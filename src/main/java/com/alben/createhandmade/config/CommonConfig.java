package com.alben.createhandmade.config;

import net.minecraftforge.common.ForgeConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * COMMON 配置：服务端权威的「禁用分区」开关。
 *
 * <p>为什么这几项放 COMMON 而不是 SERVER：
 * 「禁用 KubeJS Create 支持」需要门控 KubeJS 配方 schema 的注册，而 KubeJS 在
 * {@code FMLLoadCompleteEvent} 里调 {@code RecipeNamespace.getAll()} 一次性触发
 * {@code registerRecipeSchemas}；此时 SERVER 配置尚未加载（Forge 的加载顺序是
 * CONSTRUCT → CONFIG_LOAD（CLIENT + COMMON）→ COMMON_SETUP → SIDED_SETUP →
 * LOAD_COMPLETE）。COMMON 配置在 CONFIG_LOAD 阶段就已读完，只有它读得到。</p>
 *
 * <p>运行时所有读取统一走 {@link SyncedServerConfig}：服务端用本机 COMMON 值，
 * 客户端用登录/配置重载时同步下来的服务端值。因此联机时客户端本地的 COMMON 文件
 * 不会影响玩法与 JEI/EMI 展示，仍然是服务端权威。</p>
 *
 * <p>注意：COMMON 配置按安装生效（单人游戏里不随存档走）。{@code disable.kubejs} 只在
 * 启动时读取一次，改了要重启游戏；其余开关配置重载即可生效。</p>
 */
public class CommonConfig {
    public static final CommonConfig INSTANCE;
    public static final ForgeConfigSpec SPEC;

    // ==================== 禁用分区 ====================
    public final ForgeConfigSpec.BooleanValue disableKubeJs;
    public final ForgeConfigSpec.BooleanValue disableL3Recipes;
    public final ForgeConfigSpec.BooleanValue disableBellowsThirdParty;

    static {
        Pair<CommonConfig, ForgeConfigSpec> pair = new ForgeConfigSpec.Builder().configure(CommonConfig::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    private CommonConfig(ForgeConfigSpec.Builder builder) {
        builder.comment("Create: Hand Made 公共配置",
                        "此文件为 COMMON 类型：禁用分区以服务端为权威，并会同步给客户端（联机时客户端本地改动不影响玩法）",
                        "注意：COMMON 配置按安装生效，单人游戏里不随存档走",
                        "disable.kubejs 只在启动时读取一次（KubeJS 的配方 schema 只注册一次），改了要重启游戏")
                .push("create_hand_made");

        // ==================== 禁用分区 ====================
        builder.comment("禁用分区 —— 把某一块功能整体关掉",
                        "false = 保持原样启用；true = 禁用该功能",
                        "以服务端为权威并同步给客户端，保证 JEI / EMI 的显示跟着服务端走")
                .push("disable");

        disableKubeJs = builder
                .comment("禁用 KubeJS Create 支持（KubeJS 联动）",
                         "true = 不向 KubeJS 注册本模组的配方 schema（脚本里 create_hand_made.tool_recipe / bellows_recipe 会变成未知配方类型）",
                         "     也不再派发 HandMadeEvents.toolFilter 事件，KubeJS 写进配方池的过滤表全部忽略",
                         "只在启动时读取一次：改了需要重启游戏",
                         "默认: false")
                .define("kubejs", false);

        disableL3Recipes = builder
                .comment("禁用单独的三层配方系统",
                         "true = 本模组自有的四类配方（stonecutting_recipe / tool_recipe / bellows_recipe / hand_sequenced_assembly）全部忽略",
                         "     工具只使用 Create 原生配方与二层过滤，JEI / EMI 也不再显示这些配方分类",
                         "配方文件仍可被数据包加载，只是不参与任何加工",
                         "默认: false")
                .define("l3_recipes", false);

        disableBellowsThirdParty = builder
                .comment("禁用风箱的第三方兼容",
                         "true = 风箱只认 Create 原生的四种鼓风类型（blasting / smoking / haunting / splashing）及其触媒",
                         "     不扫描第三方模组注册的 fan_type 与鼓风触媒标签，JEI / EMI 的第三方兼容页也不注册",
                         "bellows.type_overrides 对原生类型的覆盖仍然生效",
                         "默认: false")
                .define("bellows_third_party", false);

        builder.pop(); // disable
        builder.pop(); // create_hand_made
    }

    /** 启动早期（尚未加载 COMMON 配置）读取 KubeJS 开关：未加载时按「未禁用」处理。 */
    public static boolean isKubeJsDisabledInFile() {
        return SPEC.isLoaded() && INSTANCE.disableKubeJs.get();
    }
}
