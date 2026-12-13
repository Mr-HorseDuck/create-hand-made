package com.alben.createhandmade;

import com.alben.createhandmade.client.ClientStates;
import com.alben.createhandmade.client.HandSawHudRenderer;
import com.alben.createhandmade.client.PointerHighlightClient;
import com.alben.createhandmade.network.ModNetwork;
import com.alben.createhandmade.particle.ModParticleTypes;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;

/**
 * 客户端入口（{@code fabric.mod.json} 的 {@code client} entrypoint）。
 *
 * <p>Fabric 移植说明：</p>
 * <ul>
 *   <li>原来的 {@code @Mod.EventBusSubscriber(value = Dist.CLIENT, bus = MOD)} 在 Fabric 上不存在，
 *       客户端初始化统一走 {@link ClientModInitializer#onInitializeClient()}。</li>
 *   <li>灌注枪的液体背景装饰器改由 {@code GuiGraphicsDecorationsMixin} 接管
 *       （1.20.1 的 {@code ItemRenderer} 没有装饰钩子，装饰在 {@code GuiGraphics#renderItemDecorations}），
 *       因此这里不再注册 {@code RegisterItemDecorationsEvent}。</li>
 *   <li>配置界面改由 ModMenu 入口 {@code compat.modmenu.CreateHandMadeModMenu} 提供
 *       （Forge 的 {@code ConfigScreenHandler} 扩展点在 Fabric 上不存在）。</li>
 * </ul>
 */
public class CreateHandMadeClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        // 网络监听器必须先注册：粒子包等 S2C 包到达时依赖它们的解码器
        ModNetwork.registerClientListener();
        ModParticleTypes.registerClientFactories();

        HandSawHudRenderer.register();
        ClientStates.register();
        PointerHighlightClient.register();

        CreateHandMade.LOGGER.info("HELLO FROM CLIENT SETUP");
        CreateHandMade.LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
    }
}
