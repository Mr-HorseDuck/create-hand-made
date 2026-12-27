package com.alben.createhandmade.client.config;

import com.alben.createhandmade.Config;
import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.config.ClientConfig;
import com.alben.createhandmade.config.CommonConfig;
import com.alben.createhandmade.config.SyncedServerConfig;
import com.alben.createhandmade.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;

/**
 * 配置界面的「装配」入口：把主配置的 8 页拼出来，最后交给 {@link HandMadeConfigScreen} 渲染。
 *
 * <p>主配置的每一项都直接对着 {@link Config} 里的 {@code ForgeConfigSpec.Value} 读写，
 * 范围与默认值照抄 {@code defineInRange} —— 界面里改不出配置文件不允许的值。</p>
 */
public final class ConfigScreens {

    private static final String P = "config.create_hand_made.";
    private static final String CAT = P + "category.";

    private ConfigScreens() {
    }

    /** 打开配置界面（{@code parent} 为 {@code null} 表示回到游戏）。 */
    public static void open(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(create(parent));
    }

    public static Screen create(Screen parent) {
        boolean readOnly = Minecraft.getInstance().getSingleplayerServer() == null;
        return new HandMadeConfigScreen(parent, buildCategories(), ConfigScreens::saveAll, readOnly);
    }

    // ==================== 分类 ====================

