package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.infrastructure.config.AllConfigs;
import dev.emi.emi.api.EmiRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * ★ 冲压锤（置物台 / 工作盆·打包 / 工作盆·自动摆放）+ 灌注枪·注液。
 *
 * <p>三个冲压锤分类对应同一个物品的三条路径，与 JEI 侧一一对应；
 * 「自动摆放」不是数据包里的配方，而是把无序/有序合成配方在工作盆里 4 合 1 / 9 合 1，
 * 所以这一页要现场用 {@link BasinRecipe#convertShapeless} 转换，
 * 并用原始合成配方的 id 过 L2 过滤（转换产物拿不到 id）。</p>
 */
final class PressEmi {

    private PressEmi() {
    }

    static void register(EmiRegistry registry, Level level) {
        registerDepot(registry, level);
        registerBasin(registry, level);
        registerAutoSquare(registry, level);
        registerInfusionGun(registry, level);
    }

    private static void registerDepot(EmiRegistry registry, Level level) {
        int index = 0;
        for (Recipe<?> recipe : HandMadeRecipePool.getBaseRecipes(ToolType.PRESS_HAMMER_DEPOT, level)) {
            // 与服务端口径对齐：被 KubeJS 过滤 / 数据包禁用 / L3 关闭的配方不该出现在查看器里
            if (!HandMadeRecipePool.isAvailable(ToolType.PRESS_HAMMER_DEPOT, level, recipe)) {
                continue;
            }
            if (!(recipe instanceof com.simibubi.create.content.kinetics.press.PressingRecipe pressing)) {
                continue;
            }
            if (pressing.getRollableResults().isEmpty()) {
                continue;
            }
            registry.addRecipe(EmiLayouts.processing(EmiCategories.HAND_PRESS_DEPOT,
                    id(recipe, "hand_press_depot", index), pressing, false));
            index++;
        }
    }

    private static void registerBasin(EmiRegistry registry, Level level) {
        int index = 0;
        for (Recipe<?> recipe : HandMadeRecipePool.getBaseRecipes(ToolType.PRESS_HAMMER_BASIN, level)) {
            if (!HandMadeRecipePool.isAvailable(ToolType.PRESS_HAMMER_BASIN, level, recipe)) {
                continue;
            }
            // ★ 纯流体产物的工作盆配方也要画（审计 P2 #18）：物品结果与流体结果都为空才跳过
            if (!(recipe instanceof BasinRecipe basin)
                    || (basin.getRollableResults().isEmpty() && basin.getFluidResults().isEmpty())) {
                continue;
            }
            registry.addRecipe(EmiLayouts.processing(EmiCategories.HAND_PRESS_BASIN,
                    id(recipe, "hand_press_basin", index), basin, true));
            index++;
        }
    }

    /**
     * 自动摆放：把能「压成方块」的合成配方视为工作盆配方（4 合 1 / 9 合 1）。
     * 筛选条件与 Create 的机械压床完全一致，判 L2 用的是转换前的合成配方。
     */
    private static void registerAutoSquare(EmiRegistry registry, Level level) {
        if (!AllConfigs.server().recipes.allowShapedSquareInPress.get()) {
            return;
        }
        int index = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!(recipe instanceof CraftingRecipe crafting)) {
                continue;
            }
            if (crafting instanceof com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe) {
                continue;
            }
            if (!MechanicalPressBlockEntity.canCompress(crafting)) {
                continue;
            }
            if (AllRecipeTypes.shouldIgnoreInAutomation(crafting)) {
                continue;
            }
            if (!HandMadeRecipePool.isAvailable(ToolType.PRESS_HAMMER_BASIN, level, crafting)) {
                continue;
            }
            BasinRecipe converted = BasinRecipe.convertShapeless(crafting);
            if (converted == null || converted.getRollableResults().isEmpty()) {
                continue;
            }
            registry.addRecipe(EmiLayouts.processing(EmiCategories.HAND_PRESS_BASIN_AUTO_SQUARE,
                    EmiCategories.recipeId("hand_press_basin_auto_square", index), converted, true));
            index++;
        }
    }

    private static void registerInfusionGun(EmiRegistry registry, Level level) {
        int index = 0;
        for (Recipe<?> recipe : HandMadeRecipePool.getBaseRecipes(ToolType.INFUSION_GUN, level)) {
            if (!HandMadeRecipePool.isAvailable(ToolType.INFUSION_GUN, level, recipe)) {
                continue;
            }
            if (!(recipe instanceof FillingRecipe filling)) {
                continue;
            }
            if (filling.getRollableResults().isEmpty()) {
                continue;
            }
            registry.addRecipe(EmiLayouts.processing(EmiCategories.HAND_INFUSION_GUN,
                    id(recipe, "hand_infusion_gun", index), filling, true));
            index++;
        }
    }

    private static ResourceLocation id(Recipe<?> recipe, String category, int index) {
        return recipe.getId() != null
                ? EmiCategories.unique(category, recipe.getId())
                : EmiCategories.recipeId(category, index);
    }
}
