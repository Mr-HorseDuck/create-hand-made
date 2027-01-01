package com.alben.createhandmade.network;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.config.SyncedServerConfig;
import com.simibubi.create.foundation.networking.SimplePacketBase;
import me.pepperbell.simplenetworking.SimpleChannel;
import me.pepperbell.simplenetworking.SimpleNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * 网络层底座（Fabric 1.20.1）。
 *
 * <p>Forge 的 {@code NetworkRegistry} / {@code SimpleChannel} / {@code NetworkEvent} /
 * {@code PacketDistributor} 在 Fabric 上不存在，这里改用 Create 自带的
 * {@code me.pepperbell.simplenetworking.SimpleChannel}：包体统一继承
 * {@link SimplePacketBase}（它同时实现 {@code C2SPacket} 与 {@code S2CPacket}），
 * 用 {@code write(FriendlyByteBuf)} / {@code handle(Context)} 两件套代替
 * encode / decode / consumerMainThread。</p>
 *
 * <p><b>通道为什么自建、不复用 Create 的 {@code AllPackets}：</b>
 * {@code AllPackets.PacketType} 里的 {@code index} 是 C2S/S2C 共用的单一计数器，
 * 而 {@code SimpleChannel.registerS2CPacket/registerC2SPacket} 内部只做
 * {@code Map.put}，<b>不查重</b>。复用会把本模组的 id 覆盖到 Create 自己的解码器上
 * （静默损坏），而且还得依赖 {@code AllPackets.registerPackets()} 先执行。
 * 因此本模组独占 {@code create_hand_made:main}。</p>
 *
 * <p><b>注册顺序（必须）：</b></p>
 * <ol>
 *   <li>common：{@link #register()} —— 通道 + 7 个 S2C 工厂 + 配置同步事件；</li>
 *   <li>client：{@link #registerClientListener()} —— 必须在客户端入口第一步调用，
 *       它内部就是 {@code ClientPlayNetworking.registerGlobalReceiver}。</li>
 * </ol>
 *
 * <p>包全是 S2C，服务端不注册解码器；因此 {@code handle(Context)} 里的
 * {@code ClientPayloadHandler} 引用在专用服务端<b>永远不会被解析</b>
 * （类加载是惰性的），无需 Forge 的 {@code DistExecutor} 包裹。</p>
 */
public class ModNetwork {

    /** 本模组独占的通道，标识 {@code create_hand_made:main}。 */
    public static final SimpleChannel CHANNEL =
            new SimpleChannel(new ResourceLocation(CreateHandMade.MODID, "main"));

    // ================= 包 id（S2C 计数器，与 Create 通道无关） =================

    private static final int TYPE_HIGHLIGHT = 0;
    private static final int TYPE_PRESS_PARTICLES = 1;
    private static final int TYPE_FLUID_PARTICLES = 2;
    private static final int TYPE_BELLOWS_BLAST = 3;
    private static final int TYPE_STIRRING_STATE = 4;
    private static final int TYPE_CONFIG_SYNC = 5;
    private static final int TYPE_OPEN_CONFIG_SCREEN = 6;

    private static boolean registered;

    /** common 侧注册入口：{@code CreateHandMade.onInitialize()} 里调用。 */
    public static void register() {
        if (registered) return;
        registered = true;

        // 先挂监听器，再登记包工厂（id 不查重，顺序只影响「谁先能收」）。
        CHANNEL.initServerListener();

        CHANNEL.registerS2CPacket(HighlightBlockPacket.class, TYPE_HIGHLIGHT, HighlightBlockPacket::new);
        CHANNEL.registerS2CPacket(PressParticlesPacket.class, TYPE_PRESS_PARTICLES, PressParticlesPacket::new);
        CHANNEL.registerS2CPacket(FluidParticlesPacket.class, TYPE_FLUID_PARTICLES, FluidParticlesPacket::new);
        CHANNEL.registerS2CPacket(BellowsBlastPacket.class, TYPE_BELLOWS_BLAST, BellowsBlastPacket::new);
        CHANNEL.registerS2CPacket(StirringStatePacket.class, TYPE_STIRRING_STATE, StirringStatePacket::new);
        CHANNEL.registerS2CPacket(ConfigSyncPacket.class, TYPE_CONFIG_SYNC, ConfigSyncPacket::new);
        CHANNEL.registerS2CPacket(OpenConfigScreenPacket.class, TYPE_OPEN_CONFIG_SCREEN, OpenConfigScreenPacket::new);

        // 玩家登录下发 / 配置重载广播
        ConfigSyncEvents.register();
    }

    /**
     * 客户端侧注册入口：{@code CreateHandMadeClient.onInitializeClient()} 里
     * <b>第一步</b>调用。内部即 {@code ClientPlayNetworking.registerGlobalReceiver}，
     * 只能在客户端调用。
     */
    public static void registerClientListener() {
        CHANNEL.initClientListener();
    }

    // ================= 发送：替代 Forge 的 PacketDistributor =================

    /** 发给单个玩家（{@code PacketDistributor.PLAYER}）。 */
    public static void sendToPlayer(ServerPlayer player, SimplePacketBase packet) {
        CHANNEL.sendToClient(packet, player);
    }

    /** 发给某点附近的玩家（{@code PacketDistributor.NEAR}）。 */
    public static void sendToNear(ServerLevel level, BlockPos pos, double radius, SimplePacketBase packet) {
        CHANNEL.sendToClientsAround(packet, level, pos, radius);
    }

    /** 发给正在跟踪该方块的玩家（{@code PacketDistributor.TRACKING_CHUNK}）。 */
    public static void sendToTracking(ServerLevel level, BlockPos pos, SimplePacketBase packet) {
        CHANNEL.sendToClientsTracking(packet, level, pos);
    }

    /** 发给整个维度的玩家（{@code PacketDistributor.DIMENSION}）。 */
    public static void sendToWorld(ServerLevel level, SimplePacketBase packet) {
        CHANNEL.sendToClientsInWorld(packet, level);
    }

    /** 发给正在跟踪该实体的玩家（{@code PacketDistributor.TRACKING_ENTITY}）。 */
    public static void sendToTracking(Entity tracked, SimplePacketBase packet) {
        CHANNEL.sendToClientsTracking(packet, tracked);
    }

    /** 发给所有在线玩家（{@code PacketDistributor.ALL}）。 */
    public static void broadcast(SimplePacketBase packet) {
        MinecraftServer server = SimpleNetworking.getCurrentServer();
        if (server == null) return;
        CHANNEL.sendToClientsInServer(packet, server);
    }

    /** 客户端发给服务端（C2S；当前没有 C2S 包，留给后续功能）。 */
    public static void sendToServer(SimplePacketBase packet) {
        CHANNEL.sendToServer(packet);
    }

    // ================= SERVER 配置 → 客户端 =================

    /** 把当前 SERVER 配置里的工具时间参数推给某个玩家（登录时调用）。 */
    public static void sendConfigSync(ServerPlayer player) {
        sendToPlayer(player, new ConfigSyncPacket(SyncedServerConfig.capture()));
    }

    /**
     * 让某个玩家打开配置界面（{@code /chm config} 的执行结果）。
     *
     * <p>界面在客户端，服务端只能发通知——这也是为什么这个包体是空的。</p>
     */
    public static void sendOpenConfigScreen(ServerPlayer player) {
        sendToPlayer(player, new OpenConfigScreenPacket());
    }

    /** 配置重载后广播给所有在线玩家；没有服务端（纯客户端环境）时什么也不做。 */
    public static void broadcastConfigSync() {
        MinecraftServer server = SimpleNetworking.getCurrentServer();
        if (server == null) return;

        // 两个坑：① 配置重载可能来自 fcap 的文件监听线程，发包必须回服务端主线程；
        // ② 服务端启动早期 getPlayerList() 还是 null（配置首轮校正就会触发一次重载），
        //    之前的裸调用会抛 NPE 打到 stderr。
        server.execute(() -> {
            var playerList = server.getPlayerList();
            if (playerList == null || playerList.getPlayers().isEmpty()) return;
            broadcast(new ConfigSyncPacket(SyncedServerConfig.capture()));
        });
    }
}
