package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.category.animations.AnimatedHandTool;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.gui.GuiGraphics;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
public class HandInfusionGunCategory extends CreateRecipeCategory<FillingRecipe> {

    public HandInfusionGunCategory(Info<FillingRecipe> info) {
        super(info);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, FillingRecipe recipe, IFocusGroup focuses) {
        // ★ 完全照抄 SpoutCategory.setRecipe
        // 判空：畸形/第三方生成的「空原料」配方会让 get(0) 抛 IndexOutOfBoundsException，
        // 异常冒到 JEI 的 PluginCaller 会被吞掉，把**整份**注册当成插件失败跳过（不只是这一页）。
        if (!recipe.getIngredients().isEmpty()) {
            builder
                    .addSlot(RecipeIngredientRole.INPUT, 27, 51)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addIngredients(recipe.getIngredients().get(0));
        }

        addFluidSlot(builder, 27, 32, recipe.getRequiredFluid());

        builder
                .addSlot(RecipeIngredientRole.OUTPUT, 132, 51)
                .setBackground(getRenderedSlot(), -1, -1)
                .addItemStack(getResultItem(recipe));
    }

    @Override
    public void draw(FillingRecipe recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_SHADOW.render(graphics, 62, 57);
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, 126, 29);

        // 灌注枪：与风箱同一套「沿喷嘴轴压扁」的动作（喷嘴朝左上）
        // 图标上移，下面给置物台让位（灌注枪是对置物台 / 传送带上的物品动手）
        AnimatedHandTool.drawDepot(graphics, getBackground().getWidth() / 2f - 13, 22, 100);
        AnimatedHandTool.drawInfusionGun(graphics, getBackground().getWidth() / 2f - 13, 10, 0, 2);
    }
}