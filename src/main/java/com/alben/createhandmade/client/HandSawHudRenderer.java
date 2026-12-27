package com.alben.createhandmade.client;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.item.HandSawItem;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.util.ItemStacks;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

@Mod.EventBusSubscriber(modid = CreateHandMade.MODID, value = Dist.CLIENT)
public class HandSawHudRenderer {

    /** 模组自带槽位贴图（18×18，含 1px 边框） */
    private static final ResourceLocation SLOT_SPRITE =
            new ResourceLocation(CreateHandMade.MODID, "textures/gui/slot.png");

    private static final int SLOT_SIZE = 18;
    private static final int SLOT_GAP = 4;
    private static final int ITEM_INSET = 1;

    /** 槽间距步长（一个槽占的横向/纵向空间）。行距与列距共用它。 */
    private static final int SLOT_STEP = SLOT_SIZE + SLOT_GAP;   // 22

    /** 每行最多几个槽。 */
    private static final int MAX_COLS = 9;

    /** 最多几行。 */
    private static final int MAX_ROWS = 4;

    /** 网格总容量（也是滑动窗口的格位总数：4 行 × 9 列）。 */
    private static final int MAX_SLOTS = MAX_COLS * MAX_ROWS;    // 36

    /** 选中槽位的高亮颜色（金橙色，ARGB） */
    private static final int HIGHLIGHT_COLOR = 0xFFFFD966;

    /** 滑动窗口指示符（"+N"）的文字颜色：灰色。 */
    private static final int MORE_TEXT_COLOR = 0xAAAAAA;

    /** 指示符文字相对所在格位槽顶的垂直偏移。 */
    private static final int MORE_TEXT_Y_OFFSET = 5;

    /** 指示符的语言键（值是 "+%s"）。 */
    private static final String MORE_LANG_KEY = "hud.create_hand_made.hand_saw.more";

    /**
     * 配方产物的客户端缓存：配方实例 → 产物。
     *
     * <p>{@code getResultItem} 每次都新建 ItemStack，而 HUD 每帧最多画 36 格。产物只由
     * (配方, 注册表) 决定，所以按配方实例缓存；资源重载后配方实例会换新，用
     * RecipeManager 实例 + {@code HandMadeRecipePool.cacheEpoch()} 做失效判定。</p>
     */
    private static final Map<Recipe<?>, ItemStack> RESULT_CACHE = new IdentityHashMap<>();
    private static Object resultCacheManager;
    private static int resultCacheEpoch = Integer.MIN_VALUE;

    private static ItemStack resultFor(Recipe<?> recipe, Level level) {
        Object manager = level.getRecipeManager();
        int epoch = HandMadeRecipePool.cacheEpoch();
        if (manager != resultCacheManager || epoch != resultCacheEpoch) {
            RESULT_CACHE.clear();
            resultCacheManager = manager;
            resultCacheEpoch = epoch;
        }
        ItemStack cached = RESULT_CACHE.get(recipe);
        if (cached == null) {
            cached = recipe.getResultItem(level.registryAccess());
            RESULT_CACHE.put(recipe, cached);
        }
        return cached;
    }

    /**
     * 切削配方列表的 HUD 层备忘。
     *
     * <p>{@code HandSawItem.getCuttingRecipes} 内部已经按 (RecipeManager, epoch, 物品+NBT) 缓存，
     * 但每帧仍要构造 Key、做一次深度 NBT 比较并查表。HUD 只可能对同一个副手物品连续重绘，
     * 所以在更外层再记一层：物品 / RecipeManager 实例 / epoch 任一变化才真的回去查。</p>
     *
     * <p>只对<b>无 NBT</b>的栈启用这层备忘 —— 同一份 CompoundTag 可能被原地改写，靠引用比较
     * 会漏判；有 NBT 时照常走 {@code getCuttingRecipes} 自己的深度比较。</p>
     */
    private static Item lastInputItem;
    private static CompoundTag lastInputTag;
    private static Object cuttingCacheManager;
    private static int cuttingCacheEpoch = Integer.MIN_VALUE;
    private static List<Recipe<?>> cuttingRecipes = List.of();

