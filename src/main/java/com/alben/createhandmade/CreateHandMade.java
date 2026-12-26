package com.alben.createhandmade;

import com.alben.createhandmade.bellows.BellowsMediaEvents;
import com.alben.createhandmade.command.HandMadeCommands;
import com.alben.createhandmade.config.ClientConfig;
import com.alben.createhandmade.config.CommonConfig;
import com.alben.createhandmade.guidebook.GuideBookGiver;
import com.alben.createhandmade.recipe.HandMadeRecipeLoader;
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
import fuzs.forgeconfigapiport.api.config.v2.ForgeConfigRegistry;
import net.createmod.catnip.lang.FontHelper;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

/**
 * Create: Hand Made 主入口（Fabric）。
 *
 * // PORT NOTE: Forge 的 {@code @Mod} 类 + 构造器里的事件总线接线，在 Fabric 上改为
 * // PORT NOTE: {@link ModInitializer#onInitialize()}。两条 Forge 事件被就地替换：
 * // PORT NOTE:   - FMLCommonSetupEvent      -> onInitialize() 内的直接调用
 * // PORT NOTE:   - ServerStartingEvent       -> ServerLifecycleEvents.SERVER_STARTING
 * // PORT NOTE:   - ModLoadingContext.registerConfig -> ForgeConfigRegistry.INSTANCE.register (ForgeConfigApiPort)
 * // PORT NOTE: REGISTRATE.registerEventListeners(modBus) 在 Fabric 上不存在，改为末尾 REGISTRATE.register()
 * // PORT NOTE: （已 javap 确认 AbstractRegistrate#register() 为 public void，会把 builder 投递到注册表/创造栏）。
 */
public class CreateHandMade implements ModInitializer {
    public static final String MODID = "create_hand_made";
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * // PORT NOTE: 链式调用与 Forge 版逐字一致：派生的 AbstractRegistrate 暴露
     * // PORT NOTE: customRenderedItem(...) / setTooltipModifierFactory(...) 等 create 专属方法。
     */
    public static final CreateRegistrate REGISTRATE = CreateRegistrate.create(MODID)
            .defaultCreativeTab((ResourceKey<CreativeModeTab>) null)
            // ItemDescription 与 KineticStats 是 common 侧 TooltipModifier，不引用任何客户端类
            .setTooltipModifierFactory(item -> new ItemDescription.Modifier(item, FontHelper.Palette.STANDARD_CREATE)
                    .andThen(TooltipModifier.mapNull(KineticStats.create(item))));

    @Override
    public void onInitialize() {
        // 配置注册提前到最前：任何 Config.INSTANCE.xxx.get() 都依赖 SPEC 已挂到 fcap 上
        ForgeConfigRegistry.INSTANCE.register(MODID, ModConfig.Type.SERVER, Config.SPEC);
        // 禁用分区：COMMON（服务端权威，需在 CONFIG_LOAD 阶段可读）+ CLIENT（本机 JEI/EMI 开关）
        ForgeConfigRegistry.INSTANCE.register(MODID, ModConfig.Type.COMMON, CommonConfig.SPEC);
        ForgeConfigRegistry.INSTANCE.register(MODID, ModConfig.Type.CLIENT, ClientConfig.SPEC);

        // 注册顺序与 Forge 版构造器保持一致（创造栏 -> 物品 -> 粒子 -> 网络 -> 附魔 -> 配方类型）
        // 创造栏必须先于其它注册存在，REGISTRATE.register() 才会把物品投递进该栏
        ModRegistries.CreativeTabs.register();
        ModItems.register();
        ModParticleTypes.register();
        ModNetwork.register();
        ModRegistries.Enchantments.register();
        HandMadeRecipeTypes.register();

        // 风箱传输介质：注册数据包重载监听器 + SERVER_STARTED 自动发现（幂等，见 port-bellows 段）
        BellowsMediaEvents.register();

        // L2 数据包过滤层（原 @Mod.EventBusSubscriber 自动注册 -> 显式挂到 SERVER_DATA 重载列表）
        HandMadeRecipeLoader.register();

        // /chm 命令树（原 RegisterCommandsEvent -> CommandRegistrationCallback）
        HandMadeCommands.register();

        // 首次进服发手册 + 死亡重生迁移「已赠送」标记
        GuideBookGiver.register();

        // 工具类物品的 Fabric 事件回调（替代 Forge 的 @Mod.EventBusSubscriber；各自幂等）
        com.alben.createhandmade.item.BellowsItem.register();
        com.alben.createhandmade.item.CraftingGloveItem.register();
        com.alben.createhandmade.item.HandSawItem.register();
        com.alben.createhandmade.item.InfusionGunItem.register();
        com.alben.createhandmade.item.PointerItem.register();
        com.alben.createhandmade.item.PressHammerItem.register();
        com.alben.createhandmade.item.StirringStaffItem.register();

        // 对应 Forge 的 ServerStartingEvent
        ServerLifecycleEvents.SERVER_STARTING.register(server -> LOGGER.info("HELLO from server starting"));

        LOGGER.info("HELLO FROM COMMON SETUP");

        // 战利品修饰器（批量加工附魔书进宝箱）：Fabric 侧是 LootTableEvents.MODIFY 钩子
        ModRegistries.LootModifiers.register();

        // 书商的固定交易（I/II/III 级附魔书）：Fabric 侧是 TradeOfferHelper 的列表工厂
        com.alben.createhandmade.enchantment.BatchCraftingTrades.register();

        // 必须最后调用：遍历已注册的 builder，写入 BuiltInRegistries 与创造栏
        REGISTRATE.register();
    }

    public static void debug(String format, Object... args) {
        if (!Config.SPEC.isLoaded()) {
            return;
        }
        if (!Config.INSTANCE.debugEnabled.get()) {
            return;
        }
        LOGGER.info("[HandMade-Debug] " + format, args);
    }
}
