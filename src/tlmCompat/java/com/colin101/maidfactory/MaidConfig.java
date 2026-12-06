package com.colin101.maidfactory;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import org.apache.commons.lang3.tuple.Pair;

/**
 * 女仆兼容运行时配置。
 * ★ 由 CreateHandMade 主类通过反射调用 registerSpec()，避免 main 编译时依赖 tlmCompat。
 *
 * <p>★ 注册类型为 {@link ModConfig.Type#SERVER}，与主配置 {@code Config} 对齐：
 * 单人游戏由集成的服务端加载、可在本模组自带的配置界面（Mods 列表 → 配置，或 /chm config）里改；
 * 多人游戏里客户端只读，
 * 以服务端为准。文件位于存档的 {@code serverconfig/create_hand_made-maid-server.toml}。</p>
 *
 * <p>注意：女仆兼容的屏蔽名单 {@code blocked_mods} 不在这里。它在 mod 初始化阶段（TLM
 * 的 {@code addMaidTask}）就要判定，那时 SERVER 配置还没加载；现已直接写死在
 * {@code HandMadeMaidExtension.BLOCKED_MODS}，不再开放配置。</p>
 */
public class MaidConfig {

    public static final MaidConfig INSTANCE;
    public static final ForgeConfigSpec SPEC;

    public final ForgeConfigSpec.DoubleValue maidSearchRadius;
    public final ForgeConfigSpec.IntValue maidPressHammerCooldown;
    public final ForgeConfigSpec.IntValue maidInfusionGunCooldown;
    public final ForgeConfigSpec.IntValue maidHandSawCooldown;
    public final ForgeConfigSpec.IntValue maidBellowsCooldown;
    public final ForgeConfigSpec.IntValue maidPointerDeployCooldown;
    public final ForgeConfigSpec.IntValue maidStirringStaffCooldown;
    public final ForgeConfigSpec.IntValue maidMortarCooldown;
    public final ForgeConfigSpec.IntValue maidParticleLevel;

    public final ForgeConfigSpec.BooleanValue maidEnablePressHammer;
    public final ForgeConfigSpec.BooleanValue maidEnableInfusionGun;
    public final ForgeConfigSpec.BooleanValue maidEnableHandSaw;
    public final ForgeConfigSpec.BooleanValue maidEnableStirringStaff;
    public final ForgeConfigSpec.BooleanValue maidEnableMortar;
    public final ForgeConfigSpec.BooleanValue maidEnableCrusherMortar;
    public final ForgeConfigSpec.BooleanValue maidEnableBellows;
    public final ForgeConfigSpec.BooleanValue maidEnablePointer;

    static {
        Pair<MaidConfig, ForgeConfigSpec> pair = new ForgeConfigSpec.Builder().configure(MaidConfig::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    private MaidConfig(ForgeConfigSpec.Builder builder) {
        builder.comment("车万女仆兼容设置").push("maid");

        maidSearchRadius = builder
                .comment("女仆与容器/工作方块的最大交互距离（格）",
                         "作用于：指杆标记（冲压锤/手锯/灌注枪液体搬运/搅拌杖/风箱/指杆部署）",
                         "默认: 8.0")
                .defineInRange("search_radius", 8.0, 1.0, 32.0);

        maidPressHammerCooldown = builder
                .comment("女仆使用冲压锤后的冷却时间（tick）",
                         "默认: 16")
                .defineInRange("press_hammer_cooldown", 16, 1, 200);

        maidInfusionGunCooldown = builder
                .comment("女仆使用灌注枪后的冷却时间（tick）",
                         "灌注枪只在指杆指定的抽/注/过剩目标之间搬运",
                         "默认: 16")
                .defineInRange("infusion_gun_cooldown", 16, 1, 200);

        maidHandSawCooldown = builder
                .comment("女仆使用手锯后的冷却时间（tick）",
                         "默认: 20")
                .defineInRange("hand_saw_cooldown", 20, 1, 400);

        maidBellowsCooldown = builder
                .comment("女仆使用风箱后的冷却时间（tick）",
                         "默认: 16")
                .defineInRange("bellows_cooldown", 16, 1, 200);

        maidPointerDeployCooldown = builder
                .comment("女仆使用指杆部署后的冷却时间（tick）",
                         "默认: 16")
                .defineInRange("pointer_deploy_cooldown", 16, 1, 200);

        maidStirringStaffCooldown = builder
                .comment("女仆使用搅拌杖后的冷却时间（tick）",
                         "默认: 16")
                .defineInRange("stirring_staff_cooldown", 16, 1, 200);

        maidMortarCooldown = builder
                .comment("女仆使用研钵/碾钵后的冷却时间（tick）",
                         "两者共用此配置",
                         "默认: 60")
                .defineInRange("mortar_cooldown", 60, 1, 400);

        maidParticleLevel = builder
                .comment("女仆加工粒子数量等级（1-5）",
                         "1 = 最少，3 = 默认，5 = 最多",
                         "所有女仆行为的粒子数量统一按此等级缩放",
                         "默认: 3")
                .defineInRange("particle_level", 3, 1, 5);

        maidEnablePressHammer = toolEnabled(builder, "press_hammer", "冲压锤");
        maidEnableInfusionGun = toolEnabled(builder, "infusion_gun", "灌注枪（液体搬运）");
        maidEnableHandSaw = toolEnabled(builder, "hand_saw", "手锯");
        maidEnableStirringStaff = toolEnabled(builder, "stirring_staff", "搅拌杖");
        maidEnableMortar = toolEnabled(builder, "mortar", "研钵");
        maidEnableCrusherMortar = toolEnabled(builder, "crusher_mortar", "碾钵");
        maidEnableBellows = toolEnabled(builder, "bellows", "风箱");
        maidEnablePointer = toolEnabled(builder, "pointer", "指杆（部署）");

        builder.pop();
    }

    /**
     * 按工具开/关女仆行为。关掉后那个行为在 {@code tryStart} 第一步就退出，
     * 女仆不会再去碰这类工具（比原来的「整模组黑名单」精细）。
     */
    private static ForgeConfigSpec.BooleanValue toolEnabled(ForgeConfigSpec.Builder builder,
                                                            String toolId, String toolName) {
        return builder
                .comment("是否允许女仆使用" + toolName,
                         "false = 女仆不会主动用这件工具加工（工具留在手上也不动手）",
                         "默认: true")
                .define("enable_" + toolId, true);
    }

    /**
     * 由主类通过反射调用。
     * 注册独立的 SERVER 配置文件：<存档>/serverconfig/create_hand_made-maid-server.toml
     */
    public static void registerSpec() {
        ModLoadingContext.get().registerConfig(
                ModConfig.Type.SERVER, SPEC, "create_hand_made-maid-server.toml");
    }
}
