package com.alben.createhandmade.recipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;

/**
 * 「合成手套」的 L3 独占配方类（{@code create_hand_made:crafting_glove_recipe}）。
 *
 * <p>同步写字：它不是 Create 的配方类型，Create 的动力合成器（查
 * {@code RecipeType.CRAFTING} 与 {@code create:mechanical_crafting}）<b>永远看不到</b>它，
 * 只有合成手套（{@link HandMadeTool#CRAFTING_GLOVE} 的候选集）会读到。</p>
 *
 * <p><b>格式：</b>与原版有序合成配方一致（{@code pattern} + {@code key} + {@code result}），
 * 另外多两个可选字段：
 * <ul>
 *   <li>{@code accept_mirrored}（默认 {@code false}，与 Create 动力合成配方的
 *       字段名与默认值一致）；</li>
 *   <li>{@code mode}（{@code manual} / {@code motorless}，默认 {@code manual}）——
 *       这条 L3 配方归到 JEI 的哪个页（用户要求："手动合成" / "无动力合成"，
 *       "独立 L3 里面也要这样分，为的是方便魔改"）。</li>
 * </ul>
 * 所以整合包作者可以从一条 {@code create:mechanical_crafting} 配方原样改 {@code type} 过来。</p>
 *
 * <p><b>为什么要单独一个 type 而不是并进 {@code tool_recipe}：</b>
 * {@code tool_recipe} 的 serializer 建立在 Create 的 {@code StandardProcessingRecipe} 上
 * （线性的 {@code ingredients} + {@code results}），而本模组的合成是<b>网格</b>语义，
 * 一行里的空格位置有含义，塞不进线性原料表。所以照 {@link HandMadeRecipeTypes#STONECUTTING_RECIPE}
 * 的先例给它独立常量 + 独立 serializer。</p>
 *
 * <p><b>为什么继承原版 {@link ShapedRecipe}：</b>它有 public 构造
 * {@code (String, CraftingBookCategory, ShapedRecipePattern, ItemStack)}，且
 * {@code pattern}（public 字段）、{@code getWidth()}、{@code getHeight()}、
 * {@code getIngredients()}、{@code getResultItem()}、{@code assemble()} 都可以直接复用。
 * 原版 {@code ShapedRecipe} 的 {@code getType()} 返回 {@code RecipeType.CRAFTING}、
 * {@code getSerializer()} 返回 {@code RecipeSerializer.SHAPED_RECIPE}，这里覆盖成自定义的。</p>
 *
 * <p><b>镜像：</b>{@code accept_mirrored = true} 时沿用原版的对称匹配
 * （{@code pattern.matches(input)} 自带镜像容忍）；为 {@code false} 时只看原样摆放
 * （{@link #matches} 与 Create 的 {@code MechanicalCraftingRecipe#matches} 一致）。
 * 默认 {@code false}，与 Create 动力合成配方对齐：摆反了不算成。</p>
 */
public class HandMadeCraftingGloveRecipe extends ShapedRecipe {

    /** {@code accept_mirrored} 或缺省时的值（与 Create 的 {@code mechanical_crafting} 一致）。 */
    public static final boolean DEFAULT_ACCEPT_MIRRORED = false;

    /**
     * 「这条 L3 配方算哪一类」——对应 JEI 的两个页（用户要求："无动力合成" / "手动合成"）。
     *
     * <ul>
     *   <li>{@link #MANUAL}（手动合成）：默认值。等价于原版 {@code crafting} 那一档 ——
     *       不需要任何动力，手套直接做；</li>
     *   <li>{@link #MOTORLESS}（无动力合成）：等价于 {@code create:mechanical_crafting} 那一档，
     *       由手套代劳（不用动力合成器）；</li>
     * </ul>
     */
    public enum Mode {
        /** 手动合成（默认）：出现在「手动合成」JEI 页。 */
        MANUAL("manual"),
        /** 无动力合成：出现在「无动力合成」JEI 页。 */
        MOTORLESS("motorless");

        private final String key;

        Mode(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        /** 反序列化用；识别不了的名字回落到 {@link #MANUAL}。 */
        public static Mode byKey(String key) {
            for (Mode m : values()) {
                if (m.key.equals(key)) return m;
            }
            return MANUAL;
        }
    }

    private final boolean acceptMirrored;
    private final Mode mode;

    public HandMadeCraftingGloveRecipe(String group, CraftingBookCategory category,
                                       ShapedRecipePattern pattern, ItemStack result,
                                       boolean acceptMirrored, Mode mode) {
        super(group, category, pattern, result);
        this.acceptMirrored = acceptMirrored;
        this.mode = mode == null ? Mode.MANUAL : mode;
    }

    /** 是否接受左右镜像摆放。 */
    public boolean acceptsMirrored() {
        return acceptMirrored;
    }

    /** 这条配方归到哪个 JEI 页（手动合成 / 无动力合成）。 */
    public Mode mode() {
        return mode;
    }

    @Override
    public RecipeType<?> getType() {
        return HandMadeRecipeTypes.CRAFTING_GLOVE_RECIPE.getType();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return HandMadeRecipeTypes.CRAFTING_GLOVE_RECIPE.getSerializer();
    }

    /**
     * 网格判定。
     *
     * <p>{@code acceptMirrored} 为 true 时直接用原版对称匹配；否则照
     * {@code MechanicalCraftingRecipe#matches} 的写法：滑窗逐格比对，只有完全对齐才匹配。
     * 先做了 {@code canCraftInDimensions} 的快速拒绝（输入比配方小就不可能匹配）。</p>
     */
    @Override
    public boolean matches(CraftingInput input, Level level) {
        if (acceptMirrored) {
            return this.pattern.matches(input);
        }
        if (!canCraftInDimensions(input.width(), input.height())) {
            return false;
        }
        int width = getWidth();
        int height = getHeight();
        for (int offsetX = 0; offsetX <= input.width() - width; offsetX++) {
            for (int offsetY = 0; offsetY <= input.height() - height; offsetY++) {
                if (matchesAt(input, offsetX, offsetY)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 在给定偏移处逐格比对（非镜像）。 */
    private boolean matchesAt(CraftingInput input, int offsetX, int offsetY) {
        int width = getWidth();
        int height = getHeight();
        for (int i = 0; i < input.width(); i++) {
            for (int j = 0; j < input.height(); j++) {
                int k = i - offsetX;
                int l = j - offsetY;
                Ingredient ingredient = Ingredient.EMPTY;
                if (k >= 0 && l >= 0 && k < width && l < height) {
                    ingredient = getIngredients().get(k + l * width);
                }
                if (!ingredient.test(input.getItem(i + j * input.width()))) {
                    return false;
                }
            }
        }
        return true;
    }
}
