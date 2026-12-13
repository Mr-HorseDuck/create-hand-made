package com.alben.createhandmade.mixin.client;

import com.alben.createhandmade.client.HandRenderHandlers;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 物品角标装饰的挂载点 —— 替代 Forge 的 {@code IItemDecorator} / {@code RegisterItemDecorationsEvent}。
 *
 * <p><b>为什么是 {@code GuiGraphics} 而不是 {@code ItemRenderer}：</b>1.20.1 里
 * {@code renderGuiItemDecorations} <b>不在</b> {@code net.minecraft.client.renderer.entity.ItemRenderer}
 * 上（全类只有 renderStatic / render / renderModelLists / foil buffer 等），
 * 物品栏、快捷栏、HUD 槽位最终都走 {@code GuiGraphics#renderItemDecorations}。
 * Forge 1.20.1 也是把 {@code IItemDecorator} 的调用点 patch 在这个位置。</p>
 *
 * <p>只挂 5 参重载：原版 4 参重载 {@code renderItemDecorations(Font, ItemStack, int, int)}
 * 内部就是转调这个 5 参版本（传 null 的 count 覆盖文本），所以挂 TAIL 可以覆盖
 * 全部调用路径，且不会画两遍。</p>
 */
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsDecorationsMixin {

    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
            at = @At("TAIL"))
    private void chm$renderItemDecorations(Font font, ItemStack stack, int x, int y, String text, CallbackInfo ci) {
        HandRenderHandlers.InfusionGunDecorator.render((GuiGraphics) (Object) this, font, stack, x, y);
    }
}
