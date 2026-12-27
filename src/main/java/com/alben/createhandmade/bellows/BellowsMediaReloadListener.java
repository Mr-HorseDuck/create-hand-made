package com.alben.createhandmade.bellows;

import com.alben.createhandmade.CreateHandMade;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class BellowsMediaReloadListener extends SimpleJsonResourceReloadListener {

    public static final String DIRECTORY = "bellows_media";

    public BellowsMediaReloadListener() {
        super(new Gson(), DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries,
                         ResourceManager manager, ProfilerFiller profiler) {
        applyEntries(entries);
        BellowsMediaRegistry.autoDiscover();
    }

    /** 解析并发布数据包里的条目（服务端与客户端共用）。 */
    protected void applyEntries(Map<ResourceLocation, JsonElement> entries) {
        List<BellowsMediaEntry> parsed = new ArrayList<>();

        for (Map.Entry<ResourceLocation, JsonElement> e : entries.entrySet()) {
            try {
                BellowsMediaEntry entry = BellowsMediaEntry.CODEC
                        .parse(JsonOps.INSTANCE, e.getValue())
                        .getOrThrow(false, s -> {});
                parsed.add(entry);
            } catch (Exception ex) {
                CreateHandMade.LOGGER.error("Failed to parse bellows media: {}", e.getKey(), ex);
            }
        }

        BellowsMediaRegistry.reloadData(parsed);
    }

    /**
     * 客户端版本：只重载数据包条目，<b>不</b>立即自动发现。
     *
     * <p>客户端注册的 reload listener 拿不到 AddReloadListenerEvent，{@code DATA_ENTRIES} 在
     * 客户端原本一直是空的（专用服客户端上 JEI 触媒槽全空）。这里补上客户端重载。</p>
     *
     * <p>自动发现要读物品/方块/流体标签，而标签由另一个 reload listener 应用，两者的 apply
     * 先后顺序并不保证 —— 抢在标签之前扫会得到一张空表并把它锁死（{@code autoDiscovered}）。
     * 所以客户端不在重载期扫描，改由首次查询时的 {@code ensureAutoDiscovered()} 懒跑，
     * 那时标签一定已经就位。</p>
     */
    public static final class ClientOnly extends BellowsMediaReloadListener {
        @Override
        protected void apply(Map<ResourceLocation, JsonElement> entries,
                             ResourceManager manager, ProfilerFiller profiler) {
            applyEntries(entries);
        }
    }
}