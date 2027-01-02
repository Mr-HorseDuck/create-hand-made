package com.alben.createhandmade.network;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 → 客户端：把 L2 过滤表（数据包 {@code handmade/filter/*.json} + KubeJS 禁用表）同步给客户端。
 *
 * <p>为什么需要这个包：过滤表在服务端由数据包决定，而<b>客户端的 ServerData 不包含
 * 服务端的数据包</b>，所以联机时客户端的 {@code FILTER_MAP} 永远是空的 ——
 * 被服务端屏蔽掉的配方在 JEI/EMI 里照样显示，点进去却做不出来（审计 R2）。</p>
 *
 * <p>条目格式：数据包来源 {@code "<tool id>|<配方 id>"}（例如
 * {@code hand_saw|create:cutting/andesite_alloy}）；KubeJS 来源带前缀
 * {@code "kube:<tool id>|<配方 id>"} / {@code "kubemod:<tool id>|<mod namespace>"}，
 * 解析见 {@link com.alben.createhandmade.recipe.HandMadeRecipePool#importFilters(List)}。</p>
 */
public class FilterSyncPacket {

    /** 解码时的条目数上限：挡坏包的巨额预分配（正常包是几十条；审计 P3 #30）。 */
    private static final int MAX_ENTRIES = 8192;

    private final List<String> entries;

    public FilterSyncPacket(List<String> entries) {
        this.entries = entries == null ? List.of() : List.copyOf(entries);
    }

    public FilterSyncPacket(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) {
            throw new IllegalArgumentException("FilterSyncPacket: bad entry count " + size);
        }
        List<String> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(buf.readUtf());
        }
        this.entries = List.copyOf(list);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entries.size());
        for (String entry : entries) {
            buf.writeUtf(entry);
        }
    }

    public List<String> entries() {
        return entries;
    }
}
