package com.alben.createhandmade;

import net.minecraftforge.common.ForgeConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

import java.util.List;

public class Config {
    public static final Config INSTANCE;
    public static final ForgeConfigSpec SPEC;

    // ==================== 手锯 ====================
    public final ForgeConfigSpec.BooleanValue enableTreeFelling;
    public final ForgeConfigSpec.IntValue handSawWindupTicks;
    public final ForgeConfigSpec.IntValue handSawCutTicks;

    // ==================== 冲压锤 ====================
    public final ForgeConfigSpec.IntValue pressHammerChargeTicks;
    public final ForgeConfigSpec.IntValue pressHammerChargeWindowTicks;
    public final ForgeConfigSpec.IntValue pressHammerCritDamagePercent;

    // ==================== 风箱 ====================
    public final ForgeConfigSpec.IntValue bellowsChargeTicks;
    public final ForgeConfigSpec.BooleanValue bellowsProcessFullStack;
    public final ForgeConfigSpec.ConfigValue<List<? extends String>> bellowsTypeOverrides;
    public final ForgeConfigSpec.IntValue bellowsPushStrength;
    public final ForgeConfigSpec.IntValue bellowsBlastIgniteSeconds;
    public final ForgeConfigSpec.IntValue bellowsSmokeIgniteSeconds;
    public final ForgeConfigSpec.IntValue bellowsHauntingSeconds;

    // ==================== 灌注枪 ====================
    public final ForgeConfigSpec.IntValue infusionGunCapacity;
    public final ForgeConfigSpec.BooleanValue infusionGunClearOnSneak;

    // ==================== 研钵 ====================
    public final ForgeConfigSpec.IntValue mortarWindupTicks;
    public final ForgeConfigSpec.IntValue mortarProcessingTicks;
    public final ForgeConfigSpec.IntValue mortarPoundCycleTicks;

    // ==================== 碾钵 ====================
    public final ForgeConfigSpec.IntValue crusherMortarWindupTicks;
    public final ForgeConfigSpec.IntValue crusherMortarProcessingTicks;
    public final ForgeConfigSpec.IntValue crusherMortarPoundCycleTicks;

    // ==================== 搅拌杖 ====================
    public final ForgeConfigSpec.IntValue stirringStaffWindupTicks;
    public final ForgeConfigSpec.IntValue stirringStaffProcessingTicks;

    // ==================== 合成手套 ====================
    public final ForgeConfigSpec.IntValue craftingGloveChargeTicks;
    public final ForgeConfigSpec.IntValue craftingGloveMaxDepots;

    // ==================== 批量附魔来源开关 ====================
    public final ForgeConfigSpec.BooleanValue batchCraftingEnchantingTable;
    public final ForgeConfigSpec.BooleanValue batchCraftingChestLoot;
    public final ForgeConfigSpec.BooleanValue batchCraftingVillagerTrades;

    // ==================== 手册 ====================
    public final ForgeConfigSpec.BooleanValue giveGuideBookOnFirstJoin;

    // ==================== 调试 ====================
    public final ForgeConfigSpec.BooleanValue debugEnabled;
    public final ForgeConfigSpec.BooleanValue debugVerboseRecipe;

    // ==================== API ====================
    public final ForgeConfigSpec.BooleanValue apiFireToolUsedEvents;

