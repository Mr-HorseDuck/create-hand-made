package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.category.animations.AnimatedHandTool;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.wrapper.RecipeWrapper;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.function.Supplier;

@ParametersAreNonnullByDefault
public class BellowsStandardProcessingCategory extends CreateRecipeCategory<ProcessingRecipe<RecipeWrapper>> {

    /** 第一行产物槽的 y（背景 177×70，产物按行往上排，见 {@link OutputSlotLimit}）。 */
    private static final int OUTPUT_Y = 51;

    private final Supplier<List<ItemStack>> mediaSupplier;

    public BellowsStandardProcessingCategory(Info<ProcessingRecipe<RecipeWrapper>> info,
                                             Supplier<List<ItemStack>> mediaSupplier) {
        super(info);
        this.mediaSupplier = mediaSupplier;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ProcessingRecipe<RecipeWrapper> recipe, IFocusGroup focuses) {
        var ingredients = recipe.getIngredients();
        if (!ingredients.isEmpty() && !ingredients.get(0).isEmpty()) {
            builder.addSlot(RecipeIngredientRole.INPUT, 27, 51)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addIngredients(ingredients.get(0));
        }

        List<ItemStack> media = mediaSupplier.get();
        if (!media.isEmpty()) {
            builder.addSlot(RecipeIngredientRole.CATALYST, 27, 5)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addItemStacks(media);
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
            builder.addSlot(RecipeIngredientRole.OUTPUT,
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
    public void draw(ProcessingRecipe<RecipeWrapper> recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_SHADOW.render(graphics, 62, 57);
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, 126, 29);

        // 风箱：压扁 → 鼓起来（曲线见 AnimatedHandTool）
        AnimatedHandTool.drawDepot(graphics, getBackground().getWidth() / 2f - 13, 22, 100);
        AnimatedHandTool.drawBellows(graphics, getBackground().getWidth() / 2f - 13, 10, 0, 2);
    }
}