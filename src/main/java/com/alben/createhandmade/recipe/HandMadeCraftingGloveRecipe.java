package com.alben.createhandmade.recipe;

import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/**
 * 合成手套专属配方（L3 独占，只有戴着合成手套才认得）。
 *
 * <p>外形就是一张普通的有序合成表，只是多了两个开关：
 * <ul>
 *   <li>{@code accept_mirrored}（默认 {@code false}）：{@code false} 时只认原样摆放，
 *       {@code true} 时退化为原版有序配方的「左右镜像也算」；</li>
 *   <li>{@code mode}：{@code manual}（默认，纯手搓）/ {@code motorless}（无动力自动化），
 *       与 1.21.1 分支 0.8.1-beta 的字段一一对应，供数据包与 JEI 展示使用。</li>
 * </ul>
 */
public class HandMadeCraftingGloveRecipe extends ShapedRecipe {

    /** {@code accept_mirrored} 的缺省值（与 1.21.1 分支一致：默认只认原样）。 */
    public static final boolean DEFAULT_ACCEPT_MIRRORED = false;

    /**
     * 配方的自动化模式。
     *
     * <p>只影响展示与数据包标注：{@code MANUAL} 表示只能用手套手搓；
     * {@code MOTORLESS} 表示也允许被无动力自动化识别（与 1.21.1 分支同义）。</p>
     */
    public enum Mode {
        MANUAL("manual"),
        MOTORLESS("motorless");

        private final String key;

        Mode(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        /** 按序列化名取枚举；未知或缺失时回落 {@link #MANUAL}（宽松解析，不因笔误炸配方）。 */
        public static Mode byKey(String key) {
            if (key != null) {
                for (Mode mode : values()) {
                    if (mode.key.equalsIgnoreCase(key)) return mode;
                }
            }
            return MANUAL;
        }
    }

    private final boolean acceptMirrored;
    private final Mode mode;

    public HandMadeCraftingGloveRecipe(ResourceLocation id, String group, CraftingBookCategory category,
                                       int width, int height, NonNullList<Ingredient> recipeItems,
                                       ItemStack result, boolean acceptMirrored, Mode mode) {
        super(id, group, category, width, height, recipeItems, result);
        this.acceptMirrored = acceptMirrored;
        this.mode = mode == null ? Mode.MANUAL : mode;
    }

    public boolean acceptsMirrored() {
        return acceptMirrored;
    }

    public Mode mode() {
        return mode;
    }

    @Override
    public RecipeType<?> getType() {
        return HandMadeRecipeTypes.CRAFTING_GLOVE_RECIPE.get();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return HandMadeRecipeTypes.CRAFTING_GLOVE_SERIALIZER.get();
    }

    /**
     * 网格匹配：{@code accept_mirrored} 时直接走原版对称匹配；
     * 否则只在原样摆放（不镜像）的滑窗里找 —— 对应 1.21.1 的 {@code matchesSpecific}。
     */
    @Override
    public boolean matches(CraftingContainer input, Level level) {
        if (acceptMirrored) {
            return super.matches(input, level);
        }
        if (!canCraftInDimensions(input.getWidth(), input.getHeight())) {
            return false;
        }
        int width = getWidth();
        int height = getHeight();
        for (int offsetX = 0; offsetX <= input.getWidth() - width; offsetX++) {
            for (int offsetY = 0; offsetY <= input.getHeight() - height; offsetY++) {
                if (matchesAt(input, offsetX, offsetY)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean matchesAt(CraftingContainer input, int offsetX, int offsetY) {
        int width = getWidth();
        int height = getHeight();
        for (int i = 0; i < input.getWidth(); i++) {
            for (int j = 0; j < input.getHeight(); j++) {
                int k = i - offsetX;
                int l = j - offsetY;
                Ingredient ingredient = Ingredient.EMPTY;
                if (k >= 0 && l >= 0 && k < width && l < height) {
                    ingredient = getIngredients().get(k + l * width);
                }
                if (!ingredient.test(input.getItem(i + j * input.getWidth()))) {
                    return false;
                }
            }
        }
        return true;
    }
}
