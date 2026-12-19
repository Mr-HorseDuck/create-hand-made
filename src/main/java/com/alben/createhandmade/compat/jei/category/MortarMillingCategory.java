package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.category.animations.AnimatedHandTool;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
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
public class MortarMillingCategory extends CreateRecipeCategory<MillingRecipe> {

    public MortarMillingCategory(Info<MillingRecipe> info) {
        super(info);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MillingRecipe recipe, IFocusGroup focuses) {
        // 判空：畸形/第三方生成的「空原料」配方会让 get(0) 抛 IndexOutOfBoundsException，
        // 异常冒到 JEI 的 PluginCaller 会被吞掉，把**整份**注册当成插件失败跳过（不只是这一页）。
        if (!recipe.getIngredients().isEmpty()) {
            builder
                    .addSlot(RecipeIngredientRole.INPUT, 27, 37)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addIngredients(recipe.getIngredients().get(0));
        }

        List<ProcessingOutput> results = recipe.getRollableResults();
        boolean single = results.size() == 1;
        int i = 0;
        for (ProcessingOutput output : results) {
            int xOffset = i % 2 == 0 ? 0 : 19;
            int yOffset = (i / 2) * -19;
            builder
                    .addSlot(RecipeIngredientRole.OUTPUT,
                            single ? 132 : 126 + xOffset, 37 + yOffset)
                    .setBackground(getRenderedSlot(output), -1, -1)
                    .addItemStack(output.getStack())
                    .addRichTooltipCallback(addStochasticTooltip(output));
            i++;
        }
    }

    @Override
    public void draw(MillingRecipe recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_SHADOW.render(graphics, 61, 29);
        AllGuiTextures.JEI_LONG_ARROW.render(graphics, 52, 40);

        // 研钵：杵按"抬起 → 砸下"的曲线捣（与手上使用动画同一节奏，见 AnimatedHandTool）
        // 与碾钵类别完全对齐：槽位 y=37、阴影 29、箭头 40、图标 y=8
        AnimatedHandTool.drawMortar(graphics, getBackground().getWidth() / 2f - 16, 8, 0, 2, false);
    }
}