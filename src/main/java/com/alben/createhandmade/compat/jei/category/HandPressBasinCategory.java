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

        // 锤子：绕握把末端抡起空敲。
        // 注意：这里【不】画锤子 —— 锤子走真 3D（AnimatedHandTool#drawPressHammer3DInBasin），
        // 必须排在盆之后，盆的几何才会挡住插进去的部分。平贴图版（drawPressHammerInBasin）
        // 会在 buffer.endBatch() 时关掉深度测试，导致后面画的盆 / 燃烧室按顶点顺序贴上去、
        // 燃烧室盖在工作盆前面 —— 所以盆之前这一处已删除。

        // 工作盆
        // ★ z = 250（原来 100）：
        //   流体包裹（fluidlogistics）的 BasinCategoryMixin 会在 Create 的 BasinCategory#draw 的
        //   TAIL 注入 —— 对「冷却」类配方额外画它自己的变种燃烧室（雪傀儡冷冻器，
        //   AnimatedSnowGolemFreezer），而那个类的内部固定 translate(..., z = 200)。
        //   我们继承 BasinCategory 并在开头调用 super.draw(...)，所以它也会被画到我们的
        //   「冲压锤 · 工作盆」页上；z 200 > 100 ⇒ 盖在盆前面。
        //   把盆抬到 250（比变种燃烧室更近）就能压住它。原本的燃烧室（z = 50）与锤子照样跟着抬。
        PoseStack ms = graphics.pose();
        ms.pushPose();
        ms.translate(getBackground().getWidth() / 2f + 3, 34, 250);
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
            // ★ 图层修复：Create 的 AnimatedBlazeBurner#draw 内部固定 translate(..., z = 200)，
            //   而工作盆现在画在 z = 250 ⇒ 燃烧室会盖在工作盆前面（GUI 里 3D 元素的先后由 z 决定，
            //   不是调用顺序，所以调换两段代码的顺序没用）。
            //   这里先把 PoseStack 往屏幕内部推 -150（燃烧室实际落在 z = 50），
            //   它就在工作盆后面、同时仍在 2D 背景（z ≈ 0）之上。
            PoseStack hms = graphics.pose();
            hms.pushPose();
            hms.translate(0f, 0f, -150f);
            heater.withHeat(requiredHeat.visualizeAsBlazeBurner())
                    .draw(graphics, getBackground().getWidth() / 2 + 3, 55);
            hms.popPose();
        }

        // 冲压锤（真 3D）：先画盆、再画锤子 —— 深度测试正常，盆的几何会挡住砸进盆里的那段。
        // 位置：centerY=40 与搅拌杖同高（原来给 30 偏上）；centerX 从 +28 左移到 +12 又回撤
        // 一半步长 → +20（+12 太左）；z = 盆 + 0.5（250.5）略靠前一点点，避开与盆几何共面的深度
        // 冲突（薄片贴图挨着盆面时会出现"阶梯裂纹"）。摆动面垂直地面见
        // AnimatedHandTool#drawPressHammer3DInBasin。
        AnimatedHandTool.drawPressHammer3DInBasin(graphics,
                getBackground().getWidth() / 2f + 20, 40, 250.5f, 32f, 44f);
    }
}