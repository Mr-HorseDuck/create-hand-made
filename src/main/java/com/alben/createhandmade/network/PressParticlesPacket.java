package com.alben.createhandmade.network;

import com.alben.createhandmade.network.client.ClientPayloadHandler;
import com.simibubi.create.foundation.networking.SimplePacketBase;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 压床 / 部署 / 搅拌的物品碎屑粒子包（S2C）。
 *
 * <p>编解码基于 {@link FriendlyByteBuf}；{@code List<ItemStack>} 手动写 size + 循环，
 * {@code ParticleStyle} 用 {@code writeEnum / readEnum}（1.20.1 已支持）。</p>
 */
public class PressParticlesPacket extends SimplePacketBase {

    public enum ParticleStyle {
        DEPLOY, PRESS, STIR
    }

    private final BlockPos pos;
    private final List<ItemStack> stacks;
    private final ParticleStyle style;

    public PressParticlesPacket(BlockPos pos, List<ItemStack> stacks, ParticleStyle style) {
        this.pos = pos;
        this.stacks = stacks;
        this.style = style;
    }

    /** 便捷构造：单个物品 */
    public PressParticlesPacket(BlockPos pos, ItemStack stack, ParticleStyle style) {
        this(pos, stack.isEmpty() ? List.of() : List.of(stack), style);
    }

    // ================= 解码构造器 =================

    public PressParticlesPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();

        int stackCount = buf.readVarInt();
        List<ItemStack> decoded = new ArrayList<>(stackCount);
        for (int i = 0; i < stackCount; i++) {
            decoded.add(buf.readItem());
        }
        this.stacks = decoded;

        this.style = buf.readEnum(ParticleStyle.class);
    }

    // ================= 编解码 =================

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);

        buf.writeVarInt(stacks.size());
        for (ItemStack s : stacks) {
            buf.writeItem(s);
        }

        buf.writeEnum(style);
    }

    @Override
    public boolean handle(SimplePacketBase.Context context) {
        context.enqueueWork(() -> ClientPayloadHandler.handlePressParticles(this));
        return true;
    }

    // ================= 访问器 =================

    public BlockPos pos() {
        return pos;
    }

    public List<ItemStack> stacks() {
        return stacks;
    }

    public ParticleStyle style() {
        return style;
    }
}
