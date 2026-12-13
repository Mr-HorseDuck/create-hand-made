package com.alben.createhandmade.item.contents;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
// PORT NOTE: Forge FluidStack -> Porting Lib FluidStack（amount 为 long，读取处统一窄化成 int）
// PORT NOTE: droplet 81000 = 1 bucket（Fabric Transfer API 单位），即 1 mB == 81 droplet。
// PORT NOTE:   本类内部的 FluidStack 与所有比较一律 droplet；配置项仍是 mB，
// PORT NOTE:   换算只发生在 capacityMb() <-> capacity() 这一对方法里（全项目唯一换算点）。
import io.github.fabricators_of_create.porting_lib.fluids.FluidStack;

import java.util.Objects;

/**
 * 灌注枪内容物。
 *
 * <p>1.21 用 DataComponent + Codec + StreamCodec；1.20.1 走 ItemStack NBT + FriendlyByteBuf。
 * 本类保留 1.20.1 的存储方式，但字段语义、equals/hashCode、空值处理与 1.21 对齐。</p>
 */
public record InfusionGunContents(FluidStack fluid) {

    /** 配置未加载或读取失败时的兜底容量（mB）。 */
    public static final int DEFAULT_CAPACITY = 1000;

    /**
     * 1 mB == 81 droplet（Fabric Transfer API：{@code FluidConstants.BUCKET == 81000}）。
     *
     * <p>内部一律 droplet；只有配置读取与对外显示（mB）需要乘/除它。</p>
     */
    public static final int DROPLETS_PER_MB = 81;

    /**
     * 当前灌注枪容量（<b>mB</b>），即配置原值。只给「对外显示 / 配置对照」用，内部请用
     * {@link #capacity()}（droplet）。
     *
     * <p>★ SERVER 配置在多人游戏里客户端拿到的是本地文件的值，所以物品图标上的液面
     * 可能和服务端实际容量不一致；玩法逻辑（装液/上限判断）永远在服务端执行，不受影响。</p>
     */
    public static int capacityMb() {
        try {
            return com.alben.createhandmade.Config.INSTANCE.infusionGunCapacity.get();
        } catch (Throwable t) {
            return DEFAULT_CAPACITY;
        }
    }

    /**
     * 当前灌注枪容量（<b>droplet</b>）——内部一切容量判断都用它。
     *
     * <p>这是 mB → droplet 的<b>唯一</b>换算点；不要在别处再乘 81。</p>
     */
    public static int capacity() {
        return capacityMb() * DROPLETS_PER_MB;
    }

    /** 1.20.1：NBT 存储 key（替代 DataComponentType） */
    private static final String NBT_KEY = "InfusionGunContents";
    private static final String FLUID_KEY = "Fluid";

    /**
     * 1.21 数据组件用的 Codec；1.20.1 的 NBT / 网络不走这里，保留仅为未来迁移。
     * Forge 1.20.1 的 FluidStack 只有 CODEC（无 OPTIONAL_CODEC）。
     */
    public static final Codec<InfusionGunContents> CODEC =
            FluidStack.CODEC.xmap(InfusionGunContents::new, InfusionGunContents::fluid);

    /**
     * 与 1.21 一致：FluidStack 不允许为 null，空内容物用 {@link FluidStack#EMPTY} 表示。
     */
    public InfusionGunContents {
        if (fluid == null) fluid = FluidStack.EMPTY;
    }

    // ========================================================
    // 网络编解码：FriendlyByteBuf
    // ========================================================

    public static InfusionGunContents decode(FriendlyByteBuf buf) {
        return new InfusionGunContents(FluidStack.readFromPacket(buf));
    }

    public void encode(FriendlyByteBuf buf) {
        fluid.writeToPacket(buf);
    }

    // ========================================================
    // NBT 存储
    // ========================================================

    /**
     * 从 ItemStack 的 NBT 中读取 InfusionGunContents；不存在时返回 null。
     *
     * <p>返回 null 是“空枪无内容物”的哨兵值。对外 API 请用
     * {@link com.alben.createhandmade.item.InfusionGunItem#getContents}，
     * 它会把 null 归一成 {@code new InfusionGunContents(FluidStack.EMPTY)}。</p>
     */
    public static InfusionGunContents fromStack(ItemStack holder) {
        CompoundTag tag = holder.getTagElement(NBT_KEY);
        if (tag == null || !tag.contains(FLUID_KEY)) return null;

        CompoundTag fluidTag = tag.getCompound(FLUID_KEY);
        FluidStack fluid = FluidStack.loadFluidStackFromNBT(fluidTag);
        if (fluid == null) fluid = FluidStack.EMPTY;

        return new InfusionGunContents(fluid);
    }

