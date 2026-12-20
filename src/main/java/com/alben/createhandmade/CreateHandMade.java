package com.alben.createhandmade;

import com.alben.createhandmade.config.ClientConfig;
import com.alben.createhandmade.config.CommonConfig;
import com.alben.createhandmade.registry.ModRegistries;
import com.alben.createhandmade.registry.ModItems;
import com.alben.createhandmade.network.ModNetwork;
import com.alben.createhandmade.particle.ModParticleTypes;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.mojang.logging.LogUtils;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.KineticStats;
import com.simibubi.create.foundation.item.TooltipModifier;
import net.createmod.catnip.lang.FontHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(CreateHandMade.MODID)
public class CreateHandMade {
    public static final String MODID = "create_hand_made";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final CreateRegistrate REGISTRATE = CreateRegistrate.create(MODID)
            .defaultCreativeTab((ResourceKey<CreativeModeTab>) null)
            .setTooltipModifierFactory(item -> new ItemDescription.Modifier(item, FontHelper.Palette.STANDARD_CREATE)
                    .andThen(TooltipModifier.mapNull(KineticStats.create(item))));

    public CreateHandMade() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        modEventBus.addListener(this::commonSetup);

        ModRegistries.CreativeTabs.register(modEventBus);

        REGISTRATE.registerEventListeners(modEventBus);
        ModItems.register();

        ModParticleTypes.register(modEventBus);

        ModNetwork.register();

        // ★ 附魔注册
        ModRegistries.Enchantments.register(modEventBus);

        // ★ 配方类型注册（tool_recipe / stonecutting_recipe / bellows_recipe）
        HandMadeRecipeTypes.register(modEventBus);

        // ★ 战利品修改器注册（批量加工附魔书进宝箱）
        ModRegistries.LootModifiers.register(modEventBus);

        // 注册到 Forge 事件总线
        MinecraftForge.EVENT_BUS.register(this);

        // 使用 ModLoadingContext 注册配置
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, Config.SPEC);
        // 禁用分区：COMMON（服务端权威，需在 CONFIG_LOAD 阶段可读）+ CLIENT（本机 JEI/EMI 开关）
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, CommonConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }

    /**
     * ★ 调试日志：仅当 Config.debugEnabled = true 时输出。
     *   用于排查加工逻辑 / 指杆标记 / 配方查询问题。
     *   调用处无需重复写 "[HandMade-Debug]" 前缀，本方法自动加。
     */
    public static void debug(String format, Object... args) {
        // Config 是 SERVER 配置，初始化/主菜单阶段可能还没加载；开发环境 get() 会抛异常
        if (!Config.SPEC.isLoaded()) return;
        if (Config.INSTANCE.debugEnabled.get()) {
            LOGGER.info("[HandMade-Debug] " + format, args);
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