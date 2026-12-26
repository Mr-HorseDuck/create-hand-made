package com.alben.createhandmade.recipe;

import com.alben.createhandmade.item.ModItems;
import com.zurrtum.create.content.processing.recipe.ProcessingOutput;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.network.chat.Component;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 手工序列组装（{@code create_hand_made:hand_sequenced_assembly}）的显示助手：
 * 工具 → 物品 / 语言键，以及「这一步的附加物 / 流体」。
 *
 * <p>26.1 Create Fly 的序列组装没有 1.21 的 {@code IAssemblyRecipe} /
 * {@code SequencedRecipe} 包装，步骤就是普通 {@link Recipe} 对象；工具归属由
 * {@link HandMadeToolRecipeLike#getTool()} 提供。一个物品可能对应多个枚举常量
 * （冲压锤 3 个、手锯 2 个、搅拌杖 3 个），所以这里做一次归并。</p>
 */
public final class HandMadeAssembly {

    /** 工具物品的语言键前缀（与 lang 文件里的 {@code item.create_hand_made.*} 一致）。 */
    private static final String ITEM_KEY_PREFIX = "item.create_hand_made.";

    private HandMadeAssembly() {
    }

    /**
     * 归属工具对应的物品；{@code tool} 为 {@code null} 时返回 {@code null}。
     *
     * <p>调用时机都在注册完成之后（JEI 建索引、tooltip 构建），所以
     * {@code ModItems.*} 取注册结果是安全的。</p>
     */
    @Nullable
    public static Item toolItem(@Nullable HandMadeTool tool) {
        if (tool == null) {
            return null;
        }
        return switch (tool) {
            case PRESS_HAMMER_BASIN, PRESS_HAMMER_AUTO_SQUARE, PRESS_HAMMER_DEPOT -> ModItems.PRESS_HAMMER;
            case MORTAR -> ModItems.MORTAR;
            case CRUSHER_MORTAR -> ModItems.CRUSHER_MORTAR;
            case HAND_SAW, HAND_SAW_STONECUTTING -> ModItems.HAND_SAW;
            case STIRRING_STAFF, STIRRING_STAFF_AUTO_SHAPELESS, STIRRING_STAFF_AUTO_BREWING ->
                    ModItems.STIRRING_STAFF;
            case POINTER -> ModItems.POINTER;
            case INFUSION_GUN -> ModItems.INFUSION_GUN;
            case CRAFTING_GLOVE -> ModItems.CRAFTING_GLOVE;
        };
    }

    /** 归属工具物品的语言键；{@code tool} 为 {@code null} 时返回通用兜底键。 */
    public static String toolItemKey(@Nullable HandMadeTool tool) {
        if (tool == null) {
            return "create_hand_made.recipe.assembly.unknown_tool";
        }
        return ITEM_KEY_PREFIX + switch (tool) {
            case PRESS_HAMMER_BASIN, PRESS_HAMMER_AUTO_SQUARE, PRESS_HAMMER_DEPOT -> "press_hammer";
            case MORTAR -> "mortar";
            case CRUSHER_MORTAR -> "crusher_mortar";
            case HAND_SAW, HAND_SAW_STONECUTTING -> "hand_saw";
            case STIRRING_STAFF, STIRRING_STAFF_AUTO_SHAPELESS, STIRRING_STAFF_AUTO_BREWING -> "stirring_staff";
            case POINTER -> "pointer";
            case INFUSION_GUN -> "infusion_gun";
            case CRAFTING_GLOVE -> "crafting_glove";
        };
    }

    /**
     * 一步的「额外准备」：指杆步骤的手持物、灌注枪步骤的流体。
     *
     * <p>26.1 的步骤已是解析后的普通配方：压印 / 切削 / 碾磨的原料就是被替换成过渡物品的
     * {@code $ingredient}，没有额外物；只有应用（{@code ingredient} = 手持物）与注液
     * （{@code fluid_ingredient}）有附加需求。</p>
     *
     * <p>例：{@code 燧石}、{@code 250 mB 水}；没有额外需求或拿不到显示名时返回 {@code null}。</p>
     *
     * @param level 仅用于解析 {@code SlotDisplay} 的显示名；可为 {@code null}
     */
    @Nullable
    public static Component stepDetail(Recipe<?> recipe, @Nullable Level level) {
        if (recipe instanceof HandMadeApplicationRecipe application) {
            return ingredientName(application.ingredient(), level);
        }
        if (recipe instanceof HandMadeFillingRecipe filling) {
            return fluidName(filling);
        }
        return null;
    }

    @Nullable
    private static Component ingredientName(net.minecraft.world.item.crafting.Ingredient ingredient,
                                            @Nullable Level level) {
        if (level == null) {
            return null;
        }
        ContextMap context = SlotDisplayContext.fromLevel(level);
        ItemStack stack = ingredient.display().resolveForFirstStack(context);
        return stack.isEmpty() ? null : stack.getHoverName();
    }

    private static Component fluidName(HandMadeFillingRecipe filling) {
        List<FluidStack> stacks = filling.fluidIngredient().getMatchingFluidStacks();
        Component fluidName = stacks.isEmpty()
                ? Component.translatable("create_hand_made.recipe.assembly.some_fluid")
                : stacks.get(0).getName();
        return Component.literal(filling.fluidIngredient().amount() + " mB ").append(fluidName);
    }

    /**
     * 序列组装 tooltip 里「这一步要做什么」的文本：{@code <工具>}，有额外需求时追加
     * {@code · <附加物/流体>}。
     */
    public static Component stepDescription(@Nullable HandMadeTool tool, @Nullable Component detail) {
        Component base = Component.translatable(toolItemKey(tool));
        if (detail == null) {
            return base;
        }
        return base.copy()
                .append(Component.literal(" · "))
                .append(detail);
    }

    /**
     * 一步的「副产物」：{@code results[1..]}（带 {@code chance} 的那几条）。
     *
     * <h2>为什么要把第 0 条去掉</h2>
     * <p>序列组装把步骤配方的 {@code results[0]} <b>强制替换</b>成「推进后的过渡物品」
     * （本模组的挂载点在 {@code HandMadeSequencedAssemblyRecipe} 展开的步骤里）。
     * 所以配方里写的第一条结果对玩家来说<b>不是</b>产物 —— 剩下那些才是
     * 「这一步有概率额外掉出来的东西」（本模组的说法：中途损毁的产物）。</p>
     *
     * <p>空结果（{@code ItemStack.EMPTY}，即 datagen 还留着 id 的形态）会被过滤掉 ——
     * {@code results()} 只是原样返回 {@code results}，不滤空，所以这里自己滤；
     * 否则 JEI 会画一个空槽（悬停时只剩「概率：N%」），或被当成「第 1 种副产物」。</p>
     *
     * <p><b>26.1 适配：</b>Create Fly 26.1 没有 {@code ProcessingRecipe} 基类，各步骤配方是
     * 独立的 record，这里按 instanceof 取各自的 {@code results()}。</p>
     */
    public static List<ProcessingOutput> stepByproducts(Recipe<?> step) {
        List<ProcessingOutput> all = stepResults(step);
        if (all.size() <= 1) {
            return List.of();
        }
        List<ProcessingOutput> byproducts = new ArrayList<>();
        for (int i = 1; i < all.size(); i++) {
            ProcessingOutput output = all.get(i);
            if (!output.create().isEmpty()) {
                byproducts.add(output);
            }
        }
        return byproducts;
    }

    /** 一步配方的全部产物列表（含 {@code results[0]} 过渡物品占位）；没有列表的步骤返回空。 */
    public static List<ProcessingOutput> stepResults(Recipe<?> step) {
        if (step instanceof HandMadePressingRecipe pressing) {
            return pressing.results();
        }
        if (step instanceof HandMadeCuttingRecipe cutting) {
            return cutting.results();
        }
        if (step instanceof HandMadeApplicationRecipe application) {
            return application.results();
        }
        if (step instanceof HandMadeCrushingRecipe crushing) {
            return crushing.results();
        }
        if (step instanceof HandMadeBellowsRecipe bellows) {
            return bellows.results();
        }
        if (step instanceof HandMadeToolRecipe tool) {
            return tool.results();
        }
        return List.of();
    }
}