    /** 与 1.21 的“组件永远存在、空值用 EMPTY 表示”语义对齐的安全读取入口。 */
    public static InfusionGunContents fromStackOrEmpty(ItemStack holder) {
        InfusionGunContents contents = fromStack(holder);
        return contents != null ? contents : new InfusionGunContents(FluidStack.EMPTY);
    }

    /** 将 InfusionGunContents 写入 ItemStack 的 NBT；空内容物直接清除。 */
    public void writeToStack(ItemStack holder) {
        if (this.fluid.isEmpty()) {
            clearFromStack(holder);
            return;
        }

        CompoundTag fluidTag = new CompoundTag();
        this.fluid.writeToNBT(fluidTag);

        CompoundTag tag = new CompoundTag();
        tag.put(FLUID_KEY, fluidTag);

        holder.getOrCreateTag().put(NBT_KEY, tag);
    }

    /** 从 ItemStack 的 NBT 中清除 InfusionGunContents。 */
    public static void clearFromStack(ItemStack holder) {
        holder.removeTagKey(NBT_KEY);
    }

    // ========================================================
    // 业务逻辑
    // ========================================================

    public boolean isEmpty() {
        return fluid.isEmpty();
    }

    /** 当前液体量（<b>droplet</b>）。 */
    public int amount() {
        return (int) fluid.getAmount();
    }

    /** 当前剩余空间（<b>droplet</b>）。 */
    public int remaining() {
        return capacity() - (int) fluid.getAmount();
    }

    /** 当前液体量换算成 mB，供 tooltip / HUD 显示（droplet ÷ 81，四舍五入）。 */
    public int amountMb() {
        return (int) Math.round(fluid.getAmount() / (double) DROPLETS_PER_MB);
    }

    /**
     * 累加注入：把 added 加入到现有液体中（同种 / 现有为空时）。
     * 1.20.1 用 new FluidStack(fluid, amount, tag) 替代 1.21 的 copyWithAmount()。
     *
     * <p>added 的 amount 必须已经是 droplet（调用方从 Transfer API / FluidIngredient 拿到的都是 droplet）。</p>
     */
    public InfusionGunContents withFill(FluidStack added) {
        if (added == null || added.isEmpty()) return this;

        if (!fluid.isEmpty() && !FluidStack.areFluidStackTagsEqual(fluid, added)) {
            return this;
        }

        int current = fluid.isEmpty() ? 0 : (int) fluid.getAmount();
        int space = capacity() - current;
        if (space <= 0) return this;

        int toAdd = (int) Math.min(space, added.getAmount());
        if (toAdd <= 0) return this;

        FluidStack base = fluid.isEmpty() ? added : fluid;
        FluidStack result = new FluidStack(base.getFluid(), current + toAdd, base.getTag());
        return new InfusionGunContents(result);
    }

    /**
     * 消耗指定量（amount 为 <b>droplet</b>）。
     * 1.20.1 用 new FluidStack(fluid, amount, tag) 替代 1.21 的 copyWithAmount()。
     */
    public InfusionGunContents withDrain(int amount) {
        if (amount <= 0 || fluid.isEmpty()) return this;
        int actual = (int) Math.min(fluid.getAmount(), (long) amount);
        int remainingAmount = (int) fluid.getAmount() - actual;
        if (remainingAmount <= 0) return new InfusionGunContents(FluidStack.EMPTY);
        FluidStack result = new FluidStack(fluid.getFluid(), remainingAmount, fluid.getTag());
        return new InfusionGunContents(result);
    }

    // ========================================================
    // 值语义（0.6.2 修复，不要回退成引用比较）
    // ========================================================

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof InfusionGunContents other)) return false;

        FluidStack a = this.fluid();
        FluidStack b = other.fluid();
        return a.getFluid() == b.getFluid()
                && a.getAmount() == b.getAmount()
                && Objects.equals(a.getTag(), b.getTag());
    }

    @Override
    public int hashCode() {
        FluidStack f = this.fluid();
        return Objects.hash(f.getFluid(), f.getAmount(), f.getTag());
    }
}