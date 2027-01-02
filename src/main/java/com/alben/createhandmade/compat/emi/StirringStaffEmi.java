package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.fluids.potion.PotionMixingRecipes;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.infrastructure.config.AllConfigs;
import dev.emi.emi.api.EmiRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/**
 * ★ 搅拌杖：工作盆搅拌（MIXING）+ 自动无序（合成配方转工作盆）+ 自动酿造（药水）。
 *
 * <p>后两页和 JEI 侧一样是「现场转换」出来的临时配方：数据包里并没有它们，
 * 所以 id 只能用序号兜底；但 L2 过滤必须用**转换前**的原始配方判，
 * 否则整合包禁掉的合成配方会在这两页里复活。</p>
 */
final class StirringStaffEmi {

    private StirringStaffEmi() {
    }

    static void register(EmiRegistry registry, Level level) {
        registerMixing(registry, level);
        registerAutoShapeless(registry, level);
        registerAutoBrewing(registry);
    }

    private static void registerMixing(EmiRegistry registry, Level level) {
        int index = 0;
        for (Recipe<?> recipe : HandMadeRecipePool.getBaseRecipes(ToolType.STIRRING_STAFF, level)) {
            // 与服务端口径对齐：KubeJS 过滤 / 数据包禁用 / L3 关闭的配方不进查看器
            if (!HandMadeRecipePool.isAvailable(ToolType.STIRRING_STAFF, level, recipe)) {
                continue;
            }
            // ★ 纯流体产物（无物品结果）的工作盆配方也要画：withFluids=true 的版式本来就画流体产物，
            //   只看 getRollableResults() 会把它们整条丢掉（审计 P2 #18）
            if (!(recipe instanceof BasinRecipe basin)
                    || (basin.getRollableResults().isEmpty() && basin.getFluidResults().isEmpty())) {
                continue;
            }
            ResourceLocation id = recipe.getId() != null
                    ? EmiCategories.unique("stirring_staff_mixing", recipe.getId())
                    : EmiCategories.recipeId("stirring_staff_mixing", index);
            registry.addRecipe(EmiLayouts.processing(EmiCategories.STIRRING_STAFF_MIXING, id, basin, true));
            index++;
        }
    }

    /**
     * 自动无序：能被搅拌杖当「无序合成」处理的合成配方。
     * 筛选条件与 Create 的机械搅拌器一致，判 L2 用的是原始合成配方。
     */
    private static void registerAutoShapeless(EmiRegistry registry, Level level) {
        if (!AllConfigs.server().recipes.allowShapelessInMixer.get()) {
            return;
        }
        int index = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!(recipe instanceof CraftingRecipe crafting)) {
                continue;
            }
            if (crafting instanceof ShapedRecipe) {
                continue;
            }
            if (crafting.getIngredients().size() <= 1) {
                continue;
            }
            if (MechanicalPressBlockEntity.canCompress(crafting)) {
                continue;
            }
            if (AllRecipeTypes.shouldIgnoreInAutomation(crafting)) {
                continue;
            }
            if (!HandMadeRecipePool.isAvailable(ToolType.STIRRING_STAFF, level, crafting)) {
                continue;
            }
            BasinRecipe converted = BasinRecipe.convertShapeless(crafting);
            if (converted == null || converted.getRollableResults().isEmpty()) {
                continue;
            }
            registry.addRecipe(EmiLayouts.processing(EmiCategories.STIRRING_STAFF_AUTO_SHAPELESS,
                    EmiCategories.recipeId("stirring_staff_auto_shapeless", index), converted, true));
            index++;
        }
    }

    /** 自动酿造：Create 用 {@link PotionMixingRecipes#ALL} 把酿造台配方搬进工作盆。 */
    private static void registerAutoBrewing(EmiRegistry registry) {
        if (!AllConfigs.server().recipes.allowBrewingInMixer.get()) {
            return;
        }
        int index = 0;
        for (BasinRecipe recipe : PotionMixingRecipes.ALL) {
            // PotionMixingRecipes 的配方全是「纯流体产物」（.output(FluidStack)），物品结果恒为空；
            // 只看 getRollableResults() 会把整页跳过。物品结果与流体结果都为空才跳过。
            if (recipe.getRollableResults().isEmpty() && recipe.getFluidResults().isEmpty()) {
                continue;
            }
            registry.addRecipe(EmiLayouts.processing(EmiCategories.STIRRING_STAFF_AUTO_BREWING,
                    EmiCategories.recipeId("stirring_staff_auto_brewing", index), recipe, true));
            index++;
        }
    }
}