    private static List<Recipe<?>> recipesFor(Level level, ItemStack off) {
        Object manager = level.getRecipeManager();
        int epoch = HandMadeRecipePool.cacheEpoch();
        CompoundTag tag = off.getTag();
        if (tag == null && lastInputTag == null && off.getItem() == lastInputItem
                && manager == cuttingCacheManager && epoch == cuttingCacheEpoch) {
            return cuttingRecipes;
        }
        List<Recipe<?>> recipes = HandSawItem.getCuttingRecipes(level, off);
        lastInputItem = off.getItem();
        lastInputTag = tag;
        cuttingCacheManager = manager;
        cuttingCacheEpoch = epoch;
        cuttingRecipes = recipes;
        return recipes;
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        // 只第一人称显示
        if (mc.options.getCameraType() != CameraType.FIRST_PERSON) return;

        // 主手必须拿手锯
        ItemStack mainHand = player.getMainHandItem();
        if (!(mainHand.getItem() instanceof HandSawItem)) return;

        // 副手必须有物品
        ItemStack off = player.getOffhandItem();
        if (off.isEmpty()) return;

        // 查切削配方（HUD 层备忘，同一物品不重复查）
        Level level = player.level();
        List<Recipe<?>> recipes = recipesFor(level, off);
        if (recipes.isEmpty()) return;

        // ★ 直接用 recipes 列表，不再单独收集 outputs。
        //   原因：switchRecipe / executeCut 都用 recipes.get(index)，
        //   如果 HUD 跳过空结果的配方，index 会和 recipes 列表错位，
        //   表现为"HUD 高亮和字幕不一致、切割按字幕切"。
        int total = recipes.size();

        // 读取当前选中索引（NBT）
        int index = ItemStacks.getInt(mainHand, HandSawItem.NBT_RECIPE_INDEX);
        if (index < 0 || index >= total) index = 0;

        // 计算位置：多行网格，整体水平居中；垂直方向上"最下面一行"固定在屏幕 1/3 处
        GuiGraphics graphics = event.getGuiGraphics();
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();

        // ★ 滑动窗口：配方数超过 MAX_SLOTS 时不再截断，而是让 36 个格位变成一扇滑动的窗。
        //   total ≤ 36 时退化成"窗口 = 全部配方、两端都没有指示符"，与旧版逐像素一致。
        //
        //   两遍计算：先假设只有一端溢出（35 槽）推出指示符个数，再用"实际的指示符个数"
        //   重算窗口。total > 36 时第一遍必然至少算出 1 个指示符，所以第二遍的窗口只会是
        //   34 或 35 槽（两端都溢出 / 只有一端溢出）——不会退化成 36 槽那种装不下的情况。
        int start;
        int visibleSlots;
        if (total <= MAX_SLOTS) {
            start = 0;
            visibleSlots = total;
        } else {
            int guessedSlots = MAX_SLOTS - 1;                       // 35：先假设只有一端溢出
            int guessedStart = clamp(index - (guessedSlots - 1) / 2, 0,
                    Math.max(0, total - guessedSlots));
            int guessedIndicators = (guessedStart > 0 ? 1 : 0)
                    + (guessedStart + guessedSlots < total ? 1 : 0);

            visibleSlots = MAX_SLOTS - guessedIndicators;           // 35 或 34
            start = clamp(index - (visibleSlots - 1) / 2, 0, Math.max(0, total - visibleSlots));
        }
        int end = start + visibleSlots;

        // 两端的指示符：格位 0 = "前面还藏着 start 个"，格位 MAX_SLOTS−1 = "后面还藏着 total − end 个"
        int beforeCount = start > 0 ? 1 : 0;
        int afterCount = end < total ? 1 : 0;

        // 窗口内真正要画的槽数。两遍计算已经保证它等于 36 − 指示符数，这里再取一次 min 只是防御。
        int slotsToDraw = Math.min(end - start, MAX_SLOTS - beforeCount - afterCount);

        // 行/列基准：按"实际占用的列数"居中，所有行都从这个左边距开始排（所以各槽横向对齐）。
        int rows = (slotsToDraw + MAX_COLS - 1) / MAX_COLS;
        int cols = Math.min(MAX_COLS, slotsToDraw);
        int gridWidth = cols * SLOT_SIZE + (cols - 1) * SLOT_GAP;
        int leftX = (screenWidth - gridWidth) / 2;

        // 最下面一行的 y（= 改造前单行的 y）。第 r 行在其上方 (rows−1−r) 个行距处。
        int baselineY = screenHeight / 3;

        // 前指示符占格位 0
        if (beforeCount == 1) {
            drawIndicator(graphics, mc.font, gridX(leftX, 0), gridY(baselineY, rows, 0), start);
        }

        // 中间格位：窗口内的槽按顺序铺开（选中项一定落在 [start, end) 内）
        for (int k = 0; k < slotsToDraw; k++) {
            int cell = beforeCount + k;
            int slot = start + k;
            // ★ 现算产物：和 switchRecipe / executeCut 走同一个 recipes 列表，索引一定对齐。
            //   getResultItem 每次都会新分配一个 ItemStack，36 格满窗就是每帧 36 次；
            //   产物只取决于 (配方, 注册表)，按配方缓存到 epoch 变化为止。
            ItemStack result = resultFor(recipes.get(slot), level);
            renderSlot(graphics, mc.font, result,
                    gridX(leftX, cell), gridY(baselineY, rows, cell), slot == index);
        }

        // 后指示符占格位 MAX_SLOTS − 1
        if (afterCount == 1) {
            int cell = MAX_SLOTS - 1;
            drawIndicator(graphics, mc.font, gridX(leftX, cell), gridY(baselineY, rows, cell), total - end);
        }
    }

