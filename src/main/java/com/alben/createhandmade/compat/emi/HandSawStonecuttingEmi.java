package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.ToolType;
import dev.emi.emi.api.EmiRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.level.Level;

/**
 * ★ 手锯 · 切石。
 *
 * <p>与 JEI 侧的差别：那边继承 Create 的 {@code BlockCuttingCategory}，
 * 会把「同一个输入的所有切石产物」折叠成一页 15 格（{@code condenseRecipes}）。
 * 那个类在 Create 的 {@code compat.jei} 包里，**离开 JEI 就会 NoClassDefFoundError**，
 * 所以 EMI 这边改成「一条切石配方一页」，信息不丢，只是页数多。</p>
 */
final class HandSawStonecuttingEmi {

    private HandSawStonecuttingEmi() {
    }

    static void register(EmiRegistry registry, Level level) {
        int index = 0;
        for (Recipe<?> recipe : HandMadeRecipePool.getBaseRecipes(ToolType.HAND_SAW_STONECUTTING, level)) {
            // 与服务端口径对齐：KubeJS 过滤 / 数据包禁用 / L3 关闭的配方不进查看器
            if (!HandMadeRecipePool.isAvailable(ToolType.HAND_SAW_STONECUTTING, level, recipe)) {
                continue;
            }
            if (!(recipe instanceof SingleItemRecipe single)) {
                continue;
            }
            ItemStack result = single.getResultItem(level.registryAccess());
            if (result.isEmpty()) {
                continue;
            }
            ResourceLocation id = recipe.getId() != null
                    ? EmiCategories.unique("hand_saw_stonecutting", recipe.getId())
                    : EmiCategories.recipeId("hand_saw_stonecutting", index);

            int arrowX = 30;
            int outX = EmiLayouts.arrowEnd(arrowX);
            HandMadeEmiRecipe emi = new HandMadeEmiRecipe(EmiCategories.HAND_SAW_STONECUTTING,
                    id, Math.max(96, outX + EmiLayouts.SLOT + EmiLayouts.PAD), 44);
            emi.arrow(arrowX, 12);
            if (!single.getIngredients().isEmpty()) {
                emi.input(EmiStacks.ingredient(single.getIngredients().get(0)), 8, 8);
            }
            emi.output(EmiStacks.item(result), outX, 8);
            registry.addRecipe(emi);
            index++;
        }
    }
}
