package com.alben.createhandmade.network;

import com.alben.createhandmade.network.client.ClientPayloadHandler;
import com.simibubi.create.foundation.networking.SimplePacketBase;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

/**
 * 搅拌状态包（S2C）：告诉客户端某个方块正在被搅拌，特效需要持续。
 */
public class StirringStatePacket extends SimplePacketBase {

    private final BlockPos pos;

    public StirringStatePacket(BlockPos pos) {
        this.pos = pos;
    }

    // ================= 编解码 =================

    /** 解码构造器。 */
    public StirringStatePacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(this.pos);
    }

    @Override
    public boolean handle(SimplePacketBase.Context context) {
        context.enqueueWork(() -> ClientPayloadHandler.handleStirringState(this));
        return true;
    }

    // ================= 访问器 =================

    public BlockPos pos() {
        return pos;
    }
}
