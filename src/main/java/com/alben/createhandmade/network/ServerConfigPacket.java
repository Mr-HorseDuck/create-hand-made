package com.alben.createhandmade.network;

import com.alben.createhandmade.CreateHandMade;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * 服务端 → 客户端：把服务端的 {@code create_hand_made-server.json} 整份推给刚进服的玩家。
 *
 * <p><b>为什么必须有这个包：</b>配置里的 {@code windup_ticks} / {@code processing_ticks}
 * 一类数值同时被服务端（判定挖掘耗时）和客户端（播放动画、画 HUD 进度）读取。
 * 只在启动时读一次本地文件的话，客户端读的是**玩家自己**那份配置——多人游戏里
 * 与服务器不同步，表现就是「服务器放行了，客户端还在抖」。</p>
 *
 * <p>载荷是整份 JSON 的字符串而不是逐字段编码：{@link com.alben.createhandmade.ServerConfig}
 * 已经有 {@code toJson()} / {@code apply(JsonObject)}，一份 JSON 既省掉一个与配置项数量
 * 绑死的编解码器，也保证以后加配置项不用同步改网络层。配置全文不到 1 KB。</p>
 */
public record ServerConfigPacket(String json) implements CustomPacketPayload {

    /** 与 {@code ServerConfig} 的字段数量相比余量极大，仅用于挡住畸形包。 */
    private static final int MAX_JSON_LENGTH = 32_768;

    public static final CustomPacketPayload.Type<ServerConfigPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    Identifier.fromNamespaceAndPath(CreateHandMade.MODID, "server_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerConfigPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(MAX_JSON_LENGTH), ServerConfigPacket::json,
                    ServerConfigPacket::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
