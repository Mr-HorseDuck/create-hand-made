package com.alben.createhandmade.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

/**
 * 方块高亮包。
 * ★ 默认色，客户端只消费颜色整型值。
 */
public class HighlightBlockPacket {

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

    public HighlightBlockPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.color = buf.readInt();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeInt(color);
    }

    public BlockPos pos() {
        return pos;
    }

    public int color() {
        return color;
    }
}