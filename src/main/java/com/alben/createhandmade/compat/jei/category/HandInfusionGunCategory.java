package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.category.animations.AnimatedHandTool;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.gui.GuiGraphics;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

@ParametersAreNonnullByDefault
public class HandInfusionGunCategory extends CreateRecipeCategory<FillingRecipe> {

    public HandInfusionGunCategory(Info<FillingRecipe> info) {
        super(info);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, FillingRecipe recipe, IFocusGroup focuses) {
        var ingredients = recipe.getIngredients();
        if (!ingredients.isEmpty() && !ingredients.get(0).isEmpty()) {
            builder
                    .addSlot(RecipeIngredientRole.INPUT, 27, 51)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addIngredients(ingredients.get(0));
        }

        addFluidSlot(builder, 27, 32, recipe.getRequiredFluid());

        // ★ L3 Filling 最多 4 个产物、游戏侧 rollResults() 全量结算：每个产物都要摆槽并带概率说明，
        //   以前只画 getResultItem（第 1 个），其余在 JEI 里完全丢失（审计 P2 #15）。
        //   版式照 HandPressDepotCategory：单产物居中，多产物两列往上排；画布放不下的注册为隐藏产物。
        List<ProcessingOutput> results = recipe.getRollableResults();
        boolean single = results.size() == 1;
        int visible = Math.min(results.size(),
                OutputSlotLimit.visibleSlots(51, getBackground().getHeight()));
        for (int i = 0; i < visible; i++) {
            ProcessingOutput output = results.get(i);
            int xOffset = i % 2 == 0 ? 0 : 19;
            int yOffset = (i / 2) * -19;
            builder
                    .addSlot(RecipeIngredientRole.OUTPUT,
                            single ? 132 : 126 + xOffset, 51 + yOffset)
                    .setBackground(getRenderedSlot(output), -1, -1)
                    .addItemStack(output.getStack())
                    .addRichTooltipCallback(addStochasticTooltip(output));
        }
        for (int i = visible; i < results.size(); i++) {
            builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT)
                    .addItemStack(results.get(i).getStack());
        }
    }

    @Override
    public void draw(FillingRecipe recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_SHADOW.render(graphics, 62, 57);
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, 126, 29);

        // 灌注枪：与风箱同一套"上下轻浮"的动作
        // 图标上移，下面给置物台让位（灌注枪是对置物台 / 传送带上的物品动手）
        AnimatedHandTool.drawDepot(graphics, getBackground().getWidth() / 2f - 13, 22, 100);
        AnimatedHandTool.drawInfusionGun(graphics, getBackground().getWidth() / 2f - 13, 10, 0, 2);
    }
}
