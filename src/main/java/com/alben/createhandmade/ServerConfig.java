package com.alben.createhandmade;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

import java.util.List;

/**
 * 服务端权威配置（{@code config/create_hand_made-server.toml}）：
 * <b>所有工具</b>的时间参数与开关（按两级分组 {@code [tools] → [tools.<tool>]} 组织），
 * 加上世界内容类的开关（{@code [guidebook]} 首登送手册、{@code [batch_crafting]} 附魔获取来源）。
 *
 * <h3>为什么「世界内容」也放这里</h3>
 * <p>放在 SERVER 而不是 COMMON，才能拿到 NeoForge 原生的<b>两级</b>：</p>
 * <ul>
 *   <li>全局默认 = {@code <实例>/config/create_hand_made-server.toml}（建世界前直接改它）；</li>
 *   <li>单存档覆盖 = {@code <存档>/serverconfig/create_hand_made-server.toml}（存在就整份覆盖，
 *       见 {@code ServerLifecycleHooks#getServerConfigPath} 与 {@code ConfigTracker#resolveBasePath}）。</li>
 * </ul>
 * <p>Create 6.0.10 也是这么做的（它只有 CLIENT / COMMON / SERVER 三类，
 * {@code CCommon} 只放 {@code worldGen}）—— 每存档覆盖本来就是平台能力，不需要模组自造。</p>
 * <h3>为什么是 SERVER 类型</h3>
 * <p>这些参数必须让<b>服务端与客户端读到同一个值</b>：</p>
 * <ul>
 *   <li>服务端用起手时长决定"什么时候开始出音效/粒子"，客户端用同一个值算视觉起手进度与加工相位；</li>
 *   <li>加工时长（加上"会话首次"的起手时长）决定了这次使用的总时长（{@code getUseDuration}）
 *       ——两端不一致会直接 Use 计时失步。</li>
 * </ul>
 * <p>若放 COMMON，两端各自读本地 toml，一旦不一致就会静默脱钩。SERVER 类型的同步行为
 * （NeoForge 21.1.250 实测）：专用服务器在<b>连接时</b>把本文件字节通过 {@code neoforge:config_file}
 * 包发给客户端，客户端在内存里替换本地值；<b>同步只发生在连接时</b>，改完要让已连接的客户端重连。
 * 单人模式同进程同文件，天然一致。</p>
 * <p>另一个好处：可以用存档级覆盖（{@code <存档>/serverconfig/create_hand_made-server.toml}）
 * 给单个存档单独设定节奏。</p>
 * <p>⚠ 客户端在<b>未进入世界时</b>（标题界面）SERVER 配置还没加载，此时 {@code get()} 会抛异常 ——
 * 所以<b>只有服务端路径</b>或"玩家已存在"的渲染路径才能读它。目前所有读取点都满足这一点
 * （例：{@code enable_tree_felling} 的两处读取都在 {@code level.isClientSide} 早退之后）。</p>
 *
 * <h3>分组与界面</h3>
 * <p>顶层 6 个组：{@code [tools]}（下辖 7 个工具组）、{@code [guidebook]}、{@code [batch_crafting]}、
 * {@code [debug]}、{@code [api]}、{@code [compat]}。
 * {@code [tools]} 下每个工具有自己的组（手锯 / 研钵 / 碾钵 / 搅拌杖 / 冲压锤 / 风箱 / 灌注枪）。
 * 键名<b>不带工具前缀</b>（{@code tools.mortar.windup_ticks}，而不是
 * {@code tools.mortar.mortar_windup_ticks}）—— 组名已经提供了限定。指杆没有时间参数，不建组。</p>
 * <p><b>组名与组注释必须写在 {@code push()} 之前</b>：{@code ModConfigSpec.Builder#push} 会把当前
 * context 上挂的 comment / translation 记到"新路径"（也就是这个 section）上，push 之后再写就会被
 * 当成下面第一个键的属性。</p>
 *
 * <h3>本批次（T10 批次 1）的范围</h3>
 * <p>只建结构：所有键<b>以当前硬编码值为默认值</b>建立，工具暂时仍读各自的硬编码常量
 * （唯一例外是 {@code enable_tree_felling}，它的 COMMON 家园已删除，本批次改读这里）。
 * 批次 2 才把各工具切换到读这些键 —— 这样只需要一次 toml 迁移。</p>
 *
 * <p><b>COMMON 家园已删</b>指的是：这几项（{@code guidebook.*} / {@code batch_crafting.*}）曾一度搬到
 * 独立的 COMMON 文件，现已回到这里 —— 就是为了保住按存档覆盖。</p>
 */
