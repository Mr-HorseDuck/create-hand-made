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
 * 碾钵 JEI 类别。
 *
 * <p>泛型用 {@link AbstractCrushingRecipe}（CRUSHING 与 MILLING 的共同父类），
 * 所以本类别同时展示粉碎与研磨两种配方 —— 与游戏内碾钵「先粉碎、后研磨」一致。
 * 类别显示名保持"碾钵粉碎"不变。</p>
 */
@ParametersAreNonnullByDefault
public class CrusherMortarCrushingCategory extends CreateRecipeCategory<AbstractCrushingRecipe> {

    public CrusherMortarCrushingCategory(Info<AbstractCrushingRecipe> info) {
        super(info);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AbstractCrushingRecipe recipe, IFocusGroup focuses) {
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
    public void draw(AbstractCrushingRecipe recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_SHADOW.render(graphics, 61, 29);
        AllGuiTextures.JEI_LONG_ARROW.render(graphics, 52, 40);

        // 碾钵：与研钵同一条"抬起 → 砸下"曲线，杵的幅度更大（粉碎更重）
        AnimatedHandTool.drawMortar(graphics, getBackground().getWidth() / 2f - 16, 8, 0, 2, true);
    }
}