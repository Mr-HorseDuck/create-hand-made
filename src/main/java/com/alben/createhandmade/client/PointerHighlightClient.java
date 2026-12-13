package com.alben.createhandmade.client;

import com.alben.createhandmade.item.PointerItem;
import com.simibubi.create.AllSpecialTextures;
import net.createmod.catnip.outliner.Outliner;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.Shapes;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * 指杆（PointerItem）的方块高亮。
 *
 * <p>PORT NOTE（Forge → Fabric）：旧的 {@code @Mod.EventBusSubscriber} +
 * {@code TickEvent.ClientTickEvent} 改为 {@link #register()} 挂到
 * {@code ClientTickEvents#END_CLIENT_TICK}（语义都是"客户端 tick 末尾"）。
 * 因为 Forge 的事件类型不存在了，{@code onClientTick(TickEvent.ClientTickEvent)}
 * 的形参无法保留，改为无参版本 —— 唯一调用点就是 {@link #register()} 里那个 lambda。</p>
 */
public class PointerHighlightClient {

    private static final Map<Integer, BlockPos> HIGHLIGHTS = new HashMap<>();

    private static boolean registered;

    /** 注册客户端 tick 回调。幂等：重复调用不会重复注册。 */
    public static void register() {
        if (registered) return;
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(client -> onClientTick());
    }

    public static void setHighlight(int color, BlockPos pos) {
        HIGHLIGHTS.put(color, pos.immutable());
    }

    public static void clearAll() {
        HIGHLIGHTS.clear();
    }

    @Nullable
    public static BlockPos getHighlight(int color) {
        return HIGHLIGHTS.get(color);
    }

    public static boolean hasHighlight(int color) {
        return HIGHLIGHTS.containsKey(color);
    }

    /** 每个客户端 tick 末尾调用（由 {@link #register()} 挂到 END_CLIENT_TICK）。 */
    public static void onClientTick() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;

        // ★ 主手不是指杆时清除所有高亮
        if (!(player.getMainHandItem().getItem() instanceof PointerItem)) {
            HIGHLIGHTS.clear();
            return;
        }

        if (HIGHLIGHTS.isEmpty()) return;

        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        for (Map.Entry<Integer, BlockPos> entry : HIGHLIGHTS.entrySet()) {
            BlockPos pos = entry.getValue();
            if (!level.isLoaded(pos)) continue;

            String key = "pointer_highlight_" + entry.getKey();
            Outliner.getInstance()
                    .showAABB(key, Shapes.block().bounds().move(pos), 2)
                    .lineWidth(1 / 32f)
                    .colored(0xFF000000 | entry.getKey())
                    .withFaceTexture(AllSpecialTextures.SELECTION);
        }
    }
}