public class ServerConfig {

    public static final ServerConfig INSTANCE;
    public static final ModConfigSpec SPEC;

    // ===================== 手锯 =====================

    /** 潜行左键原木时是否连锁砍掉整棵树。 */
    public final ModConfigSpec.BooleanValue enableTreeFelling;

    /** 手锯起手（进入切削姿势）时长，tick。 */
    public final ModConfigSpec.IntValue handSawWindupTicks;

    /** 手锯切削（振动）段时长，tick。 */
    public final ModConfigSpec.IntValue handSawVibrateTicks;

    /** 手锯切削时是否整组加工（对应 Create 的 {@code recipes.bulkCutting}）。 */
    public final ModConfigSpec.BooleanValue handSawProcessFullStack;

    // ===================== 研钵 =====================

    /** 研钵起手阶段时长（tick）：也是服务端开始播音效/粒子的门槛。 */
    public final ModConfigSpec.IntValue mortarWindupTicks;

    /** 研钵捶捣动画的循环周期（tick）。 */
    public final ModConfigSpec.IntValue mortarPoundCycleTicks;

    /** 研钵：单物品加工时长 = 配方 {@code processing_time} × 本系数（<b>不含起手</b>）。 */
    public final ModConfigSpec.DoubleValue mortarDurationMultiplier;

    /** 研钵：配方没写 {@code processing_time}（读到 0）时用的默认加工时长（tick，<b>不含起手</b>）。 */
    public final ModConfigSpec.IntValue mortarDefaultDuration;

    // ===================== 碾钵 =====================

    /** 碾钵起手阶段时长（tick）。 */
    public final ModConfigSpec.IntValue crusherMortarWindupTicks;

    /** 碾钵捶捣动画的循环周期（tick）。 */
    public final ModConfigSpec.IntValue crusherMortarPoundCycleTicks;

    /** 碾钵：单物品加工时长 = 配方 {@code processing_time} × 本系数（<b>不含起手</b>）。 */
    public final ModConfigSpec.DoubleValue crusherMortarDurationMultiplier;

    /** 碾钵：配方没写 {@code processing_time} 时用的默认加工时长（tick，<b>不含起手</b>）。 */
    public final ModConfigSpec.IntValue crusherMortarDefaultDuration;

    // ===================== 搅拌杖 =====================

    /** 搅拌杖起手（探入工作盆并转到搅拌姿势）时长，tick。 */
    public final ModConfigSpec.IntValue stirringStaffWindupTicks;

    /** 搅拌杖加工时长（tick，<b>不含起手</b>）。 */
    public final ModConfigSpec.IntValue stirringStaffProcessingTicks;

    // ===================== 冲压锤 =====================

    /** 冲压锤蓄力门槛：按住至少这么多 tick 才算蓄力完成。 */
    public final ModConfigSpec.IntValue pressHammerChargeTicks;

    /** 冲压锤：松手后多少 tick 内的挥击/命中仍算"蓄力命中"。 */
    public final ModConfigSpec.IntValue pressHammerChargeWindowTicks;

    /** 冲压锤蓄力暴击伤害百分比（100 = 不加成，150 = 1.5 倍）。 */
    public final ModConfigSpec.IntValue pressHammerCritDamagePercent;

    /** 冲压锤是否整组加工（对应 Create 的 {@code recipes.bulkPressing}）。 */
    public final ModConfigSpec.BooleanValue pressHammerProcessFullStack;

    // ===================== 合成手套 =====================

    /** 合成手套蓄力门槛：按住至少这么多 tick 才触发一次网格合成。 */
    public final ModConfigSpec.IntValue craftingGloveChargeTicks;

    /** 合成手套一次扫描的连通置物台上限（超过就取已连接的前 N 个）。 */
    public final ModConfigSpec.IntValue craftingGloveMaxDepots;

    // ===================== 风箱 =====================

