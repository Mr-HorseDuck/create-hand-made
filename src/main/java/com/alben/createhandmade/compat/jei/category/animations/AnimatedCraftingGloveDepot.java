package com.alben.createhandmade.compat.jei.category.animations;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.compat.jei.category.animations.AnimatedKinetics;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 合成手套 JEI 类别里那个「置物台」小图。
 *
 * <p>抄的是 Create 的 {@code AnimatedCrafter}（动力合成器类别里那个带齿轮的合成器小图），
 * 只把方块换成 <b>置物台</b>（{@link AllBlocks#DEPOT}）并去掉齿轮 —— 手套读的是置物台，
 * 不是动力合成器（用户要求："把其显示的动力合成器贴图数量改为置物台贴图和数量"）。</p>
 *
 * <p>构图照旧：阴影 → 倾斜 → 3D 方块（同 {@code AnimatedCrafter} 的 -12.5° / -22.5° 与
 * 缩放 22，这样用户一眼就能认出这是同一套 JEI 画法）。</p>
 *
 * <p>★ 移植自 1.21.1 分支（0.8.1-beta）。1.20.1 的 Create 6.0.8 已经带
 * {@code dev.engine_room.flywheel.lib.transform.TransformStack}，与 1.21 写法一致。</p>
 */
public class AnimatedCraftingGloveDepot extends AnimatedKinetics {

    @Override
    public void draw(GuiGraphics graphics, int xOffset, int yOffset) {
        PoseStack matrixStack = graphics.pose();
        matrixStack.pushPose();
        matrixStack.translate(xOffset, yOffset, 0);
        AllGuiTextures.JEI_SHADOW.render(graphics, -16, 13);

        matrixStack.translate(3, 16, 0);
        TransformStack.of(matrixStack)
                .rotateXDegrees(-12.5f)
                .rotateYDegrees(-22.5f);
        int scale = 22;

        blockElement(AllBlocks.DEPOT.getDefaultState())
                .rotateBlock(0, 180, 0)
                .scale(scale)
                .render(graphics);

        matrixStack.popPose();
    }
}
