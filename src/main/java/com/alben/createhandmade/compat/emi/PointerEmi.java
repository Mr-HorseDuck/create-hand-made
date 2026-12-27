package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import dev.emi.emi.api.EmiRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;

/**
 * ★ 指杆 · 涂装（把副手那件「抹」到方块上的物品上）。
 *
 * <p>Create 侧对应 {@code DEPLOYING} 与 {@code ITEM_APPLICATION} 两类配方，
 * 本模组的指杆两种都能做，所以两桶都收；L3 里 {@code tool=pointer} 的独立配方由
 * {@link HandMadeRecipePool#getBaseRecipes(ToolType, Level)} 一并带出来。</p>
 */
final class PointerEmi {

    private PointerEmi() {
    }

    static void register(EmiRegistry registry, Level level) {
        int index = 0;
        for (Recipe<?> recipe : HandMadeRecipePool.getBaseRecipes(ToolType.POINTER, level)) {
            // 与服务端口径对齐：KubeJS 过滤 / 数据包禁用 / L3 关闭的配方不进查看器
            if (!HandMadeRecipePool.isAvailable(ToolType.POINTER, level, recipe)) {
                continue;
            }
            if (!(recipe instanceof ItemApplicationRecipe application)) {
                continue;
            }
            if (application.getRollableResults().isEmpty()) {
                continue;
            }
            ResourceLocation id = recipe.getId() != null
                    ? EmiCategories.unique("pointer_application", recipe.getId())
                    : EmiCategories.recipeId("pointer_application", index);
            registry.addRecipe(EmiLayouts.processing(EmiCategories.POINTER_APPLICATION,
                    id, application, true));
            index++;
        }
    }
}
