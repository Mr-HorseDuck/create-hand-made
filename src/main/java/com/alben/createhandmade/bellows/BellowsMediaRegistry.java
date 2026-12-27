package com.alben.createhandmade.bellows;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.ServerConfig;
import com.zurrtum.create.api.registry.CreateRegistries;
import com.zurrtum.create.content.kinetics.fan.processing.FanProcessingType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 风箱介质表 v2：数据包条目 + 由 Create 催化剂标签自动发现的条目。
 *
 * <p><b>与 0.6.2 的区别（本类被整体重写的理由）：</b>旧版把「介质」直接绑到
 * {@code FanProcessingType} 实例上，只认 Create 自带的四种鼓风，而且一件物品只能
 * 对应一种类型。v2 一律用<b>类型 id</b>（{@link Identifier}）——</p>
 * <ol>
 *   <li>同一件物品可以是<b>多种</b>类型的介质（例如岩浆桶既是 {@code create:blasting}
 *       也可是第三方类型），返回值是<b>按发现顺序去重</b>的候选列表，
 *       由 {@code BellowsItem} 按优先级挑一条能用上的；</li>
 *   <li>介质来源有四路：数据包的 {@code ingredients}（物品/物品标签）、{@code fluids}
 *       （流体的桶）、{@code catalysts}（催化剂标签）、以及自动发现的
 *       {@code <ns>:fan_processing_catalysts/<type>} / {@code <ns>:fan_catalysts/<type>} 标签；</li>
 *   <li>类型级开关与优先级来自 {@link ServerConfig} 的 {@code tools.bellows.bellows_type_overrides}。</li>
 * </ol>
 *
 * <p><b>为什么仍然存「选择器字符串」</b>：数据包重载走无注册表的 {@code JsonOps}，
 * {@code Ingredient.CODEC} 用不了；而且标签要等标签重载之后才可查，所以一律懒解析
 * （见 {@link BellowsMediaEntry} 的类注释）。</p>
 */
public final class BellowsMediaRegistry {

    /** 一条数据包介质：类型 id + 选择器（{@code "ns:id"} 或 {@code "#ns:tag"}）。 */
    private record MediaBinding(Identifier typeId, String selector) {
    }

    /** 数据包条目（ingredients 展开）。 */
    private static volatile List<MediaBinding> DATA_ENTRIES = List.of();
    /** 数据包的 {@code fluids}：类型 id → 流体 id 列表。 */
    private static volatile Map<Identifier, List<String>> DATA_FLUIDS = Map.of();
    /** 数据包的 {@code catalysts}：类型 id → 催化剂标签 id 列表。 */
    private static volatile Map<Identifier, List<Identifier>> DATA_CATALYST_TAGS = Map.of();
    /** 数据包的 {@code priority}：类型 id → 优先级（同类型多文件取最大）。 */
    private static volatile Map<Identifier, Integer> PRIORITY_OVERRIDES = Map.of();

    /** 自动发现：物品 → 类型 id 列表（保持发现顺序）。 */
    private static volatile Map<Item, List<Identifier>> AUTO_MAP = Map.of();
    /** 自动发现：类型 id → 流体 id 列表。 */
    private static volatile Map<Identifier, List<String>> AUTO_FLUIDS = Map.of();

    /**
     * 数据修订号：数据包重载 / 自动发现完成时自增。
     *
     * <p>{@link #resolveAll} 的结果缓存在 {@link #RESOLVE_CACHE} 里，键带上这个号，
     * 重载后旧条目自然失效（不需要精确地逐条清除）。</p>
     */
    private static volatile int dataRevision;

    /**
     * {@link #resolveAll} 的解析缓存。
     *
     * <p>为什么需要：{@code BellowsItemModel} 与 {@code ItemInHandRendererMixin} 每帧都会
     * 问一次「手上这件物品是哪些类型的介质」，而解析要遍历数据包条目 + 流体表 + 催化剂标签表
     * （装了第三方鼓风模组后接近 200 条）—— 60 FPS 下就是每秒上万次全表扫描。物品就那么几十种，
     * 结果又是纯函数（物品 + 覆盖规则 + 只认原版开关 + 数据修订号），缓存下来即可。</p>
     *
     * <p>键里不放 {@link ItemStack} 的组件：介质匹配（{@code matchesSelector}）只看物品 id
     * 与物品标签，同一物品无论带什么组件结果都一样。</p>
     */
    private record MediaKey(Item item, int overridesHash, boolean vanillaOnly, int revision) {
    }

    private static final Map<MediaKey, List<Identifier>> RESOLVE_CACHE = new ConcurrentHashMap<>();
    private static final int RESOLVE_CACHE_LIMIT = 512;

    private static void bumpDataRevision() {
        dataRevision = dataRevision + 1;
        RESOLVE_CACHE.clear();
    }

    /** 由 Create 自己的鼓风催化剂标签自动发现的类型 → 标签（保序，四种内置）。 */
    private static final Map<Identifier, TagKey<Block>> BUILT_IN_BLOCK_TAGS = new LinkedHashMap<>();
    private static final Map<Identifier, TagKey<Fluid>> BUILT_IN_FLUID_TAGS = new LinkedHashMap<>();

