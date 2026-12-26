package com.alben.createhandmade.config;

import net.minecraftforge.common.ForgeConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * CLIENT 配置：只影响本机的配方查看器（JEI / EMI）显示。
 *
 * <p>放在 CLIENT 类型而不是 SERVER：这两个开关只管本机渲染/页面注册，
 * 不影响任何加工逻辑，也不存在「服务端权威」的问题；多人游戏里可以直接改本机配置。</p>
 */
public class ClientConfig {
    public static final ClientConfig INSTANCE;
    public static final ForgeConfigSpec SPEC;

    // ==================== 禁用分区 ====================
    public final ForgeConfigSpec.BooleanValue disableJei;
    public final ForgeConfigSpec.BooleanValue disableEmi;

    static {
        Pair<ClientConfig, ForgeConfigSpec> pair = new ForgeConfigSpec.Builder().configure(ClientConfig::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    private ClientConfig(ForgeConfigSpec.Builder builder) {
        builder.comment("Create: Hand Made 客户端配置",
                        "此文件为 CLIENT 类型：只影响本机的配方查看器显示，不影响任何加工逻辑与玩法")
                .push("create_hand_made");

        // ==================== 禁用分区 ====================
        builder.comment("禁用分区 —— 把本机的配方查看器页面关掉",
                        "false = 正常显示；true = 不注册该查看器的页面")
                .push("disable");

        disableJei = builder
                .comment("禁用 JEI 页面",
                         "true = 不向 JEI 注册本模组的配方分类与配方（玩法照旧，工具照样能用）",
                         "默认: false")
                .define("jei", false);

        disableEmi = builder
                .comment("禁用 EMI 页面",
                         "true = 不向 EMI 注册本模组的配方分类与配方（玩法照旧）",
                         "默认: false")
                .define("emi", false);

        builder.pop(); // disable
        builder.pop(); // create_hand_made
    }
}
