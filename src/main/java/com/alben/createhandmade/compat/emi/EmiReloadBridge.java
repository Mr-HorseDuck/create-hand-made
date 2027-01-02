package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.CreateHandMade;
import net.minecraftforge.fml.ModList;

/**
 * 客户端专用：服务端配置 / 过滤表同步到达后，请 EMI 重新跑一遍插件注册（{@code EmiPlugin#register}）。
 *
 * <p>为什么需要：EMI 只在自身 reload（进服配方同步、资源重载）时调用插件的 {@code register}；
 * 而本模组的注册门控（{@code disable.l3_recipes} / {@code disable.bellows_third_party}）与 L2 过滤表
 * 依赖登录期才送达的 {@code ConfigSyncPacket} / {@code FilterSyncPacket}。同步包只清配方池缓存、
 * 不会触发 EMI 重载，于是联机首次进服可能按客户端本地默认值注册出不该有的分类页或放行被禁配方（审计 P2 #19）。
 * 在同步应用完后调用 {@code EmiReloadManager.reloadRecipes()}（EMI 1.1.24 公开静态方法，javap 核实），
 * 让 EMI 用最新门控重新收集配方。</p>
 *
 * <p>只在客户端调用（由 {@code ClientPayloadHandler} 调）；没装 EMI 时直接返回，任何异常只记 debug，
 * 绝不影响同步处理本身。</p>
 */
public final class EmiReloadBridge {

    private EmiReloadBridge() {
    }

    public static void requestReload(String reason) {
        if (!ModList.get().isLoaded("emi")) {
            return;
        }
        try {
            dev.emi.emi.runtime.EmiReloadManager.reloadRecipes();
            CreateHandMade.LOGGER.debug("[HandMade-EMI] {} 同步到达，已请求 EMI 重建配方视图", reason);
        } catch (Throwable t) {
            CreateHandMade.LOGGER.debug("[HandMade-EMI] 请求 EMI 重建失败（{}）", reason, t);
        }
    }
}