    /** 催化剂标签的两个已知前缀（Create 用前者，CMC 等第三方用后者）。 */
    private static final List<String> CATALYST_TAG_PREFIXES =
            List.of("fan_processing_catalysts/", "fan_catalysts/");

    /** 写死的「内置介质」：这些类型没有催化剂标签，介质只能写死（与上游一致）。 */
    private static final Identifier DP_FREEZING =
            Identifier.fromNamespaceAndPath("create_dragons_plus", "freezing");
    private static final Identifier DP_ENDING =
            Identifier.fromNamespaceAndPath("create_dragons_plus", "ending");
    private static final Map<Identifier, List<String>> BUILT_IN_MEDIA = Map.of(
            DP_FREEZING, List.of("minecraft:powder_snow_bucket"),
            DP_ENDING, List.of("minecraft:dragon_head"));

    /** 鼓风类型注册表（Fabric 侧是静态字段，不是 NeoForge 的 DeferredRegister）。 */
    private static final Identifier BLAZE_BURNER_ID =
            Identifier.fromNamespaceAndPath("create", "blaze_burner");

    // ==================== 配置覆盖（规则缓存） ====================

    /** 一条覆盖规则：{@code item} 是物品 id 或类型 id，{@code typeId} 为 null 表示 {@code none}。 */
    private record OverrideRule(Identifier key, @Nullable Identifier typeId, boolean isTypeRule) {
    }

    private static volatile List<OverrideRule> RULE_CACHE = List.of();
    private static volatile List<String> RULE_SOURCE = List.of();
    /** 类型级禁用（{@code <type>=none}）。 */
    private static volatile Set<Identifier> DISABLED_TYPES = Set.of();
    /** 类型级优先级（{@code <type>=<int>}）。 */
    private static volatile Map<Identifier, Integer> TYPE_PRIORITY = Map.of();
    /** 物品级规则索引（先到先得）：0.8.1 起从 O(n) 线性扫改成 O(1) 查表。 */
    private static volatile Map<Identifier, OverrideRule> OVERRIDE_INDEX = Map.of();
    /** 冲突报告的签名，避免每次重载都刷同样的 WARN。 */
    private static volatile String CONFLICT_SIGNATURE = "";

    private BellowsMediaRegistry() {
    }

    static {
        BUILT_IN_BLOCK_TAGS.put(BellowsFanTypes.BLASTING,
                com.zurrtum.create.AllBlockTags.FAN_PROCESSING_CATALYSTS_BLASTING);
        BUILT_IN_BLOCK_TAGS.put(BellowsFanTypes.SMOKING,
                com.zurrtum.create.AllBlockTags.FAN_PROCESSING_CATALYSTS_SMOKING);
        BUILT_IN_BLOCK_TAGS.put(BellowsFanTypes.HAUNTING,
                com.zurrtum.create.AllBlockTags.FAN_PROCESSING_CATALYSTS_HAUNTING);
        BUILT_IN_BLOCK_TAGS.put(BellowsFanTypes.SPLASHING,
                com.zurrtum.create.AllBlockTags.FAN_PROCESSING_CATALYSTS_SPLASHING);
        BUILT_IN_FLUID_TAGS.put(BellowsFanTypes.BLASTING,
                com.zurrtum.create.AllFluidTags.FAN_PROCESSING_CATALYSTS_BLASTING);
        BUILT_IN_FLUID_TAGS.put(BellowsFanTypes.SMOKING,
                com.zurrtum.create.AllFluidTags.FAN_PROCESSING_CATALYSTS_SMOKING);
        BUILT_IN_FLUID_TAGS.put(BellowsFanTypes.HAUNTING,
                com.zurrtum.create.AllFluidTags.FAN_PROCESSING_CATALYSTS_HAUNTING);
        BUILT_IN_FLUID_TAGS.put(BellowsFanTypes.SPLASHING,
                com.zurrtum.create.AllFluidTags.FAN_PROCESSING_CATALYSTS_SPLASHING);
    }

    // ==================== 数据包加载 ====================