    static {
        Pair<Config, ForgeConfigSpec> pair = new ForgeConfigSpec.Builder().configure(Config::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    private Config(ForgeConfigSpec.Builder builder) {
        builder.comment("Create: Hand Made 服务端配置",
                        "此文件为 SERVER 类型：单人游戏可改，多人游戏由服务端权威，客户端只读")
                .push("create_hand_made");

        // ==================== 工具时间参数 ====================
        builder.comment("工具时间参数（单位：tick，20 tick = 1 秒）").push("tools");

        // ---- 手锯 ----
        builder.comment("手锯设置").push("hand_saw");

        enableTreeFelling = builder
                .comment("是否开启手锯的整树砍伐功能",
                         "true  = 潜行+左键砍树时，会砍倒整棵树",
                         "false = 只会破坏单个方块",
                         "默认: true")
                .define("enable_tree_felling", true);

        handSawWindupTicks = builder
                .comment("起手时长：每次长按切削开始时的准备时间",
                         "默认: 10")
                .defineInRange("windup_ticks", 10, 0, 200);

        handSawCutTicks = builder
                .comment("单次切削时长：起手结束后，每切削一次所需的 tick 数",
                         "默认: 20")
                .defineInRange("cut_ticks", 20, 1, 200);

        builder.pop(); // hand_saw

        // ---- 冲压锤 ----
        builder.comment("冲压锤设置").push("press_hammer");

        pressHammerChargeTicks = builder
                .comment("蓄力时长：按住右键多久后可以释放",
                         "默认: 15")
                .defineInRange("charge_ticks", 15, 1, 200);

        pressHammerChargeWindowTicks = builder
                .comment("蓄力命中窗口：蓄力释放后，暴击和额外击退的有效时间",
                         "默认: 20")
                .defineInRange("charge_window_ticks", 20, 1, 200);

        pressHammerCritDamagePercent = builder
                .comment("蓄力暴击伤害百分比：蓄力命中时把伤害乘上这个百分比",
                         "100 = 不加成，150 = 1.5 倍",
                         "默认: 150")
                .defineInRange("crit_damage_percent", 150, 100, 500);

        builder.pop(); // press_hammer

        // ---- 风箱 ----
        builder.comment("风箱设置").push("bellows");

        bellowsChargeTicks = builder
                .comment("蓄力时长：按住右键多久后可以释放",
                         "默认: 10")
                .defineInRange("charge_ticks", 10, 1, 200);

        bellowsProcessFullStack = builder
                .comment("一口吹风是否把整组掉落物 / 整堆传送带物品一次加工完",
                         "false（默认）：一口只加工一个，由「批量加工」附魔决定一口做几个",
                         "注意：本配置的默认值不会回填到已有 toml 文件，升级后请手动抄写该行",
                         "默认: false")
                .define("process_full_stack", false);

        bellowsTypeOverrides = builder
                .comment("风箱介质类型覆盖规则，每行一条",
                         "物品级（偏好，吃不下时仍回落）：",
                         "  'minecraft:powder_snow_bucket=create_dragons_plus:freezing'",
                         "类型级（整体禁用）：",
                         "  'create_more_catalysts:withering=none'",
                         "类型级（改优先级）：",
                         "  'create_more_catalysts:withering=50'",
                         "注意：本配置的默认值不会回填到已有 toml 文件，",
                         "     升级后请删除 bellows_type_overrides 所在行并重启，或手动抄写默认值",
                         "默认: []")
                .defineListAllowEmpty(List.of("bellows_type_overrides"),
                        () -> List.of(),
                        obj -> obj instanceof String);

        bellowsPushStrength = builder
                .comment("对着生物吹风时的基础推力（会随距离衰减，0 = 不推）",
                         "默认: 5")
                .defineInRange("push_strength", 5, 0, 20);

        bellowsBlastIgniteSeconds = builder
                .comment("鼓风（blasting）点燃生物的持续时间（秒）",
                         "默认: 6")
                .defineInRange("blast_ignite_seconds", 6, 0, 30);

        bellowsSmokeIgniteSeconds = builder
                .comment("烟熏（smoking）点燃生物的持续时间（秒）",
                         "默认: 2")
                .defineInRange("smoke_ignite_seconds", 2, 0, 30);

        bellowsHauntingSeconds = builder
                .comment("缠魂（haunting）给生物的失明/缓慢持续时间（秒）",
                         "默认: 3")
                .defineInRange("haunting_seconds", 3, 0, 30);

        builder.pop(); // bellows

        // ---- 灌注枪 ----
        builder.comment("灌注枪设置").push("infusion_gun");

        infusionGunCapacity = builder
                .comment("灌注枪最多能装多少 mB 流体",
                         "客户端物品图标上的液面按本地配置画，多人服以服务端为准（可能显示偏差）",
                         "默认: 1000")
                .defineInRange("capacity", 1000, 100, 8000);

        infusionGunClearOnSneak = builder
                .comment("对着空气潜行右键时，是否清空枪内流体（直接作废：不返回、不落地）",
                         "只在准心没有指向任何方块时生效；对着方块潜行右键仍是放液体源 / 慢速抽液",
                         "默认: true")
                .define("clear_on_sneak", true);

        builder.pop(); // infusion_gun

        // ---- 研钵 ----
        builder.comment("研钵设置").push("mortar");

        mortarWindupTicks = builder
                .comment("起手时长：每次研磨开始时的准备时间",
                         "默认: 20")
                .defineInRange("windup_ticks", 20, 0, 200);

        mortarProcessingTicks = builder
                .comment("加工时长：起手结束后，完成一次研磨所需的 tick 数",
                         "默认: 100")
                .defineInRange("processing_ticks", 100, 1, 400);

        mortarPoundCycleTicks = builder
                .comment("捶捣周期：杵上下捶捣一次的 tick 数",
                         "默认: 10")
                .defineInRange("pound_cycle_ticks", 10, 1, 100);

        builder.pop(); // mortar

        // ---- 碾钵 ----
        builder.comment("碾钵设置").push("crusher_mortar");

        crusherMortarWindupTicks = builder
                .comment("起手时长：每次粉碎开始时的准备时间",
                         "默认: 20")
                .defineInRange("windup_ticks", 20, 0, 200);

        crusherMortarProcessingTicks = builder
                .comment("加工时长：起手结束后，完成一次粉碎所需的 tick 数",
                         "默认: 50（是研钵的一半——碾钵是先粉碎、没配方才退回研磨，理应更快）",
                         "注意：已有存档的 toml 里写死的值不会被改，只有新建存档才会拿到新默认")
                .defineInRange("processing_ticks", 50, 1, 400);

        crusherMortarPoundCycleTicks = builder
                .comment("捶捣周期：杵上下捶捣一次的 tick 数",
                         "默认: 10")
                .defineInRange("pound_cycle_ticks", 10, 1, 100);

        builder.pop(); // crusher_mortar

        // ---- 搅拌杖 ----
        builder.comment("搅拌杖设置").push("stirring_staff");

        stirringStaffWindupTicks = builder
                .comment("起手时长：每次搅拌开始时的准备时间",
                         "默认: 8")
                .defineInRange("windup_ticks", 8, 0, 200);

        stirringStaffProcessingTicks = builder
                .comment("加工时长：起手结束后，完成一次搅拌所需的 tick 数",
                         "默认: 60")
                .defineInRange("processing_ticks", 60, 1, 400);

        builder.pop(); // stirring_staff

        // ---- 合成手套 ----
        builder.comment("合成手套设置").push("crafting_glove");

        craftingGloveChargeTicks = builder
                .comment("蓄力时长：按住右键多久后松手才算一次合成（单位：tick）",
                         "默认: 16")
                .defineInRange("charge_ticks", 16, 1, 200);

        craftingGloveMaxDepots = builder
                .comment("连通置物台上限：从被点中的置物台出发，最多收集多少个相连的置物台",
                         "默认: 256")
                .defineInRange("max_depots", 256, 1, 4096);

        builder.pop(); // crafting_glove

        builder.pop(); // tools

        // ==================== 批量附魔来源开关 ====================
        builder.comment("批量加工附魔的来源开关（关闭后该来源不再出现本附魔）").push("batch_crafting");

        batchCraftingEnchantingTable = builder
                .comment("开启后，批量附魔可在附魔台刷出",
                         "默认: true")
                .define("enchanting_table", true);

        batchCraftingChestLoot = builder
                .comment("开启后，批量附魔书可出现在宝箱战利品中（战利品修饰器 create_hand_made:batch_crafting_book）",
                         "默认: true")
                .define("chest_loot", true);

        batchCraftingVillagerTrades = builder
                .comment("开启后，批量附魔算「可交易」的附魔（影响图书管理员交易与村民附魔台产物），",
                         "同时控制图书管理员的固定批量附魔书交易",
                         "默认: true")
                .define("villager_trades", true);

        builder.pop(); // batch_crafting

        // ==================== 手册 ====================
        builder.comment("帕秋莉手册（需要安装 Patchouli 模组）").push("guidebook");

        giveGuideBookOnFirstJoin = builder
                .comment("玩家第一次进入世界时，是否自动赠送一本《手搓学：从入门到入土》",
                         "需要安装 Patchouli；未安装时该项无效果",
                         "每个玩家只送一次（记录在玩家数据里，换存档不会重复送）",
                         "默认: true")
                .define("give_on_first_join", true);

        builder.pop(); // guidebook

        // ==================== 调试 ====================
        builder.comment("调试选项").push("debug");

        debugEnabled = builder
                .comment("是否输出 [HandMade-Debug] 调试日志",
                         "用于排查加工逻辑 / 指杆标记 / 配方查询问题",
                         "注意：SERVER 配置在多人游戏里客户端读不到，",
                         "      debug 日志只在服务端生效；单人游戏不受影响",
                         "默认: false")
                .define("enable_debug", false);

        debugVerboseRecipe = builder
                .comment("配方查询详细日志：逐次输出配方池查询与过滤的数量统计",
                         "排查「配方不见了」时打开；比 debug 总开关更吵，平时关着",
                         "默认: false")
                .define("verbose_recipe", false);

        builder.pop(); // debug

        // ==================== API ====================
        builder.comment("对外 API 行为（给做兼容的模组看，普通玩家不用动）").push("api");

        apiFireToolUsedEvents = builder
                .comment("加工成功时是否发 HandMadeToolUsedEvent 事件",
                         "true  = 玩家手搓 / 第三方通过 API 触发，两种来源都发",
                         "false = 完全不发（第三方监听不到任何加工成功，包括通过 API 触发的）",
                         "本模组自身玩法不依赖这个事件，关掉不影响任何加工逻辑，",
                         "只影响外部监听方；想静音请关，别去删监听代码",
                         "默认: true")
                .define("fire_tool_used_events", true);

        builder.pop(); // api

        builder.pop(); // create_hand_made
    }
}