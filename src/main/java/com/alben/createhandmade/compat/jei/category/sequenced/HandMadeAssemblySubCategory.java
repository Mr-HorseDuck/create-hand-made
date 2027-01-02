package com.alben.createhandmade.compat.jei.category.sequenced;

import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeAssemblyRecipe;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.compat.jei.category.sequencedAssembly.SequencedAssemblySubCategory;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedRecipe;
import com.simibubi.create.foundation.fluid.FluidIngredient;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.mojang.blaze3d.vertex.PoseStack;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 序列组装 JEI 步骤的「本模组」子类别：一列 = 一步。
 *
 * <p>结构与 Create 的 {@code SequencedAssemblySubCategory.AssemblyDeploying} 完全一致，
 * 只是把「机器动画」换成「工具物品图标」——手搓没有机器可画：</p>
 * <pre>
 *  y=15   [附加物 / 流体槽]      ← setRecipe 里加，落在这一列的正上方
 *  y=34   [↓ 箭头]               ← 2026-08 重做：从「附加槽 → 工具图标」补上连接箭头
 *  y=50   [工具物品]
 *  y=68   [副产物槽]             ← 该步 results 第 2 条起有东西时才画（悬停显示概率）
 * </pre>
 *
 * <p><b>为什么槽位放在子类里而不是类别里</b>：Create 的序列组装类别按子类别的
 * {@link #getWidth()} 累加宽度、居中排布，每列的槽位必须跟着列坐标走（{@code x + 4}）。
 * 放在类别里就得自己重算一遍列坐标，容易和 {@code draw()} 里的位移不同步。</p>
 *
 * <p><b>客户端专用</b>：只在 JEI 建索引与绘制时（客户端）被加载，
 * 由 {@link HandMadeAssemblyRecipe#getJEISubCategory()} 返回的 supplier 构造。</p>
 *
 * <p>★ 移植自 1.21.1 分支（0.8.1-beta）的副产物槽重做；1.20.1 的 {@code PoseStack} 用法与 1.21 一致。</p>
 */
public class HandMadeAssemblySubCategory extends SequencedAssemblySubCategory {

    /** 与 Create 内置子类同宽（25），这样本模组的步骤列和原版序列组装看起来是一套。 */
    private static final int WIDTH = 25;
    /** 槽位/图标相对列左上角的偏移，取自 Create 的 AssemblyDeploying / AssemblySpouting。 */
    private static final int SLOT_DX = 4;
    private static final int SLOT_Y = 15;
    private static final int TOOL_DX = 4;
    private static final int TOOL_Y = 50;
    /** 连接箭头：水平居中（列宽 25 − 箭头宽 18 = 7，取 3），y 与 1.21 分支一致。 */
    private static final int CONNECT_W = 18;
    private static final int CONNECT_Y = 34;
    /** 副产物槽：与附加槽同一水平偏移，落在工具图标下方。 */
    public static final int BYPRODUCT_SLOT_DX = SLOT_DX;
    public static final int BYPRODUCT_SLOT_Y = 68;
    public static final int BYPRODUCT_SLOT_SIZE = 18;

    public HandMadeAssemblySubCategory() {
        super(WIDTH);
    }

    /**
     * 工具图标缓存：{@code draw()} 每帧都画一次图标，工具物品只有那几种，
     * 按物品缓存一份 ItemStack 复用（渲染只读不写）。
     */
    private final Map<Item, ItemStack> toolStacks = new HashMap<>();

    private ItemStack toolStack(Item tool) {
        return toolStacks.computeIfAbsent(tool, ItemStack::new);
    }

    /**
     * 这一步的「额外准备」：第 1 个及之后的物品输入（指杆的手持物等）或流体输入（灌注枪），
     * 以及该步的副产物槽（{@code results} 第 2 条起）。
     *
     * <p>序列组装初始化时第 0 个物品槽已被换成过渡物品，所以物品从下标 1 开始看，
     * 与 {@link HandMadeAssembly#stepDetail(ProcessingRecipe)} 的约定一致。</p>
     */
    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, SequencedRecipe<?> recipe, IFocusGroup focuses, int x) {
        ProcessingRecipe<?> stepRecipe = recipe.getRecipe();
        List<Ingredient> ingredients = stepRecipe.getIngredients();
        for (int i = 1; i < ingredients.size(); i++) {
            builder.addSlot(RecipeIngredientRole.INPUT, x + SLOT_DX, SLOT_Y)
                    .setBackground(CreateRecipeCategory.getRenderedSlot(), -1, -1)
                    .addIngredients(ingredients.get(i));
            // 一步只有一个附加槽位（应用家族最多一个手持物）
            break;
        }

        List<FluidIngredient> fluids = stepRecipe.getFluidIngredients();
        if (ingredients.size() <= 1 && !fluids.isEmpty()) {
            CreateRecipeCategory.addFluidSlot(builder, x + SLOT_DX, SLOT_Y, fluids.get(0));
        }

        addByproductSlot(builder, stepRecipe, x);
    }

    /**
     * 该步的副产物槽（{@code results} 第 2 条起，最多画第一个）。
     *
     * <p>与 1.21 分支同版式：槽位背景用 {@code getRenderedSlot(chance)} 画概率底色，
     * 悬停追加「概率：N%」；没有副产物时不加槽（JEI 不允许全空槽）。</p>
     */
    private void addByproductSlot(IRecipeLayoutBuilder builder, ProcessingRecipe<?> stepRecipe, int x) {
        List<ProcessingOutput> byproducts = HandMadeAssembly.stepByproducts(stepRecipe);
        if (byproducts.isEmpty())
            return;
        ProcessingOutput first = byproducts.get(0);
        if (first.getStack().isEmpty())
            return;
        builder.addSlot(RecipeIngredientRole.OUTPUT, x + BYPRODUCT_SLOT_DX, BYPRODUCT_SLOT_Y)
                .setBackground(CreateRecipeCategory.getRenderedSlot(first.getChance()), -1, -1)
                .addItemStack(first.getStack())
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(
                        Component.translatable("create_hand_made.recipe.assembly.chance",
                                        Math.round(first.getChance() * 100f))
                                .withStyle(ChatFormatting.GOLD)));
        // 第 2 个及之后的副产物没有槽位可画（列宽只放得下一个）：注册成隐藏产物，
        // 让 JEI 的「用途查询」照样能反查到这一步（审计 P3 #37）
        for (int i = 1; i < byproducts.size(); i++) {
            ItemStack extra = byproducts.get(i).getStack();
            if (!extra.isEmpty()) {
                builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStack(extra);
            }
        }
    }

    @Override
    public void draw(SequencedRecipe<?> recipe, GuiGraphics graphics, double mouseX, double mouseY, int index) {
        if (!(recipe.getAsAssemblyRecipe() instanceof HandMadeAssemblyRecipe handmade)) {
            return;
        }
        Item toolItem = HandMadeAssembly.toolItem(handmade.getTool());
        if (toolItem == null) {
            return;
        }
        // 附加槽 → 工具图标之间的连接箭头（1.21 分支 0.8.1-beta 版式）
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, (WIDTH - CONNECT_W) / 2, CONNECT_Y);

        PoseStack pose = graphics.pose();
        pose.pushPose();
        // 调用方已经把 pose 平移到本列左缘；这里只补列内偏移
        pose.translate(TOOL_DX, TOOL_Y, 0);
        graphics.renderItem(toolStack(toolItem), 0, 0);
        pose.popPose();
    }
}
