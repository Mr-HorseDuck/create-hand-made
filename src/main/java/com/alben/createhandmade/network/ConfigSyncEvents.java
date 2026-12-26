package com.alben.createhandmade.network;

import com.alben.createhandmade.CreateHandMade;
import fuzs.forgeconfigapiport.api.config.v2.ModConfigEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.config.ModConfig;

/**
 * 把 SERVER 配置同步到客户端的时机：
 *
 * <ul>
 *   <li>玩家登录 —— 客户端进场时拿到一次当前参数；</li>
 *   <li>服务端配置重载（{@code /reload} 或改 toml 后存档事件）—— 广播给所有在线玩家，
 *       这样热重载的改动能同步到客户端，不至于让动画/使用时长和服务端脱节。</li>
 * </ul>
 *
 * <p>Forge 的 {@code @Mod.EventBusSubscriber} + {@code PlayerEvent.PlayerLoggedInEvent} /
 * {@code ModConfigEvent.Reloading} 在 Fabric 上分别换成
 * {@link ServerPlayConnectionEvents#JOIN} 与 Forge Config API Port 的
 * {@link ModConfigEvents#reloading(String)}。</p>
 *
 * <p>{@link #register()} 由 {@link ModNetwork#register()} 调用，不要重复注册
 * （Fabric 的事件回调没有 {@code @SubscribeEvent} 的「同一方法只跑一次」保护）。</p>
 */
public final class ConfigSyncEvents {

    private static boolean registered;

    private ConfigSyncEvents() {
    }

    public static void register() {
        if (registered) return;
        registered = true;

        // 登录：等价于 Forge 的 PlayerEvent.PlayerLoggedInEvent
        // Join 回调签名 (handler, sender, server)；handler 是 ServerGamePacketListenerImpl，
        // 通过它实现的 ServerPlayerConnection#getPlayer() 取玩家。
        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> onPlayerJoin(handler.getPlayer()));

        // 断开：此时不能再发包（通道已断），但客户端要清掉镜像配置，
        // 否则会带着上一台的参数进下一个服务器。
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> onPlayerDisconnect(handler.getPlayer()));

        // 配置重载：等价于 Forge 的 ModConfigEvent.Reloading（按 modId 过滤，
        // 但仍要判 Type —— CLIENT 配置不需要下发给别人；COMMON 里的禁用开关要清缓存）。
        ModConfigEvents.reloading(CreateHandMade.MODID).register(config -> {
            ModConfig.Type type = config.getType();
            if (type != ModConfig.Type.SERVER && type != ModConfig.Type.COMMON) return;
            onConfigReload();
        });
    }

    /** 玩家登录：下发一次当前 SERVER 配置。 */
    public static void onPlayerJoin(ServerPlayer player) {
        ModNetwork.sendConfigSync(player);
    }

    /**
     * 玩家离开：客户端在断开时自行 {@code SyncedServerConfig.reset()}；
     * 这里只留钩子，不在断开时发包（连接已不可用）。
     */
    public static void onPlayerDisconnect(ServerPlayer player) {
        // 无需服务端动作：SyncPacket 只在登录与重载时推。
    }

    /** SERVER / COMMON 配置重载：清缓存 + 广播给所有在线玩家。 */
    public static void onConfigReload() {
        // COMMON 里的禁用开关同样是服务端权威，重载后也要让缓存失效并重新同步
        com.alben.createhandmade.recipe.HandMadeRecipePool.invalidateIdCache();
        com.alben.createhandmade.bellows.BellowsMediaRegistry.clearResolveCache();
        ModNetwork.broadcastConfigSync();
    }
}
