package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.JeiRecipeSource;
import com.alben.createhandmade.compat.jei.ModJeiTypes;
import com.alben.createhandmade.compat.jei.category.sequenced.BellowsAssemblySubCategory;
import com.alben.createhandmade.recipe.HandMadeApplicationRecipe;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeBellowsRecipe;
import com.alben.createhandmade.recipe.HandMadeFillingRecipe;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.recipe.HandMadeToolRecipeLike;
import com.zurrtum.create.AllItems;
import com.zurrtum.create.client.compat.jei.CreateCategory;
import com.zurrtum.create.client.compat.jei.renderer.TwoIconRenderer;
import com.zurrtum.create.client.compat.jei.widget.JunkChanceTooltip;
import com.zurrtum.create.client.foundation.gui.AllGuiTextures;
import com.zurrtum.create.client.foundation.gui.AllIcons;
import com.zurrtum.create.content.processing.recipe.ProcessingOutput;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.List;

/**
 * 手工组装（{@code create_hand_made:hand_sequenced_assembly}）的 JEI 类别，177×106。
 *
 * <p><b>布局</b>（照抄上游 0.8.0 的 {@code HandSequencedAssemblyCategory}，把 1.21 的
 * {@code results} 列表换成 26.x 的单 {@code result} 槽 + 可选 junk 槽）：</p>
 * <pre>
 *  y=4   ↻ x3（圈数）                                            [+N]
 *  y=14  [附加物/流体/触媒] [附加物/流体/触媒] …
 *  y=38  [工具1] [工具2] [工具3] …（风箱步骤画风箱）   ← 中线以上 22px
 *  y=60  [起始原料] ─────────── 长箭头 ───────────      [产物1]
 *  y=82                        [副产物1]                 [junk]
 * </pre>
 *
 * <p><b>纵向基准是箭头中线</b>（{@code ARROW_CENTER_Y}）：起始原料与产物槽的<b>中心</b>压在中线上，
 * 工具 / 风箱图标与步骤副产物以<b>相同</b>的中心距（{@code STEP_CENTER_OFFSET}）分居中线上下，
 * 附加物 / 触媒再往上。步骤副产物<b>只画一行</b>（第二行起进悬停提示），好让一个 JEI 页面放下两条流水线。</p>
 *
 * <p><b>与上游的差异</b>：26.1 Create Fly 没有 {@code SequencedRecipe} 包装，步骤就是普通
 * {@link Recipe}；工具归属来自 {@link HandMadeToolRecipeLike#getTool()}。产物概率在 26.x
 * 是单个 {@link ProcessingOutput} 的 {@code chance}（junk 概率 = 1 − chance），而不再是上游
 * 的权重池，所以不再做归一化。步骤副产物取各步骤配方的 {@code results[1..]}（{@code results[0]}
 * 是过渡物品占位）。</p>
 */
