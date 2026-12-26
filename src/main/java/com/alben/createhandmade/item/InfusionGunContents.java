package com.alben.createhandmade.item;

import com.alben.createhandmade.ServerConfig;
import com.mojang.serialization.Codec;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Objects;

public record InfusionGunContents(FluidStack fluid) {

    /** 空枪哨兵：无液体。用于把「组件缺失」与「组件存在但为空」在值语义上归一。 */
    public static final InfusionGunContents DEFAULT = new InfusionGunContents(FluidStack.EMPTY);

    /**
     * Create Fly 的 {@code FluidStack} 走 Fabric Transfer API 的单位体系：
     * <b>1 mB = 81 droplets，1 桶 = 81000 droplets</b>（与 NeoForge 版 Create 的
     * “1 桶 = 1000 mB”不同）。本模组的配置与提示仍按 mB 表达，所有跨边界的
     * 数量都必须在这里换算，否则会出现「枪显示装满 1000，盆里只少了 1%」这种
     * 单位错位。
     */
    public static final int DROPLETS_PER_MB = 81;

    /** 配置未加载 / 读取失败时的兜底容量（mB）—— 与原 NeoForge 版一致：1 桶。 */
    public static final int DEFAULT_CAPACITY = 1000;

    /** 枪内容量（mB）—— 兼容旧常量，等同 {@link #DEFAULT_CAPACITY}。 */
    public static final int CAPACITY_MB = DEFAULT_CAPACITY;

    /**
     * 当前容量（mB）。随配置 {@code tools.infusion_gun.capacity} 变化；
     * 配置尚未加载时回落到 {@link #DEFAULT_CAPACITY}。
     */
    public static int capacityMb() {
        try {
            return ServerConfig.INSTANCE.infusionGunCapacity.get();
        } catch (Throwable t) {
            return DEFAULT_CAPACITY;
        }
    }

    /** 当前容量（droplets）—— 内部实际比较用的量。 */
    public static int capacity() {
        return capacityMb() * DROPLETS_PER_MB;
    }

    public static final Codec<InfusionGunContents> CODEC =
            FluidStack.OPTIONAL_CODEC.xmap(InfusionGunContents::new, InfusionGunContents::fluid);

    public static final StreamCodec<RegistryFriendlyByteBuf, InfusionGunContents> STREAM_CODEC =
            FluidStack.OPTIONAL_PACKET_CODEC.map(InfusionGunContents::new, InfusionGunContents::fluid);

    /** 是否等价于「空枪」：无液体（本记录无独立进度字段，默认即空）。 */
    public boolean isDefault() {
        return fluid.isEmpty();
    }

    /**
     * 值语义相等。
     *
     * <p>{@code FluidStack} 没有覆写 {@code equals}，record 自动生成的 {@code equals} 会退化成
     * 引用比较，导致 {@code ItemStack#isSameItemSameComponents} 恒为 false、物流系统把数量夹成 0。
     * 这里按业务字段（流体种类 + 组件 + 数量）比较。</p>
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof InfusionGunContents other)) return false;
        if (fluid.isEmpty() && other.fluid.isEmpty()) return true;
        if (fluid.isEmpty() || other.fluid.isEmpty()) return false;
        return fluid.getAmount() == other.fluid.getAmount()
                && FluidStack.areFluidsAndComponentsEqual(fluid, other.fluid);
    }

    @Override
    public int hashCode() {
        if (fluid.isEmpty()) return 0;
        return Objects.hash(fluid.getFluid(), fluid.getAmount());
    }

    public boolean isEmpty() {
        return fluid.isEmpty();
    }

    public int amount() {
        return fluid.getAmount();
    }

    public int remaining() {
        return capacity() - fluid.getAmount();
    }

    public InfusionGunContents withFill(FluidStack added) {
        if (added.isEmpty()) return this;

        if (!fluid.isEmpty() && !FluidStack.areFluidsAndComponentsEqual(fluid, added)) {
            return this;
        }

        int current = fluid.isEmpty() ? 0 : fluid.getAmount();
        int space = capacity() - current;
        if (space <= 0) return this;

        int toAdd = Math.min(space, added.getAmount());
        if (toAdd <= 0) return this;

        FluidStack base = fluid.isEmpty() ? added : fluid;
        return new InfusionGunContents(base.copyWithAmount(current + toAdd));
    }

    public InfusionGunContents withDrain(int amount) {
        if (amount <= 0 || fluid.isEmpty()) return this;
        int actual = Math.min(fluid.getAmount(), amount);
        int remainingAmount = fluid.getAmount() - actual;
        if (remainingAmount <= 0) return new InfusionGunContents(FluidStack.EMPTY);
        return new InfusionGunContents(fluid.copyWithAmount(remainingAmount));
    }
}
