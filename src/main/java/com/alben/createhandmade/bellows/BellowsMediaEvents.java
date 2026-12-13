package com.alben.createhandmade.bellows;

import com.alben.createhandmade.CreateHandMade;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.server.packs.PackType;

/**
 * 风箱介质注册表的事件接线（Fabric）。
 *
 * <p>Forge 原版用 {@code @Mod.EventBusSubscriber(modid = ...)} 把两个静态方法挂在
 * {@code MinecraftForge.EVENT_BUS} 上；Fabric 没有全局事件总线，改为显式
 * {@link #register()} 注册回调：
 *
 * <ul>
 *   <li>Forge {@code AddReloadListenerEvent} → {@link ResourceManagerHelper}
 *       的 {@code PackType.SERVER_DATA} 重载监听器注册（语义同 vanilla
 *       {@code SimpleJsonResourceReloadListener}，随数据包 reload 重新解析
 *       {@code bellows_media/*.json}）；</li>
 *   <li>Forge {@code ServerStartedEvent} → {@link ServerLifecycleEvents#SERVER_STARTED}。</li>
 * </ul>
 *
 * <p>{@code register()} 幂等，主初始化器可以放心调用；末尾的静态初始化块是兜底，
 * 只要本类被加载（被引用 / 被初始化）就不会漏注册。
 */
public class BellowsMediaEvents {

    private static boolean registered;

    /**
     * 幂等注册所有 Fabric 回调。重复调用无副作用。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;

        // Forge AddReloadListenerEvent → Fabric 数据包重载监听器（SERVER_DATA）。
        ResourceManagerHelper.get(PackType.SERVER_DATA)
                .registerReloadListener(new BellowsMediaReloadListener());

        // Forge ServerStartedEvent → Fabric ServerLifecycleEvents.SERVER_STARTED。
        ServerLifecycleEvents.SERVER_STARTED.register(server -> BellowsMediaRegistry.autoDiscover());

        // 配置加载/重载后再跑一次 autoDiscover：Fabric 上首次数据包 reload 早于 fcap 的配置加载，
        // 那次 autoDiscover 只能拿到「无 override」的结果；配置就绪后补一遍，让 bellows_type_overrides 生效。
        fuzs.forgeconfigapiport.api.config.v2.ModConfigEvents.loading(CreateHandMade.MODID)
                .register(cfg -> BellowsMediaRegistry.autoDiscover());
        fuzs.forgeconfigapiport.api.config.v2.ModConfigEvents.reloading(CreateHandMade.MODID)
                .register(cfg -> BellowsMediaRegistry.autoDiscover());
    }

    static {
        register();
    }
}
