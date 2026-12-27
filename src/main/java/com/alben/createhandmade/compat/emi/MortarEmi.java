package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;

/**
 * ★ 研钵 · 研磨 + 碾钵 · 粉碎。
 *
 * <p>两者在 Create 侧同属「研磨类」配方（{@code AbstractCrushingRecipe} 家族：
 * 粉碎 {@code CRUSHING}、研磨 {@code MILLING}），差别只是碾钵能啃更硬的东西。
 * 这里直接吃 {@link HandMadeRecipePool#getBaseRecipes(ToolType, Level)}，
 * 与 JEI 侧口径一致（碾钵 = 粉碎 + 研磨，研钵 = 只有研磨），
 * 展示只用 {@link ProcessingRecipe} 的公共接口，不依赖具体子类。</p>
 */
final class MortarEmi {

    private MortarEmi() {
    }

    static void register(EmiRegistry registry, Level level) {
        registerFamily(registry, level, ToolType.MORTAR, EmiCategories.MORTAR_MILLING, "mortar_milling");
        registerFamily(registry, level, ToolType.CRUSHER_MORTAR,
                EmiCategories.CRUSHER_MORTAR_CRUSHING, "crusher_mortar_crushing");
    }

    private static void registerFamily(EmiRegistry registry, Level level, ToolType tool,
                                       EmiRecipeCategory category, String path) {
        int index = 0;
        for (Recipe<?> recipe : HandMadeRecipePool.getBaseRecipes(tool, level)) {
            // 与服务端口径对齐：KubeJS 过滤 / 数据包禁用 / L3 关闭的配方不进查看器
            if (!HandMadeRecipePool.isAvailable(tool, level, recipe)) {
                continue;
            }
            if (!(recipe instanceof ProcessingRecipe<?> processing)) {
                continue;
            }
            // 研磨类配方可能没有物品产物（只产流体 / 只触发副作用），这种在 EMI 里没法展示
            if (processing.getRollableResults().isEmpty()) {
                continue;
            }
            ResourceLocation id = recipe.getId() != null
                    ? EmiCategories.unique(path, recipe.getId())
                    : EmiCategories.recipeId(path, index);
            registry.addRecipe(EmiLayouts.processing(category, id, processing, true));
            index++;
        }
    }
}
