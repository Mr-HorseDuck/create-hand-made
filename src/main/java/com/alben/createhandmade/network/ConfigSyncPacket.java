package com.alben.createhandmade.network;

import com.alben.createhandmade.config.SyncedServerConfig;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 → 客户端：把 SERVER 配置里的工具时间参数推给客户端。
 *
 * <p>槽位含义与打包顺序见 {@link SyncedServerConfig#capture()} / {@link SyncedServerConfig#apply(int[])}，
 * 本类只负责搬运 int 数组，不解释内容。</p>
 *
 * <p>协议 5 起还附带 {@code bellows_type_overrides} 的字符串列表（风箱类型覆盖 / 偏好规则）：
 * 它决定客户端「能不能循环切类型 / 选哪种触媒」，以前客户端读不到 SERVER 配置只能拿空表，
 * 双端口径分叉（审计 P2 #21）。</p>
 */
public class ConfigSyncPacket {

    /** 解码时 bellows_type_overrides 的条目数上限：挡坏包的巨额预分配。 */
    private static final int MAX_OVERRIDES = 4096;

    private final int[] values;
    private final List<String> bellowsTypeOverrides;

    public ConfigSyncPacket(int[] values, List<String> bellowsTypeOverrides) {
        this.values = values;
        this.bellowsTypeOverrides = bellowsTypeOverrides == null ? List.of() : List.copyOf(bellowsTypeOverrides);
    }

    public ConfigSyncPacket(FriendlyByteBuf buf) {
        this.values = buf.readVarIntArray();
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_OVERRIDES) {
            throw new IllegalArgumentException("ConfigSyncPacket: bad override count " + size);
        }
        List<String> overrides = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            overrides.add(buf.readUtf());
        }
        this.bellowsTypeOverrides = List.copyOf(overrides);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarIntArray(this.values);
        buf.writeVarInt(this.bellowsTypeOverrides.size());
        for (String override : this.bellowsTypeOverrides) {
            buf.writeUtf(override);
        }
    }

    public int[] values() {
        return values;
    }

    public List<String> bellowsTypeOverrides() {
        return bellowsTypeOverrides;
    }
}
