package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.alben.createhandmade.registry.ModItems;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * ★ 风箱：熔炼 / 烟熏 / 缠魂 / 喷溅 / 第三方介质（本模组独占）。
 *
 * <p>前三页是原版与 Create 的「被火烤」配方：它们本来不是本模组的配方，
 * 是风箱「吹」出来的效果，所以不做 L2 过滤（JEI 侧也一样）；
 * 最后一页是 {@code bellows_recipe} 类型里 fan_type 指向第三方模组的配方
 * （与 JEI 侧同一个数据源，不看 {@code tool_recipe} 桶），
 * 介质（燃料）用 {@link BellowsMediaRegistry#getMediaFor(ResourceLocation)} 展开成一组催化剂槽。</p>
 */
final class BellowsEmi {

    private BellowsEmi() {
    }

    static void register(EmiRegistry registry, Level level) {
        registerCooking(registry, level, EmiCategories.BELLOWS_BLASTING, "bellows_blasting",
                RecipeType.SMELTING, RecipeType.BLASTING);
        registerCooking(registry, level, EmiCategories.BELLOWS_SMOKING, "bellows_smoking",
                RecipeType.SMOKING);
        registerProcessing(registry, level, EmiCategories.BELLOWS_HAUNTING,
                "bellows_haunting", AllRecipeTypes.HAUNTING.getType());
        registerProcessing(registry, level, EmiCategories.BELLOWS_SPLASHING,
                "bellows_splashing", AllRecipeTypes.SPLASHING.getType());
        registerExclusive(registry, level);
    }

    @SafeVarargs
    private static void registerCooking(EmiRegistry registry, Level level, EmiRecipeCategory category,
                                        String path, RecipeType<? extends AbstractCookingRecipe>... types) {
        int index = 0;
        for (RecipeType<? extends AbstractCookingRecipe> type : types) {
            for (AbstractCookingRecipe recipe : level.getRecipeManager().getAllRecipesFor(type)) {
                ItemStack result = recipe.getResultItem(level.registryAccess());
                if (result.isEmpty()) {
                    continue;
                }
                ResourceLocation id = recipe.getId() != null
                        ? EmiCategories.unique(recipe.getId())
                        : EmiCategories.recipeId(path, index);
                int arrowX = 30;
                int outX = EmiLayouts.arrowEnd(arrowX);
                HandMadeEmiRecipe emi = new HandMadeEmiRecipe(category, id,
                        Math.max(96, outX + EmiLayouts.SLOT + EmiLayouts.PAD), 44);
                emi.arrow(arrowX, 12);
                if (!recipe.getIngredients().isEmpty()) {
                    emi.input(EmiStacks.ingredient(recipe.getIngredients().get(0)), 8, 8);
                }
                emi.output(EmiStacks.item(result), outX, 8);
                registry.addRecipe(emi);
                index++;
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<Recipe<?>> recipesOf(Level level, RecipeType<?> type) {
        return new ArrayList<>((Collection) level.getRecipeManager().getAllRecipesFor((RecipeType) type));
    }

    private static void registerProcessing(EmiRegistry registry, Level level,
                                           EmiRecipeCategory category, String path,
                                           RecipeType<?> type) {
        int index = 0;
        for (Recipe<?> recipe : recipesOf(level, type)) {
            if (!(recipe instanceof ProcessingRecipe<?> processing)
                    || processing.getRollableResults().isEmpty()) {
                continue;
            }
            ResourceLocation id = recipe.getId() != null
                    ? EmiCategories.unique(recipe.getId())
                    : EmiCategories.recipeId(path, index);
            registry.addRecipe(EmiLayouts.processing(category, id, processing, true));
            index++;
        }
    }

    /**
     * 第三方介质，两个来源：
     * <ol>
     *   <li>本模组的 {@code HandMadeRecipes.Bellows}（数据包写的 {@code bellows_recipe}），
     *       只收 {@code fan_type} 指向非 {@code create} 命名空间的条目；</li>
     *   <li>第三方模组<b>自己</b>注册的鼓风配方。它们的鼓风类型 id 与配方类型 id 同名
     *       （{@code create_dragons_plus:freezing}、{@code create_more_catalysts:etch} 都是这样），
     *       所以能直接按同名 id 在 {@code RECIPE_TYPE} 注册表里找到并镜像过来——
     *       玩家装了什么触媒模组，这一页就有对应的配方，不必等别人给本模组写数据包。</li>
     * </ol>
     */
    private static void registerExclusive(EmiRegistry registry, Level level) {
        // 禁用第三方风箱兼容：分类页与配方都不注册
        if (com.alben.createhandmade.config.SyncedServerConfig.isBellowsThirdPartyDisabled()) return;
        int index = 0;
        int total = 0;
        int typed = 0;
        int thirdParty = 0;
        for (Recipe<?> recipe : recipesOf(level, HandMadeRecipeTypes.BELLOWS_RECIPE.get())) {
            total++;
            if (!(recipe instanceof HandMadeRecipes.Bellows bellows)) {
                continue;
            }
            typed++;
            ResourceLocation fanType = bellows.getFanType();
            if (fanType == null || "create".equals(fanType.getNamespace())) {
                continue;
            }
            // 禁用三层配方 或 该配方被 KubeJS 命名空间屏蔽：不收录
            if (com.alben.createhandmade.recipe.HandMadeRecipePool.isL3Blocked(recipe)) {
                continue;
            }
            thirdParty++;
            registry.addRecipe(withMedia(EmiCategories.BELLOWS_EXCLUSIVE,
                    recipeIdOr(recipe, "bellows_exclusive", index), bellows, fanType));
            index++;
        }

        int mirrored = 0;
        int typeCount = 0;
        for (ResourceLocation fanType : CreateBuiltInRegistries.FAN_PROCESSING_TYPE.keySet()) {
            if ("create".equals(fanType.getNamespace())) {
                continue;
            }
            RecipeType<?> recipeType = BuiltInRegistries.RECIPE_TYPE.get(fanType);
            if (recipeType == null) {
                continue;
            }
            typeCount++;
            for (Recipe<?> recipe : recipesOf(level, recipeType)) {
                if (!(recipe instanceof ProcessingRecipe<?> processing)
                        || processing.getRollableResults().isEmpty()) {
                    continue;
                }
                registry.addRecipe(withMedia(EmiCategories.BELLOWS_EXCLUSIVE,
                        recipeIdOr(recipe, "bellows_exclusive", index), processing, fanType));
                index++;
                mirrored++;
            }
        }

        CreateHandMade.LOGGER.info(
                "[HandMade-EMI] 风箱第三方兼容：bellows_recipe 共 {} 条（本模组 Bellows {} / 非 create {}），"
                        + "第三方鼓风类型 {} 个、镜像配方 {} 条，已收录 {} 条",
                total, typed, thirdParty, typeCount, mirrored, index);

        if (index == 0) {
            // 一页都没有的话，EMI 会把这个分类整个藏起来（JEI 那边会留一个空分类），
            // 玩家就会以为「不支持第三方兼容」。这里塞一张说明页，保证分类始终可见。
            HandMadeEmiRecipe placeholder = new HandMadeEmiRecipe(EmiCategories.BELLOWS_EXCLUSIVE,
                    EmiCategories.recipeId("bellows_exclusive", 0), 200, 44);
            placeholder.catalyst(EmiStacks.item(new ItemStack(ModItems.BELLOWS.get())), 6, 6);
            placeholder.label(Component.translatable("emi.create_hand_made.bellows_exclusive_none"),
                    28, 7);
            placeholder.label(
                    Component.translatable("emi.create_hand_made.bellows_exclusive_none_hint"),
                    28, 20);
            registry.addRecipe(placeholder);
        }
    }

    private static ResourceLocation recipeIdOr(Recipe<?> recipe, String path, int index) {
        return recipe.getId() != null
                ? EmiCategories.unique(recipe.getId())
                : EmiCategories.recipeId(path, index);
    }

    /** 主体排版 + 底部一行介质（催化剂）槽。 */
    private static HandMadeEmiRecipe withMedia(EmiRecipeCategory category, ResourceLocation id,
                                              ProcessingRecipe<?> recipe, ResourceLocation fanType) {
        List<ItemStack> media = new ArrayList<>(BellowsMediaRegistry.getMediaFor(fanType));
        int mediaSlots = Math.min(media.size(), 8);
        int extra = mediaSlots > 0 ? 22 : 0;
        EmiLayouts.Geom geom = EmiLayouts.geometry(recipe, true);
        HandMadeEmiRecipe emi = EmiLayouts.processing(category, id, recipe, true, extra);
        if (mediaSlots > 0) {
            int y = EmiLayouts.extrasTop(geom, recipe);
            emi.label(Component.translatable("emi.create_hand_made.bellows_media"),
                    EmiLayouts.PAD, y + 4);
            for (int i = 0; i < mediaSlots; i++) {
                emi.catalyst(EmiStacks.item(media.get(i)),
                        EmiLayouts.PAD + 44 + i * EmiLayouts.SLOT, y);
            }
        }
        return emi;
    }
}