    private static List<ConfigCategorySpec> buildCategories() {
        List<ConfigCategorySpec> categories = new ArrayList<>();

        Config c = Config.INSTANCE;

        categories.add(new ConfigCategorySpec(tr("hand_saw"), List.of(
                bool("hand_saw.enable_tree_felling", true, c.enableTreeFelling,
                        SyncedServerConfig::isTreeFellingEnabled),
                integer("hand_saw.windup_ticks", 0, 200, 10, c.handSawWindupTicks,
                        SyncedServerConfig::handSawWindup),
                integer("hand_saw.cut_ticks", 1, 200, 20, c.handSawCutTicks,
                        SyncedServerConfig::handSawCut)
        )));

        categories.add(new ConfigCategorySpec(tr("press_hammer"), List.of(
                integer("press_hammer.charge_ticks", 1, 200, 15, c.pressHammerChargeTicks,
                        SyncedServerConfig::pressHammerCharge),
                integer("press_hammer.charge_window_ticks", 1, 200, 20, c.pressHammerChargeWindowTicks,
                        SyncedServerConfig::pressHammerChargeWindow),
                integer("press_hammer.crit_damage_percent", 100, 500, 150, c.pressHammerCritDamagePercent)
        )));

        categories.add(new ConfigCategorySpec(tr("infusion_gun"), List.of(
                integer("infusion_gun.capacity", 100, 8000, 1000, c.infusionGunCapacity),
                bool("infusion_gun.clear_on_sneak", true, c.infusionGunClearOnSneak)
        )));

        categories.add(new ConfigCategorySpec(tr("bellows"), List.of(
                integer("bellows.charge_ticks", 1, 200, 10, c.bellowsChargeTicks,
                        SyncedServerConfig::bellowsCharge),
                bool("bellows.process_full_stack", false, c.bellowsProcessFullStack),
                integer("bellows.push_strength", 0, 20, 5, c.bellowsPushStrength),
                integer("bellows.blast_ignite_seconds", 0, 30, 6, c.bellowsBlastIgniteSeconds),
                integer("bellows.smoke_ignite_seconds", 0, 30, 2, c.bellowsSmokeIgniteSeconds),
                integer("bellows.haunting_seconds", 0, 30, 3, c.bellowsHauntingSeconds)
        )));

        categories.add(new ConfigCategorySpec(tr("mortar"), List.of(
                integer("mortar.windup_ticks", 0, 200, 20, c.mortarWindupTicks,
                        SyncedServerConfig::mortarWindup),
                integer("mortar.processing_ticks", 1, 400, 100, c.mortarProcessingTicks,
                        SyncedServerConfig::mortarProcessing),
                integer("mortar.pound_cycle_ticks", 1, 100, 10, c.mortarPoundCycleTicks,
                        SyncedServerConfig::mortarPoundCycle)
        )));

        categories.add(new ConfigCategorySpec(tr("crusher_mortar"), List.of(
                integer("crusher_mortar.windup_ticks", 0, 200, 20, c.crusherMortarWindupTicks,
                        SyncedServerConfig::crusherMortarWindup),
                integer("crusher_mortar.processing_ticks", 1, 400, 50, c.crusherMortarProcessingTicks,
                        SyncedServerConfig::crusherMortarProcessing),
                integer("crusher_mortar.pound_cycle_ticks", 1, 100, 10, c.crusherMortarPoundCycleTicks,
                        SyncedServerConfig::crusherMortarPoundCycle)
        )));

        categories.add(new ConfigCategorySpec(tr("stirring_staff"), List.of(
                integer("stirring_staff.windup_ticks", 0, 200, 8, c.stirringStaffWindupTicks,
                        SyncedServerConfig::stirringStaffWindup),
                integer("stirring_staff.processing_ticks", 1, 400, 60, c.stirringStaffProcessingTicks,
                        SyncedServerConfig::stirringStaffProcessing)
        )));

        categories.add(new ConfigCategorySpec(tr("crafting_glove"), List.of(
                integer("crafting_glove.charge_ticks", 1, 200, 16, c.craftingGloveChargeTicks,
                        SyncedServerConfig::craftingGloveCharge),
                integer("crafting_glove.max_depots", 1, 4096, 256, c.craftingGloveMaxDepots)
        )));

        categories.add(new ConfigCategorySpec(tr("batch_crafting"), List.of(
                bool("batch_crafting.enchanting_table", true, c.batchCraftingEnchantingTable),
                bool("batch_crafting.chest_loot", true, c.batchCraftingChestLoot),
                bool("batch_crafting.villager_trades", true, c.batchCraftingVillagerTrades)
        )));

        // 零碎开关统一收进「其他」，不占左侧分类栏：
        // 这些项一次调完就不会再动，单独占三页反而把常用页挤下去。
        categories.add(new ConfigCategorySpec(tr("other"), List.of(
                bool("guidebook.give_on_first_join", true, c.giveGuideBookOnFirstJoin),
                bool("debug.enable_debug", false, c.debugEnabled),
                bool("debug.verbose_recipe", false, c.debugVerboseRecipe),
                bool("api.fire_tool_used_events", true, c.apiFireToolUsedEvents)
        )));

        // ==================== 禁用分区 ====================
        // COMMON 文件：各端各自加载（不是服务端下发的文件）。所以这里给的是「本机可改」页，
        // 联机时改的是自己这份 toml；真正生效的值由 SyncedServerConfig 从服务端同步过来，
        // 界面显示的是本地文件值，不是服务端在用的值。
        CommonConfig cc = CommonConfig.INSTANCE;
        categories.add(new ConfigCategorySpec(tr("disable"), List.of(
                bool("disable.kubejs", false, cc.disableKubeJs),
                bool("disable.l3_recipes", false, cc.disableL3Recipes),
                bool("disable.bellows_third_party", false, cc.disableBellowsThirdParty)
        ), false));

        // 本机页（CLIENT 文件）：多人游戏里也能直接改自己的查看器开关
        ClientConfig cl = ClientConfig.INSTANCE;
        categories.add(new ConfigCategorySpec(tr("disable_client"), List.of(
                bool("disable.jei", false, cl.disableJei),
                bool("disable.emi", false, cl.disableEmi)
        ), false));

        return categories;
    }

    private static Component tr(String path) {
        return Component.translatable(CAT + path);
    }

    // ==================== 选项构造 ====================

