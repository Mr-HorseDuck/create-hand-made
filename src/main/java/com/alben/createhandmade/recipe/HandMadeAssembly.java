package com.alben.createhandmade.recipe;

import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.alben.createhandmade.registry.ModItems;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.foundation.fluid.FluidIngredient;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 序列组装（Create 的 {@code sequenced_assembly}）侧的两个小助手：工具 → 物品 / 语言键。
 *
 * <p>L3 独占配方通过 {@link HandMadeAssemblyRecipe} 实现 Create 的
 * {@code IAssemblyRecipe}，接口要求提供「这一步需要什么机器（{@code ItemLike}）」和
 * 「这一步要做什么（{@code Component}）」。本模组的「机器」是手工工具物品，
 * 归属关系记录在 {@link ToolType} 上（一个物品可能对应多个枚举常量，
 * 例如冲压锤有 2 个、手锯有 2 个），因此这里做一次归并。</p>
 *
 * <p><b>为什么单独一个类而不是放到枚举里：</b>枚举常量的顺序参与
 * {@link com.alben.createhandmade.recipe.serializer.HandMadeToolRecipeSerializer} 的
 * {@code writeEnum/readEnum} 网络同步，往枚举里加方法不改变序号，但为了不把
 * 「物品 / 语言键」这类表现层信息塞进枚举语义，仍然集中放在这里。</p>
 *
 * <p>★ 本文件移植自 1.21.1 分支（0.7.0-beta），枚举常量按 1.20.1 的 {@link ToolType} 裁剪：
 * 1.20.1 没有 {@code PRESS_HAMMER_AUTO_SQUARE} / {@code STIRRING_STAFF_AUTO_*} 这几个细分常量。</p>
 */
public final class HandMadeAssembly {

    /** 工具物品的语言键前缀（与 lang 文件里的 {@code item.create_hand_made.*} 一致）。 */
    private static final String ITEM_KEY_PREFIX = "item.create_hand_made.";

    private HandMadeAssembly() {
    }

    /**
     * 归属工具对应的物品；{@code tool} 为 {@code null}（旧数据 / 未标注）时返回 {@code null}。
     *
     * <p>调用时机都在注册完成之后（JEI 建索引、tooltip 构建），所以
     * {@code ModItems.*.get()} 取注册结果是安全的。</p>
     */
    @Nullable
    public static Item toolItem(@Nullable ToolType tool) {
        if (tool == null) {
            return null;
        }
        return switch (tool) {
            case PRESS_HAMMER_BASIN, PRESS_HAMMER_DEPOT -> ModItems.PRESS_HAMMER.get();
            case MORTAR -> ModItems.MORTAR.get();
            case CRUSHER_MORTAR -> ModItems.CRUSHER_MORTAR.get();
            case HAND_SAW, HAND_SAW_STONECUTTING -> ModItems.HAND_SAW.get();
            case STIRRING_STAFF -> ModItems.STIRRING_STAFF.get();
            case POINTER -> ModItems.POINTER.get();
            case INFUSION_GUN -> ModItems.INFUSION_GUN.get();
            case BELLOWS -> ModItems.BELLOWS.get();
            case CRAFTING_GLOVE -> ModItems.CRAFTING_GLOVE.get();
        };
    }

    /**
     * {@link HandMadeRecipeTypes#TOOL_RECIPE} 的类型，带上泛型参数以便喂给
     * {@code SequencedAssemblyRecipe#getRecipe(Level, ItemStack, RecipeType&lt;R&gt;, Class&lt;R&gt;)}。
     *
     * <p>{@code RegistryObject#get()} 的返回类型是 {@code RecipeType<ProcessingRecipe<RecipeWrapper>>}，
     * 直接传给 Create 那个方法无法让 {@code R} 收敛到具体家族类；这里做一次<b>受控</b>的
     * unchecked 转换（类型唯一，且调用方总是紧跟一个 {@code Xxx.class}，转换方向由调用点约束）。</p>
     *
     * @param <R> 家族配方类型（如 {@code HandMadeRecipes.Pressing}）
     */
    @SuppressWarnings("unchecked")
    public static <R extends Recipe<?>> RecipeType<R> toolRecipeType() {
        return (RecipeType<R>) (RecipeType<?>) HandMadeRecipeTypes.TOOL_RECIPE.get();
    }

    /**
     * 查「L3 独占配方作为 Create 序列组装的一步」的匹配结果。
     *
     * <p>{@code disable.l3_recipes = true} 时直接返回空 —— 工具只走 Create 原生配方与 L2，
     * 不会从序列组装链里捞出 L3 步骤。</p>
     */
    public static <R extends ProcessingRecipe<?>> java.util.Optional<R> findSequencedExclusive(
            net.minecraft.world.level.Level level, ItemStack input, Class<R> cls) {
        if (HandMadeRecipePool.isL3RecipesDisabled()) return java.util.Optional.empty();
        return com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe
                .getRecipe(level, input, toolRecipeType(), cls);
    }

