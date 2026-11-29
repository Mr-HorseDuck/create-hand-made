package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import dev.emi.emi.api.EmiRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * ★ 手锯 · 切削（对应 JEI「手锯切削」页）。
 *
 * <p>数据源直接用 {@link HandMadeRecipePool#getBaseRecipes(ToolType, Level)}，
 * 与 JEI 侧、游戏内实际可加工的配方是同一份池子（L1 Create 切削 + L3 本模组独立配方），
 * 所以不会出现「JEI 有、EMI 没有」的漂移。</p>
 */
final class HandSawEmi {

    private HandSawEmi() {
    }

    static void register(EmiRegistry registry, Level level) {
        List<Recipe<?>> recipes = HandMadeRecipePool.getBaseRecipes(ToolType.HAND_SAW, level);
        int index = 0;
        for (Recipe<?> recipe : recipes) {
            if (!(recipe instanceof CuttingRecipe cutting)) {
                continue;
            }
            registerCutting(registry, cutting, index++);
        }
    }

    private static void registerCutting(EmiRegistry registry, CuttingRecipe recipe, int index) {
        List<ProcessingOutput> results = recipe.getRollableResults();
        if (results.isEmpty()) {
            return;
        }

        ResourceLocation id = recipe.getId() != null
                ? EmiCategories.unique(recipe.getId())
                : EmiCategories.recipeId("hand_saw", index);

        int rows = (results.size() + 1) / 2;
        int arrowX = 30;
        int outX = EmiLayouts.arrowEnd(arrowX);
        HandMadeEmiRecipe emi = new HandMadeEmiRecipe(EmiCategories.HAND_SAW_CUTTING, id,
                Math.max(132, outX + 2 * EmiLayouts.SLOT + EmiLayouts.PAD),
                Math.max(40, 12 + rows * 19));
        emi.arrow(arrowX, 12);

        if (!recipe.getIngredients().isEmpty()) {
            emi.input(EmiStacks.ingredient(recipe.getIngredients().get(0)), 8, 8);
        }
        for (int i = 0; i < results.size(); i++) {
            emi.output(EmiStacks.output(results.get(i)),
                    outX + (i % 2) * 19, 8 + (i / 2) * 19);
        }
        registry.addRecipe(emi);
    }
}
