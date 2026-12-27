package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import dev.emi.emi.api.EmiRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 手工组装（序列组装的手搓版）。
 *
 * <p>这类配方在 EMI 里没法像 JEI 的子类别那样把「每一步用哪个工具」铺成流程条，
 * 所以这里只展示「起始物品 + 中途追加的原料 → 可能的产物」，并标一行「循环 N 次」，
 * 具体步骤写在手册里（手册「手搓流水线」一节有完整说明）。</p>
 */
final class SequencedAssemblyEmi {

    private SequencedAssemblyEmi() {
    }

    static void register(EmiRegistry registry, Level level) {
        int index = 0;
        for (HandMadeSequencedAssemblyRecipe recipe
                : level.getRecipeManager().getAllRecipesFor(HandMadeSequencedAssemblyRecipe.recipeType())) {
            List<ProcessingOutput> outputs = recipe.resultPool;
            if (outputs == null || outputs.isEmpty()) {
                continue;
            }
            // L3 关闭时整条流水线不该出现在查看器里（与服务端 isAvailable 同一判定）
            if (HandMadeRecipePool.isL3Blocked(recipe)) {
                continue;
            }

            List<Ingredient> inputs = new ArrayList<>(recipe.getIngredients());
            List<Ingredient> extra = new ArrayList<>();
            recipe.addAdditionalIngredientsAndMachines(extra);
            inputs.addAll(extra);

            int cols = EmiLayouts.columns(inputs.size());
            int rows = EmiLayouts.rows(inputs.size(), cols);
            int outCols = EmiLayouts.columns(outputs.size());
            int outRows = EmiLayouts.rows(outputs.size(), outCols);
            int bodyH = Math.max(rows, outRows) * EmiLayouts.SLOT;

            int arrowX = EmiLayouts.PAD + cols * EmiLayouts.SLOT + 4;
            int outX = EmiLayouts.arrowEnd(arrowX);
            int width = outX + outCols * EmiLayouts.SLOT + EmiLayouts.PAD;
            // 底部留一行写「循环 N 次」
            int height = EmiLayouts.PAD + bodyH + 14;

            ResourceLocation id = recipe.getId() != null
                    ? EmiCategories.unique("hand_sequenced_assembly", recipe.getId())
                    : EmiCategories.recipeId("hand_sequenced_assembly", index);

            HandMadeEmiRecipe emi = new HandMadeEmiRecipe(EmiCategories.HAND_SEQUENCED_ASSEMBLY,
                    id, width, height);
            emi.arrow(arrowX, EmiLayouts.PAD + bodyH / 2 - 2);
            for (int i = 0; i < inputs.size(); i++) {
                emi.input(EmiStacks.ingredient(inputs.get(i)),
                        EmiLayouts.PAD + (i % cols) * EmiLayouts.SLOT,
                        EmiLayouts.PAD + (i / cols) * EmiLayouts.SLOT);
            }
            for (int i = 0; i < outputs.size(); i++) {
                emi.output(EmiStacks.output(outputs.get(i)),
                        outX + (i % outCols) * EmiLayouts.SLOT,
                        EmiLayouts.PAD + (i / outCols) * EmiLayouts.SLOT);
            }
            emi.label(Component.translatable("emi.create_hand_made.loops", recipe.getLoops()),
                    EmiLayouts.PAD, EmiLayouts.PAD + bodyH + 2);
            registry.addRecipe(emi);
            index++;
        }
    }
}
