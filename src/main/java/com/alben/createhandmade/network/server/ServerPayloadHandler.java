package com.alben.createhandmade.network.server;

import java.util.List;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.network.UpdateServerConfigListPayload;

import net.createmod.catnip.config.ui.ConfigHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端侧的网络包处理（目前只有列表型服务端配置的写入）。
 *
 * <p>与 catnip 的 {@code ServerboundConfigPacket#handle} 保持同一套规则：权限 2、按路径取
 * {@code ValueSpec} 校验、通过才 {@code set} + {@code save}。任何异常都只记日志，不动配置。</p>
 */
public final class ServerPayloadHandler {

    private ServerPayloadHandler() {
    }

    /**
     * 写入一条列表型服务端配置。
     *
     * <p>注意：这是<b>直接改服务端内存 + 落盘</b>，不会主动广播给其他在线玩家
     * （与 catnip 处理标量配置时的行为一致，NeoForge 的 SERVER 配置同步只发生在连接时）。</p>
     */
    @SuppressWarnings("unchecked")
    public static void handleUpdateConfigList(UpdateServerConfigListPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player))
            return;
        if (!player.hasPermissions(2)) {
            CreateHandMade.LOGGER.debug("Ignored config list update from {} (no permission)", player.getName().getString());
            return;
        }

        try {
            ModConfigSpec spec = ConfigHelper.findModConfigSpecFor(ModConfig.Type.SERVER, CreateHandMade.MODID);
            ModConfigSpec.ValueSpec valueSpec = spec.getSpec().getRaw(payload.path());
            ModConfigSpec.ConfigValue<List<? extends String>> configValue =
                    (ModConfigSpec.ConfigValue<List<? extends String>>) spec.getValues().get(payload.path());

            if (valueSpec == null || configValue == null) {
                CreateHandMade.LOGGER.warn("Config list update for unknown path '{}' ignored", payload.path());
                return;
            }
            if (!valueSpec.test(payload.values())) {
                CreateHandMade.LOGGER.warn("Config list update for '{}' rejected by validator: {}",
                        payload.path(), payload.values());
                return;
            }

            configValue.set(payload.values());
            configValue.save();
            CreateHandMade.LOGGER.debug("Server config list '{}' updated by {} ({} entries)",
                    payload.path(), player.getName().getString(), payload.values().size());
        } catch (Exception e) {
            CreateHandMade.LOGGER.warn("Failed to apply config list update for '{}'", payload.path(), e);
        }
    }
}
