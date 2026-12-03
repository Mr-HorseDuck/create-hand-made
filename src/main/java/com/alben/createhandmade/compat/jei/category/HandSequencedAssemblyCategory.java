package com.alben.createhandmade.compat.jei.category;

import java.util.ArrayList;
import java.util.List;

import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.item.ModItems;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeAssemblyRecipe;
import com.alben.createhandmade.recipe.HandMadeBellowsRecipe;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedRecipe;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * JEI 类别：手工组装（{@code create_hand_made:hand_sequenced_assembly}）。
 *
 * <p>布局（177×106，横向四带 + 长箭头，全部以箭头中线为基准）：</p>
 * <pre>
 *  y=4   ↻ x3（圈数）                                            [+N]
 *  y=14  [附加物/流体/触媒] [附加物/流体/触媒] …
 *  y=38  [工具1] [工具2] [工具3] …（风箱步骤画风箱）   ← 中线以上 22px
 *  y=60  [起始原料] ─────────── 长箭头 ───────────      [产物1]
 *  y=82                        [副产物1]                 [产物2]   ← 中线以下 22px
 * </pre>
 *
 * <p>纵向基准是<B>箭头中线</B>（{@code ARROW_CENTER_Y}）：起始原料与产物槽的<b>中心</b>
 * 压在中线上，工具 / 风箱图标与步骤副产物以<b>相同</b>的中心距（{@code STEP_CENTER_OFFSET}）
 * 分居中线上下，附加物 / 触媒再往上。步骤副产物<b>只画一行</b>（第二行起进悬停提示），
 * 好让一个 JEI 页面能放下两条流水线。</p>
 *
 * <p><b>步骤块整体居中</b>：把「起始原料槽右缘 ~ 产物槽左缘」当作可用区间，
 * 按步数算出整块宽度再居中，所以 1 步和 5 步都不会贴着左边。</p>
 *
 * <p><b>概率</b>：序列组装的 {@code results} 与 {@code create:sequenced_assembly} 一样是
 * <b>权重池</b>（Create 的 {@code rollResult} 会先求和再按权重抽一个，不是每个产物独立判定）。
 * 所以这里显示的是<b>归一化后</b>的百分比（{@code chance / Σchance}），
 * 底纹也用归一化值决定（{@code getRenderedSlot(float)}）—— 与 Create 的
 * {@code getOutputChance()} 口径一致。</p>
 */
@ParametersAreNonnullByDefault
public class HandSequencedAssemblyCategory extends CreateRecipeCategory<HandMadeSequencedAssemblyRecipe> {

    /** 一行最多画几步（再多的部分在右上角显示 {@code +N}，悬停可看剩余步骤的工具）。 */
    private static final int MAX_STEPS = 6;
    /** 列间距：18（槽宽）+ 1 间隙，6 列正好塞进可用区间。 */
    private static final int STEP_DX = 19;
    private static final int SLOT = 18;

    /** 步骤附加物 / 流体 / 触发媒所在横带（在工具图标上方）。 */
    private static final int EXTRA_Y = 14;
    /**
     * 长箭头（Create 的 {@code JEI_LONG_ARROW} 纹理是 71×10）。
     *
     * <p><b>纵向布局的基准是这条箭头的<b>中线</b></b>：起始原料与产物槽的<b>中心</b>压在中线上，
     * 步骤图标（工具 / 风箱）在中线上方，附加物 / 触媒再往上。这样读起来就是
     * 「原料 ──流水线──▶ 产物」一条线，工具符号挂在线上方表示"这一步用什么"。</p>
     */
    private static final int ARROW_X = 52;
    private static final int ARROW_Y = 64;
    private static final int ARROW_H = 10;

    /** 箭头中线（槽位坐标都是「中心对齐」推出来的，别写死像素）。 */
    private static final int ARROW_CENTER_Y = ARROW_Y + ARROW_H / 2;

    /**
     * 步骤图标 / 步骤副产物<b>中心</b>到箭头中线的距离 —— 上下取同一个值，视觉才对称。
     *
     * <p>推导：半个槽（{@code SLOT/2}）+ 与原料行的 4px 间隙 + 半个槽（{@code SLOT/2}）= {@code SLOT + 4}。
     * 原来副产物是"紧贴箭头下沿"（中心距 16），工具图标是"与原料行留 4px"（中心距 22），
     * 两边不一致、看着别扭；现在统一成 22。</p>
     */
    private static final int STEP_CENTER_OFFSET = SLOT + 4;

