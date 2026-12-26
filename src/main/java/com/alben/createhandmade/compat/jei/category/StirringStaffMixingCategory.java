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
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
public class StirringStaffMixingCategory extends BasinCategory {

    private final AnimatedBlazeBurner heater = new AnimatedBlazeBurner();
    private final MixingType type;

    public enum MixingType {
        MIXING, AUTO_SHAPELESS, AUTO_BREWING
    }

    // ================= 静态工厂 =================

    public static StirringStaffMixingCategory standard(Info<BasinRecipe> info) {
        return new StirringStaffMixingCategory(info, MixingType.MIXING);
    }

    public static StirringStaffMixingCategory autoShapeless(Info<BasinRecipe> info) {
        return new StirringStaffMixingCategory(info, MixingType.AUTO_SHAPELESS);
    }

    public static StirringStaffMixingCategory autoBrewing(Info<BasinRecipe> info) {
        return new StirringStaffMixingCategory(info, MixingType.AUTO_BREWING);
    }

    // ================= 构造 =================

    protected StirringStaffMixingCategory(Info<BasinRecipe> info, MixingType type) {
        // AUTO_SHAPELESS 不显示加热条（跟 Create 一致），其他两类显示
        super(info, type != MixingType.AUTO_SHAPELESS);
        this.type = type;
    }

    // setRecipe 不重写——AUTO_SHAPELESS / AUTO_BREWING 走 BasinCategory 通用布局

    // ================= draw =================

    @Override
    public void draw(BasinRecipe recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        // 三类都走 BasinCategory 通用绘制
        super.draw(recipe, slotsView, graphics, mouseX, mouseY);

        // 工作盆
        // ★ z = 250（原来 100）：流体包裹的 BasinCategoryMixin 在 Create 的 BasinCategory#draw
        //   TAIL 注入，对冷却类配方额外画它的变种燃烧室（雪傀儡冷冻器，内部固定 z = 200）。
        //   我们继承 BasinCategory 并调 super.draw(...) ⇒ 它也会画到本页，200 > 100 会盖在盆前面。
        //   盆抬到 250（比它「近」）就压住了；原来的燃烧室（50）与搅拌杖跟着抬。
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

        // 烈焰燃烧器
        HeatCondition requiredHeat = recipe.getRequiredHeat();
        if (requiredHeat != HeatCondition.NONE) {
            // ★ 图层修复：AnimatedBlazeBurner#draw 内部固定 z = 200，而工作盆现在画在 z = 250
            //   ⇒ 燃烧室会盖住工作盆。先往屏幕内部推 -150（有效 z = 50）即可排到工作盆后面。
            //   （GUI 里 3D 元素的前后由 z 决定，调换调用顺序无效。）
            PoseStack hms = graphics.pose();
            hms.pushPose();
            hms.translate(0f, 0f, -150f);
            heater.withHeat(requiredHeat.visualizeAsBlazeBurner())
                    .draw(graphics, getBackground().getWidth() / 2 + 3, 55);
            hms.popPose();
        }

        // 搅拌杖（真 3D）：先画盆、再画工具 —— 深度测试正常，盆的几何会挡住插进去的部分。
        // (center 是杖的中心；32 ≈ 32 像素长的杖，item 的 FIXED 变换自带 0.5 缩放)
        // z 跟着盆一起抬到 250 + 0.5（原来 100）。
        AnimatedHandTool.drawStirringStaff3DInBasin(graphics,
                getBackground().getWidth() / 2f + 19, 40, 250.5f, 32f);
    }
}