    /** 风箱蓄力门槛：按住至少这么多 tick 才吹出效果。 */
    public final ModConfigSpec.IntValue bellowsChargeTicks;

    /** 风箱对着生物吹风时的基础推力（会随距离衰减，0 = 不推）。 */
    public final ModConfigSpec.IntValue bellowsPushStrength;

    /** 鼓风（blasting）点燃生物的持续时间（秒）。 */
    public final ModConfigSpec.IntValue bellowsBlastIgniteSeconds;

    /** 烟熏（smoking）点燃生物的持续时间（秒）。 */
    public final ModConfigSpec.IntValue bellowsSmokeIgniteSeconds;

    /** 缠魂（haunting）给生物的失明/缓慢持续时间（秒）。 */
    public final ModConfigSpec.IntValue bellowsHauntingSeconds;

    /**
     * 风箱吹<b>地上的掉落物</b>时是否整组加工（默认只吃 1 个）。
     *
     * <p>默认 {@code false}：一口只从堆里扣 1 个原料、产出 1 份，剩下的原样留在堆里 ——
     * 与"一次手搓"的分量相称；{@code true} 则整组一起加工（接近 Create 鼓风机气流的强度）。
     * <b>只影响掉落物</b>：置物台 / 传送带一直是逐个处理，不受本开关影响。</p>
     */
    public final ModConfigSpec.BooleanValue bellowsProcessFullStack;

    /**
     * 风箱触媒类型覆盖（T11 B5）：把某个物品锁定到指定鼓风类型，或直接禁用。
     *
     * <p>格式 {@code "<item_id>=<type_id>"} 或 {@code "<item_id>=none"}，
     * 例如 {@code "minecraft:powder_snow=dndesires:freezing"}。
     * 命中的物品<b>无视优先级</b>只用锁定的类型；{@code none} 表示该物品不再能当介质。
     * 用于解决多模组触媒冲突（CMC 优先级 2000 会压掉 DnD 等同物品类型）。</p>
     */
    public final ModConfigSpec.ConfigValue<List<? extends String>> bellowsTypeOverrides;

    // ===================== 灌注枪 =====================

    /** 灌注枪长按门槛：按住至少这么多 tick 才进入"长按抽取"模式。 */
    public final ModConfigSpec.IntValue infusionGunLongPressThreshold;

    /** 灌注枪最多能装多少 mB 流体。 */
    public final ModConfigSpec.IntValue infusionGunCapacity;

    /** 灌注枪抽取节奏：每这么多 tick 抽一次。 */
    public final ModConfigSpec.IntValue infusionGunExtractIntervalTicks;

    /** 对着空气潜行右键是否倒掉枪内液体。 */
    public final ModConfigSpec.BooleanValue infusionGunClearOnSneak;

    /** 调试日志总开关（默认 false）；打开后 `[HandMade-Debug]` 日志以 INFO 输出。 */
    public final ModConfigSpec.BooleanValue debugEnabled;

    /** 配方查询详细日志（默认 false）：逐次输出配方池的查询与过滤数量统计。 */
    public final ModConfigSpec.BooleanValue debugVerboseRecipe;

    /** 加工成功时是否发 {@code HandMadeToolUsedEvent}（默认 true）。 */
    public final ModConfigSpec.BooleanValue apiFireToolUsedEvents;

    /** 是否向 JEI 注册本模组的配方分类与配方（默认 true）。 */
    public final ModConfigSpec.BooleanValue compatEnableJei;

    /**
     * 风箱是否只用 Create 原版 4 种鼓风（blasting / smoking / haunting / splashing）。
     *
     * <p>true 时<b>忽略一切第三方鼓风兼容</b>：自动发现的触媒、以及数据包里的第三方条目都不再被解析；
     * 原版 4 种照旧可用。给"装了带鼓风扩展的模组、但不想让它影响风箱"的玩家一个逃生舱。</p>
     *
     * <p><b>键路径是 {@code tools.bellows.vanilla_fan_only}</b>（在风箱组里，和风箱其它项放在一起）；
     * 字段声明放在这里只是按代码分组排的。</p>
     */
    public final ModConfigSpec.BooleanValue bellowsVanillaFanOnly;

    // ===================== 世界内容：首登送手册 =====================

