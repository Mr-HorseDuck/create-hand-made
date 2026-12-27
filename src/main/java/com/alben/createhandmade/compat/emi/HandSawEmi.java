package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import dev.emi.emi.api.EmiRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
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
            // 与服务端口径对齐：KubeJS 过滤 / 数据包禁用 / L3 关闭的配方不进查看器
            if (!HandMadeRecipePool.isAvailable(ToolType.HAND_SAW, level, recipe)) {
                continue;
            }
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
                ? EmiCategories.unique("hand_saw", recipe.getId())
                : EmiCategories.recipeId("hand_saw", index);

        int rows = (results.size() + 1) / 2;
        int arrowX = 30;
        int outX = EmiLayouts.arrowEnd(arrowX);

        // ★ 空原料保护（审计 E9）：以前不管有没有原料都画箭头，空 Ingredient 走的
        //   EmiStacks.ingredient 返回 EmiStack.EMPTY，被 HandMadeEmiRecipe.input 丢掉，
        //   于是只剩一个「→ 产物」的箭头，既没有输入槽也没有空格占位。
        Ingredient first = recipe.getIngredients().isEmpty()
                ? Ingredient.EMPTY : recipe.getIngredients().get(0);
        boolean hasInput = !first.isEmpty();
        // 没有输入时不留左侧输入槽，产物列直接顶到左边，免得留一块空白
        int slotX = hasInput ? outX : EmiLayouts.PAD;

        HandMadeEmiRecipe emi = new HandMadeEmiRecipe(EmiCategories.HAND_SAW_CUTTING, id,
                Math.max(132, slotX + 2 * EmiLayouts.SLOT + EmiLayouts.PAD),
                Math.max(40, 12 + rows * 19));
        if (hasInput) {
            emi.arrow(arrowX, 12);
            emi.input(EmiStacks.ingredient(first), 8, 8);
        }
        for (int i = 0; i < results.size(); i++) {
            emi.output(EmiStacks.output(results.get(i)),
                    slotX + (i % 2) * 19, 8 + (i / 2) * 19);
        }
        registry.addRecipe(emi);
    }
}