    /** 起始原料 / 产物横带：槽位中心落在箭头中线上。 */
    private static final int MAIN_Y = ARROW_CENTER_Y - SLOT / 2;
    /** 步骤图标（工具 / 风箱）横带：在箭头中线上方 {@link #STEP_CENTER_OFFSET}。 */
    private static final int TOOL_Y = ARROW_CENTER_Y - STEP_CENTER_OFFSET - SLOT / 2;

    /**
     * 步骤副产物槽：在**同一列**里向下延申，中心距与工具图标一致（箭头中线下方同一个偏移）。
     *
     * <p><b>只画一行</b>：再往下整页就太高了（一个 JEI 页面想塞下两条流水线）。
     * 一步有第二个及以后的副产物时不画，改为写进该步的悬停提示
     * （见 {@link #addHiddenByproductLines}）。</p>
     */
    private static final int BYPRODUCT_Y = ARROW_CENTER_Y + STEP_CENTER_OFFSET - SLOT / 2;
    private static final int BYPRODUCT_DY = 19;
    private static final int MAX_BYPRODUCT_ROWS = 1;

    /**
     * {@code +N} 文字的位置与鼠标热区。
     *
     * <p>必须躲开产物槽（产物从 {@code MAIN_Y} 向上堆叠），否则悬停产物槽顶部
     * 会被我们的 tooltip 抢走。</p>
     */
    private static final int MORE_TEXT_Y = 4;
    private static final int MORE_HIT_Y0 = 0;
    private static final int MORE_HIT_Y1 = 20;
    /**
     * 圈数徽标（箭头下方原来的位置让给了步骤副产物，改到左上角，与右上角的 {@code +N} 对称）。
     *
     * <p>纵向 {@code 4..12}，不会碰到 {@link #EXTRA_Y}（从 14 开始）那一带的槽位。</p>
     */
    private static final int LOOP_X = 9;
    private static final int LOOP_Y = 4;
    /** {@code I_SEQ_REPEAT} 图标宽度（Create 的 16×16 图标）。 */
    private static final int LOOP_ICON = 16;

    private static final int INPUT_X = 9;
    private static final int OUTPUT_X = 150;
    private static final int OUTPUT_DY = 18;

    /** 步骤块可用的横向区间：[起始原料槽右缘 + 4, 产物槽左缘 - 4]。 */
    private static final int STEP_SPAN_START = INPUT_X + SLOT + 4;
    private static final int STEP_SPAN_END = OUTPUT_X - 4;

    public HandSequencedAssemblyCategory(Info<HandMadeSequencedAssemblyRecipe> info) {
        super(info);
    }

