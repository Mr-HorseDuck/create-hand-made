package com.alben.createhandmade.client;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.item.HandSawItem;
import com.alben.createhandmade.item.PressHammerItem;
import com.alben.createhandmade.item.StirringStaffItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端退出世界（退服 / 回主菜单 / 换存档）时清掉工具类里的客户端静态表。
 *
 * <p>为什么需要单独一个类：这些表在客户端侧是 {@code ConcurrentHashMap<UUID, …>} 之类，
 * 清理入口以前都挂在 {@code PlayerEvent.PlayerLoggedOutEvent} 上 —— 那是<b>服务端</b>事件，
 * 客户端（尤其是联机退服、或者中途被踢）不会走那条路径，于是条目会一直留到进程结束，
 * 下次进同一存档时表现为「一进服就在播放动画」这类假状态（审计 T3）。</p>
 */
@Mod.EventBusSubscriber(modid = CreateHandMade.MODID, value = Dist.CLIENT)
public final class ClientLogoutEvents {

    private ClientLogoutEvents() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        HandSawItem.clearClientState();
        StirringStaffItem.clearClientState();
        PressHammerItem.clearClientState();
        // 退出世界后丢掉对旧 RecipeManager 的强引用缓存（审计 P3 #47）
        com.alben.createhandmade.item.ToolRecipeCache.clear();
        com.alben.createhandmade.item.CraftingGloveItem.clearCandidateCache();
        com.alben.createhandmade.item.PointerItem.clearRecipeMemo();
    }
}
