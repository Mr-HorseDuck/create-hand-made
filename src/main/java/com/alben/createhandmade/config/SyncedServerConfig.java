package com.alben.createhandmade.config;

import com.alben.createhandmade.Config;

import java.util.List;

/**
 * 服务端配置在客户端侧的一份镜像。
 *
 * <p>背景：{@link Config} 注册为 {@code ModConfig.Type.SERVER}，多人游戏里客户端根本
 * 读不到（{@code ConfigValue#get()} 在客户端返回的是默认值），于是客户端侧的表现 ——
 * 起手提示音时机、{@code getUseDuration} 算出的使用时长、各种动画周期 —— 会和服务端
 * 实际用的参数不一致。这里的做法是让服务端在玩家登录、配置重载时把参数推给客户端，
 * 客户端各处统一从本类取值。</p>
 *
 * <p>没收到同步时（单人游戏、开发环境、以及服务端自己）自动回落到 {@link Config}，
 * 所以本类两侧都能安全调用，调用方不必判断 {@code isClientSide}。</p>
 */
public final class SyncedServerConfig {

    /** 槽位表长度；{@link #capture()} 与 {@link #apply(int[])} 的顺序必须一致。 */
    private static final int SLOT_COUNT = 18;
    /** 0.8.3-beta 新增槽 18：{@code guidebook.give_on_first_join}（创造栏手册门控也要看服务端值，审计 P3 #27）。 */
    private static final int GUIDEBOOK_SLOT_COUNT = 19;
    /** 0.8.0-beta 及以前客户端认识的槽位数：老服务端只发 14 个，新槽位保持默认。 */
    private static final int LEGACY_SLOT_COUNT = 14;
    /** 0.8.0-beta 的 17 槽报文：包含 13..16（整树砍伐 + 三个禁用分区），不含 17（手套蓄力）。 */
    private static final int DISABLE_PARTITION_SLOT_COUNT = 17;
    /** 手套蓄力时长的配置缺省值（0.8.1-beta 之前没有这一槽时用它）。 */
    private static final int DEFAULT_CRAFTING_GLOVE_CHARGE_TICKS = 16;

    private static volatile boolean synced = false;

    private static volatile boolean enableTreeFelling = true;
    private static volatile int handSawWindupTicks;
    private static volatile int handSawCutTicks;
    private static volatile int pressHammerChargeTicks;
    private static volatile int pressHammerChargeWindowTicks;
    private static volatile int bellowsChargeTicks;
    private static volatile int mortarWindupTicks;
    private static volatile int mortarProcessingTicks;
    private static volatile int mortarPoundCycleTicks;
    private static volatile int crusherMortarWindupTicks;
    private static volatile int crusherMortarProcessingTicks;
    private static volatile int crusherMortarPoundCycleTicks;
    private static volatile int stirringStaffWindupTicks;
    private static volatile int stirringStaffProcessingTicks;
    // 禁用分区（来源 CommonConfig，服务端权威）
    private static volatile boolean disableKubeJs;
    private static volatile boolean disableL3Recipes;
    private static volatile boolean disableBellowsThirdParty;
    // 合成手套（0.8.1-beta 新增槽 17）
    private static volatile int craftingGloveChargeTicks = DEFAULT_CRAFTING_GLOVE_CHARGE_TICKS;
    // 风箱类型覆盖规则（0.8.3-beta / 协议 5 起随 ConfigSyncPacket 下发；字符串列表单独搬运，不进 int 槽）
    private static volatile List<String> bellowsTypeOverrides = List.of();
    // 手册「首次进世界赠送」开关（0.8.3-beta 新增槽 18；创造栏是否摆手册也看它）
    private static volatile boolean giveGuideBookOnFirstJoin = true;

    private SyncedServerConfig() {
    }

    // ================= 同步 =================

    /** 是否已经收到过服务端同步（仅用于排查，取值逻辑不该依赖它）。 */
    public static boolean isSynced() {
        return synced;
    }

    /** 服务端侧取当前配置参数，打包待发。只能在服务端调用（配置此时已加载）。 */
    public static int[] capture() {
        return new int[]{
                Config.INSTANCE.handSawWindupTicks.get(),
                Config.INSTANCE.handSawCutTicks.get(),
                Config.INSTANCE.pressHammerChargeTicks.get(),
                Config.INSTANCE.pressHammerChargeWindowTicks.get(),
                Config.INSTANCE.bellowsChargeTicks.get(),
                Config.INSTANCE.mortarWindupTicks.get(),
                Config.INSTANCE.mortarProcessingTicks.get(),
                Config.INSTANCE.mortarPoundCycleTicks.get(),
                Config.INSTANCE.crusherMortarWindupTicks.get(),
                Config.INSTANCE.crusherMortarProcessingTicks.get(),
                Config.INSTANCE.crusherMortarPoundCycleTicks.get(),
                Config.INSTANCE.stirringStaffWindupTicks.get(),
                Config.INSTANCE.stirringStaffProcessingTicks.get(),
                Config.INSTANCE.enableTreeFelling.get() ? 1 : 0,
                CommonConfig.INSTANCE.disableKubeJs.get() ? 1 : 0,
                CommonConfig.INSTANCE.disableL3Recipes.get() ? 1 : 0,
                CommonConfig.INSTANCE.disableBellowsThirdParty.get() ? 1 : 0,
                Config.INSTANCE.craftingGloveChargeTicks.get(),
                Config.INSTANCE.giveGuideBookOnFirstJoin.get() ? 1 : 0
        };
    }