    @Override
    protected void setRecipe(IRecipeLayoutBuilder builder, HandMadeSequencedAssemblyRecipe recipe,
                             IFocusGroup focuses) {
        // 起始原料
        builder.addSlot(RecipeIngredientRole.INPUT, INPUT_X, MAIN_Y)
                .setBackground(getRenderedSlot(), -1, -1)
                .addIngredients(recipe.getIngredient());

        // 步骤块居中
        int steps = Math.min(recipe.getSequence().size(), MAX_STEPS);
        int startX = stepStartX(steps);
        for (int i = 0; i < steps; i++) {
            addStep(builder, recipe.getSequence().get(i), startX + i * STEP_DX);
        }

        // 产物：概率按权重池归一化后再画底纹 / 显示百分比
        float totalWeight = totalWeight(recipe);
        int y = MAIN_Y;
        for (ProcessingOutput output : recipe.resultPool) {
            if (y < 0) {
                break;
            }
            float normalized = totalWeight <= 0f ? 1f : output.getChance() / totalWeight;

            var slot = builder.addSlot(RecipeIngredientRole.OUTPUT, OUTPUT_X, y)
                    .setBackground(getRenderedSlot(normalized), -1, -1)
                    .addItemStack(output.getStack());
            if (normalized < 1f) {
                // addTooltipCallback 已被 JEI 标为 forRemoval；rich 回调追加在默认物品 tooltip 之后，
                // 对没有 lore 的物品与原先的「插到第 1 行」等价。
                slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(
                        Component.translatable("create_hand_made.recipe.assembly.chance",
                                        Math.round(normalized * 100f))
                                .withStyle(ChatFormatting.GOLD)));
            }
            y -= OUTPUT_DY;
        }
    }

    /** 步骤块居中：按步数算整块宽度，再在可用区间里居中。 */
    private static int stepStartX(int steps) {
        if (steps <= 0) {
            return STEP_SPAN_START;
        }
        int blockWidth = (steps - 1) * STEP_DX + SLOT;
        int center = (STEP_SPAN_START + STEP_SPAN_END) / 2;
        int startX = center - blockWidth / 2;
        return Math.max(STEP_SPAN_START, Math.min(startX, STEP_SPAN_END - blockWidth));
    }

    /**
     * 一步：中间画「工具 / 风箱」图标（{@code RENDER_ONLY}，带 tooltip），上方画附加物、流体或触媒，
     * 箭头下方画这一步的副产物。
     *
     * <p>风箱步骤排在前面判断：它不是 {@link HandMadeAssemblyRecipe}（没有 {@code tool} 字段），
     * 而是 {@link HandMadeAssemblyStep} 的另一个实现，图标与「额外需求」的形状都不一样。</p>
     */
    private void addStep(IRecipeLayoutBuilder builder, SequencedRecipe<?> step, int x) {
        if (step.getRecipe() instanceof HandMadeBellowsRecipe bellows) {
            builder.addSlot(RecipeIngredientRole.RENDER_ONLY, x, TOOL_Y)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addItemStack(new ItemStack(ModItems.BELLOWS.get()));
            addBellowsMedia(builder, bellows, x);
        } else {
            if (step.getAsAssemblyRecipe() instanceof HandMadeAssemblyRecipe assembly) {
                Item tool = HandMadeAssembly.toolItem(assembly.getTool());
                if (tool != null) {
                    builder.addSlot(RecipeIngredientRole.RENDER_ONLY, x, TOOL_Y)
                            .setBackground(getRenderedSlot(), -1, -1)
                            .addItemStack(new ItemStack(tool));
                }
            }
            addStepExtras(builder, step.getRecipe(), x);
        }

        addStepByproducts(builder, step, x);
    }

    /** 一步的「额外需求」槽（物品优先，没有物品才看流体）；一步最多一个。 */
    private void addStepExtras(IRecipeLayoutBuilder builder, ProcessingRecipe<?, ?> stepRecipe, int x) {
        List<Ingredient> ingredients = stepRecipe.getIngredients();
        for (int i = 1; i < ingredients.size(); i++) {
            builder.addSlot(RecipeIngredientRole.INPUT, x, EXTRA_Y)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addIngredients(ingredients.get(i));
            return; // 一步只有一个附加槽位（应用家族最多一个手持物）
        }

        if (!stepRecipe.getFluidIngredients().isEmpty()) {
            SizedFluidIngredient fluid = stepRecipe.getFluidIngredients().get(0);
            addFluidSlot(builder, x, EXTRA_Y, fluid);
        }
    }

    /**
     * 一步的副产物：画在箭头**下方**、该步自己的那一列里，向下延申。
     *
     * <p>{@code results[0]} 是「推进后的过渡物品」（由 {@code enforceNextResult} 顶替、不掷），
     * 所以真正的副产物从 {@code results[1]} 开始；每一次独立掷（{@code ProcessingOutput#rollOutput}），
     * 底纹与悬停百分比都用它自己的 {@code chance}。</p>
     *
     * <p>高度有限，最多画 {@link #MAX_BYPRODUCT_ROWS} 个，其余的在步骤悬停提示里列出来。</p>
     */
    private void addStepByproducts(IRecipeLayoutBuilder builder, SequencedRecipe<?> step, int x) {
        List<ProcessingOutput> results = step.getRecipe().getRollableResults();
        int shown = 0;
        for (int i = 1; i < results.size() && shown < MAX_BYPRODUCT_ROWS; i++) {
            ProcessingOutput output = results.get(i);
            builder.addSlot(RecipeIngredientRole.OUTPUT, x, BYPRODUCT_Y + shown * BYPRODUCT_DY)
                    .setBackground(getRenderedSlot(output), -1, -1)
                    .addItemStack(output.getStack())
                    .addRichTooltipCallback(addStochasticTooltip(output));
            shown++;
        }
    }

    /**
     * 风箱步骤的触媒槽（{@code fan_type} → 物品 / 流体介质）。
     *
     * <p>与 {@code BellowsExclusiveCategory} 用同一对查询（{@link BellowsMediaRegistry#mediaFor} /
     * {@link BellowsMediaRegistry#fluidsFor}）与同一个角色 {@link RecipeIngredientRole#CATALYST}：
     * 副手介质不消耗，属于"条件"而不是"原料"。该类型没登记任何触媒时干脆不放槽，
     * 避免 JEI 因空槽报错。</p>
     */
    private void addBellowsMedia(IRecipeLayoutBuilder builder, HandMadeBellowsRecipe bellows, int x) {
        List<ItemStack> media = BellowsMediaRegistry.mediaFor(bellows.getFanTypeId());
        List<Fluid> fluids = BellowsMediaRegistry.fluidsFor(bellows.getFanTypeId());
        if (media.isEmpty() && fluids.isEmpty()) {
            return;
        }

        var slot = builder.addSlot(RecipeIngredientRole.CATALYST, x, EXTRA_Y)
                .setBackground(getRenderedSlot(), -1, -1);
        if (!media.isEmpty()) {
            slot.addItemStacks(media);
        }
        for (Fluid fluid : fluids) {
            slot.addIngredient(NeoForgeTypes.FLUID_STACK, new FluidStack(fluid, FluidType.BUCKET_VOLUME));
        }
    }

    private static float totalWeight(HandMadeSequencedAssemblyRecipe recipe) {
        float total = 0f;
        for (ProcessingOutput output : recipe.resultPool) {
            total += output.getChance();
        }
        return total;
    }

    @Override
    protected void draw(HandMadeSequencedAssemblyRecipe recipe, IRecipeSlotsView slotsView,
                        GuiGraphics graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_LONG_ARROW.render(graphics, ARROW_X, ARROW_Y);

        var font = Minecraft.getInstance().font;
        int seqSize = recipe.getSequence().size();

        // 圈数：Create 的「序列循环」图标 + xN（箭头下方让给步骤副产物了，改画在左上角，
        // 与右上角的 +N 对称）
        if (recipe.getLoops() > 1) {
            Component loops = Component.literal("x" + recipe.getLoops());
            AllIcons.I_SEQ_REPEAT.render(graphics, LOOP_X, LOOP_Y - 2);
            graphics.drawString(font, loops, LOOP_X + LOOP_ICON + 2, LOOP_Y + 3, 0x888888, false);
        }

        // 步骤多于上限：右上角 +N（悬停看剩余步骤，见 getTooltipStrings）
        if (seqSize > MAX_STEPS) {
            graphics.drawString(font, Component.literal("+" + (seqSize - MAX_STEPS)),
                    OUTPUT_X + 6, MORE_TEXT_Y, 0x888888, false);
        }
    }

    /**
     * 悬停提示：{@code +N}（被折叠的步骤）与<b>步骤列</b>（这一步怎么加工）。
     *
     * <p>步骤列的提示直接用 {@code IAssemblyRecipe#getDescriptionForAssembly()} ——
     * 与过渡物品的物品栏提示同一份文本，所以风箱步骤在这里也会显示
     * {@code 用风箱吹风 · <fan_type>}（工具步骤则是 {@code <工具> · <附加物/流体>}）。</p>
     */
    @Override
    protected List<Component> getTooltipStrings(HandMadeSequencedAssemblyRecipe recipe,
                                                IRecipeSlotsView slotsView, double mouseX, double mouseY) {
        int seqSize = recipe.getSequence().size();

        // ①「+N」：把被折叠掉的步骤逐条列出来，避免「看不到 = 不知道」
        if (seqSize > MAX_STEPS
                && mouseX >= OUTPUT_X - 2 && mouseX <= OUTPUT_X + 20
                && mouseY >= MORE_HIT_Y0 && mouseY <= MORE_HIT_Y1) {
            List<Component> tooltip = new ArrayList<>();
            tooltip.add(Component.translatable("create_hand_made.recipe.assembly.more_steps",
                            seqSize - MAX_STEPS)
                    .withStyle(ChatFormatting.GRAY));
            for (int i = MAX_STEPS; i < seqSize; i++) {
                SequencedRecipe<?> step = recipe.getSequence().get(i);
                Component line = Component.literal("#" + (i + 1) + " ").append(stepName(step));
                Component detail = stepDetail(step);
                if (detail != null) {
                    line = line.copy()
                            .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(detail);
                }
                tooltip.add(line);
            }
            return tooltip;
        }

        // ② 步骤列：悬停工具 / 风箱图标时说明「这一步怎么加工」（含风箱的鼓风类型），
        //    并把「画不下」的副产物补进提示
        if (mouseY >= TOOL_Y - 1 && mouseY <= TOOL_Y + SLOT + 1) {
            int steps = Math.min(seqSize, MAX_STEPS);
            int startX = stepStartX(steps);
            for (int i = 0; i < steps; i++) {
                int x = startX + i * STEP_DX;
                if (mouseX >= x - 1 && mouseX <= x + SLOT + 1) {
                    SequencedRecipe<?> step = recipe.getSequence().get(i);
                    List<Component> tooltip = new ArrayList<>(3);
                    tooltip.add(Component.literal("#" + (i + 1) + " ")
                            .withStyle(ChatFormatting.GRAY)
                            .append(stepDescription(step)));
                    addHiddenByproductLines(tooltip, step);
                    return tooltip;
                }
            }
        }

        return List.of();
    }

    /**
     * 步骤副产物超过 {@link #MAX_BYPRODUCT_ROWS} 时，把剩下的补进悬停提示
     * （画出来的那些各自带槽位 tooltip，这里只列没画出来的）。
     */
    private static void addHiddenByproductLines(List<Component> tooltip, SequencedRecipe<?> step) {
        List<ProcessingOutput> results = step.getRecipe().getRollableResults();
        int firstHidden = 1 + MAX_BYPRODUCT_ROWS;
        if (results.size() <= firstHidden) {
            return;
        }

        tooltip.add(Component.translatable("create_hand_made.recipe.assembly.more_byproducts",
                        results.size() - firstHidden)
                .withStyle(ChatFormatting.GRAY));
        for (int i = firstHidden; i < results.size(); i++) {
            ProcessingOutput output = results.get(i);
            Component line = Component.literal("  · ")
                    .withStyle(ChatFormatting.DARK_GRAY)
                    .append(output.getStack()
                            .getHoverName());
            if (output.getChance() < 1F) {
                line = line.copy()
                        .append(Component.literal(" " + Math.round(output.getChance() * 100) + "%")
                                .withStyle(ChatFormatting.GOLD));
            }
            tooltip.add(line);
        }
    }

    /**
     * 步骤的「怎么加工」描述。
     *
     * <p>风箱步骤与物品 tooltip、{@code +N} 折叠列表**同一口径**：都用
     * {@link HandMadeBellowsRecipe#displayName()}（有译名就用类型名「批量冷冻」，没有才退回触媒示例，
     * 不会甩裸 id）。</p>
     */
    private static Component stepDescription(SequencedRecipe<?> step) {
        if (step.getRecipe() instanceof HandMadeBellowsRecipe bellows) {
            return Component.translatable("create_hand_made.recipe.assembly.bellows", bellows.displayName());
        }
        return step.getAsAssemblyRecipe().getDescriptionForAssembly();
    }

    /**
     * 「这一步还需要什么」的简短说明：风箱步骤给 {@code displayName()}（类型名 / 触媒示例），
     * 其余步骤沿用 {@link HandMadeAssembly#stepDetail}（附加物 / 流体）。
     */
    private static Component stepDetail(SequencedRecipe<?> step) {
        if (step.getRecipe() instanceof HandMadeBellowsRecipe bellows) {
            return bellows.displayName();
        }
        return HandMadeAssembly.stepDetail(step.getRecipe());
    }

    /** 折叠步骤的名字：风箱 / 工具名，机器步骤则退回配方类名。 */
    private static Component stepName(SequencedRecipe<?> step) {
        if (step.getRecipe() instanceof HandMadeBellowsRecipe) {
            return Component.translatable("item.create_hand_made.bellows");
        }
        if (step.getAsAssemblyRecipe() instanceof HandMadeAssemblyRecipe assembly) {
            return Component.translatable(HandMadeAssembly.toolItemKey(assembly.getTool()));
        }
        return Component.literal(step.getRecipe()
                .getClass()
                .getSimpleName());
    }


}