    /**
     * 读入 {@code data/<ns>/bellows_media/*.json} 的全部条目。
     *
     * <p>同类型多文件的 {@code priority} 取最大值并打一条 INFO；其余字段按文件累加。</p>
     */
    public static void reloadData(Collection<BellowsMediaEntry> files) {
        List<MediaBinding> bindings = new ArrayList<>();
        Map<Identifier, List<String>> fluids = new LinkedHashMap<>();
        Map<Identifier, List<Identifier>> catalystTags = new HashMap<>();
        Map<Identifier, Integer> priorities = new HashMap<>();

        int skippedUnknown = 0;
        for (BellowsMediaEntry file : files) {
            Identifier typeId = file.processingTypeId();
            if (typeId == null) {
                continue;
            }
            if (typeId.getNamespace().equals("minecraft") && BellowsFanTypes.isBuiltIn(typeId)) {
                // "minecraft:blasting" 这类忘写命名空间的写法已经由 BellowsFanTypes 纠正过；
                // 走到这里说明是真正的未知类型，交给下面的注册表检查。
                skippedUnknown++;
            }
            if (!isRegisteredType(typeId)) {
                CreateHandMade.LOGGER.warn(
                        "bellows_media: type '{}' is not registered in Create's FAN_PROCESSING_TYPE registry"
                                + " (the entry stays inert until a mod registers it)", typeId);
            }

            for (String selector : file.ingredients()) {
                if (selector != null && !selector.isBlank()) {
                    bindings.add(new MediaBinding(typeId, selector.trim()));
                }
            }
            if (!file.fluids().isEmpty()) {
                fluids.computeIfAbsent(typeId, k -> new ArrayList<>()).addAll(file.fluids());
            }
            file.catalysts().ifPresent(tag -> {
                Identifier tagId = parseSelectorId(tag);
                if (tagId == null) {
                    CreateHandMade.LOGGER.warn(
                            "bellows_media: invalid 'catalysts' tag '{}' for type '{}'", tag, typeId);
                    return;
                }
                catalystTags.computeIfAbsent(typeId, k -> new ArrayList<>()).add(tagId);
            });

            int previous = priorities.getOrDefault(typeId, Integer.MIN_VALUE);
            if (file.priority() != previous) {
                if (previous != Integer.MIN_VALUE) {
                    CreateHandMade.LOGGER.info(
                            "bellows_media: priority of '{}' overridden: {} -> {}",
                            typeId, previous, Math.max(previous, file.priority()));
                }
                priorities.put(typeId, Math.max(previous, file.priority()));
            }
        }

        DATA_ENTRIES = List.copyOf(bindings);
        DATA_FLUIDS = freezeLists(fluids);
        Map<Identifier, List<Identifier>> frozenTags = new LinkedHashMap<>();
        catalystTags.forEach((k, v) -> frozenTags.put(k, List.copyOf(new LinkedHashSet<>(v))));
        DATA_CATALYST_TAGS = Map.copyOf(frozenTags);
        PRIORITY_OVERRIDES = Map.copyOf(priorities);
        bumpDataRevision();

        String extra = skippedUnknown > 0 ? " (" + skippedUnknown + " with unqualified namespace)" : "";
        CreateHandMade.LOGGER.info("Loaded {} bellows media entries from {} file(s){}",
                bindings.size(), files.size(), extra);

        for (Map.Entry<Identifier, Integer> e : new TreeMap<>(PRIORITY_OVERRIDES).entrySet()) {
            if (e.getValue() != 0) {
                CreateHandMade.LOGGER.info("  priority override: {} = {}", e.getKey(), e.getValue());
            }
        }
        reportConflicts();
    }

    // ==================== 自动发现 ====================

    /**
     * 从催化剂标签自动发现介质。
     *
     * <p><b>与上游的差别</b>：上游遍历「注册表里全部标签」再按名称前缀过滤；这里反过来
     * 遍历「注册表里全部鼓风类型」，对每个类型探测两个前缀下的方块/物品/流体标签。
     * 结果集等价（标签必须挂在某个已注册类型名下才有效），但不需要
     * {@code Registry#getTags()} 这个在 26.x 上签名变过的 API。</p>
     */
    public static void autoDiscover() {
        Map<Item, List<Identifier>> items = new LinkedHashMap<>();
        Map<Identifier, List<String>> fluids = new LinkedHashMap<>();

        // ① Create 自己的四个内置类型：直接用 AllBlockTags / AllFluidTags 常量，
        //    即使类型注册表在这个时机还没填充也能拿到。
        BUILT_IN_BLOCK_TAGS.forEach((typeId, tag) -> {
            for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(tag)) {
                Item item = holder.value().asItem();
                if (item != Items.AIR) {
                    addType(items, item, typeId);
                }
            }
        });
        BUILT_IN_FLUID_TAGS.forEach((typeId, tag) -> {
            for (Holder<Fluid> holder : BuiltInRegistries.FLUID.getTagOrEmpty(tag)) {
                Item bucket = holder.value().getBucket();
                if (bucket != Items.AIR) {
                    addType(items, bucket, typeId);
                }
                addFluid(fluids, typeId, BuiltInRegistries.FLUID.getKey(holder.value()));
            }
        });

