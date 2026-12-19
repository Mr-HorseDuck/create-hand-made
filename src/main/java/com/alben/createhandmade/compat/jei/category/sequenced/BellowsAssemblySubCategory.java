package com.alben.createhandmade.compat.jei.category.sequenced;

import java.util.List;

import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.item.ModItems;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeBellowsRecipe;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.compat.jei.category.sequencedAssembly.SequencedAssemblySubCategory;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.sequenced.SequencedRecipe;
import com.simibubi.create.foundation.gui.AllGuiTextures;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

/**
 * 序列组装 JEI 步骤的「风箱」子类别：画风箱图标 + 该 {@code fan_type} 的触媒槽。
 *
 * <h2>谁在用</h2>
 * <p>只有 <b>Create 自己的序列组装类别</b>（{@code SequencedAssemblyCategory}）会调用它，
 * 而且按<b>配方类型</b>缓存实例（{@code :101}）—— 所以同一个实例会服务所有风箱步骤，
 * 介质必须每次从 {@code recipe.getFanTypeId()} 现查，不能构造时缓存。</p>
 *
 * <p>本模组自己的流水线类别（{@code HandSequencedAssemblyCategory}）不走子类别、自己排版，
 * 那里有同等的一份渲染（同样复用 {@link BellowsMediaRegistry#mediaFor} /
 * {@link BellowsMediaRegistry#fluidsFor}）。这条路径存在的意义是：作者完全可以把
 * {@code create_hand_made:bellows_recipe} 步骤塞进原版 {@code create:sequenced_assembly}
 * （{@code SequencedRecipe.CODEC} 只要求 {@code ProcessingRecipe + IAssemblyRecipe}），
 * 那时是 Create 的类别在画这一步。</p>
 *
 * <h2>为什么触媒用 CATALYST</h2>
 * <p>与 {@code BellowsExclusiveCategory} 一致：副手介质<b>不消耗</b>，属于"工具/条件"而不是
 * "原料"，用 {@link RecipeIngredientRole#CATALYST} 表达；同时也避免玩家误以为吹一次要吃掉一个。</p>
 */
public class BellowsAssemblySubCategory extends SequencedAssemblySubCategory {

    /** 与 Create 内置子类别同宽（步骤列宽 25）。 */
    private static final int WIDTH = 25;
    /** 触媒槽位置：与 Create 的注液（{@code AssemblySpouting}）/部署子类别的槽对齐。 */
    private static final int SLOT_X = 4;
    private static final int SLOT_Y = 15;
    /** 竖向连接箭头：Create 的 JEI_DOWN_ARROW（18×14），夹在触媒槽和风箱图标之间。 */
    private static final int CONNECT_W = 18;
    private static final int CONNECT_Y = 34;

    public BellowsAssemblySubCategory() {
        super(WIDTH);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, SequencedRecipe<?> recipe, IFocusGroup focuses, int x) {
        if (!(recipe.getRecipe() instanceof HandMadeBellowsRecipe bellows)) {
            return;
        }

        List<ItemStack> media = BellowsMediaRegistry.mediaFor(bellows.getFanTypeId());
        List<Fluid> fluids = BellowsMediaRegistry.fluidsFor(bellows.getFanTypeId());
        if (!media.isEmpty() || !fluids.isEmpty()) {
            var slot = builder.addSlot(RecipeIngredientRole.CATALYST, x + SLOT_X, SLOT_Y)
                    .setBackground(CreateRecipeCategory.getRenderedSlot(), -1, -1);
            if (!media.isEmpty()) {
                slot.addItemStacks(media);
            }
            for (Fluid fluid : fluids) {
                slot.addIngredient(NeoForgeTypes.FLUID_STACK, new FluidStack(fluid, FluidType.BUCKET_VOLUME));
            }
        }
        // 该类型没有登记任何触媒（或 fan_type 缺失）时不放空槽 —— JEI 会为全空槽报错。
        // 但**副产物槽照旧**（它跟触媒无关）。

        addByproductSlot(builder, recipe, x);
    }

    /**
     * 与工具列（{@code HandMadeAssemblySubCategory}）同一套规则：
     * 有副产物就画<b>第一个</b>；多于 1 种时多余的改为列内热区显示。
     */
    private void addByproductSlot(IRecipeLayoutBuilder builder, SequencedRecipe<?> recipe, int x) {
        List<ProcessingOutput> byproducts = HandMadeAssembly.stepByproducts(recipe.getRecipe());
        if (byproducts.isEmpty()) {
            return;
        }
        ProcessingOutput first = byproducts.get(0);
        if (first.getStack().isEmpty()) {
            return;
        }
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
        // ★ 竖向连接箭头：把上方的触媒槽和下方的风箱图标连起来。
        //   与手搓工具列（HandMadeAssemblySubCategory）同一位置、同一素材，
        //   两列混排时看起来是一套。
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, (WIDTH - CONNECT_W) / 2, CONNECT_Y);

        var pose = graphics.pose();
        pose.pushPose();
        // 与手搓工具子类别（HandMadeAssemblySubCategory）保持同一水平带与缩放
        pose.translate(4, 50, 0);
        graphics.renderItem(new ItemStack(ModItems.BELLOWS.get()), 0, 0);
        pose.popPose();
    }
}
