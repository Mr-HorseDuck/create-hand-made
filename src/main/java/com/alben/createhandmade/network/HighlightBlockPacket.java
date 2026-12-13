package com.alben.createhandmade.network;

import com.alben.createhandmade.network.client.ClientPayloadHandler;
import com.simibubi.create.foundation.networking.SimplePacketBase;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

/**
 * 方块高亮包（S2C）。
 * ★ 默认色，客户端只消费颜色整型值。
 */
public class HighlightBlockPacket extends SimplePacketBase {

    /** 默认高亮色（原始版本用的金色） */
    public static final int COLOR_DEFAULT = 0xFFD966;

    private final BlockPos pos;
    private final int color;

    /** 原始单参构造器（默认金色） */
    public HighlightBlockPacket(BlockPos pos) {
        this(pos, COLOR_DEFAULT);
    }

    /** 带颜色构造器 */
    public HighlightBlockPacket(BlockPos pos, int color) {
        this.pos = pos;
        this.color = color;
    }

    /** 解码构造器（SimpleChannel 用 {@code HighlightBlockPacket::new} 登记）。 */
    public HighlightBlockPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.color = buf.readInt();
    }

    // ================= 编解码 =================

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(color);
    }

    @Override
    public boolean handle(SimplePacketBase.Context context) {
        context.enqueueWork(() -> ClientPayloadHandler.handleHighlight(this));
        return true;
    }

    // ================= 访问器 =================

    public BlockPos pos() {
        return pos;
    }

    public int color() {
        return color;
    }
}