        // ② 其余类型（含第三方）：探测 <ns>:fan_processing_catalysts/<path> 与 <ns>:fan_catalysts/<path>。
        int discoveredTypes = 0;
        for (Identifier typeId : CreateRegistries.FAN_PROCESSING_TYPE.keySet()) {
            if (BUILT_IN_BLOCK_TAGS.containsKey(typeId)) {
                continue;
            }
            boolean any = false;
            for (String prefix : CATALYST_TAG_PREFIXES) {
                Identifier tagId = Identifier.fromNamespaceAndPath(typeId.getNamespace(),
                        prefix + typeId.getPath());

                for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(
                        TagKey.create(Registries.BLOCK, tagId))) {
                    Item item = holder.value().asItem();
                    if (item != Items.AIR) {
                        addType(items, item, typeId);
                        any = true;
                    }
                }
                for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(
                        TagKey.create(Registries.ITEM, tagId))) {
                    if (holder.value() != Items.AIR) {
                        addType(items, holder.value(), typeId);
                        any = true;
                    }
                }
                for (Holder<Fluid> holder : BuiltInRegistries.FLUID.getTagOrEmpty(
                        TagKey.create(Registries.FLUID, tagId))) {
                    Item bucket = holder.value().getBucket();
                    if (bucket != Items.AIR) {
                        addType(items, bucket, typeId);
                    }
                    addFluid(fluids, typeId, BuiltInRegistries.FLUID.getKey(holder.value()));
                    any = true;
                }
            }
            if (any) {
                discoveredTypes++;
            }
        }

        // ③ 命名模式兜底：<ns>:*_dye_bucket / *_fan_dyeing_catalyst →
        //    <ns>:coloring_<variant> / <ns>:<variant>（Create: Dragons Plus 的染色鼓风）。
        scanItemPatterns(items);

        Map<Item, List<Identifier>> frozenItems = new LinkedHashMap<>();
        items.forEach((item, types) -> frozenItems.put(item, List.copyOf(new LinkedHashSet<>(types))));
        AUTO_MAP = Map.copyOf(frozenItems);
        AUTO_FLUIDS = freezeLists(fluids);
        bumpDataRevision();

        CreateHandMade.LOGGER.debug("bellows auto-discovery: {} items, {} fluid types, {} third-party types",
                frozenItems.size(), fluids.size(), discoveredTypes);
        reportConflicts();
    }

    /** 客户端标签可能还没同步时，惰性补算一次。 */
    private static void ensureAutoDiscovered() {
        if (AUTO_MAP.isEmpty()) {
            autoDiscover();
        }
    }

    private static void addType(Map<Item, List<Identifier>> map, Item item, Identifier typeId) {
        List<Identifier> list = map.computeIfAbsent(item, k -> new ArrayList<>());
        if (!list.contains(typeId)) {
            list.add(typeId);
        }
    }

    private static void addFluid(Map<Identifier, List<String>> map, Identifier typeId,
                                 @Nullable Identifier fluidId) {
        if (fluidId == null) {
            return;
        }
        List<String> list = map.computeIfAbsent(typeId, k -> new ArrayList<>());
        String id = fluidId.toString();
        if (!list.contains(id)) {
            list.add(id);
        }
    }

    /**
     * 命名模式兜底：染色桶这类「同一个类型在多个命名空间下拼名字」的情况。
     *
     * <p>扫描全部物品 id，去掉 {@code _dye_bucket} / {@code _fan_dyeing_catalyst} 后缀得到
     * 变体名，再按 {@code <ns>:coloring_<variant>}、{@code <ns>:<variant>} 找已注册类型。</p>
     */
    private static void scanItemPatterns(Map<Item, List<Identifier>> items) {
        List<String> suffixes = List.of("_dye_bucket", "_fan_dyeing_catalyst");
        for (Identifier itemId : BuiltInRegistries.ITEM.keySet()) {
            String path = itemId.getPath();
            for (String suffix : suffixes) {
                if (!path.endsWith(suffix) || path.length() == suffix.length()) {
                    continue;
                }
                String variant = path.substring(0, path.length() - suffix.length());
                String ns = itemId.getNamespace();
                Identifier coloring =
                        Identifier.fromNamespaceAndPath(ns, "coloring_" + variant);
                Identifier plain = Identifier.fromNamespaceAndPath(ns, variant);
                Item item = BuiltInRegistries.ITEM.getOptional(itemId).orElse(null);
                if (item == null || item == Items.AIR) {
                    break;
                }
                if (isRegisteredType(coloring)) {
                    addType(items, item, coloring);
                }
                if (isRegisteredType(plain)) {
                    addType(items, item, plain);
                }
                break;
            }
        }
    }

    // ==================== 查询 ====================

    /** 这件物品是不是某种鼓风类型的介质（渲染用，不看类型是否还活着）。 */
    public static boolean isMedia(@Nullable ItemStack stack) {
        return stack != null && !resolveAll(stack).isEmpty();
    }

    /**
     * 这件物品能当<b>哪些</b>类型的介质（按发现顺序去重）。
     *
     * <p>被 {@code bellows_type_overrides} 禁用的类型、以及写死的抑制规则
     * （{@code create:blaze_burner} 只认 {@code create:smoking}）在这里就被剔除。</p>
     */
    public static List<Identifier> resolveAll(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return List.of();
        }
        // 先做一次自动发现（幂等），再算键 —— 否则第一次调用时 revision 还没稳定。
        ensureAutoDiscovered();

        Item item = stack.getItem();
        MediaKey key = new MediaKey(item, overridesHash(), vanillaFanOnly(), dataRevision);
        List<Identifier> cached = RESOLVE_CACHE.get(key);
        if (cached != null) {
            return cached;
        }

        LinkedHashSet<Identifier> ids = new LinkedHashSet<>();

        for (MediaBinding binding : DATA_ENTRIES) {
            if (matchesSelector(binding.selector(), stack)) {
                ids.add(binding.typeId());
            }
        }
        for (Map.Entry<Identifier, List<String>> e : DATA_FLUIDS.entrySet()) {
            for (String fluidId : e.getValue()) {
                if (isBucketOf(fluidId, item)) {
                    ids.add(e.getKey());
                    break;
                }
            }
        }
        for (Map.Entry<Identifier, List<Identifier>> e : DATA_CATALYST_TAGS.entrySet()) {
            for (Identifier tagId : e.getValue()) {
                if (isInCatalystTag(tagId, item)) {
                    ids.add(e.getKey());
                    break;
                }
            }
        }

        ensureAutoDiscovered();
        List<Identifier> auto = AUTO_MAP.get(item);
        if (auto != null) {
            ids.addAll(auto);
        }

        ids.removeIf(typeId -> isSuppressed(item, typeId) || isTypeDisabled(typeId));
        // 0.8.1：只认原版 4 种鼓风时，第三方类型一律剔除。
        if (vanillaFanOnly()) {
            ids.removeIf(id -> !isFanTypeAccepted(id));
        }
        List<Identifier> resolved = List.copyOf(ids);
        if (RESOLVE_CACHE.size() >= RESOLVE_CACHE_LIMIT) {
            RESOLVE_CACHE.clear();
        }
        RESOLVE_CACHE.put(key, resolved);
        return resolved;
    }

    /** 配置里 {@code bellows_type_overrides} 的指纹（配置改了缓存键就变）。 */
    private static int overridesHash() {
        try {
            return ServerConfig.INSTANCE.bellowsTypeOverrides.get().hashCode();
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * 反向查询：某个类型的所有介质物品（物品本身 + 流体的桶 + 自动发现 + 写死的内置介质）。
     */
    public static List<ItemStack> getMediaFor(@Nullable Identifier typeId) {
        if (typeId == null) {
            return List.of();
        }
        // 0.8.1：被关掉的类型（白名单外 / <type>=none）不该再给出任何介质
        // （JEI 催化剂栏、客户端预览都走这里）。
        if (!isFanTypeAccepted(typeId)) {
            return List.of();
        }
        if (isTypeDisabled(typeId)) {
            return List.of();
        }
        ensureAutoDiscovered();

        List<ItemStack> result = new ArrayList<>();
        Set<Item> seen = new HashSet<>();

        Consumer<Item> sink = item -> {
            if (item != null && item != Items.AIR && seen.add(item)) {
                result.add(new ItemStack(item));
            }
        };

        for (MediaBinding binding : DATA_ENTRIES) {
            if (binding.typeId().equals(typeId)) {
                collectSelector(binding.selector(), sink);
            }
        }
        for (String fluidId : DATA_FLUIDS.getOrDefault(typeId, List.of())) {
            bucketOf(fluidId).ifPresent(sink);
        }
        for (Identifier tagId : DATA_CATALYST_TAGS.getOrDefault(typeId, List.of())) {
            for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(
                    TagKey.create(Registries.BLOCK, tagId))) {
                Item item = holder.value().asItem();
                if (item != Items.AIR) {
                    sink.accept(item);
                }
            }
            for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(
                    TagKey.create(Registries.ITEM, tagId))) {
                sink.accept(holder.value());
            }
        }

        for (Map.Entry<Item, List<Identifier>> e : AUTO_MAP.entrySet()) {
            if (e.getValue().contains(typeId) && !isSuppressed(e.getKey(), typeId)) {
                sink.accept(e.getKey());
            }
        }

        for (String selector : BUILT_IN_MEDIA.getOrDefault(typeId, List.of())) {
            collectSelector(selector, sink);
        }

        result.removeIf(stack -> isSuppressed(stack.getItem(), typeId));
        return result;
    }

    /** 某个类型能用的介质流体（供 Create: Dragons Plus 之类的兼容层查询）。 */
    public static List<Fluid> getFluidsFor(@Nullable Identifier typeId) {
        if (typeId == null) {
            return List.of();
        }
        ensureAutoDiscovered();

        LinkedHashSet<Fluid> result = new LinkedHashSet<>();
        for (String fluidId : DATA_FLUIDS.getOrDefault(typeId, List.of())) {
            fluid(fluidId).ifPresent(result::add);
        }
        for (String fluidId : AUTO_FLUIDS.getOrDefault(typeId, List.of())) {
            fluid(fluidId).ifPresent(result::add);
        }
        return List.copyOf(result);
    }

    /**
     * 空安全的物品触媒查询（渲染层专用）。
     *
     * <p>{@code typeId} 为 {@code null} 时返回空列表 —— {@code fan_type} 是 serializer 写入的，
     * JSON 漏写时会是 {@code null}，JEI 页面不该因为一条坏配方炸掉。</p>
     *
     * <p>还会带上<b>配置里指向该类型的物品</b>：有些鼓风类型（典型是 Dragon+ 的
     * {@code freezing}）没有任何触媒标签，只靠 {@code tools.bellows.bellows_type_overrides}
     * 的一行（如 {@code minecraft:powder_snow_bucket=...:freezing}）才能选中；只按标签查的话
     * JEI 触媒槽会空着。已在列表里的不重复。</p>
     */
    public static List<ItemStack> mediaFor(@Nullable Identifier typeId) {
        if (typeId == null) {
            return List.of();
        }

        List<ItemStack> base = getMediaFor(typeId);
        List<ItemStack> out = null;
        Set<Item> seen = null;

        for (OverrideRule rule : rules()) {
            if (rule.isTypeRule() || !typeId.equals(rule.typeId())) {
                continue;
            }
            Item item = BuiltInRegistries.ITEM.getOptional(rule.key()).orElse(Items.AIR);
            if (item == Items.AIR) {
                continue;
            }
            if (seen == null) {
                seen = new HashSet<>(base.size());
                for (ItemStack stack : base) {
                    seen.add(stack.getItem());
                }
                out = new ArrayList<>(base.size() + 1);
                out.addAll(base);
            }
            if (seen.add(item)) {
                out.add(new ItemStack(item));
            }
        }

        return out == null ? base : List.copyOf(out);
    }

    /** 空安全的流体触媒查询，语义同 {@link #mediaFor(Identifier)}。 */
    public static List<Fluid> fluidsFor(@Nullable Identifier typeId) {
        return typeId == null ? List.of() : getFluidsFor(typeId);
    }

    // ==================== 原版鼓风白名单（0.8.1） ====================

    /**
     * Create 原版 4 种鼓风类型的 id —— {@code tools.bellows.vanilla_fan_only = true} 时只放行这几个。
     *
     * <p>用字面量而不是去摸 Create 的注册表：这套过滤要在任何阶段都能算，id 本身是常量。</p>
     */
    private static final Set<Identifier> VANILLA_FAN_TYPES = Set.of(
            Identifier.fromNamespaceAndPath("create", "blasting"),
            Identifier.fromNamespaceAndPath("create", "smoking"),
            Identifier.fromNamespaceAndPath("create", "haunting"),
            Identifier.fromNamespaceAndPath("create", "splashing")
    );

    /** 当前是否「只认 Create 原版 4 种鼓风」（配置读不到时返回 false，即保持默认行为）。 */
    private static boolean vanillaFanOnly() {
        try {
            return ServerConfig.INSTANCE.bellowsVanillaFanOnly.get();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 该鼓风类型 id 在当前配置下是否被接受（只认原版时为白名单判断，否则全收）。 */
    public static boolean isFanTypeAccepted(@Nullable Identifier typeId) {
        return typeId != null && (!vanillaFanOnly() || VANILLA_FAN_TYPES.contains(typeId));
    }

    /** 当前是否「只认 Create 原版 4 种鼓风」（给 JEI 等其它模块用）。 */
    public static boolean isVanillaFanOnly() {
        return vanillaFanOnly();
    }

    /** 数据包/配置里给这个类型设的优先级（越小越靠后；默认 0）。 */
    public static int priorityOf(@Nullable Identifier typeId) {
        if (typeId == null) {
            return 0;
        }
        return PRIORITY_OVERRIDES.getOrDefault(typeId, 0);
    }

    /** 配置里给这个类型设的优先级（{@code <type>=<int>}）。 */
    public static int typePriorityOverride(@Nullable Identifier typeId) {
        if (typeId == null) {
            return 0;
        }
        rules();
        return TYPE_PRIORITY.getOrDefault(typeId, 0);
    }

    /** 这个类型是否被配置禁用（{@code <type>=none}）。 */
    public static boolean isTypeDisabled(@Nullable Identifier typeId) {
        if (typeId == null) {
            return true;
        }
        rules();
        return DISABLED_TYPES.contains(typeId);
    }

    /** 写死的抑制规则：打火机只认烟熏，别的类型一律不认（与上游一致）。 */
    private static boolean isSuppressed(@Nullable Item item, @Nullable Identifier typeId) {
        if (item == null || typeId == null) {
            return false;
        }
        if (!BLAZE_BURNER_ID.equals(BuiltInRegistries.ITEM.getKey(item))) {
            return false;
        }
        return !BellowsFanTypes.SMOKING.equals(typeId);
    }

    /** 「这件物品最终生效的类型」+「配置指定的首选类型」。 */
    public record EffectiveTypes(List<Identifier> ids, @Nullable Identifier preferred) {

        public static final EffectiveTypes EMPTY = new EffectiveTypes(List.of(), null);

        public boolean isEmpty() {
            return ids.isEmpty();
        }
    }

    /**
     * 解算一件物品的生效类型。
     *
     * <p>配置规则有三种形态：{@code <item>=<type>}（把物品改成某类型的介质）、
     * {@code <item>=none}（这个物品不再当介质）、以及类型级的 {@code <type>=none}
     * （整套类型禁用，在 {@link #resolveAll} 里已经剔除）。</p>
     */
    public static EffectiveTypes resolveEffective(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return EffectiveTypes.EMPTY;
        }
        List<Identifier> base = resolveAll(stack);
        Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());

        OverrideRule rule = overrideFor(itemId);
        if (rule == null) {
            return new EffectiveTypes(base, null);
        }
        if (rule.typeId() == null) {
            return EffectiveTypes.EMPTY;
        }
        // 0.8.1：配置里的优先类型也要过白名单与禁用表，否则 override 会把第三方类型
        // 重新注回候选表（resolveAll 的过滤就白做了），或绕过 <type>=none 的禁用。
        if (!isFanTypeAccepted(rule.typeId()) || isTypeDisabled(rule.typeId())) {
            return new EffectiveTypes(base, null);
        }
        List<Identifier> ids = new ArrayList<>(base);
        if (!ids.contains(rule.typeId())) {
            ids.add(0, rule.typeId());
        }
        return new EffectiveTypes(List.copyOf(ids), rule.typeId());
    }

    // ==================== 配置规则 ====================

    @Nullable
    private static OverrideRule overrideFor(@Nullable Identifier itemId) {
        if (itemId == null) {
            return null;
        }
        if (rules().isEmpty()) {
            return null;
        }
        return OVERRIDE_INDEX.get(itemId);
    }

    /**
     * 解析 {@code tools.bellows.bellows_type_overrides}。
     *
     * <p>格式：{@code "<item 或 type id>=<type id | none | 整数>"}，一行一条。
     * 左侧若是已注册的鼓风类型 id，就当成<b>类型级</b>规则（{@code none} 禁用、
     * 整数设优先级）；否则当成物品级规则。结果按配置内容缓存，配置一改就重算。</p>
     */
    private static List<OverrideRule> rules() {
        List<String> source = ServerConfig.INSTANCE.bellowsTypeOverrides.get();
        if (source.equals(RULE_SOURCE)) {
            return RULE_CACHE;
        }

        List<OverrideRule> itemRules = new ArrayList<>();
        Set<Identifier> disabled = new HashSet<>();
        Map<Identifier, Integer> priorities = new HashMap<>();

        for (String raw : source) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            int split = raw.indexOf('=');
            if (split <= 0 || split == raw.length() - 1) {
                CreateHandMade.LOGGER.warn("bellows_type_overrides: ignoring malformed entry '{}'", raw);
                continue;
            }
            String left = raw.substring(0, split).trim();
            String right = raw.substring(split + 1).trim();

            Identifier leftId = BellowsFanTypes.tryParse(left);
            if (leftId == null) {
                CreateHandMade.LOGGER.warn("bellows_type_overrides: '{}' is not a valid id", left);
                continue;
            }

            boolean typeRule = isRegisteredType(leftId);
            if (typeRule) {
                if ("none".equalsIgnoreCase(right)) {
                    disabled.add(leftId);
                    continue;
                }
                try {
                    priorities.put(leftId, Integer.parseInt(right));
                    continue;
                } catch (NumberFormatException ignored) {
                    // 右侧不是整数也不是 none：留给下面按物品规则处理会误导，直接报错。
                    CreateHandMade.LOGGER.warn(
                            "bellows_type_overrides: type '{}' expects 'none' or an integer, got '{}'",
                            leftId, right);
                    continue;
                }
            }

            Identifier target = "none".equalsIgnoreCase(right) ? null : BellowsFanTypes.tryParse(right);
            if (target == null && !"none".equalsIgnoreCase(right)) {
                CreateHandMade.LOGGER.warn("bellows_type_overrides: '{}' is not a valid type id", right);
                continue;
            }
            if (target != null && !isRegisteredType(target)) {
                if (FabricLoader.getInstance().isModLoaded(target.getNamespace())) {
                    CreateHandMade.LOGGER.warn(
                            "bellows_type_overrides: fan type '{}' is unknown though mod '{}' is loaded",
                            target, target.getNamespace());
                } else {
                    CreateHandMade.LOGGER.debug(
                            "bellows_type_overrides: fan type '{}' unavailable (mod '{}' not installed)",
                            target, target.getNamespace());
                }
            }
            if (itemRules.stream().anyMatch(rule -> rule.key().equals(leftId))) {
                CreateHandMade.LOGGER.warn(
                        "bellows_type_overrides: duplicate entry for '{}' — first one wins", leftId);
                continue;
            }
            itemRules.add(new OverrideRule(leftId, target, false));
        }

        DISABLED_TYPES = Set.copyOf(disabled);
        TYPE_PRIORITY = Map.copyOf(priorities);
        Map<Identifier, OverrideRule> index = new HashMap<>();
        for (OverrideRule itemRule : itemRules) {
            index.putIfAbsent(itemRule.key(), itemRule);
        }
        OVERRIDE_INDEX = Map.copyOf(index);
        RULE_CACHE = List.copyOf(itemRules);
        RULE_SOURCE = List.copyOf(source);
        return RULE_CACHE;
    }

    // ==================== 冲突报告 ====================

    /**
     * 报告「一件物品同时是多种类型的介质」的情况。
     *
     * <p>这不是错误（多候选是 v2 的特性），但绝大多数情况下是数据包写重了，
     * 所以按物品排序后打一次 WARN，签名不变就不重复刷屏。</p>
     */
    private static void reportConflicts() {
        Map<Item, List<Identifier>> merged = new LinkedHashMap<>();
        for (MediaBinding binding : DATA_ENTRIES) {
            collectSelector(binding.selector(), item -> {
                if (!isSuppressed(item, binding.typeId())) {
                    List<Identifier> list = merged.computeIfAbsent(item, k -> new ArrayList<>());
                    if (!list.contains(binding.typeId())) {
                        list.add(binding.typeId());
                    }
                }
            });
        }
        AUTO_MAP.forEach((item, types) -> {
            List<Identifier> list = merged.computeIfAbsent(item, k -> new ArrayList<>());
            for (Identifier typeId : types) {
                if (!isSuppressed(item, typeId) && !list.contains(typeId)) {
                    list.add(typeId);
                }
            }
        });

        List<String> conflicts = new ArrayList<>();
        for (Map.Entry<Item, List<Identifier>> e : merged.entrySet()) {
            if (e.getValue().size() > 1) {
                conflicts.add(e.getKey() + " -> " + e.getValue());
            }
        }
        conflicts.sort(String::compareTo);

        String signature = String.join("|", conflicts);
        if (signature.equals(CONFLICT_SIGNATURE)) {
            return;
        }
        CONFLICT_SIGNATURE = signature;

        if (conflicts.isEmpty()) {
            return;
        }
        CreateHandMade.LOGGER.warn("{} item(s) are media for more than one fan type:", conflicts.size());
        for (String line : conflicts) {
            CreateHandMade.LOGGER.warn(" - {}", line);
        }
        CreateHandMade.LOGGER.warn(
                "Configure 'tools.bellows.bellows_type_overrides' in create_hand_made-server.json"
                        + " to pin an item to one type ('<item>=<type>') or drop it ('<item>=none').");
    }

    // ==================== 选择器解析 ====================

    private static boolean isRegisteredType(@Nullable Identifier typeId) {
        return typeId != null && CreateRegistries.FAN_PROCESSING_TYPE.getValue(typeId) != null;
    }

    /** {@code "#ns:tag"} → 物品标签；{@code "ns:id"} → 单个物品。 */
    private static boolean matchesSelector(String selector, ItemStack stack) {
        if (selector == null || selector.isEmpty()) {
            return false;
        }
        if (selector.charAt(0) == '#') {
            TagKey<Item> tag = itemTag(selector.substring(1));
            return tag != null && stack.getItem().builtInRegistryHolder().is(tag);
        }
        Identifier id = Identifier.tryParse(selector);
        if (id == null) {
            return false;
        }
        return BuiltInRegistries.ITEM.getOptional(id)
                .map(item -> item == stack.getItem())
                .orElse(false);
    }

    /** 把选择器展开成具体物品，交给 {@code sink}。 */
    private static void collectSelector(String selector, Consumer<Item> sink) {
        if (selector == null || selector.isEmpty()) {
            return;
        }
        if (selector.charAt(0) == '#') {
            TagKey<Item> tag = itemTag(selector.substring(1));
            if (tag == null) {
                return;
            }
            for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
                sink.accept(holder.value());
            }
            return;
        }
        Identifier id = Identifier.tryParse(selector);
        if (id == null) {
            return;
        }
        BuiltInRegistries.ITEM.getOptional(id).ifPresent(sink);
    }

    /** 催化剂标签：方块标签里出现（取方块物品）或物品标签里出现，都算。 */
    private static boolean isInCatalystTag(Identifier tagId, Item item) {
        for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(
                TagKey.create(Registries.BLOCK, tagId))) {
            if (holder.value().asItem() == item) {
                return true;
            }
        }
        for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(
                TagKey.create(Registries.ITEM, tagId))) {
            if (holder.value() == item) {
                return true;
            }
        }
        return false;
    }

    /** {@code "fluid_id"} → 它的桶物品。 */
    private static boolean isBucketOf(String fluidId, Item item) {
        return bucketOf(fluidId).map(bucket -> bucket == item).orElse(false);
    }

    private static java.util.Optional<Item> bucketOf(String fluidId) {
        Identifier id = Identifier.tryParse(fluidId);
        if (id == null) {
            return java.util.Optional.empty();
        }
        return BuiltInRegistries.FLUID.getOptional(id)
                .map(Fluid::getBucket)
                .filter(bucket -> bucket != Items.AIR);
    }

    private static java.util.Optional<Fluid> fluid(String fluidId) {
        Identifier id = Identifier.tryParse(fluidId);
        if (id == null) {
            return java.util.Optional.empty();
        }
        return BuiltInRegistries.FLUID.getOptional(id);
    }

    @Nullable
    private static Identifier parseSelectorId(String raw) {
        String text = raw.trim();
        if (text.startsWith("#")) {
            text = text.substring(1).trim();
        }
        return Identifier.tryParse(text);
    }

    @Nullable
    private static TagKey<Item> itemTag(String rawId) {
        Identifier id = Identifier.tryParse(rawId);
        return id == null ? null : TagKey.create(Registries.ITEM, id);
    }

    private static Map<Identifier, List<String>> freezeLists(Map<Identifier, List<String>> source) {
        Map<Identifier, List<String>> frozen = new LinkedHashMap<>();
        source.forEach((typeId, list) ->
                frozen.put(typeId, List.copyOf(new LinkedHashSet<>(list))));
        return Map.copyOf(frozen);
    }
}