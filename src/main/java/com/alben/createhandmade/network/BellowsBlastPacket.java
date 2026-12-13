package com.alben.createhandmade.network;

import com.alben.createhandmade.network.client.ClientPayloadHandler;
import com.simibubi.create.foundation.networking.SimplePacketBase;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 风箱气流包（S2C）：射线路径 + 末端爆发的全部参数。
 *
 * <p>{@code pos} 可为 null（有些爆发没有落点），用 {@code writeBoolean + writeBlockPos} 组合表达；
 * {@code List<ItemStack>} 用 {@code writeItem / readItem}（自动处理 NBT 与空栈），
 * List 手动写 size + 循环。</p>
 *
 * <p>注：原作 {@code pos} 上有 {@code @Nullable}；Fabric 侧注解库来源不一（create 走 jetbrains，
 * 本工程多数文件用 javax），为免引入编译期依赖，这里只在 javadoc 里注明可空。</p>
 */
public class BellowsBlastPacket extends SimplePacketBase {


    private final BlockPos pos;
    private final double originX, originY, originZ;
    private final double targetX, targetY, targetZ;
    private final List<ItemStack> stacks;
    private final String typeId;
    private final boolean spawnBlast;

    public BellowsBlastPacket(BlockPos pos,
                              double originX, double originY, double originZ,
                              double targetX, double targetY, double targetZ,
                              List<ItemStack> stacks,
                              String typeId,
                              boolean spawnBlast) {
        this.pos = pos;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.targetX = targetX;
        this.targetY = targetY;
        this.targetZ = targetZ;
        this.stacks = stacks;
        this.typeId = typeId;
        this.spawnBlast = spawnBlast;
    }

    // ================= 解码构造器 =================

    public BellowsBlastPacket(FriendlyByteBuf buf) {
        // 可空 BlockPos：先读 boolean 判断，再读坐标
        boolean hasPos = buf.readBoolean();
        this.pos = hasPos ? buf.readBlockPos() : null;

        this.originX = buf.readDouble();
        this.originY = buf.readDouble();
        this.originZ = buf.readDouble();
        this.targetX = buf.readDouble();
        this.targetY = buf.readDouble();
        this.targetZ = buf.readDouble();

        // List<ItemStack> 手动循环解码
        int stackCount = buf.readVarInt();
        List<ItemStack> decoded = new ArrayList<>(stackCount);
        for (int i = 0; i < stackCount; i++) {
            decoded.add(buf.readItem());
        }
        this.stacks = decoded;

        this.typeId = buf.readUtf();
        this.spawnBlast = buf.readBoolean();
    }

    // ================= 编解码 =================

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBoolean(pos != null);
        if (pos != null) {
            buf.writeBlockPos(pos);
        }

        buf.writeDouble(originX);
        buf.writeDouble(originY);
        buf.writeDouble(originZ);
        buf.writeDouble(targetX);
        buf.writeDouble(targetY);
        buf.writeDouble(targetZ);

        buf.writeVarInt(stacks.size());
        for (ItemStack s : stacks) {
            buf.writeItem(s);
        }

        buf.writeUtf(typeId);
        buf.writeBoolean(spawnBlast);
    }

    @Override
    public boolean handle(SimplePacketBase.Context context) {
        context.enqueueWork(() -> ClientPayloadHandler.handleBellowsBlast(this));
        return true;
    }

    // ================= 访问器 =================


    public BlockPos pos() { return pos; }
    public double originX() { return originX; }
    public double originY() { return originY; }
    public double originZ() { return originZ; }
    public double targetX() { return targetX; }
    public double targetY() { return targetY; }
    public double targetZ() { return targetZ; }
    public List<ItemStack> stacks() { return stacks; }
    public String typeId() { return typeId; }
    public boolean spawnBlast() { return spawnBlast; }
}
