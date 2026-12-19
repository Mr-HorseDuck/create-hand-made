package com.alben.createhandmade.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 客户端追踪：哪些工作盆正在被“搅拌杖”作用。
 * 只在客户端使用，不涉及网络同步。
 */
public class ClientStirringState {

    /** 标记后多少 tick 内视为仍在搅拌（防抖） */
    private static final long WINDOW_TICKS = 5;

    private static final Map<BlockPos, Long> ACTIVE = new HashMap<>();

    /** 由 StirringStatePacket 的处理端在客户端调用（服务端每 4 tick 发一次）。 */
    public static void markStirring(BlockPos pos) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        ACTIVE.put(pos.immutable(), level.getGameTime());
    }

    /**
     * 当前仍在搅拌的所有工作盆坐标，同时把过期条目清掉。
     *
     * <p>返回新列表，调用方可以放心遍历（不会与 {@link #markStirring} 并发改同一个迭代器）。
     * 没有在搅拌时返回共享空列表 —— 本方法在客户端每 tick 的 tick 回调里都会被调用，
     * 绝大多数 tick 都是空，尽量不分配。</p>
     *
     * <p>过滤规则与「是否仍在搅拌」一致：最后一次标记距今超过 {@link #WINDOW_TICKS}
     * 视为结束。另外，{@code age < 0} 的情况（换了存档/维度，level 的 gameTime 比旧标记还小）
     * 也直接作废 —— 否则那个坐标上的盆地会一直“在搅拌”。</p>
     */
    public static List<BlockPos> activePositions() {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            ACTIVE.clear();
            return List.of();
        }

        if (ACTIVE.isEmpty()) {
            return List.of();
        }

        long now = level.getGameTime();
        List<BlockPos> out = new ArrayList<>(ACTIVE.size());
        Iterator<Map.Entry<BlockPos, Long>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Long> entry = it.next();
            long age = now - entry.getValue();
            if (age < 0 || age > WINDOW_TICKS) {
                it.remove();
            } else {
                out.add(entry.getKey());
            }
        }
        return out;
    }

    /** 玩家断开时清空。 */
    public static void clear() {
        ACTIVE.clear();
    }
}
