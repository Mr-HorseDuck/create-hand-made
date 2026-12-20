package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.category.animations.AnimatedHandTool;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.utility.CreateLang;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

@SuppressWarnings("removal")
@ParametersAreNonnullByDefault
public class PointerApplicationCategory extends CreateRecipeCategory<ItemApplicationRecipe> {

    public PointerApplicationCategory(Info<ItemApplicationRecipe> info) {
        super(info);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ItemApplicationRecipe recipe, IFocusGroup focuses) {
        // ★ 用 Deploying 的布局（27,51），因为两种配方都要能显示
        builder.addSlot(RecipeIngredientRole.INPUT, 27, 51)
                .setBackground(getRenderedSlot(), -1, -1)
                .addIngredients(recipe.getProcessedItem());

        // ★ 保留"工具不消耗"的提示（用 @SuppressWarnings 掉弃用警告）
        // ⚠ 有的 Item Application 配方**没有工具**（KubeJS / 别的模组直接生成的），
        //   此时 Create 的 getRequiredHeldItem() 会抛 IllegalStateException。
        //   以前这个异常会一路冒到 JEI 的注册流程里，把后面注册的类别一起带崩；
        //   这里先探一次，没有工具就整格跳过。
        boolean hasTool;
        try {
            recipe.getRequiredHeldItem();
            hasTool = true;
        } catch (RuntimeException e) {
            hasTool = false;
        }
        if (hasTool) {
            var handItemSlot = builder.addSlot(RecipeIngredientRole.INPUT, 51, 5)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addIngredients(recipe.getRequiredHeldItem());

            if (recipe.shouldKeepHeldItem()) {
                handItemSlot.addTooltipCallback((view, tooltip) ->
                        tooltip.add(1, CreateLang.translateDirect("recipe.deploying.not_consumed")
                                .withStyle(ChatFormatting.GOLD)));
            }
        }

        List<ProcessingOutput> results = recipe.getRollableResults();
        boolean single = results.size() == 1;
        for (int i = 0; i < results.size(); i++) {
            ProcessingOutput output = results.get(i);
            int xOffset = i % 2 == 0 ? 0 : 19;
            int yOffset = (i / 2) * -19;
            builder.addSlot(RecipeIngredientRole.OUTPUT, single ? 132 : 132 + xOffset, 51 + yOffset)
                    .setBackground(getRenderedSlot(output), -1, -1)
                    .addItemStack(output.getStack())
                    .addRichTooltipCallback(addStochasticTooltip(output));
        }
    }

    @Override
    public void draw(ItemApplicationRecipe recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_SHADOW.render(graphics, 62, 57);
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics,
                126, 29 + (recipe.getRollableResults().size() > 2 ? -19 : 0));

        // 指杆：小幅点动（曲线与支点见 AnimatedHandTool）
        // 图标上移，下面给置物台让位（指杆是对置物台 / 传送带上的物品动手）
        AnimatedHandTool.drawDepot(graphics, getBackground().getWidth() / 2f - 16, 22, 100);
        AnimatedHandTool.drawPointer(graphics, getBackground().getWidth() / 2f - 16, 10, 100, 2);
    }
}