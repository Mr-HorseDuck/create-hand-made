package com.alben.createhandmade.compat.jei.category.sequenced;

import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.alben.createhandmade.registry.ModItems;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.compat.jei.category.sequencedAssembly.JeiSequencedAssemblySubCategory;
import com.simibubi.create.content.processing.sequenced.SequencedRecipe;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.fabricators_of_create.porting_lib.fluids.FluidStack;
import mezz.jei.api.fabric.constants.FabricTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import java.util.List;

/**
 * 序列组装 JEI 步骤的「风箱」子类别：画风箱图标 + 该 {@code fan_type} 的触媒槽。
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
 * <p>★ 移植自 1.21.1 分支（0.7.1-beta）。1.20.1 Fabric 的 JEI 流体类型是
 * {@link FabricTypes#FLUID_STACK}（Fabric 侧不再有 {@code ForgeTypes}）。</p>
 */
public class BellowsAssemblySubCategory extends JeiSequencedAssemblySubCategory {

    /** 与 Create 内置子类别同宽（步骤列宽 25）。 */
    private static final int WIDTH = 25;
    /** 触媒槽位置：与 Create 的注液 / 部署子类别的槽对齐。 */
    private static final int SLOT_DX = 4;
    private static final int SLOT_Y = 15;
    private static final int TOOL_DX = 4;
    private static final int TOOL_Y = 50;

    public BellowsAssemblySubCategory() {
        super(WIDTH);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, SequencedRecipe<?> recipe, IFocusGroup focuses, int x) {
        if (!(recipe.getAsAssemblyRecipe() instanceof HandMadeRecipes.Bellows bellows)) {
            return;
        }

        List<ItemStack> media = BellowsMediaRegistry.mediaFor(bellows.getFanType());
        List<Fluid> fluids = BellowsMediaRegistry.fluidsFor(bellows.getFanType());
        if (media.isEmpty() && fluids.isEmpty()) {
            // 该类型没有登记任何触媒（或 fan_type 缺失）：不放空槽，JEI 会为全空槽报错
            return;
        }

        var slot = builder.addSlot(RecipeIngredientRole.CATALYST, x + SLOT_DX, SLOT_Y)
                .setBackground(CreateRecipeCategory.getRenderedSlot(), -1, -1);
        if (!media.isEmpty()) {
            slot.addItemStacks(media);
        }
        for (Fluid fluid : fluids) {
            // PORT NOTE: Forge 的 BUCKET_VOLUME（1000 mB）在 Fabric 侧对应 FluidConstants.BUCKET（81000 droplet）。
            slot.addIngredient(FabricTypes.FLUID_STACK,
                    CreateRecipeCategory.toJei(new FluidStack(fluid, FluidConstants.BUCKET)));
        }
    }

    @Override
    public void draw(SequencedRecipe<?> recipe, GuiGraphics graphics, double mouseX, double mouseY, int index) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        // 与手搓工具子类别（HandMadeAssemblySubCategory）保持同一水平带与缩放
        pose.translate(TOOL_DX, TOOL_Y, 0);
        graphics.renderItem(new ItemStack(ModItems.BELLOWS.get()), 0, 0);
        pose.popPose();
    }
}