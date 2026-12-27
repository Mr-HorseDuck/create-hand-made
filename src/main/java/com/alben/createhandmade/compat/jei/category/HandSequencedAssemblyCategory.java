package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.JeiRecipeSource;
import com.alben.createhandmade.compat.jei.ModJeiTypes;
import com.alben.createhandmade.compat.jei.category.sequenced.BellowsAssemblySubCategory;
import com.alben.createhandmade.compat.jei.category.sequenced.HandMadeAssemblySubCategory;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeBellowsRecipe;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.recipe.HandMadeTool;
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
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.joml.Matrix3x2fStack;

import java.util.List;

/**
 * 手工组装（{@code create_hand_made:hand_sequenced_assembly}）的 JEI 类别，180×115（0.8.1 版式）。
 *
 * <h3>版式（照抄上游 0.8.1 的 {@code HandSequencedAssemblyCategory}）</h3>
 * <ul>
 *   <li><b>长箭头</b>在 {@code (52, 94)}（{@code JEI_LONG_ARROW}，先 {@code translate(0,15)} 再画在
 *       {@code (52,79)}）。</li>
 *   <li><b>起始原料</b> {@code (27,91)}、<b>产物</b> {@code (132,91)} —— 都压在箭头同一行上。</li>
 *   <li><b>步骤列</b>：25px 宽、3px 间隙，整块在 180 宽里居中（{@code (180 - blockWidth) / 2}），
 *       顶部 y=5 到 y=88。每列：罗马数字（I..V）在最上方，附加物在 y=15、工具/风箱图标在 y=50、
 *       副产物在 y=68（见 {@link HandMadeAssemblySubCategory} / {@link BellowsAssemblySubCategory}）。</li>
 *   <li><b>圈数徽标</b>：箭头下方 {@code (65,99)} 画 {@code I_SEQ_REPEAT} + {@code xN}
 *       （上游把 0.8.0 的左上角徽标移到箭头下方，坐标与 Create Fly 自己的序列组装页一致）。</li>
 *   <li><b>{@code +N}</b>：步骤多于 {@link #MAX_STEPS} 时在右上角 {@code (162,2)} 显示，
 *       悬停列出被折叠的步骤。</li>
 * </ul>
 *
 * <h3>26.1 适配</h3>
 * <ul>
 *   <li>上游 0.8.1 用「结果池」{@code resultPool}：确定性时池里只有一件产物；非确定性时在
 *       {@code x-7} 处画概率槽并画一个「?」背景槽。26.x 的 Create Fly 是<b>单产物 + 可选
 *       junk 槽</b>（{@code ProcessingOutput result} 的 {@code chance} 就是「成功推进」的概率，
 *       失败出 junk）：这里照 Create Fly 自己的 {@code SequencedAssemblyCategory} ——
 *       概率 &lt; 1 时整体左移 7px（与上游相同的 {@link #RANDOM_OFFSET}），产物槽用
 *       {@link CreateCategory#addChanceSlot}（自动画 {@code JEI_CHANCE_SLOT} 底图 + 概率提示），
 *       右侧 19px 处用 {@link CreateCategory#addJunkSlot} 画「?」槽（它的
 *       {@code JunkSlotRenderer} 自己会画 {@code JEI_CHANCE_SLOT} 底图 + 粗体「?」），
 *       并挂 {@link JunkChanceTooltip}(1 − chance)。因为「?」槽是真正的 JEI 槽位，所以
 *       {@code draw} 里不再手画「?」。</li>
 *   <li>步骤就是 26.1 的已解析配方（没有 Create 的 {@code SequencedRecipe} 包装），
 *       除风箱外统一交给 {@link HandMadeAssemblySubCategory}，风箱交给
 *       {@link BellowsAssemblySubCategory}。</li>
 *   <li>{@code graphics.drawString} → {@code graphics.text}；tooltip 走 JEI 26.1 的
 *       {@link #getTooltip(ITooltipBuilder, RecipeHolder, IRecipeSlotsView, double, double)}
 *       （没有 {@code getTooltipStrings(mouseX, mouseY)}）。</li>
 * </ul>
 */
