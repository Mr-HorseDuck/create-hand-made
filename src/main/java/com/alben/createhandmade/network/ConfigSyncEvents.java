package com.alben.createhandmade.network;

import com.alben.createhandmade.CreateHandMade;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * 把 SERVER 配置同步到客户端的时机：
 *
 * <ul>
 *   <li>玩家登录 —— 客户端进场时拿到一次当前参数；</li>
 *   <li>服务端配置重载（{@code /reload} 或改 toml 后存档事件）—— 广播给所有在线玩家，
 *       这样热重载的改动能同步到客户端，不至于让动画/使用时长和服务端脱节。</li>
 * </ul>
 */
public final class ConfigSyncEvents {

    private ConfigSyncEvents() {
    }

    @Mod.EventBusSubscriber(modid = CreateHandMade.MODID)
    public static final class ForgeBusEvents {

        @SubscribeEvent
        public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                ModNetwork.sendConfigSync(player);
                // L2 过滤表也得发：客户端读不到服务端数据包，否则 JEI/EMI 会显示被屏蔽的配方
                ModNetwork.sendFilterSync(player);
            }
        }
    }

    @Mod.EventBusSubscriber(modid = CreateHandMade.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBusEvents {

        /**
         * Forge 文件监视走 {@code Reloading}，而 {@code ConfigTracker#loadConfigs}（{@code /chm reload}、
         * 存档载入）走的是 {@code Loading}。以前只订阅了后者，于是命令报「成功」但客户端拿不到新值、
         * 配方/风箱缓存也不失效——同一个 toml 改两次还会看到「第一次没反应、第二次才对」。
         */
        @SubscribeEvent
        public static void onConfigLoading(ModConfigEvent.Loading event) {
            handle(event.getConfig().getType());
        }

        @SubscribeEvent
        public static void onConfigReload(ModConfigEvent.Reloading event) {
            handle(event.getConfig().getType());
        }

        private static void handle(ModConfig.Type type) {
            // COMMON 里的禁用开关同样是服务端权威，重载后也要让缓存失效并重新同步
            if (type != ModConfig.Type.SERVER && type != ModConfig.Type.COMMON) return;
            ModNetwork.onConfigReloaded();
        }
    }
}