    /** 服务端侧取风箱类型覆盖规则（{@code bellows.type_overrides}），与 {@link #capture()} 一起打包。 */
    public static List<String> captureOverrides() {
        return List.copyOf(Config.INSTANCE.bellowsTypeOverrides.get());
    }

    /**
     * 客户端收到同步包时调用；长度不足（版本不匹配）直接忽略，回落默认值。
     *
     * <p>分层兼容（槽位只增不改，老服务端发来的短报文照样能用）：</p>
     * <ul>
     *   <li>{@code length >= 14}：读 0..12（时间参数）与 13（整树砍伐）；</li>
     *   <li>{@code length >= 17}：读 13..16（整树砍伐 + 三个禁用分区开关）——
     *       0.8.1-beta 的槽位表变成 18 槽后，17 槽报文不能再按「长度不足」把禁用分区清成 false；</li>
     *   <li>{@code length >= 18}：读 17（合成手套蓄力时长），否则用默认值 16。</li>
     * </ul>
     */
    public static void apply(int[] values) {
        apply(values, List.of());
    }

    /**
     * 协议 5 的同步包：槽位数组 + {@code bellows_type_overrides} 列表一起应用。
     */
    public static void apply(int[] values, List<String> overrides) {
        if (values == null || values.length < LEGACY_SLOT_COUNT) return;

        handSawWindupTicks = values[0];
        handSawCutTicks = values[1];
        pressHammerChargeTicks = values[2];
        pressHammerChargeWindowTicks = values[3];
        bellowsChargeTicks = values[4];
        mortarWindupTicks = values[5];
        mortarProcessingTicks = values[6];
        mortarPoundCycleTicks = values[7];
        crusherMortarWindupTicks = values[8];
        crusherMortarProcessingTicks = values[9];
        crusherMortarPoundCycleTicks = values[10];
        stirringStaffWindupTicks = values[11];
        stirringStaffProcessingTicks = values[12];
        enableTreeFelling = values[13] != 0;

        if (values.length >= DISABLE_PARTITION_SLOT_COUNT) {
            disableKubeJs = values[14] != 0;
            disableL3Recipes = values[15] != 0;
            disableBellowsThirdParty = values[16] != 0;
        } else {
            disableKubeJs = false;
            disableL3Recipes = false;
            disableBellowsThirdParty = false;
        }

        if (values.length >= SLOT_COUNT) {
            craftingGloveChargeTicks = values[17];
        } else {
            craftingGloveChargeTicks = DEFAULT_CRAFTING_GLOVE_CHARGE_TICKS;
        }
        if (values.length >= GUIDEBOOK_SLOT_COUNT) {
            giveGuideBookOnFirstJoin = values[18] != 0;
        } else {
            giveGuideBookOnFirstJoin = true;
        }
        bellowsTypeOverrides = overrides == null ? List.of() : List.copyOf(overrides);

        synced = true;
        onSyncedSettingsChanged();
    }

    /** 断开连接时清空，避免离开多人服务器后进单人游戏仍沿用旧服务端的参数。 */
    public static void reset() {
        synced = false;
        bellowsTypeOverrides = List.of();
        giveGuideBookOnFirstJoin = true;
        onSyncedSettingsChanged();
    }

    /**
     * 同步值发生变化后让依赖「服务端配置」的缓存失效：
     * 配方池的基础配方缓存（BASE_CACHE，epoch 变化即重建）与风箱介质解析缓存。
     */
    private static void onSyncedSettingsChanged() {
        com.alben.createhandmade.recipe.HandMadeRecipePool.invalidateIdCache();
        com.alben.createhandmade.bellows.BellowsMediaRegistry.clearResolveCache();
    }

    // ================= 取值 =================
    // ★ 未同步（单机 / 客户端刚进服）时回落到本地 SERVER 配置。但 SERVER 配置在
    //   CONFIG_LOAD 之前根本没加载，ForgeConfigSpec 的 get() 会抛
    //   IllegalStateException("Cannot get config value before config is loaded.")。
    //   而本模组有若干静态初始化路径（注册期、事件类加载、渲染器构造）会提前问值，
    //   以前就直接崩在类初始化里。统一改成：未加载时读 getDefault()。

