package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.bellows.BellowsFanTypeNames;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.compat.jei.JeiRecipeSource;
import com.alben.createhandmade.compat.jei.ModJeiTypes;
import com.alben.createhandmade.compat.jei.category.animations.AnimatedHandTool;
import com.alben.createhandmade.compat.jei.display.BellowsExclusiveDisplay;
import com.alben.createhandmade.item.ModItems;
import com.zurrtum.create.client.compat.jei.CreateCategory;
import com.zurrtum.create.client.compat.jei.renderer.TwoIconRenderer;
import com.zurrtum.create.client.foundation.gui.AllGuiTextures;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;

import java.util.List;
import java.util.Locale;

/**
 * 风箱 · 第三方类型独占（v2 新增，对应上游 {@code BellowsExclusiveCategory}）。
 *
 * <p>介质体系 v2 之后，{@code bellows_recipe} 的 {@code fan_type} 可以写任意已注册的鼓风类型
 * （Create: Dragons Plus 的 {@code coloring_*}、Create: More Catalysts 的 {@code exploding} …）。
 * 这类类型没有对应的 Create 原生类别可挂，于是统一进这个类别。</p>
 *
 * <p><b>一个类型一个实例</b>：上游是「一个类别 + 一个自制 UID」，靠反射去猜第三方模组为
 * 自己的鼓风类型注册的 JEI 类别 UID；本项目的 JEI 是 29 版 {@code IRecipeType} 体系，
 * 没有那套 UID 查询入口，也不该去反射别人的模组。所以改成「每个第三方类型一个独立类别」，
 * UID 由 {@link ModJeiTypes#bellowsExclusive(Identifier)} 按类型 id 现造并缓存 ——
 * 结果是玩家在 JEI 里能按类型分页看到配方，且不会和第三方模组自己的类别抢配方。</p>
 *
 * <p><b>标题不做翻译</b>：第三方类型是运行时才出现的，静态 lang 文件里不可能预先有它的词条
 * （上游也是靠反射拿别人的 lang）。这里把类型 id 直接美化成可读文本，
 * 例如 {@code create_dragons_plus:coloring_red} → 「Coloring Red（create_dragons_plus）」。</p>
 *
 * <p><b>槽位坐标与缠魂/喷溅类别一致</b>（输入 (21,48)、产物起点 (141,48)、按 3 列向上排、高度 72）：
 * 风箱的多产物展示在三个类别里长得一样，玩家不用重新学。</p>
 *
 * <p><b>装饰层：纹理坐标用 Create 26.1 对应类别的坐标（与我们的槽位布局匹配），工具物品用
 * {@code GuiGameElement} 放大 2 倍 + 抖动动画</b>（参考 {@code FanBlastingCategory}）——
 * {@code JEI_SHADOW}(46,27) + {@code JEI_LONG_ARROW}(54 + 7 * shift, 51)，只画一道影子（同其余风箱类别），
 * 风箱放在 {@code (72, 4, 100)}（{@code shake = sin(时间 × 0.4f) × 2f}）。
 * 不是 Create 的 3D {@code FanRenderState} 鼓风机模型，也不是 16×16 小图标。</p>
 */
public class BellowsExclusiveCategory extends CreateCategory<BellowsExclusiveDisplay> {

    private static final int INPUT_X = 21;
    private static final int INPUT_Y = 48;
    private static final int SINGLE_OUTPUT_X = 141;
    private static final int SINGLE_OUTPUT_Y = 48;
    private static final int OUTPUT_STEP = 19;
    /** 产物多于 9 条时整体下移一行（与缠魂 / 喷溅类别同一个算法）。 */
    private static final int OUTPUT_WRAP_LIMIT = 9;
    private static final int OUTPUT_Y_TALL = 57;

    /** 介质触媒槽（0.8.0）：放在放大 2 倍的风箱图标右侧空位。 */
    private static final int MEDIA_X = 110;
    private static final int MEDIA_Y = 30;

    /** 这个实例服务哪种第三方鼓风类型。 */
    private final Identifier fanType;

    /**
     * @param fanType 第三方鼓风类型 id（由 {@link JeiRecipeSource#exclusiveFanTypes()} 发现）
     */
    public BellowsExclusiveCategory(Identifier fanType) {
        this.fanType = fanType;
    }

    /** 源：{@code JeiRecipeSource} 是唯一配方来源（本项目所有类别都只经过它）。 */
    public static List<BellowsExclusiveDisplay> getRecipes(Identifier fanType) {
        return JeiRecipeSource.bellowsExclusive(fanType);
    }

    /** 这个类别服务的鼓风类型 id（注册期用来判断要不要挂风箱催化剂）。 */
    public Identifier getFanType() {
        return fanType;
    }

