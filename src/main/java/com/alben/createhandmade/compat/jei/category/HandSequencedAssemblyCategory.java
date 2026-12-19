package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.JeiRecipeSource;
import com.alben.createhandmade.compat.jei.ModJeiTypes;
import com.alben.createhandmade.recipe.HandMadeApplicationRecipe;
import com.alben.createhandmade.recipe.HandMadeAssembly;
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
 * 手工组装（{@code create_hand_made:hand_sequenced_assembly}）的 JEI 类别，177×92。
 *
 * <p><b>布局</b>（照抄上游 1.21 的 {@code HandSequencedAssemblyCategory}，把 1.21 的
 * {@code results} 列表换成 26.x 的单 {@code result} 槽 + 可选 junk 槽）：</p>
 * <pre>
 *  y=14  [附加物/流体] [附加物/流体] …                          [+N]
 *  y=40  [起始原料] [工具1] [工具2] [工具3] …            [产物]
 *                                                        [junk]
 *  y=64            ─────────── 长箭头 ───────────
 *  y=74                     ↻ x3（圈数，箭头下方居中）
 * </pre>
 *
 * <p><b>步骤块整体居中</b>：把「起始原料槽右缘 ~ 产物槽左缘」当作可用区间，按步数算出
 * 整块宽度再居中；最多画 {@link #MAX_STEPS} 步，更多的在右上角显示 {@code +N}，
 * 悬停可看被折叠步骤的工具与附加物/流体。</p>
 *
 * <p><b>与上游的差异</b>：26.1 Create Fly 没有 {@code SequencedRecipe} 包装，步骤就是普通
 * {@link Recipe}；工具归属来自 {@link HandMadeToolRecipeLike#getTool()}。产物概率在 26.x
 * 是单个 {@link ProcessingOutput} 的 {@code chance}（junk 概率 = 1 − chance），而不再是上游
 * 的权重池，所以不再做归一化。</p>
 */
public class HandSequencedAssemblyCategory
        extends CreateCategory<RecipeHolder<HandMadeSequencedAssemblyRecipe>> {

    private static final String TITLE_KEY = "jei.create_hand_made.hand_sequenced_assembly";

    /** 一行最多画几步（再多的部分在右上角显示 {@code +N}）。 */
    private static final int MAX_STEPS = 6;
    /** 列间距：18（槽宽）+ 1 间隙。 */
    private static final int STEP_DX = 19;
    /** 槽尺寸（像素）；与 CreateCategory 的静态 SLOT（槽底图）同名，故用此名避免遮蔽。 */
    private static final int SLOT_SIZE = 18;

    /** 步骤附加物 / 流体所在横带。 */
    private static final int EXTRA_Y = 14;
    /** {@code +N} 文字的位置与鼠标热区（躲开第二个产物槽）。 */
    private static final int MORE_TEXT_Y = 4;
    private static final int MORE_HIT_Y0 = 0;
    private static final int MORE_HIT_Y1 = 20;
    /** 起始原料、工具、产物所在横带。 */
    private static final int MAIN_Y = 40;
    /** 长箭头。 */
    private static final int ARROW_X = 52;
    private static final int ARROW_Y = 64;
    /** 圈数图标 + 文字（箭头下方居中）。 */
    private static final int LOOP_Y = 74;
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
        return 92;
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

    /** 一步：下带工具图标（{@code RENDER_ONLY}，带 tooltip），上带附加物或流体。 */
    private static void addStep(IRecipeLayoutBuilder builder, Recipe<?> step, int x) {
        if (step instanceof HandMadeToolRecipeLike like) {
            Item tool = HandMadeAssembly.toolItem(like.getTool());
            if (tool != null) {
                builder.addSlot(RecipeIngredientRole.RENDER_ONLY, x, MAIN_Y)
                        .setBackground(SLOT, -1, -1)
                        .add(new ItemStack(tool));
            }
        }

        // 一步只有一个附加槽位：应用家族的手持物 / 注液家族的流体。
        if (step instanceof HandMadeApplicationRecipe application) {
            builder.addInputSlot(x, EXTRA_Y)
                    .setBackground(SLOT, -1, -1)
                    .add(application.ingredient());
        } else if (step instanceof HandMadeFillingRecipe filling) {
            addFluidSlot(builder, x, EXTRA_Y, filling.fluidIngredient());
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

        // 圈数：Create 的「序列循环」图标 + xN，整组在箭头下方居中
        if (recipe.loops() > 1) {
            Component loops = Component.literal("x" + recipe.loops());
            int textW = font.width(loops);
            int groupW = LOOP_ICON + 2 + textW;
            int groupX = ARROW_X + 30 - groupW / 2;
            AllIcons.I_SEQ_REPEAT.render(graphics, groupX, LOOP_Y - 2);
            graphics.text(font, loops, groupX + LOOP_ICON + 2, LOOP_Y + 3, 0x888888, false);
        }

        // 步骤多于上限：右上角 +N（悬停看剩余步骤，见 getTooltip）
        if (seqSize > MAX_STEPS) {
            graphics.text(font, Component.literal("+" + (seqSize - MAX_STEPS)),
                    OUTPUT_X + 6, MORE_TEXT_Y, 0x888888, false);
        }
    }

    /**
     * {@code +N} 的 tooltip：把被折叠掉的步骤逐条列出来，避免「看不到 = 不知道」。
     * 这些步骤仍然参与游戏内的推进，只是 JEI 一行放不下。
     */
    @Override
    public void getTooltip(ITooltipBuilder tooltip, RecipeHolder<HandMadeSequencedAssemblyRecipe> holder,
                           IRecipeSlotsView slotsView, double mouseX, double mouseY) {
        HandMadeSequencedAssemblyRecipe recipe = holder.value();
        int seqSize = recipe.baseStepCount();
        if (seqSize <= MAX_STEPS) {
            return;
        }
        if (mouseX < OUTPUT_X - 2 || mouseX > OUTPUT_X + 20 || mouseY < MORE_HIT_Y0 || mouseY > MORE_HIT_Y1) {
            return;
        }

        tooltip.add(Component.translatable("create_hand_made.recipe.assembly.more_steps",
                        seqSize - MAX_STEPS)
                .withStyle(ChatFormatting.GRAY));
        for (int i = MAX_STEPS; i < seqSize; i++) {
            Recipe<?> step = recipe.sequence().get(i);
            Component line = Component.literal("#" + (i + 1) + " ").append(stepName(step));
            Component detail = HandMadeAssembly.stepDetail(step, Minecraft.getInstance().level);
            if (detail != null) {
                line = line.copy()
                        .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(detail);
            }
            tooltip.add(line);
        }
    }

    /** 折叠步骤的工具名（非本模组步骤则退回配方类名）。 */
    private static Component stepName(Recipe<?> step) {
        if (step instanceof HandMadeToolRecipeLike like) {
            return Component.translatable(HandMadeAssembly.toolItemKey(like.getTool()));
        }
        return Component.literal(step.getClass().getSimpleName());
    }
}