    /** 玩家首次进入世界时是否赠送帕秋莉手册（默认 false，需要 Patchouli）。 */
    public final ModConfigSpec.BooleanValue giveGuideBookOnFirstJoin;

    // ===================== 批量加工附魔的来源 =====================

    /** 允许批量加工附魔在附魔台刷出（默认 true）。 */
    public final ModConfigSpec.BooleanValue batchCraftingEnchantingTable;

    /** 允许批量加工附魔书出现在宝箱战利品里（默认 true）。 */
    public final ModConfigSpec.BooleanValue batchCraftingChestLoot;

    /** 允许批量加工附魔作为图书管理员的随机交易（默认 true）。 */
    public final ModConfigSpec.BooleanValue batchCraftingVillagerTrades;

    static {
        Pair<ServerConfig, ModConfigSpec> pair = new ModConfigSpec.Builder().configure(ServerConfig::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    private ServerConfig(ModConfigSpec.Builder builder) {
        // ★ 组名/组注释必须在 push 之前（见类注释）
        builder.comment("Timing and switches of every hand tool.",
                        "Server-authoritative: synced to clients on connect.",
                        "Reconnect required for the change to reach already-connected clients.")
                .translation("create_hand_made.configuration.tools")
                .push("tools");

        // ===================== 手锯 =====================
        builder.comment("Hand Saw.")
                .translation("create_hand_made.configuration.tools.hand_saw")
                .push("hand_saw");
        enableTreeFelling = builder
                .comment("Allow the Hand Saw to fell the entire tree when breaking a log.",
                        "When false, breaking a log breaks only that single block (vanilla behaviour).",
                        "This only affects the chain-felling; cutting recipes and stripping are unaffected.")
                .translation("create_hand_made.configuration.enable_tree_felling")
                .define("enable_tree_felling", true);

        handSawWindupTicks = builder
                .comment("Hand Saw wind-up duration in ticks (moving into the cutting pose).")
                .translation("create_hand_made.configuration.tools.hand_saw.windup_ticks")
                .defineInRange("windup_ticks", 10, 0, 100);

        handSawVibrateTicks = builder
                .comment("Hand Saw cutting (vibration) duration in ticks.",
                        "One item is processed every windup_ticks + vibrate_ticks.")
                .translation("create_hand_made.configuration.tools.hand_saw.vibrate_ticks")
                .defineInRange("vibrate_ticks", 20, 1, 200);

        handSawProcessFullStack = builder
                .comment("Process the entire offhand stack in one cut.",
                        "Corresponds to Create's 'recipes.bulkCutting' (default false there).",
                        "false (default): the Batch Crafting enchantment decides how many items (2/4/8).",
                        "true: one cut consumes the whole offhand stack (durability still costs 1).")
                .translation("create_hand_made.configuration.tools.hand_saw.process_full_stack")
                .define("process_full_stack", false);
        builder.pop();

        // ===================== 研钵 =====================
        builder.comment("Mortar.")
                .translation("create_hand_made.configuration.tools.mortar")
                .push("mortar");
        mortarWindupTicks = builder
                .comment("Mortar wind-up duration in ticks.",
                        "Also gates when the server starts grinding sounds/particles.",
                        "0 = no wind-up (the tool snaps into position immediately).")
                .translation("create_hand_made.configuration.tools.mortar.windup_ticks")
                .defineInRange("windup_ticks", 10, 0, 100);

        mortarPoundCycleTicks = builder
                .comment("Mortar pounding animation cycle in ticks.",
                        "The server plays the grinding sound once per cycle, exactly when the pestle",
                        "reaches the bottom of the bowl.")
                .translation("create_hand_made.configuration.tools.mortar.pound_cycle_ticks")
                .defineInRange("pound_cycle_ticks", 6, 2, 100);

        mortarDurationMultiplier = builder
                .comment("Mortar: processing time = recipe 'processing_time' x this multiplier.",
                        "The wind-up duration is NOT included (it is added on top).",
                        "Recipes that do not specify 'processing_time' use 'default_duration'.")
                .translation("create_hand_made.configuration.tools.mortar.duration_multiplier")
                .defineInRange("duration_multiplier", 0.2D, 0.05D, 20.0D);

        mortarDefaultDuration = builder
                .comment("Mortar: processing time used when the recipe has no 'processing_time'.",
                        "Does not include the wind-up duration.")
                .translation("create_hand_made.configuration.tools.mortar.default_duration")
                .defineInRange("default_duration", 100, 1, 1200);
        builder.pop();

        // ===================== 碾钵 =====================
        builder.comment("Crusher Mortar.")
                .translation("create_hand_made.configuration.tools.crusher_mortar")
                .push("crusher_mortar");
        crusherMortarWindupTicks = builder
                .comment("Crusher Mortar wind-up duration in ticks.",
                        "Also gates when the server starts grinding sounds/particles.",
                        "0 = no wind-up (the tool snaps into position immediately).")
                .translation("create_hand_made.configuration.tools.crusher_mortar.windup_ticks")
                .defineInRange("windup_ticks", 10, 0, 100);

        crusherMortarPoundCycleTicks = builder
                .comment("Crusher Mortar pounding animation cycle in ticks.",
                        "The server plays the grinding sound once per cycle, exactly when the pestle",
                        "reaches the bottom of the bowl.")
                .translation("create_hand_made.configuration.tools.crusher_mortar.pound_cycle_ticks")
                .defineInRange("pound_cycle_ticks", 6, 2, 100);

        crusherMortarDurationMultiplier = builder
                .comment("Crusher Mortar: processing time = recipe 'processing_time' x this multiplier.",
                        "The wind-up duration is NOT included (it is added on top).",
                        "Recipes that do not specify 'processing_time' use 'default_duration'.")
                .translation("create_hand_made.configuration.tools.crusher_mortar.duration_multiplier")
                .defineInRange("duration_multiplier", 0.1D, 0.05D, 20.0D);

        crusherMortarDefaultDuration = builder
                .comment("Crusher Mortar: processing time used when the recipe has no 'processing_time'.",
                        "Does not include the wind-up duration.")
                .translation("create_hand_made.configuration.tools.crusher_mortar.default_duration")
                .defineInRange("default_duration", 100, 1, 1200);
        builder.pop();

        // ===================== 搅拌杖 =====================
        builder.comment("Stirring Staff.")
                .translation("create_hand_made.configuration.tools.stirring_staff")
                .push("stirring_staff");
        stirringStaffWindupTicks = builder
                .comment("Stirring Staff wind-up duration in ticks.",
                        "Also gates when the server starts stirring sounds/particles.",
                        "0 = no wind-up (the staff snaps into the stirring pose immediately).")
                .translation("create_hand_made.configuration.tools.stirring_staff.windup_ticks")
                .defineInRange("windup_ticks", 8, 0, 100);

        stirringStaffProcessingTicks = builder
                .comment("Stirring Staff processing duration in ticks.",
                        "Does not include the wind-up duration (it is added on top).")
                .translation("create_hand_made.configuration.tools.stirring_staff.processing_ticks")
                .defineInRange("processing_ticks", 52, 1, 1200);
        builder.pop();

        // ===================== 冲压锤 =====================
        builder.comment("Press Hammer.")
                .translation("create_hand_made.configuration.tools.press_hammer")
                .push("press_hammer");
        pressHammerChargeTicks = builder
                .comment("Press Hammer charge time: hold at least this many ticks for a charged press.")
                .translation("create_hand_made.configuration.tools.press_hammer.charge_ticks")
                .defineInRange("charge_ticks", 16, 1, 200);

        pressHammerChargeWindowTicks = builder
                .comment("Press Hammer: for how many ticks after release a swing or a hit still",
                        "counts as a charged hit.")
                .translation("create_hand_made.configuration.tools.press_hammer.charge_window_ticks")
                .defineInRange("charge_window_ticks", 20, 1, 200);

        pressHammerCritDamagePercent = builder
                .comment("Press Hammer charged-hit damage multiplier, in percent.",
                        "100 = no bonus, 150 = x1.5 (default).",
                        "Only applies within charge_window_ticks after a charged release.")
                .translation("create_hand_made.configuration.tools.press_hammer.crit_damage_percent")
                .defineInRange("crit_damage_percent", 150, 100, 500);

        pressHammerProcessFullStack = builder
                .comment("Process the entire stack in one swing (basin and depot/belt).",
                        "Corresponds to Create's 'recipes.bulkPressing' (default false there).",
                        "false (default): the Batch Crafting enchantment decides how many items (2/4/8).",
                        "true: one swing consumes the whole stack (durability still costs 1).")
                .translation("create_hand_made.configuration.tools.press_hammer.process_full_stack")
                .define("process_full_stack", false);
        builder.pop();

        // ===================== 合成手套 =====================
        builder.comment("Crafting Glove.")
                .translation("create_hand_made.configuration.tools.crafting_glove")
                .push("crafting_glove");
        craftingGloveChargeTicks = builder
                .comment("Crafting Glove charge time: hold at least this many ticks to craft on depots.",
                        "Same shape as the Press Hammer: hold, then release.")
                .translation("create_hand_made.configuration.tools.crafting_glove.charge_ticks")
                .defineInRange("charge_ticks", 16, 1, 200);
        craftingGloveMaxDepots = builder
                .comment("Maximum number of connected depots one Crafting Glove use may scan.",
                        "The flood fill stops at this many depots; the depots it already reached are",
                        "still used to look up a recipe (the rest of the block is ignored).",
                        "Create has no equivalent config for the Mechanical Crafter chain, so this is ours.")
                .translation("create_hand_made.configuration.tools.crafting_glove.max_depots")
                .defineInRange("max_depots", 256, 1, 4096);
        builder.pop();

        // ===================== 风箱 =====================
        builder.comment("Bellows.")
                .translation("create_hand_made.configuration.tools.bellows")
                .push("bellows");
        bellowsChargeTicks = builder
                .comment("Bellows charge time: hold at least this many ticks to blow.")
                .translation("create_hand_made.configuration.tools.bellows.charge_ticks")
                .defineInRange("charge_ticks", 16, 1, 200);

        bellowsPushStrength = builder
                .comment("Base push strength when blowing mobs (falls off with distance; 0 = no push).",
                        "Default 5. Sneaking targets are pushed at half strength as before.")
                .translation("create_hand_made.configuration.tools.bellows.push_strength")
                .defineInRange("push_strength", 5, 0, 20);

        bellowsBlastIgniteSeconds = builder
                .comment("Blasting fan type: how many seconds a blown mob stays on fire.",
                        "Default 6 (same as the 1.20.1 branch).")
                .translation("create_hand_made.configuration.tools.bellows.blast_ignite_seconds")
                .defineInRange("blast_ignite_seconds", 6, 0, 30);

        bellowsSmokeIgniteSeconds = builder
                .comment("Smoking fan type: how many seconds a blown mob stays on fire.",
                        "Default 2.")
                .translation("create_hand_made.configuration.tools.bellows.smoke_ignite_seconds")
                .defineInRange("smoke_ignite_seconds", 2, 0, 30);

        bellowsHauntingSeconds = builder
                .comment("Haunting fan type: how many seconds of Blindness + Slowness II are applied.",
                        "Default 3.")
                .translation("create_hand_made.configuration.tools.bellows.haunting_seconds")
                .defineInRange("haunting_seconds", 3, 0, 30);

        bellowsProcessFullStack = builder
                .comment("Blowing items dropped on the ground: process the whole stack in one puff.",
                        "false (default) = one item per puff; the rest of the stack stays as it is.",
                        "true = the entire stack is processed at once (closer to Create's fan, much stronger).",
                        "Only affects dropped items; depots and belts are not affected.")
                .translation("create_hand_made.configuration.tools.bellows.process_full_stack")
                .define("process_full_stack", false);

        bellowsTypeOverrides = builder
                .comment("Force a specific fan type for an item, or disable a type.",
                        "Format: 'item_id=type_id' or 'item_id=none'",
                        "Example: 'minecraft:powder_snow_bucket=create_dragons_plus:freezing'",
                        "Example: 'minecraft:sand=none' (disable entirely)",
                        "'item_id=type_id' is a PREFERENCE: the chosen type wins over getPriority(),",
                        "and other types still serve as a fallback when it cannot process the item.",
                        "Rules whose mod is not installed are skipped silently (debug log only).",
                        "Defaults below only take effect when the matching mod is installed.",
                        "Note: a blaze burner prefers DnD's seething, but DnD also has a dedicated",
                        "medium (dndesires:seething_sail) that needs no configuration at all.",
                        "Only affects the bellows media selection; recipes are untouched.")
                .translation("create_hand_made.configuration.bellows_type_overrides")
                // 默认值走 Supplier 重载（NeoForge 21.1 起「直接给 List」的旧重载已标 @Deprecated）
                .defineListAllowEmpty("bellows_type_overrides",
                        () -> List.of(
                                // 默认让龙+ 的读取优先级高于更多触媒（"龙+ 优于 CMC"）
                                "minecraft:dragon_head=create_dragons_plus:ending",
                                // 细雪桶：龙+「批量冷冻」优先
                                "minecraft:powder_snow_bucket=create_dragons_plus:freezing",
                                // 沙子：DnD「磨砂」优先，吃不下时仍回落 CMC「扬沙」
                                "minecraft:sand=dndesires:sanding",
                                // 沙类全部对齐到 DnD，避免"沙子走 DnD、红沙走 CMC"的同族不一致
                                "minecraft:red_sand=dndesires:sanding",
                                "minecraft:suspicious_sand=dndesires:sanding"),
                        // 界面里「新增一行」时的初始内容；留空的行会被 BellowsMediaRegistry 记 warn 并跳过
                        () -> "",
                        o -> o instanceof String);

        // ---------- 第三方鼓风兼容（逃生舱） ----------
        // 放在 [tools.bellows] 里而不是顶层 [bellows_compat]：这是风箱自己的开关，
        // 配置界面里应该和它的其它项待在一起（用户明确要求「风箱的配置和风箱页面放一起」）。
        bellowsVanillaFanOnly = builder
                .comment("Only allow Create's four built-in fan types; ignore third-party fan compatibility.",
                        "true: ignore every third-party fan type (both auto-discovered catalysts and",
                        "data-pack entries); only blasting / smoking / haunting / splashing work.",
                        "Use this when another mod's fan processing gets in the way.",
                        "Default false (all compatible fan types are recognised).",
                        "Takes effect after rejoining the world (bellows media is resolved on world load).")
                .translation("create_hand_made.configuration.tools.bellows.vanilla_fan_only")
                .define("vanilla_fan_only", false);
        builder.pop();

        // ===================== 灌注枪 =====================
        builder.comment("Infusion Gun.")
                .translation("create_hand_made.configuration.tools.infusion_gun")
                .push("infusion_gun");
        infusionGunLongPressThreshold = builder
                .comment("Infusion Gun long-press threshold: hold at least this many ticks to enter",
                        "the continuous extraction mode.")
                .translation("create_hand_made.configuration.tools.infusion_gun.long_press_threshold")
                .defineInRange("long_press_threshold", 8, 0, 100);

        infusionGunCapacity = builder
                .comment("Maximum fluid capacity of the Infusion Gun, in mB.",
                        "Default 1000. The rendered fluid level uses the client's local synced value.")
                .translation("create_hand_made.configuration.tools.infusion_gun.capacity")
                .defineInRange("capacity", 1000, 100, 8000);

        infusionGunExtractIntervalTicks = builder
                .comment("Infusion Gun extraction cadence: extract once every this many ticks.")
                .translation("create_hand_made.configuration.tools.infusion_gun.extract_interval_ticks")
                .defineInRange("extract_interval_ticks", 8, 1, 100);

        infusionGunClearOnSneak = builder
                .comment("Sneak + right-click while aiming at nothing dumps the fluid inside the gun.",
                        "Only triggers when the crosshair does NOT hit a block, so it never steals the",
                        "sneak + right-click actions on blocks (place fluid / slow extraction).",
                        "false: the old behaviour, the gun keeps its fluid.")
                .translation("create_hand_made.configuration.tools.infusion_gun.clear_on_sneak")
                .define("clear_on_sneak", true);
        builder.pop();

        builder.pop();   // tools

        // ===================== 调试 =====================
        builder.comment("Debug logging.")
                .translation("create_hand_made.configuration.debug")
                .push("debug");
        debugEnabled = builder
                .comment("Enable [HandMade-Debug] diagnostic log lines at INFO level.",
                        "Default false.")
                .translation("create_hand_made.configuration.debug.enable_debug")
                .define("enable_debug", false);

        debugVerboseRecipe = builder
                .comment("Verbose recipe-pool logging: record recipe query/filter counts as INFO.",
                        "Noisier than enable_debug; use when investigating missing recipes.",
                        "Default false.")
                .translation("create_hand_made.configuration.debug.verbose_recipe")
                .define("verbose_recipe", false);
        builder.pop();

        // ===================== 对外 API =====================
        builder.comment("Public API behaviour (for mods integrating with Create: Hand Made).")
                .translation("create_hand_made.configuration.api")
                .push("api");
        apiFireToolUsedEvents = builder
                .comment("Fire the HandMadeToolUsedEvent after a successful tool use.",
                        "Set false to suppress all HandMadeToolUsedEvent callbacks.",
                        "Default true.")
                .translation("create_hand_made.configuration.api.fire_tool_used_events")
                .define("fire_tool_used_events", true);
        builder.pop();

        // ===================== 配方查看器兼容 =====================
        builder.comment("Recipe viewer integration.",
                        "Only affects registration of recipe pages; crafting logic and gameplay are unchanged.")
                .translation("create_hand_made.configuration.compat")
                .push("compat");
        compatEnableJei = builder
                .comment("Show Create: Hand Made's hand-crafted (\"手搓学\") recipes in JEI.",
                        "false: none of this mod's JEI recipe categories or recipes are registered",
                        "(the tools themselves keep working); true (default): they are shown.",
                        "Takes effect after rejoining the world / restarting the client.")
                .translation("create_hand_made.configuration.compat.enable_jei")
                .define("enable_jei", true);
        builder.pop();

        // ===================== 世界内容：首登送手册 =====================
        //
        // 放在 SERVER（而不是 COMMON）：这些开关决定"世界里会出现什么"，但**必须**跟着存档走。
        // NeoForge 的 SERVER 配置天然支持两级：
        //   全局默认 = <实例>/config/create_hand_made-server.toml（建世界前就能改，还是纯文本）
        //   单存档   = <存档>/serverconfig/create_hand_made-server.toml（存在就整份覆盖，见 ServerLifecycleHooks）
        // 这正是"全局默认 + 按存档覆盖"的做法，不需要我们自造一套。
        // 另外世界内改完会走 ModConfigEvent.Reloading（BatchCraftingSources）立刻生效。
        builder.comment("Guide book settings. All of them do nothing when Patchouli is not installed.")
                .translation("create_hand_made.configuration.guidebook")
                .push("guidebook");
        giveGuideBookOnFirstJoin = builder
                .comment("Give the handbook to every player on their first join.",
                        "The per-player 'already given' flag is stored per save; this switch itself",
                        "follows the server config, so a save can override it.",
                        "false (default): never hand it out; players get the book with the press-hammer recipe",
                        "(a vanilla book pressed on a depot by the Press Hammer).",
                        "true: each player receives one book per save on first login.",
                        "Only takes effect when Patchouli is installed.")
                .translation("create_hand_made.configuration.guidebook.give_on_first_join")
                .define("give_on_first_join", false);
        builder.pop();

        // ===================== 批量加工附魔的来源 =====================
        builder.comment("Where the Batch Crafting enchantment can be obtained.",
                        "Applied when the enchantment tags are rebuilt; changing a switch inside a",
                        "world also re-applies them right away (no rejoin needed).",
                        "Already generated loot and already rolled villager trades are not rewritten.")
                .translation("create_hand_made.configuration.batch_crafting")
                .push("batch_crafting");
        batchCraftingEnchantingTable = builder
                .comment("Allow Batch Crafting to appear in enchanting table offerings.",
                        "Default true.")
                .translation("create_hand_made.configuration.batch_crafting.enchanting_table")
                .define("enchanting_table", true);

        batchCraftingChestLoot = builder
                .comment("Allow Batch Crafting books to be added to dungeon/chest loot.",
                        "Uses the 8% per-chest roll defined by the loot modifier, not random-loot tags.",
                        "Default true.")
                .translation("create_hand_made.configuration.batch_crafting.chest_loot")
                .define("chest_loot", true);

        batchCraftingVillagerTrades = builder
                .comment("Allow Batch Crafting to appear as a random librarian enchanted-book trade.",
                        "This mirrors vanilla tradeable enchantments; no fixed shop entries are added.",
                        "Default true.")
                .translation("create_hand_made.configuration.batch_crafting.villager_trades")
                .define("villager_trades", true);
        builder.pop();
    }
}