    @Override
    public IRecipeType<BellowsExclusiveDisplay> getRecipeType() {
        return ModJeiTypes.bellowsExclusive(fanType);
    }

    @Override
    public Component getTitle() {
        // 0.8.0：优先用鼓风类型自己的译名（BellowsFanTypeNames 探测），查不到再退回美化后的 id。
        return BellowsFanTypeNames.findKey(fanType) != null
                ? BellowsFanTypeNames.displayName(fanType)
                : Component.literal(prettyName(fanType));
    }

    @Override
    public IDrawable getIcon() {
        // Create 的鼓风类别是 (螺旋桨, 介质)；本模组没有螺旋桨，换成 (风箱, 通用「介质」龙首)。
        return new TwoIconRenderer(ModItems.BELLOWS, Items.DRAGON_HEAD);
    }

    @Override
    public int getHeight() {
        return 72;
    }

    @Override
    public Identifier getIdentifier(BellowsExclusiveDisplay recipe) {
        return recipe.id();
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, BellowsExclusiveDisplay recipe, IFocusGroup focuses) {
        // 0.8.0：该鼓风类型的介质（物品 + 流体）显示为一个只读触媒槽。
        // JEI 29 的 RecipeIngredientRole 没有 CATALYST，用 RENDER_ONLY。
        IRecipeSlotBuilder media = builder.addSlot(RecipeIngredientRole.RENDER_ONLY, MEDIA_X, MEDIA_Y)
                .setBackground(SLOT, -1, -1);
        List<ItemStack> mediaStacks = BellowsMediaRegistry.mediaFor(fanType);
        if (!mediaStacks.isEmpty()) {
            media.addItemStacks(mediaStacks);
        }
        for (Fluid fluid : BellowsMediaRegistry.fluidsFor(fanType)) {
            media.addFluidStack(fluid, 1000L);
        }

        List<net.minecraft.world.item.ItemStackTemplate> results = recipe.results();
        int size = results.size();
        if (size == 1) {
            builder.addInputSlot(INPUT_X, INPUT_Y)
                    .setBackground(SLOT, -1, -1)
                    .add(recipe.input());
            builder.addOutputSlot(SINGLE_OUTPUT_X, SINGLE_OUTPUT_Y)
                    .setBackground(SLOT, -1, -1)
                    .add(results.getFirst());
            return;
        }

        int shift = 1 - Math.min(3, size);
        builder.addInputSlot(INPUT_X + shift * 5, INPUT_Y)
                .setBackground(SLOT, -1, -1)
                .add(recipe.input());

        int startX = SINGLE_OUTPUT_X + shift * 9;
        int startY = size <= OUTPUT_WRAP_LIMIT ? SINGLE_OUTPUT_Y : OUTPUT_Y_TALL;
        for (int i = 0; i < size; i++) {
            // 独占配方没有「概率」语义（那是 ProcessingOutput 的字段），所以不走 addChanceSlot，
            // 直接按显示类型里的 ItemStackTemplate 摆槽位。
            builder.addOutputSlot(startX + (i % 3) * OUTPUT_STEP, startY - (i / 3) * OUTPUT_STEP)
                    .setBackground(SLOT, -1, -1)
                    .add(results.get(i));
        }
    }

    @Override
    public void draw(BellowsExclusiveDisplay recipe, IRecipeSlotsView slotsView,
                     GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_SHADOW.render(graphics, 46, 27);
        // 箭头 x 与槽位共用同一个 shift（上游 FanBlastingCategory 的写法）。
        int shift = 1 - Math.min(3, recipe.results().size());
        AllGuiTextures.JEI_LONG_ARROW.render(graphics, 54 + 7 * shift, 51);

        // 风箱：AnimatedHandTool 的轻浮动画（0.8.0）
        AnimatedHandTool.drawBellows(graphics, getWidth() / 2f - 13, 22, 0, 2);
    }

    /**
     * 类型 id → 可读标题：{@code create_dragons_plus:coloring_red} → {@code Coloring Red（create_dragons_plus）}。
     *
     * <p>只做首字母大写与下划线换空格，不猜词义（比如 {@code fan_freezing} 不会被翻成“冻结”——
     * 那是第三方模组的命名，翻译成什么由它们自己决定，我们不越界）。</p>
     */
    private static String prettyName(Identifier id) {
        String[] words = id.getPath().split("_");
        StringBuilder builder = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (!builder.isEmpty()) {
                builder.append(' ');
            }
            builder.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        if (builder.isEmpty()) {
            builder.append(id.getPath());
        }
        return builder + "（" + id.getNamespace() + "）";
    }
}