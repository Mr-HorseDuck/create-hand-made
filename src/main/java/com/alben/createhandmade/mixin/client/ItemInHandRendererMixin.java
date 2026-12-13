package com.alben.createhandmade.mixin.client;

import com.alben.createhandmade.client.HandRenderHandlers;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第一人称手部渲染的「取消」能力 —— 替代 Forge 的 {@code RenderHandEvent#setCanceled(true)}。
 *
 * <p>原版 {@code renderArmWithItem} 就是那一只手真正的绘制入口；在 HEAD cancel，
 * 效果与 Forge 事件取消完全一致（整只手连同物品都不画）。判定逻辑仍在
 * {@link HandRenderHandlers} 里，这里只做转发，方便与旧代码对照。</p>
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void chm$cancelHandRender(AbstractClientPlayer player,
                                      float partialTicks,
                                      float pitch,
                                      InteractionHand hand,
                                      float swingProgress,
                                      ItemStack stack,
                                      float equippedProgress,
                                      PoseStack poseStack,
                                      MultiBufferSource buffer,
                                      int packedLight,
                                      CallbackInfo ci) {
        if (HandRenderHandlers.shouldCancelHandRender(player, hand)) {
            ci.cancel();
        }
    }
}
