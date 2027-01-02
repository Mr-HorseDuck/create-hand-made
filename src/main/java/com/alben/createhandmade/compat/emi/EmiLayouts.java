package com.alben.createhandmade.compat.emi;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.foundation.fluid.FluidIngredient;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ EMI 配方排版：把「原料（含流体原料）→ 箭头 → 产物（含流体产物）」
 * 摆成左右两列，尺寸按数量自动算。
 *
 * <p>坐标常量都在这儿，各分类不再各算一套，改一次全站生效。
 * 需要额外往下加内容（比如风箱的介质槽）时先调 {@link #layout} 拿一次尺寸与格子，
 * 再用吃 {@link Layout} 与 {@code extraHeight} 的重载把画布撑高——别自己再算一遍尺寸。</p>
 *
 * <p>两个版本踩过的坑，别改回去：</p>
 * <ul>
 *   <li>EMI 的 {@code addFillingArrow} 贴图是 <b>24×17</b>（不是 22），
 *       产物列必须从 {@code arrowX + 24 + 4} 起，否则箭头右沿会压住槽位右上角。</li>
 *   <li>流体不要用 {@code addTank}：那里画的是 18×32 的液柱，和 18×18 的槽位混排会
 *       溢到画布外；统一当普通槽位显示（液量在悬停提示里），格子对齐、永不超界。</li>
 * </ul>
 */
final class EmiLayouts {

    static final int SLOT = 19;
    static final int PAD = 8;
    /** EMI 箭头贴图的实际宽度。 */
    static final int ARROW_W = 24;
    /** 箭头与产物列之间的呼吸位。 */
    static final int ARROW_GAP = 4;
    /** 「需要加热」那一行占的高度（火盆槽 + 文字）。 */
    static final int HEAT_ROW_H = 22;

    private EmiLayouts() {
    }

    /** 一次算好的坐标与尺寸。{@code bodyBottom} 是物品区的下沿，往下加东西请从这里起。 */
    record Geom(int width, int height, int arrowX, int arrowY, int outX,
                int inCols, int outCols, int bodyBottom) {
    }

    /**
     * 一张配方的全套排版素材：尺寸 + 已经按渲染口径过滤好的输入 / 输出列表。
     *
     * <p>格子数直接取这两个列表的长度，于是「画布算出来的格子数」与「真正画出来的格子数」
     * 永远是同一批对象。以前 {@link #geometry} 按 {@code getFluidIngredients().size()} 计数，
     * 而 {@link #inputStacks} 却跳过转不出栈的空流体原料 —— 两边口径不一致，空原料的配方
     * 会多算一列 / 后续格子错位（审计 E10）。</p>
     */
    record Layout(Geom geom, List<EmiIngredient> inputs, List<EmiStack> outputs) {
    }

    /** 箭头占掉的横向空间（宽度 + 间距），产物列从这个偏移起。 */
    static int arrowSpan() {
        return ARROW_W + ARROW_GAP;
    }

    /** 给定箭头左沿 x，返回产物列的起始 x。 */
    static int arrowEnd(int arrowX) {
        return arrowX + arrowSpan();
    }

    /**
     * 算一张配方的全套排版素材（尺寸 + 输入 / 输出列表）。
     *
     * <p>一张配方只调一次，结果可以传给
     * {@link #processing(EmiRecipeCategory, ResourceLocation, Layout, ProcessingRecipe, int)} 复用：
     * 需要先看 {@code geom} 才能决定额外高度的调用方（风箱介质槽）以前会自己算一次
     * {@link #geometry}、再被 {@code processing} 内部算第二次（审计 E6）。</p>
     */
    static Layout layout(ProcessingRecipe<?> recipe, boolean withFluids) {
        List<EmiIngredient> inputs = inputStacks(recipe, withFluids);
        List<EmiStack> outputs = outputStacks(recipe, withFluids);
        return new Layout(geometry(inputs.size(), outputs.size()), inputs, outputs);
    }

    /** 纯算术：按要画的格子数算尺寸，不碰配方。 */
    static Geom geometry(int inputCount, int outputCount) {
        int inCols = columns(inputCount);
        int inRows = rows(inputCount, inCols);
        int outCols = columns(outputCount);
        int outRows = rows(outputCount, outCols);

        int bodyH = Math.max(inRows, outRows) * SLOT;

        int arrowX = PAD + inCols * SLOT + 4;
        int outX = arrowEnd(arrowX);
        int width = outX + Math.max(1, outCols) * SLOT + PAD;
        int bodyBottom = PAD + bodyH;

        return new Geom(width, bodyBottom + 4, arrowX, PAD + bodyH / 2 - 2, outX,
                inCols, outCols, bodyBottom);
    }

    /**
     * Create 系 {@link ProcessingRecipe}（工作盆、灌注枪、研钵、搅拌杖、风箱兼容等）的统一排版。
     *
     * @param withFluids 是否显示流体原料/产物（熔炼、烟熏这类原版配方没有，传 false）
     */
    static HandMadeEmiRecipe processing(EmiRecipeCategory category, ResourceLocation id,
                                        ProcessingRecipe<?> recipe, boolean withFluids) {
        return processing(category, id, layout(recipe, withFluids), recipe, 0);
    }

    /**
     * 同上，但直接吃一份已经算好的 {@link Layout}，并且画布底部多留 {@code extraHeight} 像素
     * （放介质槽之类的额外内容）。
     *
     * <p>风箱第三方页要先拿到尺寸才能算出介质槽占几行，所以它自己先调 {@link #layout}，
     * 再走这里复用同一份 geom 与输入 / 输出列表（审计 E6：以前同一张配方的尺寸算了两遍）。</p>
     */
    static HandMadeEmiRecipe processing(EmiRecipeCategory category, ResourceLocation id,
                                        Layout layout, ProcessingRecipe<?> recipe, int extraHeight) {
        Geom geom = layout.geom();
        HeatCondition heat = heatOf(recipe);
        int extras = extraHeight + (heat == HeatCondition.NONE ? 0 : HEAT_ROW_H);

        // ★ 加热标签画在火盆槽右边（x = PAD + SLOT + 2）：窄版式（1 进 1 出 → 86px 宽）下英文
        //   "Super-Heated" 约 62px 会超出画布右缘（审计 P3 #40）。按标签实际宽度把画布加宽。
        int width = geom.width();
        if (heat != HeatCondition.NONE) {
            int labelWidth = net.minecraft.client.Minecraft.getInstance().font.width(heatLabel(heat));
            width = Math.max(width, PAD + SLOT + 2 + labelWidth + PAD);
        }

        HandMadeEmiRecipe emi = new HandMadeEmiRecipe(category, id, width,
                Math.max(geom.height() + extras, 44));
        emi.arrow(geom.arrowX(), geom.arrowY());

        List<EmiIngredient> inputs = layout.inputs();
        for (int i = 0; i < inputs.size(); i++) {
            emi.input(inputs.get(i),
                    PAD + (i % geom.inCols()) * SLOT, PAD + (i / geom.inCols()) * SLOT);
        }

        List<EmiStack> outputs = layout.outputs();
        for (int i = 0; i < outputs.size(); i++) {
            emi.output(outputs.get(i),
                    geom.outX() + (i % geom.outCols()) * SLOT, PAD + (i / geom.outCols()) * SLOT);
        }

        if (heat != HeatCondition.NONE) {
            int y = geom.bodyBottom() + 4;
            emi.catalyst(EmiStacks.item(new ItemStack(AllBlocks.BLAZE_BURNER.get())), PAD, y);
            emi.label(heatLabel(heat), PAD + SLOT + 2, y + 5);
        }
        return emi;
    }

    /**
     * 加热等级的显示文字。
     *
     * <p>坑：{@code HeatCondition.getTranslationKey()} 返回的是 {@code recipe.heat_requirement.heated}，
     * <b>不带命名空间前缀</b>（Create 内部是靠自己的 lang 加 {@code create.} 拼出来的），
     * 直接丢给 {@code Component.translatable} 会显示成键名。</p>
     */
    private static Component heatLabel(HeatCondition heat) {
        String key = heat.getTranslationKey();
        return Component.translatable(key.startsWith("create.") ? key : "create." + key);
    }

    /** 配方要求的加热等级（工作盆、搅拌杖这类才有，其余一律 {@code NONE}）。 */
    static HeatCondition heatOf(ProcessingRecipe<?> recipe) {
        HeatCondition heat = recipe.getRequiredHeat();
        return heat == null ? HeatCondition.NONE : heat;
    }

    /**
     * 画布底部「额外内容」的起始 y。
     *
     * <p>需要加热的配方会先占掉 {@link #HEAT_ROW_H} 那行，调用方要放自己的东西
     * （比如风箱的介质槽）请从这个 y 开始，别写死 {@code bodyBottom + 4}。</p>
     */
    static int extrasTop(Geom geom, ProcessingRecipe<?> recipe) {
        int y = geom.bodyBottom() + 4;
        return heatOf(recipe) == HeatCondition.NONE ? y : y + HEAT_ROW_H;
    }

    /**
     * 物品原料在前、流体原料在后。
     *
     * <p>★ 空栈一律跳过，计数由 {@link #layout} 取「列表长度」，两边口径因此天然一致
     * （审计 E10）。注意 {@code EmiIngredient.of(Ingredient)} 对空 Ingredient 返回
     * {@code EmiStack.EMPTY}，跳过它不影响别的原料。</p>
     */
    static List<EmiIngredient> inputStacks(ProcessingRecipe<?> recipe, boolean withFluids) {
        List<Ingredient> items = recipe.getIngredients();
        List<EmiIngredient> list = new ArrayList<>(items.size() + 2);
        for (Ingredient item : items) {
            EmiIngredient stack = EmiStacks.ingredient(item);
            if (!stack.isEmpty()) {
                list.add(stack);
            }
        }
        if (withFluids) {
            for (FluidIngredient fluid : recipe.getFluidIngredients()) {
                EmiIngredient stack = EmiStacks.fluidIngredient(fluid);
                if (!stack.isEmpty()) {
                    list.add(stack);
                }
            }
        }
        return list;
    }

    /** 物品产物在前、流体产物在后；空产物同样跳过（与 {@link #inputStacks} 口径一致）。 */
    static List<EmiStack> outputStacks(ProcessingRecipe<?> recipe, boolean withFluids) {
        List<ProcessingOutput> results = recipe.getRollableResults();
        List<EmiStack> list = new ArrayList<>(results.size() + 2);
        for (ProcessingOutput result : results) {
            EmiStack stack = EmiStacks.output(result);
            if (!stack.isEmpty()) {
                list.add(stack);
            }
        }
        if (withFluids) {
            for (FluidStack fluid : recipe.getFluidResults()) {
                if (fluid == null || fluid.isEmpty()) {
                    continue;
                }
                list.add(EmiStacks.fluid(fluid));
            }
        }
        return list;
    }

    static int columns(int count) {
        return Math.max(1, Math.min(3, count));
    }

    static int rows(int count, int cols) {
        return count <= 0 ? 0 : (count + cols - 1) / cols;
    }
}
