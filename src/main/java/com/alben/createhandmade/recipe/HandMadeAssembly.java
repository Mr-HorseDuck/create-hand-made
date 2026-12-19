package com.alben.createhandmade.recipe;

import com.alben.createhandmade.item.ModItems;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.network.chat.Component;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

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
}