public class HandSequencedAssemblyCategory
        extends CreateCategory<RecipeHolder<HandMadeSequencedAssemblyRecipe>> {

    private static final String TITLE_KEY = "jei.create_hand_made.hand_sequenced_assembly";

    /** 面板尺寸（0.8.1：177×106 → 180×115）。 */
    private static final int WIDTH = 180;
    private static final int HEIGHT = 115;

    /** 一行最多画几步（再多的部分在右上角显示 {@code +N}，悬停列出）。 */
    private static final int MAX_STEPS = 5;
    /** 列间距里的间隙。 */
    private static final int MARGIN = 3;
    /** 一列宽（见 HandMadeAssemblySubCategory.WIDTH）。 */
    private static final int STEP_WIDTH = HandMadeAssemblySubCategory.WIDTH;
    /** 罗马数字（列顶的步骤序号）。 */
    private static final String[] ROMAN_NUMERALS = {"I", "II", "III", "IV", "V", "VI"};

    /** 原料 / 产物 / 箭头所在行。 */
    private static final int MAIN_Y = 91;
    private static final int INPUT_X = 27;
    private static final int OUTPUT_X = 132;
    /** junk（「?」）槽相对产物槽的 x 偏移（与 Create Fly 的 127→146 一致）。 */
    private static final int JUNK_DX = 19;
    /** 非确定性（{@code chance < 1}）时原料 / 产物 / 箭头整体左移，与 Create Fly 一致。 */
    private static final int RANDOM_OFFSET = -7;

    /** 长箭头与圈数徽标（画之前统一 {@code translate(0, 15)}）。 */
    private static final int ARROW_X = 52;
    private static final int ARROW_Y = 79;
    private static final int BAND_Y = 75;
    private static final int LOOP_ICON_X = 50;
    private static final int LOOP_TEXT_X = 66;
    private static final int BAND_SHIFT_Y = 15;

    /** 步骤列的悬停纵向范围。 */
    private static final int STEP_HIT_Y0 = 5;
    private static final int STEP_HIT_Y1 = 88;
    /** 圈数徽标的悬停范围。 */
    private static final int REPEAT_HIT_X0 = 55;
    private static final int REPEAT_HIT_W = 65;
    private static final int REPEAT_HIT_Y0 = 92;
    private static final int REPEAT_HIT_Y1 = 116;

    /** {@code +N} 的位置与悬停范围。 */
    private static final int MORE_X = 162;
    private static final int MORE_Y = 2;
    private static final int MORE_HIT_X0 = 158;
    private static final int MORE_HIT_X1 = 180;
    private static final int MORE_HIT_Y0 = 0;
    private static final int MORE_HIT_Y1 = 14;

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
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<HandMadeSequencedAssemblyRecipe> holder,
                          IFocusGroup focuses) {
        HandMadeSequencedAssemblyRecipe recipe = holder.value();
        ProcessingOutput result = recipe.result();
        boolean deterministic = result.chance() >= 1F;
        int xOffset = deterministic ? 0 : RANDOM_OFFSET;

        // 起始原料
        builder.addInputSlot(INPUT_X + xOffset, MAIN_Y)
                .setBackground(SLOT, -1, -1)
                .add(recipe.ingredient());

        // 步骤列（居中，25px + 3px 间隙）
        int steps = Math.min(recipe.safeStepCount(), MAX_STEPS);
        int startX = stepStartX(steps);
        for (int i = 0; i < steps; i++) {
            int x = startX + i * (STEP_WIDTH + MARGIN);
            Recipe<?> step = recipe.sequence().get(i);
            if (step instanceof HandMadeBellowsRecipe bellows) {
                BellowsAssemblySubCategory.addStep(builder, bellows, x);
            } else {
                HandMadeAssemblySubCategory.addStep(builder, step, x);
            }
        }

        // 产物（26.x：单产物 + chance；概率 < 1 时旁边画 junk「?」槽）
        addChanceSlot(builder, OUTPUT_X + xOffset, MAIN_Y, result);
        if (!deterministic) {
            addJunkSlot(builder, OUTPUT_X + JUNK_DX + xOffset, MAIN_Y)
                    .addRichTooltipCallback(new JunkChanceTooltip(1f - result.chance()));
        }
    }

    /** 步骤列居中：按步数算整块宽度，再在 {@link #WIDTH} 里居中（与上游一致）。 */
    private static int stepStartX(int steps) {
        if (steps <= 0) {
            return WIDTH / 2;
        }
        int blockWidth = steps * STEP_WIDTH + (steps - 1) * MARGIN;
        return (WIDTH - blockWidth) / 2;
    }

    @Override
    public void draw(RecipeHolder<HandMadeSequencedAssemblyRecipe> holder, IRecipeSlotsView slotsView,
                     GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        HandMadeSequencedAssemblyRecipe recipe = holder.value();
        var font = Minecraft.getInstance().font;
        boolean deterministic = recipe.result().chance() >= 1F;
        int xOffset = deterministic ? 0 : RANDOM_OFFSET;
        int seqSize = recipe.safeStepCount();
        if (seqSize == 0) {
            // 空序列的配方在加载期已被丢弃；这里再守一道，避免坏数据包直连查看器时取下标越界。
            return;
        }
        int steps = Math.min(seqSize, MAX_STEPS);

        Matrix3x2fStack pose = graphics.pose();

        // ---- 箭头带：长箭头 + 圈数徽标（整体下移 15px，与上游一致）----
        pose.pushMatrix();
        pose.translate(0, BAND_SHIFT_Y);
        AllGuiTextures.JEI_LONG_ARROW.render(graphics, ARROW_X + xOffset, ARROW_Y);
        if (recipe.loops() > 1) {
            pose.pushMatrix();
            pose.translate(15, 9);
            AllIcons.I_SEQ_REPEAT.render(graphics, LOOP_ICON_X + xOffset, BAND_Y);
            graphics.text(font, Component.literal("x" + recipe.loops()),
                    LOOP_TEXT_X + xOffset, BAND_Y + 5, 0x888888, false);
            pose.popMatrix();
        }
        pose.popMatrix();

        // ---- 步骤列：罗马数字 + 连接箭头/工具图标 + 风箱图标 ----
        int startX = stepStartX(steps);
        pose.pushMatrix();
        pose.translate(startX, 0);
        for (int i = 0; i < steps; i++) {
            String numeral = ROMAN_NUMERALS[i];
            graphics.text(font, numeral, (STEP_WIDTH - font.width(numeral)) / 2, 2, 0x888888, false);
            Recipe<?> step = recipe.sequence().get(i);
            if (step instanceof HandMadeBellowsRecipe) {
                BellowsAssemblySubCategory.draw(graphics, 0);
            } else {
                HandMadeAssemblySubCategory.draw(graphics, step, 0);
            }
            pose.translate(STEP_WIDTH + MARGIN, 0);
        }
        pose.popMatrix();

        // ---- 步骤多于上限：右上角 +N ----
        if (seqSize > MAX_STEPS) {
            graphics.text(font, Component.literal("+" + (seqSize - MAX_STEPS)),
                    MORE_X, MORE_Y, 0x888888, false);
        }
    }

    /**
     * 悬停提示：{@code +N}（被折叠的步骤）、圈数徽标（{@code xN}）、以及<b>步骤列</b>
     * （第几步、怎么加工、这一步的副产物）。
     */
    @Override
    public void getTooltip(ITooltipBuilder tooltip, RecipeHolder<HandMadeSequencedAssemblyRecipe> holder,
                           IRecipeSlotsView slotsView, double mouseX, double mouseY) {
        HandMadeSequencedAssemblyRecipe recipe = holder.value();
        int seqSize = recipe.safeStepCount();
        if (seqSize == 0) {
            return;
        }

        // ①「+N」：把被折叠掉的步骤逐条列出来
        if (seqSize > MAX_STEPS
                && mouseX >= MORE_HIT_X0 && mouseX <= MORE_HIT_X1
                && mouseY >= MORE_HIT_Y0 && mouseY <= MORE_HIT_Y1) {
            tooltip.add(Component.translatable("create_hand_made.recipe.assembly.more_steps",
                            seqSize - MAX_STEPS)
                    .withStyle(ChatFormatting.GRAY));
            for (int i = MAX_STEPS; i < seqSize; i++) {
                Recipe<?> step = recipe.sequence().get(i);
                tooltip.add(Component.literal("#" + (i + 1) + " ").append(stepDescription(step)));
                addByproductLines(tooltip, step);
            }
            return;
        }

        // ② 圈数徽标
        if (recipe.loops() > 1
                && mouseX >= REPEAT_HIT_X0 && mouseX <= REPEAT_HIT_X0 + REPEAT_HIT_W
                && mouseY >= REPEAT_HIT_Y0 && mouseY <= REPEAT_HIT_Y1) {
            tooltip.add(Component.translatable("create.recipe.assembly.repeat", recipe.loops())
                    .withStyle(ChatFormatting.GRAY));
            return;
        }

        // ③ 步骤列
        if (mouseY >= STEP_HIT_Y0 && mouseY <= STEP_HIT_Y1) {
            int steps = Math.min(seqSize, MAX_STEPS);
            int relativeX = (int) mouseX - stepStartX(steps);
            for (int i = 0; i < steps; i++) {
                if (relativeX >= 0 && relativeX < STEP_WIDTH) {
                    Recipe<?> step = recipe.sequence().get(i);
                    tooltip.add(Component.translatable("create.recipe.assembly.step", i + 1)
                            .withStyle(ChatFormatting.GRAY));
                    tooltip.add(stepDescription(step).copy().withStyle(ChatFormatting.DARK_GREEN));
                    addByproductLines(tooltip, step);
                    return;
                }
                relativeX -= STEP_WIDTH + MARGIN;
            }
        }
    }

    /**
     * 一步的副产物说明：只在这一步有<b>不止一件</b>副产物（{@code results[1..]}）时列出 ——
     * 第一件已经画在该列的副产物槽里，其余在槽外看不到，靠这里补全概率。
     */
    private static void addByproductLines(ITooltipBuilder tooltip, Recipe<?> step) {
        List<ProcessingOutput> byproducts = HandMadeAssembly.stepByproducts(step);
        if (byproducts.size() < 2) {
            return;
        }
        tooltip.add(Component.translatable("create_hand_made.recipe.assembly.byproducts")
                .withStyle(ChatFormatting.GRAY));
        for (ProcessingOutput output : byproducts) {
            tooltip.add(Component.empty()
                    .append(output.create().getHoverName())
                    .append(Component.literal(" " + Math.round(output.chance() * 100f) + "%")
                            .withStyle(ChatFormatting.GOLD)));
        }
    }

    /** 步骤的「怎么加工」描述：风箱用 {@code displayName()}，其余用工具名（含附加物/流体）。 */
    private static Component stepDescription(Recipe<?> step) {
        if (step instanceof HandMadeBellowsRecipe bellows) {
            return Component.translatable("create_hand_made.recipe.assembly.bellows", bellows.displayName());
        }
        HandMadeTool tool = step instanceof HandMadeToolRecipeLike like ? like.getTool() : null;
        return HandMadeAssembly.stepDescription(tool,
                HandMadeAssembly.stepDetail(step, Minecraft.getInstance().level));
    }
}
