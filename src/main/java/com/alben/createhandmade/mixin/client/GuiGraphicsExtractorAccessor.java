package com.alben.createhandmade.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读取 {@link GuiGraphicsExtractor} 的 {@code guiRenderState}。
 *
 * <p>26.1 的 {@code GuiGraphicsExtractor.guiRenderState} 是 {@code private final}
 * 字段、没有公开 getter（{@code javap -p} 实证）。JEI 类别里想发 Create 的
 * Picture-in-Picture 状态（如 {@code ManualBlockRenderState} 画工作盆）必须拿到
 * {@link GuiRenderState} 再 {@code addPicturesInPictureState(...)}。
 * Create Fly 是靠它自己的 access widener 打开这个字段的，本模组不能依赖别人的 AW，
 * 所以自己开一个 accessor。</p>
 */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsExtractorAccessor {

    @Accessor("guiRenderState")
    GuiRenderState createHandMade$guiRenderState();
}
