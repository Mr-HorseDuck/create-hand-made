package com.alben.createhandmade.network;

import java.util.List;

import com.alben.createhandmade.CreateHandMade;
import com.mojang.serialization.Codec;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 客户端 → 服务端：提交一条 <b>列表型</b> 服务端配置（目前只有 {@code bellows_type_overrides}）。
 *
 * <h3>为什么需要自己发一个包</h3>
 * <p>catnip 的 Create 风格配置界面保存时用的是 {@code ServerboundConfigPacket}，它的
 * {@code serialize()} 只认 Boolean/Enum/Integer/Float/Double —— 遇到 {@code List<String>} 直接抛
 * {@code IllegalArgumentException}。所以在「提交列表」这条路线上我们另起一个包，
 * 服务端按同样的规则校验（权限 2 + {@code ValueSpec.test}），再写入并落盘。</p>
 *
 * <p>权限与校验故意和 catnip 的行为保持一致：只有 op（权限等级 2）能改服务端配置，
 * 非法值（元素不是字符串等）一律丢弃、不改动原值。</p>
 */
public record UpdateServerConfigListPayload(String path, List<String> values) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<UpdateServerConfigListPayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(CreateHandMade.MODID, "update_server_config_list"));

    public static final StreamCodec<RegistryFriendlyByteBuf, UpdateServerConfigListPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, UpdateServerConfigListPayload::path,
                    ByteBufCodecs.fromCodec(Codec.STRING.listOf()), UpdateServerConfigListPayload::values,
                    UpdateServerConfigListPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
