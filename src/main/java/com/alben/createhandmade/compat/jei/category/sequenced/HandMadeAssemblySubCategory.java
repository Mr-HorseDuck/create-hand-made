package com.alben.createhandmade.compat.jei.category.sequenced;

import java.util.List;

import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeAssemblyRecipe;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.compat.jei.category.sequencedAssembly.SequencedAssemblySubCategory;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedRecipe;
import com.simibubi.create.foundation.gui.AllGuiTextures;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/**
 * 序列组装 JEI 步骤的「本模组」子类别：一列 = 一步。
 *
 * <p>结构与 Create 的 {@code SequencedAssemblySubCategory.AssemblyDeploying} 完全一致，
 * 只是把「机器动画」换成「工具物品图标」——手搓没有机器可画：</p>
 * <pre>
 *  y=15   [附加物 / 流体槽]      ← setRecipe 里加，落在这一列的正上方
 *  y=50   [工具物品]
 * </pre>
 *
 * <p><b>为什么槽位放在子类里而不是类别里</b>：Create 的序列组装类别按子类别的
 * {@link #getWidth()} 累加宽度、居中排布，每列的槽位必须跟着列坐标走（{@code x + 4}）。
 * 放在类别里就得自己重算一遍列坐标，容易和 {@code draw()} 里的位移不同步。</p>
 *
 * <p><b>客户端专用</b>：只在 JEI 建索引与绘制时（客户端）被加载。</p>
 */
public class HandMadeAssemblySubCategory extends SequencedAssemblySubCategory {

    /** 与 Create 内置子类同宽（25），这样本模组的步骤列和原版序列组装看起来是一套。 */
    private static final int WIDTH = 25;
    /** 槽位/图标相对列左上角的偏移，取自 Create 的 AssemblyDeploying / AssemblySpouting。 */
    private static final int SLOT_DX = 4;
    private static final int SLOT_Y = 15;
    private static final int TOOL_DX = 4;
    private static final int TOOL_Y = 50;
    /** 竖向连接箭头：Create 的 JEI_DOWN_ARROW 尺寸（18×14），夹在槽位和工具图标之间。 */
    private static final int CONNECT_W = 18;
    private static final int CONNECT_Y = 34;
    /**
     * 副产物槽：工具图标（y=50，16 高 ⇒ 底边 66）正下方那格。
     * 主横带（起始原料/产物）在 y=91，所以 66~91 之间正好塞下一个 18×18 的槽位。
     * 与上面的输入槽同列（{@code SLOT_DX}），竖着对齐成一条线。
     */
    public static final int BYPRODUCT_SLOT_DX = SLOT_DX;
    public static final int BYPRODUCT_SLOT_Y = 68;
    /** 副产物槽的边长（含底纹），给类别的鼠标热区用。 */
    public static final int BYPRODUCT_SLOT_SIZE = 18;

    public HandMadeAssemblySubCategory() {
        super(WIDTH);
    }

    /**
     * 这一步的「额外准备」：第 1 个及之后的物品输入（指杆的手持物等）或流体输入（灌注枪）。
     *
     * <p>序列组装初始化时第 0 个物品槽已被换成过渡物品，所以物品从下标 1 开始看。</p>
     */
    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, SequencedRecipe<?> recipe, IFocusGroup focuses, int x) {
        ProcessingRecipe<?, ?> stepRecipe = recipe.getRecipe();
        List<Ingredient> ingredients = stepRecipe.getIngredients();
        for (int i = 1; i < ingredients.size(); i++) {
            builder.addSlot(RecipeIngredientRole.INPUT, x + SLOT_DX, SLOT_Y)
                    .setBackground(CreateRecipeCategory.getRenderedSlot(), -1, -1)
                    .addIngredients(ingredients.get(i));
            break; // 一步只有一个附加槽位（应用家族最多一个手持物）
        }

        List<SizedFluidIngredient> fluids = stepRecipe.getFluidIngredients();
        if (ingredients.size() <= 1 && !fluids.isEmpty()) {
            CreateRecipeCategory.addFluidSlot(builder, x + SLOT_DX, SLOT_Y, fluids.get(0));
        }

        addByproductSlot(builder, stepRecipe, x);
    }

    /**
     * 这一步的「副产物」槽：工具图标正下方的那个位置（{@code BYPRODUCT_SLOT_Y}）。
     *
     * <p><b>有副产物就画第一个</b>（0 种才不画）。多于 1 种时<b>多余的</b>那几条不画图标，
     * 改为在类别那边的鼠标热区里列出来 —— 见 {@code HandSequencedAssemblyCategory#getTooltipStrings}。
     * 用户原话：「副产物多于一个不显示指的是<b>多余的部分</b>不显示，还是要显示第一个的」。</p>
     *
     * <p>背景用 {@link CreateRecipeCategory#getRenderedSlot(float)} 传概率 ⇒ 概率 &lt; 1 时
     * Create 会自动换成带「机会槽」底纹的那张（与主产物槽同一套语义），
     * 不用自己画半透明。</p>
     */
    private void addByproductSlot(IRecipeLayoutBuilder builder, ProcessingRecipe<?, ?> stepRecipe, int x) {
        List<ProcessingOutput> byproducts = HandMadeAssembly.stepByproducts(stepRecipe);
        if (byproducts.isEmpty()) {
            return;
        }
        ProcessingOutput first = byproducts.get(0);
        if (first.getStack().isEmpty()) {
            return;
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, x + BYPRODUCT_SLOT_DX, BYPRODUCT_SLOT_Y)
                .setBackground(CreateRecipeCategory.getRenderedSlot(first.getChance()), -1, -1)
                .addItemStack(first.getStack())
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(
                        Component.translatable("create_hand_made.recipe.assembly.chance",
                                        Math.round(first.getChance() * 100f))
                                .withStyle(ChatFormatting.GOLD)));
    }

    @Override
    public void draw(SequencedRecipe<?> recipe, GuiGraphics graphics, double mouseX, double mouseY, int index) {
        if (!(recipe.getAsAssemblyRecipe() instanceof HandMadeAssemblyRecipe handmade)) {
            return;
        }
        ItemLike toolItem = HandMadeAssembly.toolItem(handmade.getTool());
        if (toolItem == null) {
            return;
        }

        // ★ 竖向连接箭头：把这一列上方的「附加物/流体槽」和下方的「工具图标」连起来。
        //   没有它，每列看着像两个互不相干的图标（玩家："上下缺联通感"）。
        //   素材用 Create 自己的 JEI_DOWN_ARROW（jei/widgets.png，18×14）——
        //   它在 CrushingCategory / BasinCategory 等原版 JEI 页里就是这个用途（上方输入 ↓ 下方机器）。
        //   槽位 y=15（18 高 ⇒ 底边 33），工具图标 y=50，中间 33~50 刚好夹下 14px。
        //   位置放在工具图标判定**之后**：没有工具图标（toolItem == null）时不画指向空的箭头。
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, (WIDTH - CONNECT_W) / 2, CONNECT_Y);

        var pose = graphics.pose();
        pose.pushPose();
        // 调用方已经把 pose 平移到本列左缘；这里只补列内偏移
        pose.translate(TOOL_DX, TOOL_Y, 0);
        graphics.renderItem(new ItemStack(toolItem), 0, 0);
        pose.popPose();
    }
}
