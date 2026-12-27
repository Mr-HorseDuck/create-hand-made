package com.alben.createhandmade;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 服务端权威配置：所有工具的时间参数与开关。
 *
 * <p>Fabric 没有内置的 SERVER 配置同步，因此这里自己实现：</p>
 * <ul>
 *   <li>服务端把 {@code config/create_hand_made-server.json} 作为权威值；</li>
 *   <li>玩家加入时通过 {@code ServerConfigPayload} 把整份 JSON 推给客户端，
 *       客户端直接覆盖内存里的值（不落盘），从而保证 Use 计时两端一致。</li>
 * </ul>
 */
public final class ServerConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /**
     * ★ 必须在 {@link #INSTANCE} 之前初始化：{@code INSTANCE} 的实例字段在构造时会
     * 往这里登记配置项，若本字段后声明则此时仍为 null。
     */
    private static final List<Value<?>> ALL_VALUES = new ArrayList<>();

    public static final ServerConfig INSTANCE = new ServerConfig();

    // ===================== 手锯 =====================
    public final BoolValue enableTreeFelling = new BoolValue("tools.hand_saw.enable_tree_felling", true);
    public final IntValue handSawWindupTicks = new IntValue("tools.hand_saw.windup_ticks", 10, 0, 100);
    public final IntValue handSawVibrateTicks = new IntValue("tools.hand_saw.vibrate_ticks", 20, 1, 200);
    /**
     * 0.8.1 新增：手锯切削时是否整组加工（对应 Create 的 {@code recipes.bulkCutting}）。
     *
     * <p>默认 false —— 份数由批量加工附魔决定（2/4/8）；true 时一次切掉整摞副手原料（耐久仍只扣 1）。</p>
     */
    public final BoolValue handSawProcessFullStack =
            new BoolValue("tools.hand_saw.process_full_stack", false);

    // ===================== 研钵 =====================
    public final IntValue mortarWindupTicks = new IntValue("tools.mortar.windup_ticks", 10, 0, 100);
    public final IntValue mortarPoundCycleTicks = new IntValue("tools.mortar.pound_cycle_ticks", 6, 2, 100);
    public final DoubleValue mortarDurationMultiplier =
            new DoubleValue("tools.mortar.duration_multiplier", 0.2D, 0.05D, 20.0D);
    public final IntValue mortarDefaultDuration = new IntValue("tools.mortar.default_duration", 100, 1, 1200);

    // ===================== 碾钵 =====================
    public final IntValue crusherMortarWindupTicks = new IntValue("tools.crusher_mortar.windup_ticks", 10, 0, 100);
    public final IntValue crusherMortarPoundCycleTicks =
            new IntValue("tools.crusher_mortar.pound_cycle_ticks", 6, 2, 100);
    public final DoubleValue crusherMortarDurationMultiplier =
            new DoubleValue("tools.crusher_mortar.duration_multiplier", 0.1D, 0.05D, 20.0D);
    public final IntValue crusherMortarDefaultDuration =
            new IntValue("tools.crusher_mortar.default_duration", 100, 1, 1200);

    // ===================== 搅拌杖 =====================
    public final IntValue stirringStaffWindupTicks = new IntValue("tools.stirring_staff.windup_ticks", 8, 0, 100);
    public final IntValue stirringStaffProcessingTicks =
            new IntValue("tools.stirring_staff.processing_ticks", 52, 1, 1200);

    // ===================== 冲压锤 =====================
    public final IntValue pressHammerChargeTicks = new IntValue("tools.press_hammer.charge_ticks", 16, 1, 200);
    public final IntValue pressHammerChargeWindowTicks =
            new IntValue("tools.press_hammer.charge_window_ticks", 20, 1, 200);
    /** 0.8.1 新增：蓄力暴击伤害百分比（100 = 不加成，150 = 1.5 倍）。 */
    public final IntValue pressHammerCritDamagePercent =
            new IntValue("tools.press_hammer.crit_damage_percent", 150, 100, 500);
    /**
     * 0.8.1 新增：冲压锤是否整组加工（工作盆与置物台/传送带都适用；对应 Create 的
     * {@code recipes.bulkPressing}）。默认 false —— 份数由批量加工附魔决定。
     */
    public final BoolValue pressHammerProcessFullStack =
            new BoolValue("tools.press_hammer.process_full_stack", false);

    // ===================== 合成手套 =====================
    /** 0.8.1 新增：合成手套蓄力门槛（按住多少 tick 才触发一次网格合成）。 */
    public final IntValue craftingGloveChargeTicks =
            new IntValue("tools.crafting_glove.charge_ticks", 16, 1, 200);
    /** 0.8.1 新增：合成手套一次扫描的连通置物台上限。 */
    public final IntValue craftingGloveMaxDepots =
            new IntValue("tools.crafting_glove.max_depots", 256, 1, 4096);

    // ===================== 风箱 =====================
    public final IntValue bellowsChargeTicks = new IntValue("tools.bellows.charge_ticks", 16, 1, 200);
    /** 0.8.1 新增：风箱对着生物吹风时的基础推力（随距离衰减，0 = 不推）。 */
    public final IntValue bellowsPushStrength =
            new IntValue("tools.bellows.push_strength", 5, 0, 20);
    /** 0.8.1 新增：鼓风（blasting）点燃生物的秒数。 */
    public final IntValue bellowsBlastIgniteSeconds =
            new IntValue("tools.bellows.blast_ignite_seconds", 6, 0, 30);
    /** 0.8.1 新增：烟熏（smoking）点燃生物的秒数。 */
    public final IntValue bellowsSmokeIgniteSeconds =
            new IntValue("tools.bellows.smoke_ignite_seconds", 2, 0, 30);
    /** 0.8.1 新增：缠魂（haunting）给生物的失明/缓慢持续秒数。 */
    public final IntValue bellowsHauntingSeconds =
            new IntValue("tools.bellows.haunting_seconds", 3, 0, 30);
    /**
     * 0.8.1 新增：风箱是否只用 Create 原版 4 种鼓风（blasting / smoking / haunting / splashing）。
     * true 时忽略一切第三方鼓风兼容（自动发现的触媒与数据包条目都不再解析）。
     */
    public final BoolValue bellowsVanillaFanOnly =
            new BoolValue("tools.bellows.vanilla_fan_only", false);
    /**
     * 0.8.0 新增：对着<b>掉落物</b>吹时，是否一口气把整摞都加工掉。
     *
     * <p>默认 false —— 和 0.7.0 一样一口只吃一个（{@code BatchCrafting} 的份数上限仍然生效）。
     * 置物台上的物品与传送带上的物品不受此开关影响。</p>
     */
    public final BoolValue bellowsProcessFullStack = new BoolValue("tools.bellows.process_full_stack", false);
    /**
     * 风箱介质类型的覆盖表（v2 新增）。
     *
     * <p>一行一条，格式 {@code "<物品或类型 id>=<类型 id | none | 整数>"}：</p>
     * <ul>
     *   <li>{@code "minecraft:lava_bucket=dndesires:fan_seething"} —— 把某一物品钉到某类型；</li>
     *   <li>{@code "minecraft:lava_bucket=none"} —— 这个物品不再当介质；</li>
     *   <li>{@code "create_dragons_plus:freezing=none"} —— 整套第三方类型禁用；</li>
     *   <li>{@code "create_dragons_plus:freezing=10} —— 调整类型优先级（越大越优先）。</li>
     * </ul>
     * 解析逻辑见 {@code BellowsMediaRegistry#rules()}。
     */
    public final StringListValue bellowsTypeOverrides =
            new StringListValue("tools.bellows.bellows_type_overrides", List.of());

    // ===================== 灌注枪 =====================
    public final IntValue infusionGunLongPressThreshold =
            new IntValue("tools.infusion_gun.long_press_threshold", 8, 0, 100);
    /** 0.8.1 新增：灌注枪最多能装多少 mB 流体。 */
    public final IntValue infusionGunCapacity =
            new IntValue("tools.infusion_gun.capacity", 1000, 100, 8000);
    public final IntValue infusionGunExtractIntervalTicks =
            new IntValue("tools.infusion_gun.extract_interval_ticks", 8, 1, 100);
    /**
     * 0.8.0 新增：手持灌注枪、空手潜行右键且准心未命中方块时，把枪里存的液体倒空。
     *
     * <p>默认 true。只有「准心没对着方块」时才触发，所以不会顶掉对着容器灌液的动作。</p>
     */
    public final BoolValue infusionGunClearOnSneak =
            new BoolValue("tools.infusion_gun.clear_on_sneak", true);

    // ===================== 手册 =====================
    /**
     * 0.8.0 新增：首次登录（每个存档每人一次）是否赠送一本 Patchouli 手册《手搓学手册》。
     *
     * <p>默认 false —— 由整合包作者决定是否开启；不开启时玩家靠「冲压锤砸书」的配方拿手册。
     * 需要装 Patchouli，没装时无感（连赠送逻辑都跳过）。</p>
     */
    public final BoolValue giveGuideBookOnFirstJoin =
            new BoolValue("guidebook.give_on_first_join", false);

    // ===================== 调试（0.8.1） =====================
    /** 调试日志总开关；打开后 {@code [HandMade-Debug]} 日志以 INFO 输出。 */
    public final BoolValue debugEnabled = new BoolValue("debug.enable_debug", false);
    /** 配方查询详细日志：逐次输出配方池的查询与过滤数量统计。 */
    public final BoolValue debugVerboseRecipe = new BoolValue("debug.verbose_recipe", false);

    // ===================== 对外 API（0.8.1） =====================
    /** 加工成功时是否发 {@code HandMadeToolUsedEvent}（默认 true）。 */
    public final BoolValue apiFireToolUsedEvents = new BoolValue("api.fire_tool_used_events", true);

    // ===================== 配方查看器兼容（0.8.1） =====================
    /** 是否向 JEI 注册本模组的配方分类与配方（默认 true）。 */
    public final BoolValue compatEnableJei = new BoolValue("compat.enable_jei", true);

    // ===================== 批量加工附魔的来源（0.8.1） =====================
    /** 允许批量加工附魔在附魔台刷出（默认 true）。 */
    public final BoolValue batchCraftingEnchantingTable =
            new BoolValue("batch_crafting.enchanting_table", true);
    /** 允许批量加工附魔书出现在宝箱战利品里（默认 true）。 */
    public final BoolValue batchCraftingChestLoot =
            new BoolValue("batch_crafting.chest_loot", true);

    private ServerConfig() {
        // 字段初始化时已把各值登记进 ALL_VALUES
    }

    /**
     * 按字段声明顺序列出全部配置项（只读视图），供配置界面遍历。
     *
     * <p>顺序即 {@link #toJson()} 的写入顺序，所以界面上的排列与写出的
     * JSON 一致，不会因为反射或哈希顺序而变。</p>
     */
    public static List<Value<?>> allValues() {
        return java.util.Collections.unmodifiableList(ALL_VALUES);
    }

    // ===================== 生命周期 =====================

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("create_hand_made-server.json");
    }

    /** 服务端/单机启动时读盘；缺失则写出一份默认值。 */
    public static void load() {
        Path path = file();
        JsonObject root = new JsonObject();
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                JsonElement parsed = GSON.fromJson(reader, JsonElement.class);
                if (parsed != null && parsed.isJsonObject()) {
                    root = parsed.getAsJsonObject();
                }
            } catch (Exception ex) {
                CreateHandMade.LOGGER.warn("Failed to read {}", path, ex);
            }
        }
        INSTANCE.apply(root);
        INSTANCE.save();
    }

    public void save() {
        Path path = file();
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(toJson(), writer);
            }
        } catch (IOException ex) {
            CreateHandMade.LOGGER.warn("Failed to write {}", path, ex);
        }
    }

    // ===================== 序列化（供网络同步） =====================

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        for (Value<?> value : ALL_VALUES) {
            root.add(value.path, value.toJson());
        }
        return root;
    }

    /** 从 JSON 覆盖内存值（缺省键保持当前值）。 */
    public void apply(JsonObject root) {
        for (Value<?> value : ALL_VALUES) {
            if (root.has(value.path)) {
                try {
                    value.fromJson(root.get(value.path));
                } catch (Exception ex) {
                    CreateHandMade.LOGGER.warn("Invalid value for config key '{}' — keeping current", value.path);
                }
            }
        }
    }

    // ===================== 服务端下发 =====================

    /**
     * 当前的配置是否来自服务器（{@link #applyFromServer} 被调用过）。
     *
     * <p>为 true 时本地文件里的值已经不重要了：界面不再写盘，改动也不会生效——
     * 服务端在每次登录时都会重新推一份。</p>
     */
    private static volatile boolean remote;

    /**
     * 进入服务器前的本地值快照（断开时按它回滚）。
     *
     * <p>{@link #toJson()} 每次都新建 JsonObject，所以这份快照天然是深拷贝；只在「第一次进服」时拍，
     * 避免 A 服 → B 服 连续登录时把 B 服的配置当成「本地值」存进快照。</p>
     */
    private static volatile JsonObject localSnapshot;

    public static boolean isRemote() {
        return remote;
    }

    /**
     * 应用服务端推来的配置（{@code network/ServerConfigPacket}）。
     *
     * <p>不写盘：这是别人的配置，写到玩家本地只会让下次单机开档时被悄悄继承。</p>
     */
    public static void applyFromServer(JsonObject root) {
        if (localSnapshot == null) {
            localSnapshot = INSTANCE.toJson();
        }
        INSTANCE.apply(root);
        remote = true;
        CreateHandMade.LOGGER.debug("Applied {} config keys from the server", root.size());
    }

    /** 断开连接时调用：按进服前的快照回滚，回到本地配置的语义。 */
    public static void clearRemote() {
        JsonObject snapshot = localSnapshot;
        localSnapshot = null;
        if (snapshot != null) {
            INSTANCE.apply(snapshot);
        }
        remote = false;
    }

    // ===================== 值类型 =====================

    public abstract static class Value<T> {
        private final String path;
        private final T defaultValue;
        protected T current;

        private Value(String path, T defaultValue) {
            this.path = path;
            this.defaultValue = defaultValue;
            this.current = defaultValue;
            ALL_VALUES.add(this);
        }

        public T get() {
            return current;
        }

        public T getDefault() {
            return defaultValue;
        }

        public void set(T value) {
            this.current = clamp(value);
        }

        public String getPath() {
            return path;
        }

        protected abstract T clamp(T value);

        protected abstract JsonElement toJson();

        protected abstract void fromJson(JsonElement json);
    }

    public static final class IntValue extends Value<Integer> {
        private final int min;
        private final int max;

        private IntValue(String path, int defaultValue, int min, int max) {
            super(path, defaultValue);
            this.min = min;
            this.max = max;
        }

        @Override
        protected Integer clamp(Integer value) {
            return Math.max(min, Math.min(max, value));
        }

        /** 下限（配置界面的步进与滑块需要）。 */
        public int min() {
            return min;
        }

        /** 上限（配置界面的步进与滑块需要）。 */
        public int max() {
            return max;
        }

        @Override
        protected JsonPrimitive toJson() {
            return new JsonPrimitive(current);
        }

        @Override
        protected void fromJson(JsonElement json) {
            set(json.getAsInt());
        }
    }

    public static final class DoubleValue extends Value<Double> {
        private final double min;
        private final double max;

        private DoubleValue(String path, double defaultValue, double min, double max) {
            super(path, defaultValue);
            this.min = min;
            this.max = max;
        }

        public double getD() {
            return current;
        }

        /** 下限（配置界面的步进与滑块需要）。 */
        public double min() {
            return min;
        }

        /** 上限（配置界面的步进与滑块需要）。 */
        public double max() {
            return max;
        }

        @Override
        protected Double clamp(Double value) {
            return Math.max(min, Math.min(max, value));
        }

        @Override
        protected JsonPrimitive toJson() {
            return new JsonPrimitive(current);
        }

        @Override
        protected void fromJson(JsonElement json) {
            set(json.getAsDouble());
        }
    }

    public static final class BoolValue extends Value<Boolean> {
        private BoolValue(String path, boolean defaultValue) {
            super(path, defaultValue);
        }

        @Override
        protected Boolean clamp(Boolean value) {
            return value;
        }

        @Override
        protected JsonPrimitive toJson() {
            return new JsonPrimitive(current);
        }

        @Override
        protected void fromJson(JsonElement json) {
            set(json.getAsBoolean());
        }
    }

    /**
     * 字符串列表值（v2 新增）：JSON 里是字符串数组，配置界面暂不提供编辑器。
     *
     * <p>用 {@link JsonArray} 而不是逗号拼接：条目本身就含 {@code =} 与 {@code :}，
     * 拼接后再拆容易出错。</p>
     */
    public static final class StringListValue extends Value<List<String>> {

        private StringListValue(String path, List<String> defaultValue) {
            super(path, defaultValue);
        }

        @Override
        protected List<String> clamp(List<String> value) {
            return value == null ? List.of() : List.copyOf(value);
        }

        @Override
        protected JsonElement toJson() {
            JsonArray array = new JsonArray();
            for (String entry : current) {
                array.add(entry);
            }
            return array;
        }

        @Override
        protected void fromJson(JsonElement json) {
            if (json == null || json.isJsonNull()) {
                set(List.of());
                return;
            }
            if (!json.isJsonArray()) {
                // 也接受单个字符串，方便手写配置。
                set(List.of(json.getAsString()));
                return;
            }
            List<String> list = new ArrayList<>();
            for (JsonElement element : json.getAsJsonArray()) {
                if (element != null && element.isJsonPrimitive()) {
                    String text = element.getAsString();
                    if (!text.isBlank()) {
                        list.add(text.trim());
                    }
                }
            }
            set(list);
        }
    }
}
