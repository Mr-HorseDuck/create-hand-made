package com.alben.createhandmade.bellows;

import com.alben.createhandmade.CreateHandMade;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = CreateHandMade.MODID)
public class BellowsMediaEvents {

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new BellowsMediaReloadListener());
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        BellowsMediaRegistry.autoDiscover();
    }

    /**
     * 客户端资源重载。
     *
     * <p>{@link AddReloadListenerEvent} 只挂在服务端数据包重载上，所以专用服客户端永远拿不到
     * {@code bellows_media/*.json}，{@code DATA_ENTRIES} 一直是空表（JEI 触媒槽全空）。客户端
     * 的重载必须走 {@link RegisterClientReloadListenersEvent} —— 它是<b>模组总线</b>上的事件
     * （同一套用法见 Create 的 {@code ClientEvents.ModBusEvents}）。</p>
     */
    @Mod.EventBusSubscriber(modid = CreateHandMade.MODID, value = Dist.CLIENT,
            bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ClientReload {

        @SubscribeEvent
        public static void registerClientReloadListeners(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(new BellowsMediaReloadListener.ClientOnly());
        }
    }
}
