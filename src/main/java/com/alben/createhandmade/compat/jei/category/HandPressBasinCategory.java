package com.alben.createhandmade.compat.jei.category;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllBlocks;
import com.alben.createhandmade.compat.jei.category.animations.AnimatedHandTool;
import com.simibubi.create.compat.jei.category.BasinCategory;
import com.simibubi.create.compat.jei.category.animations.AnimatedBlazeBurner;
import com.simibubi.create.compat.jei.category.animations.AnimatedKinetics;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.crafting.Ingredient;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
public class HandPressBasinCategory extends BasinCategory {

    private final AnimatedBlazeBurner heater = new AnimatedBlazeBurner();
    private final PackingType type;

    public enum PackingType {
        COMPACTING, AUTO_SQUARE
    }

    // ================= 静态工厂 =================

    public static HandPressBasinCategory standard(Info<BasinRecipe> info) {
        return new HandPressBasinCategory(info, PackingType.COMPACTING);
    }

    public static HandPressBasinCategory autoSquare(Info<BasinRecipe> info) {
        return new HandPressBasinCategory(info, PackingType.AUTO_SQUARE);
    }

    // ================= 构造 =================

    protected HandPressBasinCategory(Info<BasinRecipe> info, PackingType type) {
        // COMPACTING 需要加热条，AUTO_SQUARE 不需要
        super(info, type == PackingType.COMPACTING);
        this.type = type;
    }

    // ================= setRecipe =================

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, BasinRecipe recipe, IFocusGroup focuses) {
        if (type == PackingType.COMPACTING) {
            // 打包：走 BasinCategory 通用布局（含加热槽）
            super.setRecipe(builder, recipe, focuses);
            return;
        }

        // AUTO_SQUARE：Create 原版 4/9 合 1 布局
        int i = 0;
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        int size = ingredients.size();
        int rows = size == 4 ? 2 : 3;
        while (i < size) {
            Ingredient ingredient = ingredients.get(i);
            builder
                    .addSlot(RecipeIngredientRole.INPUT,
                            (rows == 2 ? 27 : 18) + (i % rows) * 19,
                            51 - (i / rows) * 19)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addIngredients(ingredient);
            i++;
        }

        builder
                .addSlot(RecipeIngredientRole.OUTPUT, 142, 51)
                .setBackground(getRenderedSlot(), -1, -1)
                .addItemStack(getResultItem(recipe));
    }

    // ================= draw =================

    @Override
    public void draw(BasinRecipe recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        if (type == PackingType.COMPACTING) {
            // 打包：走 BasinCategory 通用绘制（阴影 + 箭头 + 加热条）
            super.draw(recipe, slotsView, graphics, mouseX, mouseY);
        } else {
            // AUTO_SQUARE：只有箭头 + 阴影
            AllGuiTextures.JEI_DOWN_ARROW.render(graphics, 136, 32);
            AllGuiTextures.JEI_SHADOW.render(graphics, 81, 68);
        }

        // 锤子：绕握把末端抡起空敲（平贴图版；尺寸 ×0.9）。
        // 画在盆【之前】：物品渲染内部会关掉深度测试，先画它、后画盆，盆才会盖住砸进盆里的那段。
        AnimatedHandTool.drawPressHammerInBasin(graphics, getBackground().getWidth() / 2f + 28, 28, 90, 1.8f, 44f);

        // 工作盆
        PoseStack ms = graphics.pose();
        ms.pushPose();
        ms.translate(getBackground().getWidth() / 2f + 3, 34, 100);
        ms.mulPose(Axis.XP.rotationDegrees(-15.5f));
        ms.mulPose(Axis.YP.rotationDegrees(22.5f));

        GuiGameElement.of(AllBlocks.BASIN.getDefaultState())
                .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
                .atLocal(0, 1.65, 0)
                .scale(23)
                .render(graphics);

        ms.popPose();

        // 烈焰燃烧器（配方需要加热时才画）
        HeatCondition requiredHeat = recipe.getRequiredHeat();
        if (requiredHeat != HeatCondition.NONE) {
            // ★ 图层修复：AnimatedBlazeBurner#draw 内部固定 z = 200，而工作盆画在 z = 100
            //   ⇒ 燃烧室会盖住工作盆。先往屏幕内部推 -150（有效 z = 50）即可排到工作盆后面。
            //   （GUI 里 3D 元素的前后由 z 决定，调换调用顺序无效。）
            PoseStack hms = graphics.pose();
            hms.pushPose();
            hms.translate(0f, 0f, -150f);
            heater.withHeat(requiredHeat.visualizeAsBlazeBurner())
                    .draw(graphics, getBackground().getWidth() / 2 + 3, 55);
            hms.popPose();
        }

    }
}