    /**
     * 选项的读值统一走这里：{@code value.get()} 在对应 toml 还没加载时会抛
     * {@code IllegalStateException("Cannot get config value before config is loaded.")}。
     * 典型场景是多人游戏：客户端根本不加载 SERVER 文件（那是服务端独有的），
     * 而界面照样要渲染这一页 —— 以前一进配置界面就崩。
     * 读不到时回落到 {@code mirror}（服务端同步镜像或默认值）。
     */
    private static ConfigOption.Bool bool(String path, boolean defaultValue,
                                          net.minecraftforge.common.ForgeConfigSpec.BooleanValue value) {
        return bool(path, defaultValue, value, () -> defaultValue);
    }

    private static ConfigOption.Bool bool(String path, boolean defaultValue,
                                          net.minecraftforge.common.ForgeConfigSpec.BooleanValue value,
                                          java.util.function.BooleanSupplier mirror) {
        return new ConfigOption.Bool(label(path), tooltip(path), defaultValue,
                () -> {
                    try {
                        return value.get();
                    } catch (Throwable t) {
                        return mirror.getAsBoolean();
                    }
                },
                v -> {
                    try {
                        value.set(v);
                    } catch (Throwable ignored) {
                        // 文件未加载（多人客户端）：只读页，改了也没地方存，直接忽略
                    }
                });
    }

    private static ConfigOption.Int integer(String path, int min, int max, int defaultValue,
                                            net.minecraftforge.common.ForgeConfigSpec.IntValue value) {
        return integer(path, min, max, defaultValue, value, () -> defaultValue);
    }

    private static ConfigOption.Int integer(String path, int min, int max, int defaultValue,
                                            net.minecraftforge.common.ForgeConfigSpec.IntValue value,
                                            java.util.function.IntSupplier mirror) {
        return new ConfigOption.Int(label(path), tooltip(path), min, max, defaultValue,
                () -> {
                    try {
                        return value.get();
                    } catch (Throwable t) {
                        return mirror.getAsInt();
                    }
                },
                v -> {
                    try {
                        value.set(v);
                    } catch (Throwable ignored) {
                        // 同上
                    }
                });
    }

    private static Component label(String path) {
        return Component.translatable(P + path);
    }

    /** 用 {@code path.tooltip}（单行）或 {@code path.tooltip.0/1/2…}（多行）。 */
    private static List<Component> tooltip(String path) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(P + path + ".tooltip.0"));
        lines.add(Component.translatable(P + path + ".tooltip.1"));
        lines.add(Component.translatable(P + path + ".tooltip.2"));
        // 多行键不存在时 translatable 会原样显示键名——这里用「翻译结果等于键名」来剔除
        lines.removeIf(line -> line.getString().equals(P + path + ".tooltip.1")
                || line.getString().equals(P + path + ".tooltip.2")
                || line.getString().equals(P + path + ".tooltip.0"));
        if (lines.isEmpty()) {
            lines.add(Component.translatable(P + path + ".tooltip"));
        }
        return lines;
    }

    // ==================== 保存 ====================

    /**
     * 落盘 + 广播。
     *
     * <p>改值的过程已经写进 {@code ForgeConfigSpec} 的内存值，这里只负责写回 toml；
     * 广播丢回服务端线程执行，因为单人游戏里「客户端线程」并不等于「集成服务端线程」。</p>
     */
    private static void saveAll() {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        boolean singleplayer = server != null;

        // ★ 主配置 / COMMON 配置：只有在单人存档里才加载过，多人游戏里客户端不该去写它们
        if (singleplayer) {
            try {
                Config.SPEC.save();
            } catch (Throwable t) {
                CreateHandMade.LOGGER.error("[HandMade] 保存主配置失败", t);
            }
            try {
                CommonConfig.SPEC.save();
            } catch (Throwable t) {
                CreateHandMade.LOGGER.error("[HandMade] 保存公共配置失败", t);
            }
        }

        // ★ 客户端配置（JEI / EMI 开关）永远可写：多人游戏里也管用
        try {
            ClientConfig.SPEC.save();
        } catch (Throwable t) {
            CreateHandMade.LOGGER.error("[HandMade] 保存客户端配置失败", t);
        }

        if (server != null) {
            server.execute(ModNetwork::broadcastConfigSync);
        }
    }
}
