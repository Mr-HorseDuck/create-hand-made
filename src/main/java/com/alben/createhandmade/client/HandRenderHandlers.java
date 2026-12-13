package com.alben.createhandmade.client;

import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.item.BellowsItem;
import com.alben.createhandmade.item.HandSawItem;
import com.alben.createhandmade.item.InfusionGunItem;
import com.alben.createhandmade.item.contents.InfusionGunContents;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * 手部渲染相关的两个判定 + 灌注枪的液体条装饰。
 *
 * <p>PORT NOTE（Forge → Fabric）：Forge 的 {@code RenderHandEvent} /
 * {@code IItemDecorator} / {@code RegisterItemDecorationsEvent} 在 Fabric 侧都不存在。
 * 所以这里不再有事件订阅，改为两组「被动调用」的静态方法，由 Mixin 打进来：</p>
 * <ul>
 *   <li>{@link #shouldCancelHandRender} ← {@code ItemInHandRendererMixin}
 *       注入 {@code ItemInHandRenderer#renderArmWithItem} 的 HEAD 并 cancel，
 *       等价于旧版 {@code RenderHandEvent#setCanceled(true)}；</li>
 *   <li>{@link InfusionGunDecorator#render} ← {@code GuiGraphicsDecorationsMixin}
 *       注入 {@code GuiGraphics#renderItemDecorations} 的 TAIL，等价于旧版
 *       {@code IItemDecorator#render}。</li>
 * </ul>
 */
public final class HandRenderHandlers {

    private HandRenderHandlers() {}

    // ==================== 手部渲染取消 ====================

    /**
     * 这只手的原版渲染是否应该被取消（风箱 / 手锯的「介质分身」问题）。
     *
     * <p>由 {@code ItemInHandRendererMixin} 在 {@code renderArmWithItem} 开头调用；
     * 返回 {@code true} 时 Mixin 直接 cancel，与旧版的 {@code setCanceled(true)} 等价。</p>
     */
    public static boolean shouldCancelHandRender(AbstractClientPlayer player, InteractionHand hand) {
        if (player == null) return false;
        return shouldCancelForBellows(player, hand) || shouldCancelForHandSaw(player, hand);
    }

    /**
     * 正在使用风箱时，隐藏"另一只手（持有介质的那只）"的原版渲染。
     *
     * <p>风箱渲染器会在**风箱所在那只手**的渲染 pass 里，把介质作为一份"预览副本"
     * 画到风箱附近；如果介质那只手再按原版画一份，玩家就会看到两份介质（"分身"）。</p>
     *
     * <p>关键点：风箱可以拿在主手，也可以拿在副手，所以不能写死要取消哪一只手——
     * 必须根据 {@code getUsedItemHand()} 动态判断"风箱在哪只手、介质在另一只手"，
     * 然后取消**介质那只手**的渲染。</p>
     */
    private static boolean shouldCancelForBellows(AbstractClientPlayer player, InteractionHand hand) {
        // 必须正在使用风箱
        if (!player.isUsingItem()) return false;
        ItemStack used = player.getUseItem();
        if (!(used.getItem() instanceof BellowsItem)) return false;

        // 风箱正在被哪只手使用？介质在另一只手。
        InteractionHand bellowsHand = player.getUsedItemHand();
        InteractionHand mediaHand = (bellowsHand == InteractionHand.MAIN_HAND)
                ? InteractionHand.OFF_HAND
                : InteractionHand.MAIN_HAND;

        // 只取消"介质那只手"的原版渲染
        if (hand != mediaHand) return false;

        // 介质必须存在且是合法介质
        ItemStack media = player.getItemInHand(mediaHand);
        if (media.isEmpty()) return false;
        if (BellowsMediaRegistry.resolve(media) == null) return false;

        return true;
    }

    /**
     * 手锯切削时隐藏"副手的原版渲染"。
     *
     * <p>原因：手锯渲染器已经在主手的渲染 pass 里把副手原料作为"预览副本"画到锯子附近；
     * 如果副手再按原版画一份，就会看到两份原料（"分身"）。</p>
     *
     * <p>取消条件与 {@code HandSawItemRenderer} 画预览的条件严格对应：
     * 副手 + 主手手持手锯且正在使用它（= 切削中）+ 副手有原料。</p>
     */
    private static boolean shouldCancelForHandSaw(AbstractClientPlayer player, InteractionHand hand) {
        // 只处理副手
        if (hand != InteractionHand.OFF_HAND) return false;

        // 主手必须是手锯
        if (!(player.getMainHandItem().getItem() instanceof HandSawItem)) return false;

        // 必须正在使用主手的手锯（= 切削中）
        if (!player.isUsingItem()) return false;
        if (player.getUsedItemHand() != InteractionHand.MAIN_HAND) return false;
        if (player.getUseItem() != player.getMainHandItem()) return false;

        // 副手必须有原料
        if (player.getOffhandItem().isEmpty()) return false;

        return true;
    }

    // ==================== 灌注枪液体条 ====================

    /**
     * 灌注枪物品图标上的液体存量条（2px 高，贴在图标左下）。
     *
     * <p>原为 {@code IItemDecorator} 的实现类，由 {@code RegisterItemDecorationsEvent} 注册；
     * Fabric 侧改由 {@code GuiGraphicsDecorationsMixin} 在
     * {@code GuiGraphics#renderItemDecorations(Font, ItemStack, int, int, String)} 的 TAIL 调用。
     * 类名保留，避免其它文件的外部引用失效。</p>
     */
    public static class InfusionGunDecorator {

        /**
         * @return 是否真的画了东西（旧 {@code IItemDecorator#render} 的返回值语义）
         */
        public static boolean render(GuiGraphics guiGraphics, Font font, ItemStack stack, int xOffset, int yOffset) {
            if (!(stack.getItem() instanceof InfusionGunItem)) return false;
            InfusionGunContents contents = InfusionGunItem.getContents(stack);
            if (contents.isEmpty()) return false;

            float ratio = Math.min(1.0F, (float) contents.fluid().getAmount() / InfusionGunContents.capacity());

            int barHeight = 2;
            int barX = xOffset + 2;
            int barY = yOffset + 13;
            int barWidth = 12;

            // PORT NOTE：Forge 的 IClientFluidTypeExtensions#getTintColor 在 Fabric 无对应物
            // （Porting Lib fluids 不含任何客户端着色 API）。改用 Fabric Transfer API 的
            // FluidVariantRendering#getColor —— 等价于「用流体自己的渲染色」。
            // 语义差异：FluidVariant.of(Fluid) 不带 NBT，所以染色只看流体类型，
            // 不区分「同种流体不同 NBT」（如带药水效果的）。灌注枪只存单一流体，可接受。
            int liquidColor = FluidVariantRendering.getColor(FluidVariant.of(contents.fluid().getFluid()));

            // 兜底：如果某些流体没有定义 tint，可能会返回 0xFFFFFF（白色）
            guiGraphics.fill(barX, barY, barX + barWidth, barY + barHeight, 0x80000000);

            int filledWidth = (int) (barWidth * ratio);
            int argb = (0xCC << 24) | (liquidColor & 0xFFFFFF);
            guiGraphics.fill(barX, barY, barX + filledWidth, barY + barHeight, argb);

            return true;
        }
    }
}
