package com.alben.createhandmade.network;

import com.alben.createhandmade.network.client.ClientPayloadHandler;
import com.simibubi.create.foundation.networking.SimplePacketBase;
import net.minecraft.network.FriendlyByteBuf;

/**
 * 「请打开配置界面」——空包（S2C）。
 *
 * <p>为什么需要它：{@code /chm config} 是<b>服务端</b>命令，而界面在客户端。
 * 服务端只能通知「这个玩家该开界面了」，真正 {@code setScreen} 得客户端自己做。</p>
 *
 * <p>0.7.0 新增。Forge 版本靠通道 {@code PROTOCOL_VERSION} 卡老客户端；
 * Fabric 的 simplenetworking 通道没有版本握手，这里退化为「老客户端收不到已知 id 就丢弃」。</p>
 */
public class OpenConfigScreenPacket extends SimplePacketBase {

    public OpenConfigScreenPacket() {
    }

    /** 解码构造器（无字段）。 */
    public OpenConfigScreenPacket(FriendlyByteBuf buffer) {
        // 无字段
    }

    // ================= 编解码 =================

    @Override
    public void write(FriendlyByteBuf buffer) {
        // 无字段
    }

    @Override
    public boolean handle(SimplePacketBase.Context context) {
        context.enqueueWork(() -> ClientPayloadHandler.handleOpenConfigScreen(this));
        return true;
    }
}