    /** 归属工具物品的语言键；{@code tool} 为 {@code null} 时返回通用兜底键。 */
    public static String toolItemKey(@Nullable ToolType tool) {
        if (tool == null) {
            return "create_hand_made.recipe.assembly.unknown_tool";
        }
        return ITEM_KEY_PREFIX + switch (tool) {
            case PRESS_HAMMER_BASIN, PRESS_HAMMER_DEPOT -> "press_hammer";
            case MORTAR -> "mortar";
            case CRUSHER_MORTAR -> "crusher_mortar";
            case HAND_SAW, HAND_SAW_STONECUTTING -> "hand_saw";
            case STIRRING_STAFF -> "stirring_staff";
            case POINTER -> "pointer";
            case INFUSION_GUN -> "infusion_gun";
            case BELLOWS -> "bellows";
            case CRAFTING_GLOVE -> "crafting_glove";
        };
    }

    /**
     * 一步的「额外准备」：指杆这类步骤的手持物、灌注枪这类步骤的流体。
     *
     * <p>序列组装初始化时第 0 槽已被换成过渡物品，所以物品从 1 开始看。
     * 与 Create 的 {@code addAssemblyIngredients} / {@code addAssemblyFluidIngredients}
     * 是同一份数据，只是这里压成一行的文本，供 tooltip 与 JEI 使用。</p>
     *
     * <p>例：{@code 燧石}、{@code 250 mB 水}；没有额外需求时返回 {@code null}。</p>
     */
    @Nullable
    public static Component stepDetail(ProcessingRecipe<?> recipe) {
        List<Ingredient> ingredients = recipe.getIngredients();
        for (int i = 1; i < ingredients.size(); i++) {
            ItemStack[] stacks = ingredients.get(i).getItems();
            if (stacks.length > 0) {
                return stacks[0].getHoverName();
            }
        }

        if (!recipe.getFluidIngredients().isEmpty()) {
            FluidIngredient fluid = recipe.getFluidIngredients().get(0);
            List<io.github.fabricators_of_create.porting_lib.fluids.FluidStack> stacks = fluid.getMatchingFluidStacks();
            Component fluidName = !stacks.isEmpty()
                    ? stacks.get(0).getDisplayName()
                    : Component.translatable("create_hand_made.recipe.assembly.some_fluid");
            // [PORT] Fabric/Porting Lib 的流体单位是 droplet（FluidConstants.BUCKET == 81000），
            // 换回玩家熟悉的 mB 再显示。
            long milliBuckets = Math.round(fluid.getRequiredAmount() * 1000.0 / FluidConstants.BUCKET);
            return Component.literal(milliBuckets + " mB ")
                    .append(fluidName);
        }

        return null;
    }

    /**
     * 序列组装 tooltip 里「这一步要做什么」的文本：{@code <工具>}，有额外需求时追加
     * {@code · <附加物/流体>}。
     *
     * <p>与 Create 的 {@code getDescriptionForAssembly()} 语义一致（Create 会写成
     * “deploying item: sandpaper” / “spout filling fluid: water”，这里用中点分隔以保持精简）。</p>
     */
    public static Component stepDescription(@Nullable ToolType tool, @Nullable Component detail) {
        Component base = Component.translatable(toolItemKey(tool));
        if (detail == null) {
            return base;
        }
        return base.copy()
                .append(Component.literal(" · "))
                .append(detail);
    }

    /**
     * 一步的「副产物」清单：{@code results} 里<b>下标 1 起</b>、物品非空的那几条。
     *
     * <p>序列组装的 {@code ProcessingRecipe#validate} 约定：{@code results[0]} 是过渡物品
     * （{@code transitionalItem}），它会被配方推进逻辑消费掉，不是给玩家的产出；
     * 真正能被玩家拿到的只有它后面的条目。所以这里从下标 1 开始收集，
     * 与 {@link #stepDetail(ProcessingRecipe)} 从 {@code ingredients[1]} 开始看是同一套约定。</p>
     *
     * @param recipe 任意 {@code ProcessingRecipe}
     * @return 副产物列表（可能为空）；{@code results} 只有 1 条时直接返回空表
     */
    public static List<ProcessingOutput> stepByproducts(ProcessingRecipe<?> recipe) {
        List<ProcessingOutput> all = recipe.getRollableResults();
        if (all.size() <= 1) {
            return List.of();
        }
        List<ProcessingOutput> byproducts = new ArrayList<>();
        for (int i = 1; i < all.size(); i++) {
            ProcessingOutput output = all.get(i);
            if (!output.getStack().isEmpty()) {
                byproducts.add(output);
            }
        }
        return byproducts;
    }

    /**
     * 该步骤配方允许声明的 {@code results} 条数上限（转发到
     * {@link HandMadeRecipes#maxOutputCount(ProcessingRecipe)}）。
     *
     * <p>序列组装解析步骤时用它提前打 WARN：超过上限的步骤会被 Create 的
     * {@code ProcessingRecipe#validate} 在加载时整条丢掉，提前在日志里说清楚是哪一步、
     * 声明了几条、上限是多少，比事后只看到「配方丢了」好查得多。</p>
     */
    public static int stepOutputLimit(ProcessingRecipe<?> recipe) {
        return HandMadeRecipes.maxOutputCount(recipe);
    }
}