public class HandSequencedAssemblyCategory
        extends CreateCategory<RecipeHolder<HandMadeSequencedAssemblyRecipe>> {

    private static final String TITLE_KEY = "jei.create_hand_made.hand_sequenced_assembly";

    /** 一行最多画几步（再多的部分在右上角显示 {@code +N}）。 */
    private static final int MAX_STEPS = 6;
    /** 列间距：18（槽宽）+ 1 间隙，6 列正好塞进可用区间。 */
    private static final int STEP_DX = 19;
    /** 槽尺寸（像素）；与 CreateCategory 的静态 SLOT（槽底图）同名，故用此名避免遮蔽。 */
    private static final int SLOT_SIZE = 18;

    /** 步骤附加物 / 流体 / 触媒所在横带（在工具图标上方）。 */
    private static final int EXTRA_Y = 14;
    /** 长箭头（Create 的 {@code JEI_LONG_ARROW} 纹理是 71×10）。 */
    private static final int ARROW_X = 52;
    private static final int ARROW_Y = 64;
    private static final int ARROW_H = 10;

    /** 箭头中线（槽位坐标都是「中心对齐」推出来的，别写死像素）。 */
    private static final int ARROW_CENTER_Y = ARROW_Y + ARROW_H / 2;

    /** 步骤图标 / 步骤副产物<b>中心</b>到箭头中线的距离（上下取同一个值，视觉才对称）。 */
    private static final int STEP_CENTER_OFFSET = SLOT_SIZE + 4;

    /** 起始原料 / 产物横带：槽位中心落在箭头中线上。 */
    private static final int MAIN_Y = ARROW_CENTER_Y - SLOT_SIZE / 2;
    /** 步骤图标（工具 / 风箱）横带：在箭头中线上方 {@link #STEP_CENTER_OFFSET}。 */
    private static final int TOOL_Y = ARROW_CENTER_Y - STEP_CENTER_OFFSET - SLOT_SIZE / 2;

    /** 步骤副产物槽：在<b>同一列</b>里向下延申，中心距与工具图标一致（只画一行，其余进悬停提示）。 */
    private static final int BYPRODUCT_Y = ARROW_CENTER_Y + STEP_CENTER_OFFSET - SLOT_SIZE / 2;
    private static final int BYPRODUCT_DY = 19;
    private static final int MAX_BYPRODUCT_ROWS = 1;

    /** {@code +N} 文字的位置与鼠标热区（躲开产物槽）。 */
    private static final int MORE_TEXT_Y = 4;
    private static final int MORE_HIT_Y0 = 0;
    private static final int MORE_HIT_Y1 = 20;
    /** 圈数徽标（箭头下方让给步骤副产物，改到左上角，与右上角的 {@code +N} 对称）。 */
    private static final int LOOP_X = 9;
    private static final int LOOP_Y = 4;
    /** {@code I_SEQ_REPEAT} 图标宽度（Create 的 16×16 图标）。 */
    private static final int LOOP_ICON = 16;

    private static final int INPUT_X = 9;
    private static final int OUTPUT_X = 150;
    private static final int OUTPUT_DY = 18;

    /** 步骤块可用的横向区间：[起始原料槽右缘 + 4, 产物槽左缘 - 4]。 */
    private static final int STEP_SPAN_START = INPUT_X + SLOT_SIZE + 4;
    private static final int STEP_SPAN_END = OUTPUT_X - 4;

    public static List<RecipeHolder<HandMadeSequencedAssemblyRecipe>> getRecipes() {
        return JeiRecipeSource.handSequencedAssembly();
    }

    @Override
    public IRecipeType<RecipeHolder<HandMadeSequencedAssemblyRecipe>> getRecipeType() {
        return ModJeiTypes.HAND_SEQUENCED_ASSEMBLY;
    }

    @Override
    public Component getTitle() {
        return Component.translatable(TITLE_KEY);
    }

    @Override
    public IDrawable getIcon() {
        return new TwoIconRenderer(AllItems.PRECISION_MECHANISM, AllItems.BRASS_HAND);
    }

    @Override
    public int getHeight() {
        return 106;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<HandMadeSequencedAssemblyRecipe> holder,
                          IFocusGroup focuses) {
        HandMadeSequencedAssemblyRecipe recipe = holder.value();

        // 起始原料
        builder.addInputSlot(INPUT_X, MAIN_Y)
                .setBackground(SLOT, -1, -1)
                .add(recipe.ingredient());

        // 步骤块居中
        int steps = Math.min(recipe.baseStepCount(), MAX_STEPS);
        int startX = stepStartX(steps);
        for (int i = 0; i < steps; i++) {
            addStep(builder, recipe.sequence().get(i), startX + i * STEP_DX);
        }

        // 产物（26.x：单产物 + chance；概率 < 1 时旁边画垃圾槽）
        ProcessingOutput result = recipe.result();
        addChanceSlot(builder, OUTPUT_X, MAIN_Y, result);
        float chance = result.chance();
        if (chance != 1f) {
            addJunkSlot(builder, OUTPUT_X, MAIN_Y + OUTPUT_DY)
                    .addRichTooltipCallback(new JunkChanceTooltip(1f - chance));
        }
    }

    /** 步骤块居中：按步数算整块宽度，再在可用区间里居中。 */
    private static int stepStartX(int steps) {
        if (steps <= 0) {
            return STEP_SPAN_START;
        }
        int blockWidth = (steps - 1) * STEP_DX + SLOT_SIZE;
        int center = (STEP_SPAN_START + STEP_SPAN_END) / 2;
        int startX = center - blockWidth / 2;
        return Math.max(STEP_SPAN_START, Math.min(startX, STEP_SPAN_END - blockWidth));
    }

    /**
     * 一步：中间画「工具 / 风箱」图标（{@code RENDER_ONLY}，带 tooltip），上方画附加物、流体或触媒，
     * 箭头下方画这一步的副产物。
     *
     * <p>风箱步骤排在前面判断：它不是 {@link HandMadeApplicationRecipe}，没有 {@code tool} 字段，
     * 图标与「额外需求」的形状都不一样，交给 {@link BellowsAssemblySubCategory#addStep}。</p>
     */
    private static void addStep(IRecipeLayoutBuilder builder, Recipe<?> step, int x) {
        if (step instanceof HandMadeBellowsRecipe bellows) {
            BellowsAssemblySubCategory.addStep(builder, bellows, x);
            addStepByproducts(builder, bellows.results(), x);
            return;
        }

        if (step instanceof HandMadeToolRecipeLike like) {
            Item tool = HandMadeAssembly.toolItem(like.getTool());
            if (tool != null) {
                builder.addSlot(RecipeIngredientRole.RENDER_ONLY, x, TOOL_Y)
                        .setBackground(SLOT, -1, -1)
                        .add(new ItemStack(tool));
            }
        }

        // 一步只有一个附加槽位：应用家族的手持物 / 注液家族的流体。
        if (step instanceof HandMadeApplicationRecipe application) {
            builder.addInputSlot(x, EXTRA_Y)
                    .setBackground(SLOT, -1, -1)
                    .add(application.ingredient());
            addStepByproducts(builder, application.results(), x);
        } else if (step instanceof HandMadeFillingRecipe filling) {
            addFluidSlot(builder, x, EXTRA_Y, filling.fluidIngredient());
        }
    }

    /**
     * 一步的副产物：画在箭头<b>下方</b>、该步自己的那一列里。
     *
     * <p>{@code results[0]} 是「推进后的过渡物品」（由 Create 顶替、不掷），所以真正的副产物从
     * {@code results[1]} 开始；每次独立掷，底纹与悬停百分比都用它自己的 {@code chance}（由
     * {@link CreateCategory#addChanceSlot} 负责）。高度有限，最多画 {@link #MAX_BYPRODUCT_ROWS} 个，
     * 其余的在步骤悬停提示里列出来。</p>
     */
    private static void addStepByproducts(IRecipeLayoutBuilder builder, List<ProcessingOutput> results, int x) {
        int shown = 0;
        for (int i = 1; i < results.size() && shown < MAX_BYPRODUCT_ROWS; i++) {
            addChanceSlot(builder, x, BYPRODUCT_Y + shown * BYPRODUCT_DY, results.get(i));
            shown++;
        }
    }

    @Override
    public void draw(RecipeHolder<HandMadeSequencedAssemblyRecipe> holder, IRecipeSlotsView slotsView,
                     GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        HandMadeSequencedAssemblyRecipe recipe = holder.value();
        AllGuiTextures.JEI_LONG_ARROW.render(graphics, ARROW_X, ARROW_Y);

        Minecraft minecraft = Minecraft.getInstance();
        var font = minecraft.font;
        int seqSize = recipe.baseStepCount();

        // 圈数：Create 的「序列循环」图标 + xN（改画在左上角，与右上角的 +N 对称）
        if (recipe.loops() > 1) {
            Component loops = Component.literal("x" + recipe.loops());
            AllIcons.I_SEQ_REPEAT.render(graphics, LOOP_X, LOOP_Y - 2);
            graphics.text(font, loops, LOOP_X + LOOP_ICON + 2, LOOP_Y + 3, 0x888888, false);
        }

        // 步骤多于上限：右上角 +N（悬停看剩余步骤，见 getTooltip）
        if (seqSize > MAX_STEPS) {
            graphics.text(font, Component.literal("+" + (seqSize - MAX_STEPS)),
                    OUTPUT_X + 6, MORE_TEXT_Y, 0x888888, false);
        }
    }

    /**
     * 悬停提示：{@code +N}（被折叠的步骤）与<b>步骤列</b>（这一步怎么加工，含风箱的鼓风类型），
     * 并把「画不下」的副产物补进提示。
     */
    @Override
    public void getTooltip(ITooltipBuilder tooltip, RecipeHolder<HandMadeSequencedAssemblyRecipe> holder,
                           IRecipeSlotsView slotsView, double mouseX, double mouseY) {
        HandMadeSequencedAssemblyRecipe recipe = holder.value();
        int seqSize = recipe.baseStepCount();

        // ①「+N」：把被折叠掉的步骤逐条列出来，避免「看不到 = 不知道」
        if (seqSize > MAX_STEPS
                && mouseX >= OUTPUT_X - 2 && mouseX <= OUTPUT_X + 20
                && mouseY >= MORE_HIT_Y0 && mouseY <= MORE_HIT_Y1) {
            tooltip.add(Component.translatable("create_hand_made.recipe.assembly.more_steps",
                            seqSize - MAX_STEPS)
                    .withStyle(ChatFormatting.GRAY));
            for (int i = MAX_STEPS; i < seqSize; i++) {
                Recipe<?> step = recipe.sequence().get(i);
                Component line = Component.literal("#" + (i + 1) + " ").append(stepName(step));
                Component detail = stepDetail(step);
                if (detail != null) {
                    line = line.copy()
                            .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(detail);
                }
                tooltip.add(line);
            }
            return;
        }

        // ② 步骤列：悬停工具 / 风箱图标时说明「这一步怎么加工」
        if (mouseY >= TOOL_Y - 1 && mouseY <= TOOL_Y + SLOT_SIZE + 1) {
            int steps = Math.min(seqSize, MAX_STEPS);
            int startX = stepStartX(steps);
            for (int i = 0; i < steps; i++) {
                int x = startX + i * STEP_DX;
                if (mouseX >= x - 1 && mouseX <= x + SLOT_SIZE + 1) {
                    Recipe<?> step = recipe.sequence().get(i);
                    tooltip.add(Component.literal("#" + (i + 1) + " ")
                            .withStyle(ChatFormatting.GRAY)
                            .append(stepDescription(step)));
                    addHiddenByproductLines(tooltip, step);
                    return;
                }
            }
        }
    }

    /** 步骤副产物超过 {@link #MAX_BYPRODUCT_ROWS} 时，把剩下的补进悬停提示。 */
    private static void addHiddenByproductLines(ITooltipBuilder tooltip, Recipe<?> step) {
        List<ProcessingOutput> results = rollableResults(step);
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
                    .append(output.create().getHoverName());
            if (output.chance() < 1F) {
                line = line.copy()
                        .append(Component.literal(" " + Math.round(output.chance() * 100) + "%")
                                .withStyle(ChatFormatting.GOLD));
            }
            tooltip.add(line);
        }
    }

    /** 一步可掷的产物列表（{@code results[0]} 是过渡物品占位）；没有产物列表的步骤返回空。 */
    private static List<ProcessingOutput> rollableResults(Recipe<?> step) {
        if (step instanceof HandMadeApplicationRecipe application) {
            return application.results();
        }
        if (step instanceof HandMadeBellowsRecipe bellows) {
            return bellows.results();
        }
        return List.of();
    }

    /** 步骤的「怎么加工」描述：风箱用 {@code displayName()}，其余用工具名。 */
    private static Component stepDescription(Recipe<?> step) {
        if (step instanceof HandMadeBellowsRecipe bellows) {
            return Component.translatable("create_hand_made.recipe.assembly.bellows", bellows.displayName());
        }
        return stepName(step);
    }

    /** 「这一步还需要什么」的简短说明：风箱给 {@code displayName()}，其余沿用 {@link HandMadeAssembly#stepDetail}。 */
    private static Component stepDetail(Recipe<?> step) {
        if (step instanceof HandMadeBellowsRecipe bellows) {
            return bellows.displayName();
        }
        return HandMadeAssembly.stepDetail(step, Minecraft.getInstance().level);
    }

    /** 折叠步骤的名字：风箱 / 工具名，机器步骤则退回配方类名。 */
    private static Component stepName(Recipe<?> step) {
        if (step instanceof HandMadeBellowsRecipe) {
            return Component.translatable("item.create_hand_made.bellows");
        }
        if (step instanceof HandMadeToolRecipeLike like) {
            return Component.translatable(HandMadeAssembly.toolItemKey(like.getTool()));
        }
        return Component.literal(step.getClass().getSimpleName());
    }
}