    private static int intOf(net.minecraftforge.common.ForgeConfigSpec.IntValue value) {
        return Config.SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    private static boolean boolOf(net.minecraftforge.common.ForgeConfigSpec.BooleanValue value) {
        return Config.SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    public static int handSawWindup() {
        return synced ? handSawWindupTicks : intOf(Config.INSTANCE.handSawWindupTicks);
    }

    /** 是否开启手锯整树砍伐。 */
    public static boolean isTreeFellingEnabled() {
        return synced ? enableTreeFelling : boolOf(Config.INSTANCE.enableTreeFelling);
    }

    public static int handSawCut() {
        return synced ? handSawCutTicks : intOf(Config.INSTANCE.handSawCutTicks);
    }

    public static int pressHammerCharge() {
        return synced ? pressHammerChargeTicks : intOf(Config.INSTANCE.pressHammerChargeTicks);
    }

    public static int pressHammerChargeWindow() {
        return synced ? pressHammerChargeWindowTicks : intOf(Config.INSTANCE.pressHammerChargeWindowTicks);
    }

    public static int bellowsCharge() {
        return synced ? bellowsChargeTicks : intOf(Config.INSTANCE.bellowsChargeTicks);
    }

    public static int mortarWindup() {
        return synced ? mortarWindupTicks : intOf(Config.INSTANCE.mortarWindupTicks);
    }

    public static int mortarProcessing() {
        return synced ? mortarProcessingTicks : intOf(Config.INSTANCE.mortarProcessingTicks);
    }

    public static int mortarPoundCycle() {
        return synced ? mortarPoundCycleTicks : intOf(Config.INSTANCE.mortarPoundCycleTicks);
    }

    public static int crusherMortarWindup() {
        return synced ? crusherMortarWindupTicks : intOf(Config.INSTANCE.crusherMortarWindupTicks);
    }

    public static int crusherMortarProcessing() {
        return synced ? crusherMortarProcessingTicks : intOf(Config.INSTANCE.crusherMortarProcessingTicks);
    }

    public static int crusherMortarPoundCycle() {
        return synced ? crusherMortarPoundCycleTicks : intOf(Config.INSTANCE.crusherMortarPoundCycleTicks);
    }

    public static int stirringStaffWindup() {
        return synced ? stirringStaffWindupTicks : intOf(Config.INSTANCE.stirringStaffWindupTicks);
    }

    public static int stirringStaffProcessing() {
        return synced ? stirringStaffProcessingTicks : intOf(Config.INSTANCE.stirringStaffProcessingTicks);
    }

    /** 合成手套蓄力时长（tick，服务端权威）。 */
    public static int craftingGloveCharge() {
        return synced ? craftingGloveChargeTicks : intOf(Config.INSTANCE.craftingGloveChargeTicks);
    }

    /**
     * {@code bellows.type_overrides}（风箱类型覆盖 / 偏好规则）。
     *
     * <p>这是 SERVER 配置：远程客户端未同步时本机 toml 里是空的、开发环境里 {@code get()} 还会抛，
     * 所以这里与槽位取值同口径——已同步用镜像，未同步且配置已加载读本机值，否则空表。</p>
     */
    public static List<String> bellowsTypeOverrides() {
        if (synced) {
            return bellowsTypeOverrides;
        }
        return Config.SPEC.isLoaded() ? List.copyOf(Config.INSTANCE.bellowsTypeOverrides.get()) : List.of();
    }

    /**
     * 创造模式物品栏要不要列出手册（{@code guidebook.give_on_first_join}，服务端权威）。
     *
     * <p>本机 SERVER 配置已加载（单人 / 集成服务端）时直接读真值——在配置界面改了开关立刻生效，
     * 不用等同步包绕一圈；远程客户端读不到 SERVER 配置，用同步下来的镜像（未同步时按默认 true，
     * 与服务端默认值一致）。（审计 P3 #27：此前远程客户端恒为 true，服务端关了开关创造栏照样摆。）</p>
     */
    public static boolean isGuidebookListedInCreativeTab() {
        if (Config.SPEC.isLoaded()) {
            return Config.INSTANCE.giveGuideBookOnFirstJoin.get();
        }
        return !synced || giveGuideBookOnFirstJoin;
    }

    // ================= 禁用分区（来源 CommonConfig） =================

    /** {@code disable.kubejs}：KubeJS 联动是否禁用。 */
    public static boolean isKubeJsDisabled() {
        if (synced) return disableKubeJs;
        return CommonConfig.SPEC.isLoaded() && CommonConfig.INSTANCE.disableKubeJs.get();
    }

    /** {@code disable.l3_recipes}：三层配方系统是否禁用。 */
    public static boolean isL3RecipesDisabled() {
        if (synced) return disableL3Recipes;
        return CommonConfig.SPEC.isLoaded() && CommonConfig.INSTANCE.disableL3Recipes.get();
    }

    /** {@code disable.bellows_third_party}：风箱第三方兼容是否禁用。 */
    public static boolean isBellowsThirdPartyDisabled() {
        if (synced) return disableBellowsThirdParty;
        return CommonConfig.SPEC.isLoaded() && CommonConfig.INSTANCE.disableBellowsThirdParty.get();
    }
}
