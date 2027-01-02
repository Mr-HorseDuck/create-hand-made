package com.alben.createhandmade.item;

import com.alben.createhandmade.Config;
import com.alben.createhandmade.api.HandMadeResult;
import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.config.SyncedServerConfig;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.network.ModNetwork;
import com.alben.createhandmade.network.PressParticlesPacket;
import com.alben.createhandmade.network.PressParticlesPacket.ParticleStyle;
import com.alben.createhandmade.recipe.HandMadeCraftingGloveRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 合成手套：手搓版「动力合成器」（Create 的 Mechanical Crafter）。
 *
 * <p><b>玩法：</b>把原料按配方的样子摆在<b>水平相连的置物台</b>上（空置物台也算连通，
 * 只是不贡献物品），然后对着其中任意一个置物台蓄力（按住右键，与冲压锤同款蓄力），
 * 松手即按这块连通区域拼出的网格查配方：命中就合成、把产物给玩家、从置物台上扣掉原料，
 * 并像冲压锤一样砸出一圈物品粒子。</p>
 *
 * <p><b>检测方式</b>（对着 Create 的 {@code RecipeGridHandler} 写，但网格朝向取的是<b>玩家朝向</b>，
 * 而不是 Create 动力合成器的 {@code HORIZONTAL_FACING}）：</p>
 * <ol>
 *   <li>从被点中的置物台出发，在同一水平面（同 Y）上按四向相邻 BFS 出<b>整个连通块</b>；
 *       空置物台照样能穿过（用户要求"空置物台也参与联通"）；</li>
 *   <li>用<b>玩家朝向</b>把世界坐标映射成网格坐标：玩家右手方向是网格的 +X，
 *       玩家面朝方向是网格的 -Y（即"离玩家越远越靠上"）；</li>
 *   <li>只拿有物品的格子定边界（裁剪到最小包围盒），中间的空格照样保留成空位 ——
 *       这与 Create 的 {@code MechanicalCraftingInventory} 的裁剪方式一致；</li>
 *   <li>逐格填 {@link CraftingContainer}，按「原版 {@code crafting} → {@code create:mechanical_crafting}
 *       → 本模组 L3 独占 {@code crafting_glove_recipe}」的顺序找第一条匹配的配方。</li>
 * </ol>
 *
 * <p><b>为什么不 mixin 置物台：</b>置物台是 Create 的方块，不改它 —— 这里只读
 * {@link DepotBlockEntity#getHeldItem()} 与 {@link DepotBlockEntity#setHeldItem(ItemStack)}，
 * 以及 {@code instanceof DepotBlockEntity} 判断方块是不是置物台。</p>
 *
 * <p><b>批量加工：</b>和冲压锤一样读「批量加工」附魔（1 / 2 / 3 级 = 2 / 4 / 8 轮），每轮都会重新匹配 ——
 * 因为上一轮扣过料之后，网格可能已经不再匹配了。</p>
 *
 * <p><b>音效：</b>成功 = 「盔甲穿戴」（{@link SoundEvents#ARMOR_EQUIP_LEATHER}，皮革手套的捏合感，
 * pitch 1.3）+ Create 的 {@code CRAFTER_CRAFT}（动力合成器合成的那声"咔"，pitch 1.15）叠在一起；
 * 失败 = 只有一声压低的皮手套闷响（pitch 0.7、音量 0.7）。失败不扣耐久，只有成功才扣 1 点。</p>
 */
@Mod.EventBusSubscriber
public class CraftingGloveItem extends Item {

    // 蓄力门槛读 SyncedServerConfig（服务端权威），运行时读，不能进静态字段。

    public CraftingGloveItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getEnchantmentValue() {
        return 15;
    }

    // ================= 拦截右键 =================

    /**
     * 右键点到置物台时的拦截，与冲压锤同样的理由：
     * 不拦的话会用掉"方块交互"（比如把手里物品放进置物台），蓄力就用不起来了。
     *
     * <p>只有置物台上<b>有物品</b>时才拦；空的置物台仍然允许右键放物品（正常玩法）。</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!(player.getMainHandItem().getItem() instanceof CraftingGloveItem)) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (level.getBlockEntity(pos) instanceof DepotBlockEntity depot && !depot.getHeldItem().isEmpty()) {
            event.setUseBlock(Event.Result.DENY);
        }
    }

    // ================= 蓄力 =================

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) return;

        int usedTicks = getUseDuration(stack) - remainingTicks;
        int chargeTicks = SyncedServerConfig.craftingGloveCharge();
        if (usedTicks == chargeTicks && level.isClientSide) {
            // 蓄力完成的一刻给一声轻提示（本地播）
            player.playSound(AllSoundEvents.CONFIRM.getMainEvent(), 1.0f, 1.0f);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;

        int usedTicks = getUseDuration(stack) - timeLeft;
        if (usedTicks < SyncedServerConfig.craftingGloveCharge()) return;
        if (level.isClientSide) return;

        player.swing(player.getUsedItemHand(), true);

        // 目标：玩家视线所指的方块（与冲压锤一致）
        double blockReach = player.getBlockReach();
        Vec3 eye = player.getEyePosition(1);
        Vec3 look = player.getViewVector(1);
        Vec3 end = eye.add(look.scale(blockReach));
        BlockHitResult hit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

        BlockPos pos = null;
        if (hit.getType() == HitResult.Type.BLOCK) {
            pos = hit.getBlockPos();
        }

        HandMadeResult result = tryCraft(level, player, pos, stack);

        // 音效：成功与失败要"一听就分得出来"，同时保住皮革手套的手感。
        // 成功 → Create 的 CRAFTER_CRAFT + 皮革手感的 ARMOR_EQUIP_LEATHER（pitch 偏高 1.3）；
        // 失败 → 只来一声皮革的"闷"声（pitch 0.7、音量 0.7）。
        // 都在交互的方块处播，远近的其它玩家也能听到。
        BlockPos soundPos = pos != null ? pos : player.blockPosition();
        boolean success = result.isSuccess();
        if (success) {
            level.playSound(null, soundPos, SoundEvents.ARMOR_EQUIP_LEATHER,
                    SoundSource.PLAYERS, 1.0f, 1.3f);
            AllSoundEvents.CRAFTER_CRAFT.playOnServer(level, soundPos, 1f, 1.15f);
        } else {
            level.playSound(null, soundPos, SoundEvents.ARMOR_EQUIP_LEATHER,
                    SoundSource.PLAYERS, 0.7f, 0.7f);
        }

        // 耐久：只在成功时扣 1 点（失败不触发）
        if (success) {
            stack.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
        }
    }

    // ================= 核心：网格合成 =================

    /**
     * 对着一块置物台触发一次网格合成（朝向取玩家面朝方向）。
     *
     * @param targetPos 视线击中的方块；不是置物台时返回 {@link HandMadeResult#INVALID_TARGET}（并仍会播放失败音）
     */
    public static HandMadeResult tryCraft(Level level, Player player, @Nullable BlockPos targetPos, ItemStack tool) {
        if (level == null || player == null) return HandMadeResult.INVALID_TARGET;
        return tryCraft(level, player, targetPos, tool, player.getDirection());
    }

    /**
     * 同上，但显式指定「网格朝上方向」（玩家面朝方向）。
     */
    public static HandMadeResult tryCraft(Level level, Player player, @Nullable BlockPos targetPos,
                                          ItemStack tool, Direction facing) {
        if (level == null || player == null || targetPos == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;
        if (!(level.getBlockEntity(targetPos) instanceof DepotBlockEntity)) {
            return HandMadeResult.INVALID_TARGET;
        }

        // 连通块（含空置物台）：超过 max_depots 时只取已连到的那一片（见 collectGrid 的说明）
        boolean[] capped = {false};
        Map<BlockPos, ItemStack> grid = collectGrid(level, targetPos, facing, capped);
        if (grid.isEmpty()) return HandMadeResult.INVALID_TARGET;

        boolean hasItem = false;
        for (ItemStack s : grid.values()) {
            if (!s.isEmpty()) {
                hasItem = true;
                break;
            }
        }
        if (!hasItem) return HandMadeResult.NO_INPUT;

        int batch = Math.max(1, BatchCrafting.getBatchSize(tool));
        boolean any = false;
        for (int round = 0; round < batch; round++) {
            // 每轮重新收集 / 匹配：上一轮扣过料，网格里的物品可能已经变了
            Map<BlockPos, ItemStack> current = round == 0 ? grid
                    : collectGrid(level, targetPos, facing, null);
            HandMadeResult r = craftOnce(level, player, current, facing);
            if (!r.isSuccess()) {
                // 第一轮就失败 → 如实返回失败原因；后续轮失败 → 提前收手（已经合成了几份）
                if (round == 0) {
                    maybeWarnCapped(player, r, capped[0]);
                    return r;
                }
                break;
            }
            any = true;
        }

        if (any) {
            ToolUseEvents.post(ToolType.CRAFTING_GLOVE, level, targetPos, tool, ItemStack.EMPTY);
            return HandMadeResult.SUCCESS;
        }
        return HandMadeResult.NO_RECIPE;
    }

    /**
     * 连通数量撞了 {@code max_depots} 上限、且这一轮<b>没找到配方</b>时，给玩家一句提示。
     * 只在 {@link HandMadeResult#NO_RECIPE} 时发：其它失败原因与上限无关，多说只会变成噪音。
     */
    private static void maybeWarnCapped(Player player, HandMadeResult result, boolean capped) {
        if (!capped || result != HandMadeResult.NO_RECIPE) return;
        int limit = Math.max(1, Config.INSTANCE.craftingGloveMaxDepots.get());
        player.displayClientMessage(Component
                .translatable("message.create_hand_made.crafting_glove.depot_limit", limit)
                .withStyle(ChatFormatting.YELLOW), true);
    }

    /**
     * 一轮：收集网格 → 裁剪成 {@link CraftingContainer} → 找配方 → 执行。
     *
     * <p>返回 {@link HandMadeResult#SUCCESS} 表示这一轮真的合成了。</p>
     */
    private static HandMadeResult craftOnce(Level level, Player player, Map<BlockPos, ItemStack> grid,
                                            Direction facing) {
        // 只拿有物品的格子定边界
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (Map.Entry<BlockPos, ItemStack> e : grid.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            GridPos gp = toGridPos(e.getKey(), facing);
            minX = Math.min(minX, gp.x);
            maxX = Math.max(maxX, gp.x);
            minY = Math.min(minY, gp.y);
            maxY = Math.max(maxY, gp.y);
        }
        if (minX > maxX || minY > maxY) return HandMadeResult.NO_INPUT;

        int width = maxX - minX + 1;
        int height = maxY - minY + 1;
        // 防御：网格太大（超长条置物台链）直接拒绝
        if (width > MAX_GRID || height > MAX_GRID) return HandMadeResult.FAILED;

        List<ItemStack> items = new ArrayList<>(width * height);
        BlockPos[] cellOrigins = new BlockPos[width * height];
        Map<GridPos, BlockPos> lookup = new LinkedHashMap<>();
        for (Map.Entry<BlockPos, ItemStack> e : grid.entrySet()) {
            lookup.put(toGridPos(e.getKey(), facing), e.getKey());
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                BlockPos origin = lookup.get(new GridPos(x + minX, y + minY));
                cellOrigins[y * width + x] = origin;
                ItemStack stack = origin == null ? ItemStack.EMPTY
                        : grid.getOrDefault(origin, ItemStack.EMPTY);
                items.add(stack);
            }
        }

        GridCraftingContainer input = new GridCraftingContainer(width, height, items);
        if (input.isEmpty()) return HandMadeResult.NO_INPUT;

        Recipe<?> matched = findRecipe(level, input);
        if (matched == null) return HandMadeResult.NO_RECIPE;

        // 产物
        ItemStack result = assemble(matched, input, level);
        if (result.isEmpty()) return HandMadeResult.NO_RECIPE;

        // 扣料：每个非空输入格各扣 1 个。
        // 扣完必须 notifyUpdate()：DepotBlockEntity#setHeldItem 只写 depotBehaviour.heldItem，
        // 不发同步包，少了这一步客户端还显示旧物品 —— 就是"幽灵物品"。
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).isEmpty()) continue;
            BlockPos origin = cellOrigins[i];
            if (origin == null) continue;
            if (!(level.getBlockEntity(origin) instanceof DepotBlockEntity depot)) continue;
            ItemStack held = depot.getHeldItem();
            if (held.isEmpty()) continue;
            held.shrink(1);
            depot.setHeldItem(held.isEmpty() ? ItemStack.EMPTY : held);
            depot.notifyUpdate();
        }

        // 给玩家：背包，塞不下就掉在脚下
        if (!player.getInventory().add(result)) {
            player.drop(result, false);
        } else {
            // 吸收音效：物品直接进背包，这里补一个拾取音，不发任何提示文字
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.2f,
                    1.0f + level.getRandom().nextFloat() * 0.4f);
        }

        // 粒子（复用冲压锤的 PRESS 样式）
        broadcastParticles(level, cellOrigins, items);
        return HandMadeResult.SUCCESS;
    }

    /**
     * 调 {@code Recipe#assemble}。
     *
     * <p>{@code Recipe<?>} 的泛型参数是通配符，编译器无法确认 {@link CraftingContainer}
     * 就是那条配方接受的输入类型，所以这里按原始类型调一次（候选集只可能是 CraftingRecipe）。</p>
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static ItemStack assemble(Recipe<?> recipe, CraftingContainer input, Level level) {
        Recipe raw = recipe;
        return raw.assemble(input, level.registryAccess());
    }

    /**
     * 在候选集里找匹配的配方。
     *
     * <p><b>「最大配方优先」</b>：候选按 宽×高 降序 排一遍再试，第一条命中的就用。
     * 同尺寸内的相对顺序仍是候选集原序（原版 crafting → create:mechanical_crafting
     * → L3 crafting_glove_recipe），也就是 L1 优先于 L3。</p>
     */
    @Nullable
    private static Recipe<?> findRecipe(Level level, CraftingContainer input) {
        try {
            List<Recipe<?>> candidates = sortedCandidates(level);
            for (Recipe<?> recipe : candidates) {
                if (matchesGrid(recipe, input, level)) return recipe;
            }
        } catch (Exception ignored) {
            // 畸形配方不应中断整次合成（与冲压锤一致）
        }
        return null;
    }

    /**
     * 候选集 + 排序结果，按「配方集身份 + 配方池 epoch」缓存。
     *
     * <p>★ 批量加工（附魔 2/4/8 轮）每轮都会重找配方，而每轮都重建候选集意味着
     * 把整个 crafting 表遍历 + 过滤 + 排序 8 遍；候选集只取决于配方集，
     * 一轮之内不会变（扣料不影响候选），所以这里缓存到配方集或过滤规则变化为止。</p>
     */
    private record CandidateCache(Object manager, int epoch, List<Recipe<?>> sorted) {}

    private static volatile CandidateCache CANDIDATE_CACHE;

    /** 世界卸载 / 退出存档时调用：丢掉候选缓存里对旧 RecipeManager 的强引用（审计 P3 #47）。 */
    public static void clearCandidateCache() {
        CANDIDATE_CACHE = null;
    }

    private static List<Recipe<?>> sortedCandidates(Level level) {
        Object manager = level.getRecipeManager();
        int epoch = HandMadeRecipePool.cacheEpoch();
        CandidateCache cached = CANDIDATE_CACHE;
        if (cached != null && cached.manager() == manager && cached.epoch() == epoch) {
            return cached.sorted();
        }
        List<Recipe<?>> list = new ArrayList<>(collectCandidates(level));
        list.sort((a, b) -> Integer.compare(area(b), area(a)));
        List<Recipe<?>> sorted = List.copyOf(list);
        CANDIDATE_CACHE = new CandidateCache(manager, epoch, sorted);
        return sorted;
    }

    /**
     * 候选配方：原版 crafting → create:mechanical_crafting → L3 crafting_glove_recipe。
     * 都经过 {@link HandMadeRecipePool#isAvailable} 过滤（禁用分区 / 逐条禁用）。
     */
    private static List<Recipe<?>> collectCandidates(Level level) {
        List<Recipe<?>> candidates = new ArrayList<>();

        for (CraftingRecipe r : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (r instanceof CraftingRecipe && HandMadeRecipePool.isAvailable(ToolType.CRAFTING_GLOVE, level, r)) {
                candidates.add(r);
            }
        }

        RecipeType<MechanicalCraftingRecipe> mechanicalType = AllRecipeTypes.MECHANICAL_CRAFTING.getType();
        for (MechanicalCraftingRecipe r : level.getRecipeManager().getAllRecipesFor(mechanicalType)) {
            if (HandMadeRecipePool.isAvailable(ToolType.CRAFTING_GLOVE, level, r)) {
                candidates.add(r);
            }
        }

        // L3 独占：disable.l3_recipes 时整体不参与
        if (!HandMadeRecipePool.isL3RecipesDisabled()) {
            for (HandMadeCraftingGloveRecipe r : level.getRecipeManager()
                    .getAllRecipesFor(HandMadeRecipeTypes.CRAFTING_GLOVE_RECIPE.get())) {
                if (HandMadeRecipePool.isAvailable(ToolType.CRAFTING_GLOVE, level, r)) {
                    candidates.add(r);
                }
            }
        }
        return candidates;
    }

    /** 配方的网格面积（宽×高），排序用的；不是 shaped 的按 0 算（排最后）。 */
    private static int area(Recipe<?> recipe) {
        if (recipe instanceof ShapedRecipe shaped) {
            return shaped.getWidth() * shaped.getHeight();
        }
        return 0;
    }

    /**
     * 网格匹配：按配方类分派。
     *
     * <ul>
     *   <li>{@link MechanicalCraftingRecipe}（Create 机械合成）：它盖掉了
     *       {@code matches} 并加了 {@code instanceof MechanicalCraftingInventory} 检查，
     *       而本模组只构造普通 {@link CraftingContainer}，所以这里自己实现同样的比对；</li>
     *   <li>{@link HandMadeCraftingGloveRecipe}（L3 独占）：它自己实现了同样的网格匹配；</li>
     *   <li>其余 {@link CraftingRecipe}（原版有序 / 无序）：直接用原版 {@code matches}。</li>
     * </ul>
     */
    private static boolean matchesGrid(Recipe<?> recipe, CraftingContainer input, Level level) {
        if (recipe instanceof MechanicalCraftingRecipe mechanical) {
            return matchesMechanical(mechanical, input);
        }
        if (recipe instanceof CraftingRecipe crafting) {
            return crafting.matches(input, level);
        }
        return false;
    }

    /**
     * Create 机械合成配方的网格匹配（{@code MechanicalCraftingRecipe#matches} 的等价实现）。
     *
     * <p>{@code accept_mirrored = true} 时用原版对称匹配（滑窗内原样或镜像都算）；
     * 否则与 Create 一样只认原样摆放（滑窗逐格比对）。</p>
     */
    private static boolean matchesMechanical(MechanicalCraftingRecipe recipe, CraftingContainer input) {
        if (!recipe.canCraftInDimensions(input.getWidth(), input.getHeight())) {
            return false;
        }
        int width = recipe.getWidth();
        int height = recipe.getHeight();
        boolean mirrored = recipe.acceptsMirrored();
        for (int offsetX = 0; offsetX <= input.getWidth() - width; offsetX++) {
            for (int offsetY = 0; offsetY <= input.getHeight() - height; offsetY++) {
                if (matchesMechanicalAt(recipe, input, offsetX, offsetY, false)) {
                    return true;
                }
                if (mirrored && matchesMechanicalAt(recipe, input, offsetX, offsetY, true)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesMechanicalAt(MechanicalCraftingRecipe recipe, CraftingContainer input,
                                               int offsetX, int offsetY, boolean mirrored) {
        int width = recipe.getWidth();
        int height = recipe.getHeight();
        var ingredients = recipe.getIngredients();
        for (int i = 0; i < input.getWidth(); i++) {
            for (int j = 0; j < input.getHeight(); j++) {
                int k = i - offsetX;
                int l = j - offsetY;
                Ingredient ingredient = Ingredient.EMPTY;
                if (k >= 0 && l >= 0 && k < width && l < height) {
                    int col = mirrored ? width - k - 1 : k;
                    ingredient = ingredients.get(col + l * width);
                }
                if (!ingredient.test(input.getItem(i + j * input.getWidth()))) {
                    return false;
                }
            }
        }
        return true;
    }

    // ================= 连通块 / 坐标映射 =================

    /** 网格上的整数坐标（玩家视角：+x 向右，-y 远离玩家）。 */
    private record GridPos(int x, int y) {
    }

    /**
     * 把世界坐标映射成玩家视角的网格坐标。
     *
     * <p>玩家面朝 {@code facing}，右手方向 {@code right = facing.getClockWise()}：
     * <ul>
     *   <li>gridX = 沿 right 的投影（向右为正）</li>
     *   <li>gridY = 沿 facing 的投影的<b>负数</b>（远离玩家为小 y，即"上"）</li>
     * </ul>
     */
    private static GridPos toGridPos(BlockPos pos, Direction facing) {
        Direction right = facing.getClockWise();
        int gx = right.getStepX() * pos.getX() + right.getStepZ() * pos.getZ();
        int gy = -(facing.getStepX() * pos.getX() + facing.getStepZ() * pos.getZ());
        return new GridPos(gx, gy);
    }

    /**
     * 收集连通块（同 Y 水平面、四向相邻的置物台），返回「方块 → 置物台上的物品」。
     *
     * <p>空置物台也是连通块的一部分（BFS 会穿过它），只是它的物品是空栈。
     * 斜角不连通（只走 {@link Direction.Plane#HORIZONTAL} 的四向）。</p>
     *
     * <p>置物台数量上限读 {@code tools.crafting_glove.max_depots}（默认 256）：
     * 撞上限时不判失败，只做一次温和的截断 —— 取 BFS 层序前 {@code max_depots} 个，
     * 其余不参与匹配、也不会被扣料。</p>
     *
     * <p>每个置物台只算一件：置物台里是一摞，这里把数量归一成 1 当成一个配方格；
     * 那一摞的剩余数量交给扣料阶段 {@code shrink(1)} 去消化。</p>
     */
    private static Map<BlockPos, ItemStack> collectGrid(Level level, BlockPos start, Direction facing,
                                                        boolean[] cappedOut) {
        Map<BlockPos, ItemStack> result = new LinkedHashMap<>();
        List<BlockPos> frontier = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        frontier.add(start);
        visited.add(start);

        int y = start.getY();
        int limit = Math.max(1, Config.INSTANCE.craftingGloveMaxDepots.get());

        for (int i = 0; i < frontier.size(); i++) {
            BlockPos pos = frontier.get(i);
            if (!(level.getBlockEntity(pos) instanceof DepotBlockEntity depot)) continue;
            if (result.size() >= limit) {
                // 撞上限：不判失败，也不再往后看 —— 只把已经收集到的这一片交出去查配方
                if (cappedOut != null) cappedOut[0] = true;
                break;
            }
            ItemStack held = depot.getHeldItem();
            result.put(pos, held.isEmpty() ? ItemStack.EMPTY : held.copyWithCount(1));

            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(dir);
                if (next.getY() != y) continue;
                if (visited.contains(next)) continue;
                if (!(level.getBlockEntity(next) instanceof DepotBlockEntity)) continue;
                visited.add(next);
                frontier.add(next);
            }
        }
        return result;
    }

    // ================= 粒子 =================

    /**
     * 复刻冲压锤的粒子广播：对每个有物品的格子各播一次。
     * 手套一次合成会涉及多个置物台，所以按格子逐个包一个 {@link PressParticlesPacket}，
     * 只发给 64 格内的玩家（与冲压锤的可见范围一致）。
     */
    private static void broadcastParticles(Level level, BlockPos[] cellOrigins, List<ItemStack> items) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        for (int i = 0; i < items.size(); i++) {
            ItemStack s = items.get(i);
            BlockPos pos = cellOrigins[i];
            if (s.isEmpty() || pos == null) continue;

            PressParticlesPacket packet = new PressParticlesPacket(pos, s, ParticleStyle.PRESS);
            // 就近广播：一次 send 由服务端按 TargetPoint 分发，取代「遍历 players 逐个发包」
            // （与冲压锤/搅拌杖同一口径）。手套一次合成有多个格子，逐玩家发会被放大成
            // 「格子数 × 玩家数」次序列化。
            ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(
                    () -> new PacketDistributor.TargetPoint(
                            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            64.0, serverLevel.dimension())), packet);
        }
    }

    // ================= 网格容器 =================

    /**
     * 1.20.1 的 {@link CraftingContainer} 最小实现：按行主序装 {@code width * height} 个格子。
     * 只读不改（合成扣料走置物台），所以 setItem/removeItem 只做最朴素的实现。
     */
    private static final class GridCraftingContainer implements CraftingContainer {

        private final int width;
        private final int height;
        private final List<ItemStack> items;

        GridCraftingContainer(int width, int height, List<ItemStack> items) {
            this.width = width;
            this.height = height;
            this.items = items;
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }

        @Override
        public List<ItemStack> getItems() {
            return items;
        }

        @Override
        public int getContainerSize() {
            return items.size();
        }

        @Override
        public boolean isEmpty() {
            for (ItemStack stack : items) {
                if (!stack.isEmpty()) return false;
            }
            return true;
        }

        @Override
        public ItemStack getItem(int index) {
            return index >= 0 && index < items.size() ? items.get(index) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int index, int count) {
            ItemStack stack = getItem(index);
            if (stack.isEmpty()) return ItemStack.EMPTY;
            items.set(index, ItemStack.EMPTY);
            return stack;
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            return removeItem(index, 0);
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            if (index >= 0 && index < items.size()) {
                items.set(index, stack);
            }
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            NonNullList<ItemStack> blank = NonNullList.withSize(items.size(), ItemStack.EMPTY);
            for (int i = 0; i < items.size(); i++) {
                items.set(i, blank.get(i));
            }
        }

        @Override
        public void fillStackedContents(StackedContents stackedContents) {
            for (ItemStack stack : items) {
                stackedContents.accountStack(stack);
            }
        }
    }

    // ================= 常量 =================

    /**
     * 网格边长上限（防御用，硬编码）。
     * 这不是配置项 {@code tools.crafting_glove.max_depots}（那个在 {@link #collectGrid} 里生效），
     * 只是包围盒 宽/高 的兜底，避免一次合成把内存撑爆。
     */
    private static final int MAX_GRID = 64;
}
