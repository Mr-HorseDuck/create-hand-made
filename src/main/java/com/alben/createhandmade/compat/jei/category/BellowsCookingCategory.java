package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.category.animations.AnimatedHandTool;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.function.Supplier;

@ParametersAreNonnullByDefault
public class BellowsCookingCategory extends CreateRecipeCategory<AbstractCookingRecipe> {

    private final Supplier<List<ItemStack>> mediaSupplier;

    public BellowsCookingCategory(Info<AbstractCookingRecipe> info,
                                  Supplier<List<ItemStack>> mediaSupplier) {
        super(info);
        this.mediaSupplier = mediaSupplier;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AbstractCookingRecipe recipe, IFocusGroup focuses) {
        // 输入槽
        List<Ingredient> ingredients = recipe.getIngredients();
        if (!ingredients.isEmpty() && !ingredients.get(0).isEmpty()) {
            builder.addSlot(RecipeIngredientRole.INPUT, 27, 51)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addIngredients(ingredients.get(0));
        }

        // ★ 介质催化剂槽（输入槽上方）
        List<ItemStack> media = mediaSupplier.get();
        if (!media.isEmpty()) {
            builder.addSlot(RecipeIngredientRole.CATALYST, 27, 5)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addItemStacks(media);
        }

        // 输出槽：level 为空时也要摆（烹饪配方的 getResultItem 不读注册表），
        // 以前这里直接 return，导致「进世界前预览」只剩半个页面。
        var level = Minecraft.getInstance().level;
        ItemStack result = recipe.getResultItem(level == null ? null : level.registryAccess());
        if (!result.isEmpty()) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, 132, 51)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addItemStack(result);
        }
    }

    @Override
    public void draw(AbstractCookingRecipe recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_SHADOW.render(graphics, 62, 57);
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, 126, 29);

        // 风箱图标 + 抖动
        // 风箱：压扁 → 鼓起来（曲线见 AnimatedHandTool）
        // 工具图标上移，下面给置物台让位（风箱吹的是置物台 / 传送带上的物品）
        AnimatedHandTool.drawDepot(graphics, getBackground().getWidth() / 2f - 13, 22, 100);
        AnimatedHandTool.drawBellows(graphics, getBackground().getWidth() / 2f - 13, 10, 0, 2);
    }
}