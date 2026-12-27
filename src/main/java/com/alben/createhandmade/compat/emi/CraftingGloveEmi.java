package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.recipe.HandMadeCraftingGloveRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * ★ 合成手套 · 手动合成 / 无动力合成（对应 JEI 的两个手套页）。
 *
 * <p>数据源用 {@link HandMadeRecipePool#collectCraftingGlove(Level)}：原版 crafting →
 * Create 的 {@code mechanical_crafting} → 本模组的 {@code crafting_glove_recipe}，
 * 与手套实际匹配用的是同一份候选集，再整体过一遍 {@link HandMadeRecipePool#applyFilter}
 * （L2 数据包 / KubeJS 过滤；L3 关闭时候选集里本来就不含 L3 配方），
 * 所以「EMI 有、游戏里做不出来」不会出现。</p>
 *
 * <p>分流规则与 JEI 侧一致：L3 配方按 {@code mode} 分页，L1 配方按
 * {@code mechanical_crafting} 与否分页；手动合成页只列 shaped + 单原料 shapeless
 * （照抄 Create「自动合成」页的过滤，多槽无序配方游戏里仍可做，只是不画）。</p>
 *
 * <p>版式沿用 EMI 现有「输入槽 → 箭头 → 输出槽」：把配方网格按行摆成槽位，
 * 空格跳过不画；网格超过 {@value #MAX_DISPLAY} 格时只画左上角并补一个省略号，
 * 避免超大机械合成配方把画布撑爆。</p>
 */
final class CraftingGloveEmi {

    /** 画布最多画多少行 / 列，超出部分用省略号代替。 */
    private static final int MAX_DISPLAY = 9;

    private CraftingGloveEmi() {
    }

    static void register(EmiRegistry registry, Level level) {
        // ★ 过滤只做一次（审计 E7）：以前在循环里逐条问 isAvailable，每条都要走
        //   「配方 → id 反查 → 三张过滤表」。applyFilter 用同一套 L2 判定，但三张表只遍历一遍；
        //   L3 关闭时 collectCraftingGlove 已经不收 L3 配方，这里不必再补 isL3Blocked。
        List<Recipe<?>> recipes = HandMadeRecipePool.applyFilter(ToolType.CRAFTING_GLOVE, level,
                HandMadeRecipePool.collectCraftingGlove(level));
        int manualIndex = 0;
        int motorlessIndex = 0;
        for (Recipe<?> recipe : recipes) {
            if (!(recipe instanceof CraftingRecipe crafting)) {
                continue;
            }
            boolean isL3 = recipe instanceof HandMadeCraftingGloveRecipe;
            boolean motorless = isL3
                    ? ((HandMadeCraftingGloveRecipe) recipe).mode() == HandMadeCraftingGloveRecipe.Mode.MOTORLESS
                    : recipe instanceof MechanicalCraftingRecipe;
            if (!motorless && !(crafting instanceof ShapedRecipe)
                    && crafting.getIngredients().size() != 1) {
                // 手动合成页只列 shaped + 单原料 shapeless（多槽无序配方没有"摆法"可画）
                continue;
            }
            if (motorless) {
                registerRecipe(registry, level, crafting,
                        EmiCategories.HAND_CRAFTING_GLOVE_MOTORLESS, "hand_crafting_glove_motorless", motorlessIndex++);
            } else {
                registerRecipe(registry, level, crafting,
                        EmiCategories.HAND_CRAFTING_GLOVE_MANUAL, "hand_crafting_glove_manual", manualIndex++);
            }
        }
    }

    private static void registerRecipe(EmiRegistry registry, Level level, CraftingRecipe recipe,
                                       EmiRecipeCategory category, String categoryKey, int index) {
        ItemStack result = recipe.getResultItem(level.registryAccess());
        if (result.isEmpty()) {
            return;
        }

        List<Ingredient> ingredients = recipe.getIngredients();
        int gridW = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 1;
        int gridH = recipe instanceof ShapedRecipe shaped ? shaped.getHeight() : 1;
        gridW = Math.max(1, gridW);
        gridH = Math.max(1, gridH);
        int shownW = Math.min(gridW, MAX_DISPLAY);
        int shownH = Math.min(gridH, MAX_DISPLAY);

        ResourceLocation id = recipe.getId() != null
                ? EmiCategories.unique(categoryKey, recipe.getId())
                : EmiCategories.recipeId(categoryKey, index);

        int gridX = EmiLayouts.PAD;
        int gridY = EmiLayouts.PAD;
        int gridPixelW = shownW * EmiLayouts.SLOT;
        int gridPixelH = shownH * EmiLayouts.SLOT;
        int arrowX = gridX + gridPixelW + 2;
        int arrowY = gridY + Math.max(0, (gridPixelH - 17) / 2);
        int outX = EmiLayouts.arrowEnd(arrowX);
        int outY = gridY + Math.max(0, (gridPixelH - EmiLayouts.SLOT) / 2);
        int width = outX + EmiLayouts.SLOT + EmiLayouts.PAD;
        int height = Math.max(gridY + gridPixelH, outY + EmiLayouts.SLOT) + EmiLayouts.PAD;

        HandMadeEmiRecipe emi = new HandMadeEmiRecipe(category, id, width, height);
        emi.arrow(arrowX, arrowY);
        for (int row = 0; row < shownH; row++) {
            for (int col = 0; col < shownW; col++) {
                int slot = row * gridW + col;
                if (slot >= ingredients.size()) {
                    continue;
                }
                Ingredient ingredient = ingredients.get(slot);
                if (ingredient.isEmpty()) {
                    continue;
                }
                emi.input(EmiStacks.ingredient(ingredient),
                        gridX + col * EmiLayouts.SLOT, gridY + row * EmiLayouts.SLOT);
            }
        }
        if (gridW > MAX_DISPLAY || gridH > MAX_DISPLAY) {
            emi.label(Component.literal("…"),
                    gridX + gridPixelW - 6, gridY + gridPixelH - 10);
        }
        emi.output(EmiStacks.item(result), outX, outY);
        registry.addRecipe(emi);
    }
}
