package com.alben.createhandmade.compat.jei.category.sequenced;

import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.alben.createhandmade.registry.ModItems;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.compat.jei.category.sequencedAssembly.SequencedAssemblySubCategory;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.sequenced.SequencedRecipe;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.mojang.blaze3d.vertex.PoseStack;
import mezz.jei.api.forge.ForgeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;

import java.util.List;

/**
 * 序列组装 JEI 步骤的「风箱」子类别：画风箱图标 + 该 {@code fan_type} 的触媒槽
 * + 该步的副产物槽。
 *
 * <h2>谁在用</h2>
 * <p>两处：</p>
 * <ol>
 *   <li><b>本模组自己的流水线类别</b>（{@code HandSequencedAssemblyCategory}）—— 它按列
 *       {@code instanceof HandMadeRecipes.Bellows} 选列，风箱步骤就走这个子类别，
 *       与手搓工具列（{@code HandMadeAssemblySubCategory}）同宽 25，混排不会错位；</li>
 *   <li><b>Create 自己的序列组装类别</b>（{@code SequencedAssemblyCategory}）—— 作者可以把
 *       {@code create_hand_made:bellows_recipe} 步骤塞进原版 {@code create:sequenced_assembly}
 *       （{@code SequencedRecipe} 只要求 {@code ProcessingRecipe + IAssemblyRecipe}），
 *       那时由本类的 {@code getJEISubCategory()} 返回本子类别。</li>
 * </ol>
 * <p>它按<b>配方类型</b>缓存实例 —— 所以同一个实例会服务所有风箱步骤，
 * 介质必须每次从 {@code recipe.getFanType()} 现查，不能构造时缓存。</p>
 *
 * <h2>为什么触媒用 CATALYST</h2>
 * <p>与 {@code BellowsExclusiveCategory} 一致：副手介质<b>不消耗</b>，属于"工具/条件"而不是
 * "原料"，用 {@link RecipeIngredientRole#CATALYST} 表达；同时也避免玩家误以为吹一次要吃掉一个。</p>
 *
 * <p>★ 移植自 1.21.1 分支（0.8.1-beta）的副产物槽重做；JEI 的流体类型用 1.20.1 的
 * {@link ForgeTypes}（1.21.1 分支用的是另一套加载器类型）。</p>
 */
public class BellowsAssemblySubCategory extends SequencedAssemblySubCategory {

    /** 与 Create 内置子类别同宽（步骤列宽 25）。 */
    private static final int WIDTH = 25;
    /** 触媒槽位置：与 Create 的注液 / 部署子类别的槽对齐。 */
    private static final int SLOT_DX = 4;
    private static final int SLOT_Y = 15;
    private static final int TOOL_DX = 4;
    private static final int TOOL_Y = 50;
    /** 连接箭头：水平居中（25 − 18 = 7 → 3），y 与 1.21 分支一致。 */
    private static final int CONNECT_W = 18;
    private static final int CONNECT_Y = 34;

    public BellowsAssemblySubCategory() {
        super(WIDTH);
    }

    /** 风箱图标：{@code draw()} 每帧都画，ItemStack 复用一份（渲染只读不写）。 */
    private ItemStack bellowsStack;

    private ItemStack bellowsStack() {
        if (bellowsStack == null) {
            bellowsStack = new ItemStack(ModItems.BELLOWS.get());
        }
        return bellowsStack;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, SequencedRecipe<?> recipe, IFocusGroup focuses, int x) {
        if (!(recipe.getAsAssemblyRecipe() instanceof HandMadeRecipes.Bellows bellows)) {
            return;
        }

        List<ItemStack> media = BellowsMediaRegistry.mediaFor(bellows.getFanType());
        List<Fluid> fluids = BellowsMediaRegistry.fluidsFor(bellows.getFanType());
        if (!media.isEmpty() || !fluids.isEmpty()) {
            var slot = builder.addSlot(RecipeIngredientRole.CATALYST, x + SLOT_DX, SLOT_Y)
                    .setBackground(CreateRecipeCategory.getRenderedSlot(), -1, -1);
            if (!media.isEmpty()) {
                slot.addItemStacks(media);
            }
            for (Fluid fluid : fluids) {
                slot.addIngredient(ForgeTypes.FLUID_STACK, new FluidStack(fluid, FluidType.BUCKET_VOLUME));
            }
        }

        addByproductSlot(builder, recipe, x);
    }

    /**
     * 该步的副产物槽（{@code results} 第 2 条起，最多画第一个）。
     *
     * <p>槽位坐标沿用 {@link HandMadeAssemblySubCategory} 的副产物槽位置，
     * 保证工具列与风箱列上下对齐。</p>
     */
    private void addByproductSlot(IRecipeLayoutBuilder builder, SequencedRecipe<?> recipe, int x) {
        List<ProcessingOutput> byproducts = HandMadeAssembly.stepByproducts(recipe.getRecipe());
        if (byproducts.isEmpty())
            return;
        ProcessingOutput first = byproducts.get(0);
        if (first.getStack().isEmpty())
            return;
        builder.addSlot(RecipeIngredientRole.OUTPUT,
                        x + HandMadeAssemblySubCategory.BYPRODUCT_SLOT_DX,
                        HandMadeAssemblySubCategory.BYPRODUCT_SLOT_Y)
                .setBackground(CreateRecipeCategory.getRenderedSlot(first.getChance()), -1, -1)
                .addItemStack(first.getStack())
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(
                        Component.translatable("create_hand_made.recipe.assembly.chance",
                                        Math.round(first.getChance() * 100f))
                                .withStyle(ChatFormatting.GOLD)));
    }

    @Override
    public void draw(SequencedRecipe<?> recipe, GuiGraphics graphics, double mouseX, double mouseY, int index) {
        // 触媒槽 → 风箱图标之间的连接箭头（1.21 分支 0.8.1-beta 版式）
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, (WIDTH - CONNECT_W) / 2, CONNECT_Y);

        PoseStack pose = graphics.pose();
        pose.pushPose();
        // 与手搓工具子类别（HandMadeAssemblySubCategory）保持同一水平带与缩放
        pose.translate(TOOL_DX, TOOL_Y, 0);
        graphics.renderItem(bellowsStack(), 0, 0);
        pose.popPose();
    }
}
