package com.alben.createhandmade;

import com.alben.createhandmade.item.ModCreativeModeTabs;
import com.alben.createhandmade.item.ModItems;
import com.alben.createhandmade.particle.ModParticleTypes;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.mojang.logging.LogUtils;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.KineticStats;
import com.simibubi.create.foundation.item.TooltipModifier;
import net.createmod.catnip.lang.FontHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;

@Mod(CreateHandMade.MODID)
public class CreateHandMade {
    public static final String MODID = "create_hand_made";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final CreateRegistrate REGISTRATE = CreateRegistrate.create(MODID)
            .defaultCreativeTab((net.minecraft.resources.ResourceKey<net.minecraft.world.item.CreativeModeTab>) null)
            .setTooltipModifierFactory(item -> new ItemDescription.Modifier(item, FontHelper.Palette.STANDARD_CREATE)
                    .andThen(TooltipModifier.mapNull(KineticStats.create(item))));

    public CreateHandMade(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(this::commonSetup);

        ModCreativeModeTabs.register(modEventBus);
        ModDataComponents.register(modEventBus);
        ModLootModifiers.register(modEventBus);

        REGISTRATE.registerEventListeners(modEventBus);
        ModItems.register();

        ModParticleTypes.register(modEventBus);

        // L3 独占层：自定义 RecipeType / RecipeSerializer（见 HandMadeRecipeTypes）
        HandMadeRecipeTypes.register(modEventBus);

        NeoForge.EVENT_BUS.register(this);

        // 服务端权威配置：工具时间参数与开关、附魔来源、首登送手册
        //（连接时由服务端同步给客户端；支持 <存档>/serverconfig/ 按存档覆盖，见 ServerConfig 类注释）
        modContainer.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);

        // 客户端配置：只影响本机界面（配置界面风格开关，见 ClientConfig）
        modContainer.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }

    /**
     * 调试日志：仅当 {@code ServerConfig.debug.enable_debug = true} 时以 INFO 输出。
     * 调用处不用重复写 {@code [HandMade-Debug]} 前缀。
     */
    public static void debug(String format, Object... args) {
        // SERVER 配置在标题界面 / 世界加载前尚未加载，此时直接跳过。
        if (!ServerConfig.SPEC.isLoaded()) return;
        try {
            if (ServerConfig.INSTANCE.debugEnabled.get()) {
                LOGGER.info("[HandMade-Debug] " + format, args);
            }
        } catch (Throwable ignored) {
            // 配置未加载或已卸载：静默跳过
        }
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("HELLO FROM COMMON SETUP");
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("HELLO from server starting");
    }
}