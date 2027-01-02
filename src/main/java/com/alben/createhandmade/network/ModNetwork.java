package com.alben.createhandmade.network;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.config.SyncedServerConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * ★ Forge 1.20.1 版本：
 *   - 用 SimpleChannel 替代 NeoForge 的 PayloadRegistrar
 *   - 用 messageBuilder(...).encoder(...).decoder(...).consumerMainThread(...).add() 注册每个包
 *   - 客户端处理逻辑用 DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...) 包裹，
 *     避免服务端加载客户端类时抛 NoClassDefFoundError
 *
 *   ★ 需要在主类 CreateHandMade 的构造函数里调用 ModNetwork.register()，
 *     或在 FMLCommonSetupEvent 里调用。
 */
public class ModNetwork {

    // ★ 0.7.0 升到 "3"：新增 OpenConfigScreenPacket（/chm config）。
    //   老客户端不认识这个包，宁可被判为不兼容，也不要收到包后崩在解码阶段。
    // ★ 0.8.2-beta 升到 "4"：新增 FilterSyncPacket（联机时把服务端的 L2 过滤表同步给客户端，
    //   否则客户端读不到服务端数据包，被屏蔽的配方在 JEI/EMI 里照样显示）。
    // ★ 0.8.3-beta 升到 "5"：ConfigSyncPacket 增带 bellows_type_overrides 列表（P2 #21）、
    //   FilterSyncPacket 增带 KubeJS 来源的过滤条目（P2 #8）——包体格式变了，与 0.8.1.1 及更早不互通。
    private static final String PROTOCOL_VERSION = "5";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CreateHandMade.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    public static void register() {
        int id = 0;

        // ================= HighlightBlockPacket =================
        CHANNEL.messageBuilder(HighlightBlockPacket.class, id++)
                .encoder(HighlightBlockPacket::encode)
                .decoder(HighlightBlockPacket::new)
                .consumerMainThread((packet, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                                com.alben.createhandmade.network.client.ClientPayloadHandler
                                        .handleHighlight(packet)))
                .add();

        // ================= PressParticlesPacket =================
        CHANNEL.messageBuilder(PressParticlesPacket.class, id++)
                .encoder(PressParticlesPacket::encode)
                .decoder(PressParticlesPacket::new)
                .consumerMainThread((packet, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                                com.alben.createhandmade.network.client.ClientPayloadHandler
                                        .handlePressParticles(packet)))
                .add();

        // ================= FluidParticlesPacket =================
        CHANNEL.messageBuilder(FluidParticlesPacket.class, id++)
                .encoder(FluidParticlesPacket::encode)
                .decoder(FluidParticlesPacket::new)
                .consumerMainThread((packet, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                                com.alben.createhandmade.network.client.ClientPayloadHandler
                                        .handleFluidParticles(packet)))
                .add();

        // ================= BellowsBlastPacket =================
        CHANNEL.messageBuilder(BellowsBlastPacket.class, id++)
                .encoder(BellowsBlastPacket::encode)
                .decoder(BellowsBlastPacket::new)
                .consumerMainThread((packet, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                                com.alben.createhandmade.network.client.ClientPayloadHandler
                                        .handleBellowsBlast(packet)))
                .add();

        // ================= StirringStatePacket =================
        CHANNEL.messageBuilder(StirringStatePacket.class, id++)
                .encoder(StirringStatePacket::encode)
                .decoder(StirringStatePacket::new)
                .consumerMainThread((packet, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                                com.alben.createhandmade.network.client.ClientPayloadHandler
                                        .handleStirringState(packet)))
                .add();

        // ================= ConfigSyncPacket =================
        CHANNEL.messageBuilder(ConfigSyncPacket.class, id++)
                .encoder(ConfigSyncPacket::encode)
                .decoder(ConfigSyncPacket::new)
                .consumerMainThread((packet, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                                com.alben.createhandmade.network.client.ClientPayloadHandler
                                        .handleConfigSync(packet)))
                .add();

        // ================= OpenConfigScreenPacket（/chm config） =================
        CHANNEL.messageBuilder(OpenConfigScreenPacket.class, id++)
                .encoder(OpenConfigScreenPacket::encode)
                .decoder(OpenConfigScreenPacket::new)
                .consumerMainThread((packet, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                                com.alben.createhandmade.network.client.ClientPayloadHandler
                                        .handleOpenConfigScreen(packet)))
                .add();

        // ================= FilterSyncPacket（服务端 → 客户端 L2 过滤表） =================
        CHANNEL.messageBuilder(FilterSyncPacket.class, id++)
                .encoder(FilterSyncPacket::encode)
                .decoder(FilterSyncPacket::new)
                .consumerMainThread((packet, ctx) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                                com.alben.createhandmade.network.client.ClientPayloadHandler
                                        .handleFilterSync(packet)))
                .add();
    }

    // ================= SERVER 配置 → 客户端 =================

    /** 把当前 SERVER 配置里的工具时间参数推给某个玩家（登录时调用）。 */
    public static void sendConfigSync(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new ConfigSyncPacket(SyncedServerConfig.capture(), SyncedServerConfig.captureOverrides()));
    }

    /** 把服务端的 L2 过滤表推给某个玩家（登录 / 配方重载时调用）。 */
    public static void sendFilterSync(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new FilterSyncPacket(com.alben.createhandmade.recipe.HandMadeRecipePool.exportFilters()));
    }

    /**
     * 只把 L2 过滤表（数据包 + KubeJS 来源）广播给所有在线玩家。
     *
     * <p>KubeJS 服务端脚本重载后调用：KubeJS 过滤表在服务端脚本里声明，重载后表会变，
     * 不补发的话联机客户端 JEI/EMI 还按旧表显示（审计 P2 #8）。</p>
     */
    public static void broadcastFilterSync() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        Runnable task = () -> {
            if (server.isStopped() || server.getPlayerList().getPlayers().isEmpty()) return;
            CHANNEL.send(PacketDistributor.ALL.noArg(),
                    new FilterSyncPacket(com.alben.createhandmade.recipe.HandMadeRecipePool.exportFilters()));
        };
        if (server.isSameThread()) {
            task.run();
        } else {
            server.execute(task);
        }
    }

    /**
     * 让某个玩家打开配置界面（{@code /chm config} 的执行结果）。
     *
     * <p>界面在客户端，服务端只能发通知——这也是为什么这个包体是空的。</p>
     */
    public static void sendOpenConfigScreen(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenConfigScreenPacket());
    }

    /** 配置重载后广播给所有在线玩家；没有服务端（纯客户端环境）时什么也不做。 */
    public static void broadcastConfigSync() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        if (server.isSameThread()) {
            broadcastConfigSyncNow(server);
        } else {
            // Forge 的文件监视线程直接发包会在连接的发包缓冲上和服务端线程抢同一个 channel；
            // 游标（cursor）、DimensionDataStorage 这类东西也要求在主线程碰。
            server.execute(() -> broadcastConfigSyncNow(server));
        }
    }

    private static void broadcastConfigSyncNow(MinecraftServer server) {
        if (server.isStopped() || server.getPlayerList().getPlayers().isEmpty()) return;
        CHANNEL.send(PacketDistributor.ALL.noArg(),
                new ConfigSyncPacket(SyncedServerConfig.capture(), SyncedServerConfig.captureOverrides()));
        // 配方重载同时会重建 L2 过滤表，一起推过去（客户端没有服务端数据包，只能靠这个）
        CHANNEL.send(PacketDistributor.ALL.noArg(),
                new FilterSyncPacket(com.alben.createhandmade.recipe.HandMadeRecipePool.exportFilters()));
    }

    /**
     * 配置重载后的统一收尾：清配方/风箱缓存，再把新值广播给在线玩家。
     *
     * <p>触发点有两个：Forge 的文件监视（主线程之外）和 {@code /chm reload}（主线程）。
     * 两条路径都走这里，保证缓存失效与广播的先后顺序固定，且不依赖调用线程。</p>
     */
    public static void onConfigReloaded() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        Runnable task = () -> {
            com.alben.createhandmade.recipe.HandMadeRecipePool.invalidateIdCache();
            com.alben.createhandmade.bellows.BellowsMediaRegistry.clearResolveCache();
            if (server != null) broadcastConfigSyncNow(server);
        };
        if (server == null || server.isSameThread()) {
            task.run();
            return;
        }
        try {
            server.execute(task);
        } catch (java.util.concurrent.RejectedExecutionException e) {
            // 服务端正在关闭：缓存照清，广播没有意义
            com.alben.createhandmade.recipe.HandMadeRecipePool.invalidateIdCache();
            com.alben.createhandmade.bellows.BellowsMediaRegistry.clearResolveCache();
        }
    }
}
