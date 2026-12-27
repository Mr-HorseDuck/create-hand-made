package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.category.animations.AnimatedHandTool;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.content.kinetics.crusher.AbstractCrushingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.gui.GuiGraphics;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/**
 * ★ 泛型用 AbstractCrushingRecipe（CrushingRecipe / MillingRecipe /
 *   HandMadeRecipes.Crushing 的公共父类）。
 */
@ParametersAreNonnullByDefault
public class CrusherMortarCrushingCategory extends CreateRecipeCategory<AbstractCrushingRecipe> {

    /** 第一行产物槽的 y（背景 177×70；产物按行往上排，见 {@link OutputSlotLimit}）。 */
    private static final int OUTPUT_Y = 37;

    public CrusherMortarCrushingCategory(Info<AbstractCrushingRecipe> info) {
        super(info);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AbstractCrushingRecipe recipe, IFocusGroup focuses) {
        var ingredients = recipe.getIngredients();
        if (!ingredients.isEmpty() && !ingredients.get(0).isEmpty()) {
            builder
                    .addSlot(RecipeIngredientRole.INPUT, 27, 37)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addIngredients(ingredients.get(0));
        }

        List<ProcessingOutput> results = recipe.getRollableResults();
        boolean single = results.size() == 1;
        // 上限：产物按 (i/2)*-19 往上排，超过画布的行不画（否则顶出背景外）
        int visible = Math.min(results.size(),
                OutputSlotLimit.visibleSlots(OUTPUT_Y, getBackground().getHeight()));
        for (int i = 0; i < visible; i++) {
            ProcessingOutput output = results.get(i);
            int xOffset = i % 2 == 0 ? 0 : 19;
            int yOffset = (i / 2) * -19;
            builder
                    .addSlot(RecipeIngredientRole.OUTPUT,
                            single ? 132 : 126 + xOffset, OUTPUT_Y + yOffset)
                    .setBackground(getRenderedSlot(output), -1, -1)
                    .addItemStack(output.getStack())
                    .addRichTooltipCallback(addStochasticTooltip(output));
        }
        // 画布放不下的产物注册成隐藏产物：看不见，但 JEI 的「用途查询」照样能反查到这条配方
        for (int i = visible; i < results.size(); i++) {
            builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT)
                    .addItemStack(results.get(i).getStack());
        }
    }

    @Override
    public void draw(AbstractCrushingRecipe recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_SHADOW.render(graphics, 61, 29);
        AllGuiTextures.JEI_LONG_ARROW.render(graphics, 52, 40);

        // ★ 纯 Y 轴上下抖动（幅度更大）
        // 碾钵：与研钵同一条"抬起 → 砸下"曲线，杵的幅度更大（粉碎更重）
        AnimatedHandTool.drawMortar(graphics, getBackground().getWidth() / 2f - 16, 8, 0, 2, true);
    }
}