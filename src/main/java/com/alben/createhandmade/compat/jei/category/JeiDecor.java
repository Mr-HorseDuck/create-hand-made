package com.alben.createhandmade.compat.jei.category;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/**
 * JEI 类别面板上的「装饰物品」绘制助手。
 *
 * <p>本模组每个 JEI 类别都会在面板上画一个代表物品（手锯、研钵、风箱……），坐标见各类别的
 * {@code DECOR_X}/{@code DECOR_Y}。这张面板是 JEI 自己合成的假屏幕，不是真正的容器界面，
 * 因此画物品要走「假物品」通道。</p>
 *
 * <h2>为什么用 {@code fakeItem}</h2>
 * <p>JEI 自己画配方槽位里的物品用的就是这一条：{@code mezz.jei.library.render.ItemStackRenderer#render}
 * 的字节码是 {@code graphics.fakeItem(stack, x, y)} → {@code graphics.itemDecorations(...)}。
 * 槽位物品能正常显示，本身就证明这条路在 JEI 的类别绘制上下文里是通的。</p>
 *
 * <p>{@code item} 与 {@code fakeItem} 的差别只在传给 {@code ItemModelResolver} 的「持有者/所在世界」
 * （前者是 {@code Minecraft#player} 与 {@code Minecraft#level}，后者是 {@code null}）。对假屏幕来说
 * 后者更准确，也不会把玩家的手持状态带进面板。</p>
 *
 * <p>不要照搬 Create 的画法（{@code graphics.guiRenderState.addPicturesInPictureState(new XxxRenderState(...))}）：
 * 那种「图片中图片」状态类是按屏幕绝对坐标和裁剪区算边界的，放进本模组的类别会被裁掉，导致物品不可见。</p>
 */
final class JeiDecor {

    private JeiDecor() {}

    /**
     * 在类别面板的 {@code (x, y)} 处画一个物品（左上角对齐，尺寸 16×16）。
     *
     * @param graphics 类别 {@code draw} 方法拿到的绘制器
     * @param stack    要画的物品；空栈直接跳过
     * @param x        面板内横坐标
     * @param y        面板内纵坐标
     */
    static void item(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) {
            return;
        }
        graphics.fakeItem(stack, x, y);
    }
}
