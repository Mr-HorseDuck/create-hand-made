package com.alben.createhandmade.compat.emi;

import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.foundation.fluid.FluidIngredient;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ EMI 栈转换小工具：MC 的 {@link Ingredient} / {@link FluidStack} / Create 的
 * {@link FluidIngredient} 与 {@link ProcessingOutput} 都有各自的一点点怪癖，
 * 集中在这里处理，免得每个分类各写一遍。
 */
public final class EmiStacks {

    private EmiStacks() {
    }

    public static EmiIngredient ingredient(Ingredient ingredient) {
        return EmiIngredient.of(ingredient);
    }

    public static EmiIngredient ingredients(List<Ingredient> ingredients) {
        List<EmiIngredient> list = new ArrayList<>(ingredients.size());
        for (Ingredient ingredient : ingredients) {
            list.add(ingredient(ingredient));
        }
        return EmiIngredient.of(list);
    }

    public static EmiStack item(ItemStack stack) {
        return EmiStack.of(stack);
    }

    public static EmiStack item(ItemStack stack, int amount) {
        return EmiStack.of(stack.copyWithCount(amount));
    }

    /** Create 的可概率产物：概率 < 1 时 EMI 会在槽位右下角显示百分比。 */
    public static EmiStack output(ProcessingOutput output) {
        ItemStack result = output.getStack();
        // 空产物直接返回共享的 EMPTY：对它 setChance() 会污染那个单例，
        // 后面所有空槽都会带上这个概率（审计 E8）。
        if (result == null || result.isEmpty()) {
            return EmiStack.EMPTY;
        }
        EmiStack stack = EmiStack.of(result);
        float chance = output.getChance();
        if (chance < 1.0F) {
            stack.setChance(chance);
        }
        return stack;
    }

    /**
     * 权重表里的产物（序列组装 resultPool）：{@code chance} 是权重而不是 0..1 概率，
     * 先按总权重归一化再交给 EMI 画百分比（审计 P2 #17）。空栈返回共享 EMPTY，不 setChance。
     */
    public static EmiStack weightedOutput(ProcessingOutput output, float totalWeight) {
        ItemStack result = output.getStack();
        if (result == null || result.isEmpty()) {
            return EmiStack.EMPTY;
        }
        EmiStack stack = EmiStack.of(result);
        float normalized = totalWeight <= 0f ? 1f : output.getChance() / totalWeight;
        if (normalized < 1.0F) {
            stack.setChance(normalized);
        }
        return stack;
    }

    public static EmiStack fluid(FluidStack fluid) {
        CompoundTag tag = fluid.hasTag() ? fluid.getTag() : null;
        return EmiStack.of(fluid.getFluid(), tag, fluid.getAmount());
    }

    /** Create 的流体原料（可能是 tag，对应多个具体流体）。 */
    public static EmiIngredient fluidIngredient(FluidIngredient ingredient) {
        List<FluidStack> matching = ingredient.getMatchingFluidStacks();
        if (matching.isEmpty()) {
            return EmiStack.EMPTY;
        }
        List<EmiStack> stacks = new ArrayList<>(matching.size());
        for (FluidStack stack : matching) {
            stacks.add(fluid(stack));
        }
        return EmiIngredient.of(stacks);
    }
}