    /** 把 {@code value} 夹到 {@code [min, max]}。 */
    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }

    /** 格位索引（0..MAX_SLOTS−1）→ 屏幕 x。 */
    private static int gridX(int leftX, int cell) {
        return leftX + (cell % MAX_COLS) * SLOT_STEP;
    }

    /** 格位索引（0..MAX_SLOTS−1）→ 屏幕 y。第 r 行在 baselineY 上方 (rows−1−r) 个行距处。 */
    private static int gridY(int baselineY, int rows, int cell) {
        return baselineY - (rows - 1 - cell / MAX_COLS) * SLOT_STEP;
    }

    /**
     * 画一个滑动窗口指示符：{@code +N}（N = 该方向被窗口挡住的配方数）。
     */
    private static void drawIndicator(GuiGraphics graphics, Font font, int cellX, int cellY, int hiddenCount) {
        String text = indicatorText(hiddenCount);
        int x = cellX + SLOT_SIZE / 2 - font.width(text) / 2;
        int y = cellY + MORE_TEXT_Y_OFFSET;
        graphics.drawString(font, text, x, y, MORE_TEXT_COLOR, true);
    }

    /**
     * {@code +N} 指示符文案缓存。
     *
     * <p>{@code translatable(..).getString()} 每次都要建组件、查语言表、跑格式化，而 N 只有
     * 「被挡住的配方数」这么几种取值，缓存住即可。</p>
     *
     * <p>键里不带语言：这条文案在每一个 lang 文件里都是纯格式串 {@code "+%s"}（数字加号，任何
     * 语言下分量一致），所以换语言不会让缓存变脏。真要哪天有人给它加了别的词，
     * {@link #clearTextCache()} 就在那儿（推测：目前没有更便宜的语言变更信号可用，
     * {@code options.languageCode} 未在本项目 API 参考里核对过，不敢直接读）。</p>
     */
    private static final Map<Integer, String> MORE_TEXT_CACHE = new HashMap<>();
    private static final int MORE_TEXT_CACHE_LIMIT = 64;

    private static String indicatorText(int hiddenCount) {
        String cached = MORE_TEXT_CACHE.get(hiddenCount);
        if (cached != null) return cached;
        String text = Component.translatable(MORE_LANG_KEY, hiddenCount).getString();
        if (MORE_TEXT_CACHE.size() < MORE_TEXT_CACHE_LIMIT) MORE_TEXT_CACHE.put(hiddenCount, text);
        return text;
    }

    /** 语言/资源重载后作废 {@link #MORE_TEXT_CACHE}（当前没有调用方，留给将来的语言变更钩子）。 */
    public static void clearTextCache() {
        MORE_TEXT_CACHE.clear();
    }

    private static void renderSlot(GuiGraphics graphics, Font font, ItemStack stack,
                                   int x, int y, boolean selected) {
        // 模组自带槽位贴图（1.20.1 传统 blit）
        graphics.blit(SLOT_SPRITE, x, y, 0, 0, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE);

        // ★ 空产物只画槽框，不画物品图标和数量角标
        if (!stack.isEmpty()) {
            int itemX = x + ITEM_INSET;
            int itemY = y + ITEM_INSET;
            graphics.renderItem(stack, itemX, itemY);
            graphics.renderItemDecorations(font, stack, itemX, itemY);
        }

        // 选中槽位：画一圈金色高亮边框（贴在槽外沿 1px 处）
        if (selected) {
            drawOutline(graphics, x - 1, y - 1, SLOT_SIZE + 2, SLOT_SIZE + 2, HIGHLIGHT_COLOR);
        }
    }

    /** 用四次 fill 模拟 1px 边框（1.20.1 没有 renderOutline） */
    private static void drawOutline(GuiGraphics graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x, y, x + w, y + 1, color);
        graphics.fill(x, y + h - 1, x + w, y + h, color);
        graphics.fill(x, y, x + 1, y + h, color);
        graphics.fill(x + w - 1, y, x + w, y + h, color);
    }
}