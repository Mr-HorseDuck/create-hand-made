package com.alben.createhandmade.compat.jei.category;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.pip.OversizedItemRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix3x2f;

/**
 * 类别装饰层里画物品的唯一入口。
 *
 * <p>为什么不用 {@code graphics.item(stack, x, y)}：26.x 的渲染管线把一帧拆成「状态提取」和「渲染」两段，
 * JEI 回调 {@code IRecipeCategory#draw} 时主通道（{@code GuiRenderState} 的普通元素列表）已经提取完毕，
 * 这时再往 {@code guiRenderState} 里塞 {@code GuiItemRenderState} 不会进入本帧的绘制列表——表现就是
 * 「纹理装饰（箭头、阴影）正常，物品装饰全部空白」。Create Fly 自己的 JEI 类别在同一个 JEI/同一台机器上
 * 一律走 {@code addPicturesInPictureState}（pip 通道，在主通道之后单独渲染），因此这里的做法与它保持一致：
 * 把物品包成 {@link GuiItemRenderState}，再装进 pip 专用的 {@link OversizedItemRenderState}。</p>
 *
 * <p>物品尺寸按 16×16 的背景格计算，pip 的缩放系数正好是 1，视觉上与原版槽位一致。</p>
 */
final class JeiDecor {
    private static final int ICON_SIZE = 16;

    private JeiDecor() {
    }

    /**
     * 在类别面板的 (x, y) 处画一个 16×16 的物品图标。
     */
    static void item(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        TrackingItemStackRenderState itemState = new TrackingItemStackRenderState();
        minecraft.getItemModelResolver().updateForTopItem(itemState, stack, ItemDisplayContext.GUI,
                minecraft.level, null, 0);
        GuiItemRenderState state = new GuiItemRenderState(new Matrix3x2f(graphics.pose()), itemState, x, y, null);
        graphics.guiRenderState.addPicturesInPictureState(
                new OversizedItemRenderState(state, x, y, x + ICON_SIZE, y + ICON_SIZE));
    }
}
