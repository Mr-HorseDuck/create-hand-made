package com.alben.createhandmade.network;

import com.alben.createhandmade.network.client.ClientPayloadHandler;
import com.simibubi.create.foundation.networking.SimplePacketBase;
import io.github.fabricators_of_create.porting_lib.fluids.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

/**
 * 流体粒子包（S2C）。
 *
 * <p>Forge 的 {@code net.minecraftforge.fluids.FluidStack} 在 Fabric 上由 Porting Lib
 * 提供同名类：{@code io.github.fabricators_of_create.porting_lib.fluids.FluidStack}，
 * 它同样带 {@code writeToPacket / readFromPacket}（自动处理空流体与 NBT），
 * 与 Create 自己的 {@code FluidSplashPacket} 用法一致。</p>
 */
public class FluidParticlesPacket extends SimplePacketBase {

    private final BlockPos pos;
    private final FluidStack fluid;

    public FluidParticlesPacket(BlockPos pos, FluidStack fluid) {
        this.pos = pos;
        this.fluid = fluid;
    }

    // ================= 解码构造器 =================

    public FluidParticlesPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.fluid = FluidStack.readFromPacket(buf);
    }

    // ================= 编解码 =================

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        fluid.writeToPacket(buf);
    }

    @Override
    public boolean handle(SimplePacketBase.Context context) {
        context.enqueueWork(() -> ClientPayloadHandler.handleFluidParticles(this));
        return true;
    }

    // ================= 访问器 =================

    public BlockPos pos() {
        return pos;
    }

    public FluidStack fluid() {
        return fluid;
    }
}
