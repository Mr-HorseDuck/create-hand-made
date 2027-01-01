package com.alben.createhandmade.bellows;

import com.alben.createhandmade.Config;
import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.config.SyncedServerConfig;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllTags;
import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 风箱的「副手介质」注册表：把<b>物品</b>映射到<b>鼓风类型的 id</b>。
 *
 * <p>1.20.1 版：内部用 {@link ResourceLocation} 存类型，调用方通过
 * {@code CreateBuiltInRegistries.FAN_PROCESSING_TYPE.get(id)} 动态取类型对象，
 * 因此任何注册进 Create 注册表的第三方鼓风类型都能被表达。</p>
 *
 * <h3>数据来源</h3>
 * <ol>
 *   <li>数据包 {@code data/<ns>/bellows_media/*.json}：{@code ingredients} / {@code catalysts} / {@code fluids} / {@code priority}</li>
 *   <li>自动发现：扫所有 {@code fan_processing_catalysts/<type>} / {@code fan_catalysts/<type>} 标签</li>
 *   <li>id 规律：龙+ 染料桶、创意传动催化剂</li>
 *   <li>内置写死：细雪桶→freezing、龙首→ending、烈焰人燃烧室只做烟熏</li>
 * </ol>
 */
public class BellowsMediaRegistry {

    /** 一条展开后的绑定：要么是 Ingredient，要么是具体 Item。 */
    private record Binding(ResourceLocation typeId, @Nullable Ingredient ingredient, @Nullable Item item) {
        boolean matches(ItemStack stack) {
            if (item != null) return stack.getItem() == item;
            return ingredient != null && ingredient.test(stack);
        }
    }

    private static volatile List<Binding> DATA_ENTRIES = List.of();
    private static volatile Map<ResourceLocation, List<Fluid>> DATA_FLUID_MEDIA = Map.of();
    private static volatile Map<ResourceLocation, List<Fluid>> AUTO_FLUID_MEDIA = Map.of();
    private static volatile Map<ResourceLocation, Integer> PRIORITY_OVERRIDES = Map.of();
    private static volatile Map<Item, List<ResourceLocation>> AUTO_MAP = Map.of();

    // ================= 解析结果缓存 =================
    // resolveAll 每次调用都要新建一个 LinkedHashSet + 再 List.copyOf 一份，
    // 而它挂在两条真正的热路径上：风箱渲染器每帧问一次「手上/副手是不是介质」，
    // 第三方行为每个冷却窗口问一次。结果只取决于「注册表快照」和物品本身，
    // 所以这里按 Item 记一份，key = 三个 volatile 表的实例身份。
    //
    // 失效是天然的：reloadData / 配置改禁用类型都整体换表（List.copyOf / Map.copyOf /
    // Set.copyOf），实例一换，下面的快照比对立刻对不上 → 整表作废重建。不需要任何人
    // 记得手动调 clear。
    //
    // ★ 只缓存「无 NBT、未掉耐久」的栈：Ingredient 可能按 NBT 匹配，那种栈的结果
    //   不能只看 Item。风箱介质（桶、染料、打火石…）都是无 NBT 的，热路径全都命中。

    private static final int RESOLVE_CACHE_LIMIT = 256;

    private static volatile Map<Item, List<ResourceLocation>> resolveCache = Map.of();
    private static volatile List<Binding> resolveCacheEntries;
    private static volatile Map<Item, List<ResourceLocation>> resolveCacheAuto;
    private static volatile Set<ResourceLocation> resolveCacheDisabled;

    private static boolean cacheable(ItemStack stack) {
        return !stack.hasTag() && stack.getDamageValue() == 0;
    }

    /**
     * 强制作废解析缓存（配置 / 服务端同步值变化后调用）。
     * 把快照 key 置空即可让下一轮 {@link #cachedResolve} 判定失配并重建。
     */
    public static void clearResolveCache() {
        resolveCacheEntries = null;
        resolveCacheAuto = null;
        resolveCacheDisabled = null;
        resolveCache = Map.of();
    }

    /** 命中返回缓存的列表；未命中返回 null（注册表换了表也会顺手把缓存清空）。 */
    @Nullable
    private static List<ResourceLocation> cachedResolve(ItemStack stack) {
        if (!cacheable(stack)) return null;

        List<Binding> entries = DATA_ENTRIES;
        Map<Item, List<ResourceLocation>> auto = AUTO_MAP;
        Set<ResourceLocation> disabled = DISABLED_TYPES;

        if (entries != resolveCacheEntries || auto != resolveCacheAuto
                || disabled != resolveCacheDisabled) {
            resolveCacheEntries = entries;
            resolveCacheAuto = auto;
            resolveCacheDisabled = disabled;
            resolveCache = Map.of();
            return null;
        }
        return resolveCache.get(stack.getItem());
    }

    private static void putResolve(ItemStack stack, List<ResourceLocation> ids) {
        // 带 NBT / 掉过耐久的栈结果不可按 Item 复用，压根不记
        if (!cacheable(stack)) return;

        Map<Item, List<ResourceLocation>> cache = resolveCache;
        // 上限只是防止第三方模组的物品把表撑爆；到顶后只是不再记新的，结果依旧正确。
        if (cache.size() >= RESOLVE_CACHE_LIMIT) return;

        Map<Item, List<ResourceLocation>> next = new HashMap<>(cache);
        next.put(stack.getItem(), ids);
        resolveCache = next;
    }

    // ================= 内置写死规则 =================

    private static final ResourceLocation DP_FREEZING =
            new ResourceLocation("create_dragons_plus", "freezing");
    private static final ResourceLocation DP_ENDING =
            new ResourceLocation("create_dragons_plus", "ending");
    private static final ResourceLocation CREATE_SMOKING =
            new ResourceLocation("create", "smoking");
    private static final ResourceLocation BLAZE_BURNER_ID =
            new ResourceLocation("create", "blaze_burner");

    /**
     * 写死的「类型 ← 介质」映射，只覆盖那些自己没提供触媒标签的第三方鼓风类型。
     * <ul>
     *   <li>细雪桶 → 龙+ freezing</li>
     *   <li>龙首 → 龙+ ending</li>
     * </ul>
     * 这些类型由第三方模组注册，没装那个模组时 {@link #builtInMediaFor} 会返回空，
     * 不会把物品误认成介质。
     */
    private static final Map<ResourceLocation, List<ResourceLocation>> BUILT_IN_TYPE_MEDIA = Map.of(
            DP_FREEZING, List.of(new ResourceLocation("minecraft", "powder_snow_bucket")),
            DP_ENDING, List.of(new ResourceLocation("minecraft", "dragon_head"))
    );

    /** 龙+ 染料桶后缀。 */
    private static final String DYE_BUCKET_SUFFIX = "_dye_bucket";
    /** 创意传动催化剂后缀。 */
    private static final String CREATIVE_TRANSMISSION_SUFFIX = "_fan_dyeing_catalyst";
    /** 染料桶 id 的主干前缀（龙+ 实测带 coloring_ 前缀）。 */
    private static final List<String> DYE_TYPE_PREFIXES = List.of("", "coloring_");
    /** 触媒标签前缀。 */
    private static final List<String> CATALYST_TAG_PREFIXES =
            List.of("fan_processing_catalysts/", "fan_catalysts/");

    // ================= 数据包重载 =================

    public static void reloadData(Collection<BellowsMediaEntry> files) {
        List<Binding> flat = new ArrayList<>();
        Map<ResourceLocation, Integer> priorities = new HashMap<>();
        Map<ResourceLocation, List<Fluid>> dataFluids = new LinkedHashMap<>();
        int withCatalysts = 0;
        int tagItems = 0;
        int fluidOnly = 0;

        for (BellowsMediaEntry file : files) {
            ResourceLocation typeId = file.processingTypeId();

            // priority
            file.priority().ifPresent(priority -> {
                Integer previous = priorities.putIfAbsent(typeId, priority);
                if (previous != null && !previous.equals(priority)) {
                    CreateHandMade.LOGGER.warn(
                            "bellows_media: conflicting priority for {} ({} vs {}); using the larger value",
                            typeId, previous, priority);
                    priorities.put(typeId, Math.max(previous, priority));
                }
            });

            // ingredients
            for (Ingredient ing : file.ingredients()) {
                flat.add(new Binding(typeId, ing, null));
            }

            // catalysts
            file.catalysts().ifPresent(rawTag -> {
                // 这里用局部变量是为了配合 lambda
            });
            Optional<String> rawTag = file.catalysts();
            if (rawTag.isPresent()) {
                withCatalysts++;
                ResourceLocation tagId = parseTagId(rawTag.get());
                if (tagId != null) {
                    Set<Item> items = itemsInTag(tagId);
                    if (items.isEmpty()) {
                        CreateHandMade.LOGGER.debug(
                                "bellows_media: catalysts tag {} expanded to 0 items", tagId);
                    }
                    for (Item item : items) {
                        flat.add(new Binding(typeId, null, item));
                        tagItems++;
                    }
                }
            }

            // fluids
            for (ResourceLocation fluidId : file.fluids()) {
                Fluid fluid = BuiltInRegistries.FLUID.get(fluidId);
                if (fluid == null || fluid == Fluids.EMPTY) {
                    CreateHandMade.LOGGER.warn(
                            "bellows_media: unknown fluid {} for type {} (ignored)", fluidId, typeId);
                    continue;
                }
                addFluid(dataFluids, typeId, fluid);
                Item bucket = fluid.getBucket();
                if (bucket != Items.AIR) {
                    flat.add(new Binding(typeId, null, bucket));
                } else {
                    fluidOnly++;
                }
            }
        }

        DATA_ENTRIES = List.copyOf(flat);
        PRIORITY_OVERRIDES = Map.copyOf(priorities);
        DATA_FLUID_MEDIA = freezeFluids(dataFluids);
        CreateHandMade.LOGGER.info(
                "Loaded {} bellows media entries ({} with catalysts, {} catalyst items, {} fluid media "
                        + "({} without bucket item), {} priority overrides)",
                files.size(), withCatalysts, tagItems,
                dataFluids.values().stream().mapToInt(List::size).sum(), fluidOnly, priorities.size());
    }

    // ================= 自动发现 =================

    public static void autoDiscover() {
        Map<Item, List<ResourceLocation>> map = new LinkedHashMap<>();
        Map<ResourceLocation, List<Fluid>> fluids = new LinkedHashMap<>();

        // ① Create 4 组内置标签（兼容旧行为）
        scanTag(BuiltInRegistries.BLOCK.getTagOrEmpty(
                        AllTags.AllBlockTags.FAN_PROCESSING_CATALYSTS_BLASTING.tag),
                new ResourceLocation("create", "blasting"), map);
        scanTag(BuiltInRegistries.BLOCK.getTagOrEmpty(
                        AllTags.AllBlockTags.FAN_PROCESSING_CATALYSTS_SMOKING.tag),
                new ResourceLocation("create", "smoking"), map);
        scanTag(BuiltInRegistries.BLOCK.getTagOrEmpty(
                        AllTags.AllBlockTags.FAN_PROCESSING_CATALYSTS_HAUNTING.tag),
                new ResourceLocation("create", "haunting"), map);
        scanTag(BuiltInRegistries.BLOCK.getTagOrEmpty(
                        AllTags.AllBlockTags.FAN_PROCESSING_CATALYSTS_SPLASHING.tag),
                new ResourceLocation("create", "splashing"), map);

        // ② 泛化扫描所有第三方触媒标签
        scanCatalystTags(map, fluids);

        // ③ id 规律识别
        scanItemPatterns(map);

        Map<Item, List<ResourceLocation>> frozen = new HashMap<>();
        map.forEach((item, ids) -> frozen.put(item, List.copyOf(ids)));
        AUTO_MAP = Map.copyOf(frozen);
        AUTO_FLUID_MEDIA = freezeFluids(fluids);

        // 诊断（配置可能还没加载：Fabric 上首次数据包 reload 早于 fcap 的配置加载，
        // 直接 get() 会在开发环境抛 "Cannot get config value before config is loaded"）
        if (Config.SPEC.isLoaded() && Config.INSTANCE.debugEnabled.get()) {
            Map<String, Integer> perType = new java.util.TreeMap<>();
            map.forEach((item, ids) -> ids.forEach(id -> {
                if (isSuppressed(item, id)) return;
                perType.merge(id.toString(), 1, Integer::sum);
            }));
            CreateHandMade.LOGGER.info("[HandMade-Debug] bellows media by fan type: {}", perType);
            List<String> withoutMedia = new ArrayList<>();
            for (ResourceLocation id : CreateBuiltInRegistries.FAN_PROCESSING_TYPE.keySet()) {
                if (!perType.containsKey(id.toString())) withoutMedia.add(id.toString());
            }
            CreateHandMade.LOGGER.info("[HandMade-Debug] fan types without any bellows media: {}", withoutMedia);

            // 写死映射（内置介质）单独打一遍：它不进 AUTO_MAP，上面那行看不见它。
            Map<String, String> builtIn = new java.util.TreeMap<>();
            for (Map.Entry<ResourceLocation, List<ResourceLocation>> e : BUILT_IN_TYPE_MEDIA.entrySet()) {
                List<String> items = new ArrayList<>();
                for (Item item : builtInMediaFor(e.getKey())) {
                    items.add(String.valueOf(BuiltInRegistries.ITEM.getKey(item)));
                }
                builtIn.put(e.getKey().toString(),
                        "registered=" + isRegisteredFanType(e.getKey()) + " items=" + items);
            }
            CreateHandMade.LOGGER.info("[HandMade-Debug] built-in media mappings: {}", builtIn);
        }

        reportConflicts();
    }

    private static void scanTag(Iterable<Holder<Block>> holders, ResourceLocation typeId,
                                Map<Item, List<ResourceLocation>> map) {
        for (Holder<Block> h : holders) {
            Block block = h.value();
            // 烈焰人燃烧室只给烟熏，不给熔炼
            if (block == AllBlocks.BLAZE_BURNER.get() && !CREATE_SMOKING.equals(typeId)) {
                continue;
            }
            Item item = itemForBlock(block);
            if (item != Items.AIR) addTypeId(map, item, typeId);
        }
    }

    /** 遍历所有 block/item/fluid 标签，名字像触媒的展开。 */
    private static void scanCatalystTags(Map<Item, List<ResourceLocation>> map,
                                         Map<ResourceLocation, List<Fluid>> fluids) {
        int tagCount = 0;
        int itemCountBefore = map.size();
        int noItemBlocks = 0;
        int bucketlessFluids = 0;

        // block tags
        for (TagKey<Block> tagKey : BuiltInRegistries.BLOCK.getTagNames().toList()) {
    ResourceLocation tagId = tagKey.location();
    ResourceLocation typeId = catalystTypeIdFor(tagId);
    if (typeId == null) continue;
    if (!isRegisteredFanType(typeId)) continue;
    if (isThirdPartyBlocked(typeId)) continue;
    tagCount++;

    for (Holder<Block> h : BuiltInRegistries.BLOCK.getTagOrEmpty(tagKey)) {
        Item item = itemForBlock(h.value());
        if (item == Items.AIR) {
            noItemBlocks++;
            continue;
        }
        addTypeId(map, item, typeId);
    }
}

        // item tags
        for (TagKey<Item> tagKey : BuiltInRegistries.ITEM.getTagNames().toList()) {
    ResourceLocation tagId = tagKey.location();
    ResourceLocation typeId = catalystTypeIdFor(tagId);
    if (typeId == null) continue;
    if (!isRegisteredFanType(typeId)) continue;
    if (isThirdPartyBlocked(typeId)) continue;
    tagCount++;

    for (Holder<Item> h : BuiltInRegistries.ITEM.getTagOrEmpty(tagKey)) {
        if (h.value() != Items.AIR) addTypeId(map, h.value(), typeId);
    }
}

        // fluid tags
        for (TagKey<Fluid> tagKey : BuiltInRegistries.FLUID.getTagNames().toList()) {
    ResourceLocation tagId = tagKey.location();
    ResourceLocation typeId = catalystTypeIdFor(tagId);
    if (typeId == null) continue;
    if (!isRegisteredFanType(typeId)) continue;
    if (isThirdPartyBlocked(typeId)) continue;
    tagCount++;

    for (Holder<Fluid> h : BuiltInRegistries.FLUID.getTagOrEmpty(tagKey)) {
        Item bucket = h.value().getBucket();
        if (bucket != Items.AIR) {
            addTypeId(map, bucket, typeId);
        } else {
            bucketlessFluids++;
            addFluid(fluids, typeId, h.value());
        }
    }
}
    }

    /** 按 id 后缀识别染料桶。 */
    private static void scanItemPatterns(Map<Item, List<ResourceLocation>> map) {
        int matched = 0;
        for (ResourceLocation itemId : BuiltInRegistries.ITEM.keySet()) {
            String path = itemId.getPath();
            String suffix = null;
            if (path.endsWith(DYE_BUCKET_SUFFIX) && path.length() > DYE_BUCKET_SUFFIX.length()) {
                suffix = DYE_BUCKET_SUFFIX;
            } else if (path.endsWith(CREATIVE_TRANSMISSION_SUFFIX)
                    && path.length() > CREATIVE_TRANSMISSION_SUFFIX.length()) {
                suffix = CREATIVE_TRANSMISSION_SUFFIX;
            }
            if (suffix == null) continue;

            String variant = path.substring(0, path.length() - suffix.length());
            Item item = BuiltInRegistries.ITEM.get(itemId);
            if (item == null || item == Items.AIR) continue;

            boolean bound = false;
            for (String prefix : DYE_TYPE_PREFIXES) {
                ResourceLocation typeId = new ResourceLocation(itemId.getNamespace(), prefix + variant);
                if (!isRegisteredFanType(typeId)) continue;
                if (isThirdPartyBlocked(typeId)) continue;
                addTypeId(map, item, typeId);
                bound = true;
                break;
            }
            if (!bound) {
                ResourceLocation dpType = new ResourceLocation("create_dragons_plus", "coloring_" + variant);
                if (isRegisteredFanType(dpType) && !isThirdPartyBlocked(dpType)) {
                    addTypeId(map, item, dpType);
                    bound = true;
                }
            }
            if (bound) matched++;
        }
        if (matched > 0) {
            CreateHandMade.LOGGER.info(
                    "Auto-discovered {} dye catalyst item(s) via id-suffix rule", matched);
        }
    }

    // ================= 解析 API =================

    /** 旧 API：返回优先级最高的可用类型。 */
    @Nullable
    public static FanProcessingType resolve(ItemStack stack) {
        EffectiveTypes eff = resolveEffective(stack);
        if (eff.ids().isEmpty()) return null;
        if (eff.preferred() != null) {
            FanProcessingType preferred = getType(eff.preferred());
            if (preferred != null) return preferred;
        }
        FanProcessingType best = null;
        int bestPriority = Integer.MIN_VALUE;
        for (ResourceLocation id : eff.ids()) {
            FanProcessingType type = getType(id);
            if (type == null) continue;
            int p = getPriority(type, id);
            if (p > bestPriority) {
                best = type;
                bestPriority = p;
            }
        }
        return best;
    }

    /** 所有候选 typeId（去重保序）。 */
    public static List<ResourceLocation> resolveAll(ItemStack stack) {
        if (stack.isEmpty()) return List.of();

        // 自动发现的表是懒加载的，先确保它就位：否则这一轮算出的快照 key
        // 和下一轮对不上，缓存永远不命中。
        ensureAutoDiscovered();

        List<ResourceLocation> cached = cachedResolve(stack);
        if (cached != null) return cached;

        // collectTypes 已经返回不可变列表，这里直接拿来当缓存值，不再多拷一份
        List<ResourceLocation> resolved = collectTypes(stack);
        putResolve(stack, resolved);
        return resolved;
    }

    /** 真正干活的那一层：不做缓存判断。 */
    private static List<ResourceLocation> collectTypes(ItemStack stack) {
        Set<ResourceLocation> ids = new LinkedHashSet<>();
        for (Binding b : DATA_ENTRIES) {
            if (b.matches(stack)) ids.add(b.typeId());
        }

        List<ResourceLocation> auto = AUTO_MAP.get(stack.getItem());
        if (auto != null) ids.addAll(auto);

        ids.removeIf(id -> isSuppressed(stack.getItem(), id));
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> e : BUILT_IN_TYPE_MEDIA.entrySet()) {
            for (Item builtIn : builtInMediaFor(e.getKey())) {
                if (builtIn == stack.getItem() && !isSuppressed(builtIn, e.getKey())) {
                    ids.add(e.getKey());
                    break;
                }
            }
        }
        // ①②③ 的发现结果按 typeId 逐条过滤：禁用第三方兼容时只保留 create 命名空间的类型
        ids.removeIf(BellowsMediaRegistry::isTypeDisabled);
        ids.removeIf(BellowsMediaRegistry::isThirdPartyBlocked);
        return List.copyOf(ids);
    }

    public record EffectiveTypes(List<ResourceLocation> ids, @Nullable ResourceLocation preferred) {}

    public static EffectiveTypes resolveEffective(ItemStack stack) {
        if (stack.isEmpty()) return new EffectiveTypes(List.of(), null);
        List<ResourceLocation> base = resolveAll(stack);
        MediaTypeOverride override = overrideFor(stack.getItem());
        if (override == null) return new EffectiveTypes(base, null);
        if (override.disabled()) return new EffectiveTypes(List.of(), null);

        ResourceLocation preferred = override.typeId();
        // 偏好类型若是被禁用的第三方类型，退回普通候选集
        if (isThirdPartyBlocked(preferred)) return new EffectiveTypes(base, null);
        if (base.contains(preferred)) return new EffectiveTypes(base, preferred);

        List<ResourceLocation> withPreferred = new ArrayList<>(base.size() + 1);
        withPreferred.add(preferred);
        withPreferred.addAll(base);
        return new EffectiveTypes(List.copyOf(withPreferred), preferred);
    }

    /** 旧 API：按类型对象反查介质。 */
    public static List<ItemStack> getMediaFor(FanProcessingType type) {
        ResourceLocation typeId = getTypeId(type);
        if (typeId == null) return List.of();
        return getMediaFor(typeId);
    }

    /** 新 API：按 typeId 反查介质。 */
    public static List<ItemStack> getMediaFor(ResourceLocation typeId) {
        if (isThirdPartyBlocked(typeId)) return List.of();
        ensureAutoDiscovered();

        List<ItemStack> result = new ArrayList<>();
        Set<Item> seen = new HashSet<>();

        for (Binding b : DATA_ENTRIES) {
            if (!b.typeId().equals(typeId)) continue;
            if (b.item() != null) {
                if (!allowedByRules(b.item(), typeId)) continue;
                if (seen.add(b.item())) result.add(new ItemStack(b.item()));
            } else if (b.ingredient() != null) {
                for (ItemStack s : b.ingredient().getItems()) {
                    if (s.isEmpty()) continue;
                    if (!allowedByRules(s.getItem(), typeId)) continue;
                    if (seen.add(s.getItem())) result.add(s.copy());
                }
            }
        }

        for (Map.Entry<Item, List<ResourceLocation>> e : AUTO_MAP.entrySet()) {
            if (!e.getValue().contains(typeId)) continue;
            if (!allowedByRules(e.getKey(), typeId)) continue;
            if (seen.add(e.getKey())) result.add(new ItemStack(e.getKey()));
        }

        result.removeIf(s -> isSuppressed(s.getItem(), typeId));
        for (Item builtIn : builtInMediaFor(typeId)) {
            if (isSuppressed(builtIn, typeId)) continue;
            if (seen.add(builtIn)) result.add(new ItemStack(builtIn));
        }

        return result;
    }

    public static boolean isMedia(ItemStack stack) {
        return !resolveAll(stack).isEmpty();
    }

    /**
     * 空安全的物品触媒查询：{@code typeId} 为 {@code null} 时返回空列表。
     *
     * <p>专门给渲染层（JEI 步骤槽 / 类别页 / 流水线步骤）用：{@code fan_type} 是 serializer
     * 写入的，JSON 漏写时会是 {@code null}，页面不该因为一条坏配方炸掉。</p>
     *
     * <p><b>还会带上配置指向它的物品</b>：有些鼓风类型没有任何触媒标签，只靠
     * {@code tools.bellows.bellows_type_overrides} 里的一行（如
     * {@code minecraft:powder_snow_bucket=create_dragons_plus:freezing}）才能选中。
     * 如果 JEI 只按标签查，这种类型的触媒槽会空着，玩家根本不知道该拿什么 ——
     * 所以这里把配置里指向该类型的物品也补进来（已在列表里的不重复）。</p>
     *
     * <p>★ 移植自 1.21.1 分支（0.7.1-beta）。</p>
     */
    public static List<ItemStack> mediaFor(@Nullable ResourceLocation typeId) {
        if (typeId == null || isThirdPartyBlocked(typeId)) return List.of();

        List<ItemStack> base = getMediaFor(typeId);
        List<ItemStack> out = null;
        Set<Item> seen = null;

        for (OverrideRule rule : rules()) {
            if (!typeId.equals(rule.typeId())) continue;

            Item item = BuiltInRegistries.ITEM.get(rule.item());
            if (item == Items.AIR) continue;

            if (seen == null) {
                seen = new HashSet<>(base.size());
                for (ItemStack stack : base) seen.add(stack.getItem());
                out = new ArrayList<>(base.size() + 1);
                out.addAll(base);
            }
            if (seen.add(item)) {
                out.add(new ItemStack(item));
            }
        }

        return out == null ? base : List.copyOf(out);
    }

    /** 空安全的流体触媒查询，语义同 {@link #mediaFor(ResourceLocation)}。 */
    public static List<Fluid> fluidsFor(@Nullable ResourceLocation typeId) {
        return typeId == null || isThirdPartyBlocked(typeId) ? List.of() : getFluidsFor(typeId);
    }

    // ================= 优先级 / 配置 =================

    @Nullable
    public static Integer priorityOverride(ResourceLocation typeId) {
        return PRIORITY_OVERRIDES.get(typeId);
    }

    @Nullable
    public static Integer typePriorityOverride(ResourceLocation typeId) {
        return TYPE_PRIORITY.get(typeId);
    }

    public static boolean isTypeDisabled(ResourceLocation typeId) {
        return DISABLED_TYPES.contains(typeId);
    }

    private static int getPriority(FanProcessingType type, ResourceLocation typeId) {
        Integer dataOverride = PRIORITY_OVERRIDES.get(typeId);
        if (dataOverride != null) return dataOverride;
        Integer configOverride = TYPE_PRIORITY.get(typeId);
        if (configOverride != null) return configOverride;
        return type.getPriority();
    }

    // ================= 配置覆盖 =================

    public record MediaTypeOverride(@Nullable ResourceLocation typeId) {
        public boolean disabled() { return typeId == null; }
    }

    private record OverrideRule(ResourceLocation item, @Nullable ResourceLocation typeId) {}

    private static volatile List<OverrideRule> RULE_CACHE = List.of();
    /**
     * 已解析规则的「物品 → 覆盖」索引，随 {@link #RULE_CACHE} 同步重建。
     *
     * <p>原来是 {@code overrideFor} 里逐条 {@code rule.item().equals(BuiltInRegistries.ITEM.getKey(item))}
     * —— 既是线性扫，每条规则还各查一次注册表，而它挂在渲染与逐物品冷却窗口上。</p>
     */
    private static volatile Map<Item, MediaTypeOverride> OVERRIDE_INDEX = Map.of();
    private static volatile List<? extends String> RULE_SOURCE = List.of();
    private static volatile Set<ResourceLocation> DISABLED_TYPES = Set.of();
    private static volatile Map<ResourceLocation, Integer> TYPE_PRIORITY = Map.of();
    private static volatile String CONFLICT_SIGNATURE = "";

    private static List<OverrideRule> rules() {
        List<? extends String> raw;
        try {
            raw = Config.INSTANCE.bellowsTypeOverrides.get();
        } catch (Exception e) {
            return List.of();
        }
        if (raw == RULE_SOURCE || raw.equals(RULE_SOURCE)) return RULE_CACHE;

        List<OverrideRule> parsed = new ArrayList<>();
        Set<ResourceLocation> disabledTypes = new LinkedHashSet<>();
        Map<ResourceLocation, Integer> typePriorities = new LinkedHashMap<>();
        Set<ResourceLocation> seenItems = new LinkedHashSet<>();

        for (String entry : raw) {
            if (entry == null) continue;
            String line = entry.trim();
            int eq = line.indexOf('=');
            if (eq <= 0 || eq == line.length() - 1) {
                CreateHandMade.LOGGER.warn("bellows_type_overrides: invalid rule '{}' (use 'item_id=type_id')", entry);
                continue;
            }
            ResourceLocation leftId = ResourceLocation.tryParse(line.substring(0, eq).trim());
            if (leftId == null) {
                CreateHandMade.LOGGER.warn("bellows_type_overrides: invalid id in '{}'", entry);
                continue;
            }

            // 类型级规则
            if (isRegisteredFanType(leftId)) {
                String rhs = line.substring(eq + 1).trim();
                if (rhs.equalsIgnoreCase("none")) {
                    disabledTypes.add(leftId);
                } else {
                    try {
                        typePriorities.put(leftId, Integer.parseInt(rhs));
                    } catch (NumberFormatException nfe) {
                        CreateHandMade.LOGGER.warn("bellows_type_overrides: type rule '{}' needs 'none' or an integer", entry);
                    }
                }
                continue;
            }

            // 物品级规则
            // PORT NOTE: vanilla 的 DefaultedRegistry 对未知 id 返回 Items.AIR，Forge 的 getValue 返回 null
            if (BuiltInRegistries.ITEM.get(leftId) == Items.AIR) {
                CreateHandMade.LOGGER.warn(
                        "bellows_type_overrides: '{}' is not a registered item; rule ignored", leftId);
                continue;
            }
            if (!seenItems.add(leftId)) {
                CreateHandMade.LOGGER.warn("bellows_type_overrides: duplicate rule for {} ignored", leftId);
                continue;
            }

            String rhs = line.substring(eq + 1).trim();
            if (rhs.equalsIgnoreCase("none")) {
                parsed.add(new OverrideRule(leftId, null));
                continue;
            }
            ResourceLocation typeId = ResourceLocation.tryParse(rhs);
            if (typeId == null) {
                CreateHandMade.LOGGER.warn("bellows_type_overrides: invalid type id in '{}'", entry);
                continue;
            }
            if (!isRegisteredFanType(typeId)) {
                if (FabricLoader.getInstance().isModLoaded(typeId.getNamespace())) {
                    CreateHandMade.LOGGER.warn(
                            "bellows_type_overrides: unknown fan type {} in '{}' (ignored)", typeId, entry);
                } else {
                    CreateHandMade.LOGGER.debug(
                            "bellows_type_overrides: skipping '{}' (mod '{}' not installed)",
                            entry, typeId.getNamespace());
                }
                continue;
            }
            parsed.add(new OverrideRule(leftId, typeId));
        }

        // 物品级规则建成索引：注册表查询每条规则只做一次，且「先到先得」与线性扫语义一致。
        // 索引在 volatile 发布前写完，之后只读，并发安全。
        Map<Item, MediaTypeOverride> index = new HashMap<>();
        for (OverrideRule rule : parsed) {
            Item item = BuiltInRegistries.ITEM.get(rule.item());
            if (item == null || item == Items.AIR) continue;
            index.putIfAbsent(item, new MediaTypeOverride(rule.typeId()));
        }

        DISABLED_TYPES = Set.copyOf(disabledTypes);
        TYPE_PRIORITY = Map.copyOf(typePriorities);
        OVERRIDE_INDEX = index;
        RULE_CACHE = List.copyOf(parsed);
        RULE_SOURCE = raw;
        return RULE_CACHE;
    }

    @Nullable
    public static MediaTypeOverride overrideFor(Item item) {
        return OVERRIDE_INDEX.get(item);
    }

    private static boolean allowedByRules(Item item, ResourceLocation typeId) {
        MediaTypeOverride override = overrideFor(item);
        if (override == null) return true;
        return !override.disabled();
    }

    // ================= 冲突诊断 =================

    private static void reportConflicts() {
        Map<Item, List<ResourceLocation>> byItem = new LinkedHashMap<>();
        for (Binding b : DATA_ENTRIES) {
            if (b.item() != null) {
                collectType(byItem, b.item(), b.typeId());
            } else if (b.ingredient() != null) {
                for (ItemStack s : b.ingredient().getItems()) {
                    if (!s.isEmpty()) collectType(byItem, s.getItem(), b.typeId());
                }
            }
        }
        for (Map.Entry<Item, List<ResourceLocation>> e : AUTO_MAP.entrySet()) {
            for (ResourceLocation id : e.getValue()) collectType(byItem, e.getKey(), id);
        }

        List<Item> conflicts = new ArrayList<>();
        for (Map.Entry<Item, List<ResourceLocation>> e : byItem.entrySet()) {
            if (e.getValue().size() > 1) conflicts.add(e.getKey());
        }
        conflicts.sort((a, b) -> {
            ResourceLocation ka = BuiltInRegistries.ITEM.getKey(a);
            ResourceLocation kb = BuiltInRegistries.ITEM.getKey(b);
            return String.valueOf(ka).compareTo(String.valueOf(kb));
        });

        StringBuilder sig = new StringBuilder();
        for (Item item : conflicts) {
            MediaTypeOverride override = overrideFor(item);
            sig.append(item).append('=').append(byItem.get(item))
                    .append(override == null ? "" : "|" + override.typeId()).append(';');
        }
        String s = sig.toString();
        if (s.equals(CONFLICT_SIGNATURE)) return;
        CONFLICT_SIGNATURE = s;

        if (conflicts.isEmpty()) return;

        CreateHandMade.LOGGER.warn("Found catalyst conflicts for {} item(s):", conflicts.size());
        for (Item item : conflicts) {
            MediaTypeOverride override = overrideFor(item);
            String note = override == null ? ""
                    : (override.disabled() ? "  [disabled]" : "  [prefers " + override.typeId() + "]");
            CreateHandMade.LOGGER.warn(" - {}: {}{}",
                    BuiltInRegistries.ITEM.getKey(item), byItem.get(item), note);
        }
        CreateHandMade.LOGGER.warn(
                "Please configure 'tools.bellows.bellows_type_overrides' in create_hand_made-server.toml");
    }

    private static void collectType(Map<Item, List<ResourceLocation>> map, Item item, ResourceLocation typeId) {
        if (isSuppressed(item, typeId)) return;
        List<ResourceLocation> ids = map.computeIfAbsent(item, k -> new ArrayList<>());
        // 同一个（物品，类型）会被 built-in / 数据包 / 自动扫描重复报到，这里必须去重，
        // 否则 reportConflicts 会把 [create:smoking, create:smoking] 这种伪冲突也当成真冲突报出来。
        if (!ids.contains(typeId)) ids.add(typeId);
    }

    // ================= 内置写死规则 =================

    /**
     * 烈焰人燃烧室物品，解析一次后缓存。
     *
     * <p>它被 {@link #isSuppressed} 在逐 id 收集介质时反复调用，而
     * {@code BuiltInRegistries.ITEM.get} 每次都要查一次注册表。物品注册表在游戏生命周期里
     * 不变，缓存安全；只在拿到非空结果时才写缓存，避免早期空注册表把 null 毒化进来。</p>
     */
    private static volatile Item BLAZE_BURNER_ITEM;

    @Nullable
    private static Item blazeBurnerItem() {
        Item cached = BLAZE_BURNER_ITEM;
        if (cached != null) return cached;

        Item item = BuiltInRegistries.ITEM.get(BLAZE_BURNER_ID);
        if (item == null || item == Items.AIR) return null;
        BLAZE_BURNER_ITEM = item;
        return item;
    }

    private static boolean isSuppressed(Item item, ResourceLocation typeId) {
        Item burner = blazeBurnerItem();
        return burner != null && item == burner && !CREATE_SMOKING.equals(typeId);
    }

    private static List<Item> builtInMediaFor(ResourceLocation typeId) {
        List<ResourceLocation> ids = BUILT_IN_TYPE_MEDIA.get(typeId);
        if (ids == null) return List.of();
        if (isThirdPartyBlocked(typeId)) return List.of();
        // 写死映射里的类型全是第三方模组提供的：没装那个模组时类型不存在，
        // 对应的物品也就不该被当成介质（否则会变成一个什么都不干的「介质」）。
        if (!isRegisteredFanType(typeId)) return List.of();
        List<Item> out = new ArrayList<>(ids.size());
        for (ResourceLocation id : ids) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != null && item != Items.AIR) out.add(item);
        }
        return out;
    }

    // ================= 工具方法 =================

    @Nullable
    private static ResourceLocation parseTagId(String raw) {
        String s = raw.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.isEmpty()) {
            CreateHandMade.LOGGER.warn("bellows_media: empty catalysts tag '{}'", raw);
            return null;
        }
        return ResourceLocation.tryParse(s);
    }

    private static Set<Item> itemsInTag(ResourceLocation tagId) {
        Set<Item> items = new LinkedHashSet<>();
        for (Holder<Block> h : BuiltInRegistries.BLOCK.getTagOrEmpty(
                TagKey.create(Registries.BLOCK, tagId))) {
            Item item = itemForBlock(h.value());
            if (item != Items.AIR) items.add(item);
        }
        for (Holder<Item> h : BuiltInRegistries.ITEM.getTagOrEmpty(
                TagKey.create(Registries.ITEM, tagId))) {
            if (h.value() != Items.AIR) items.add(h.value());
        }
        for (Holder<Fluid> h : BuiltInRegistries.FLUID.getTagOrEmpty(
                TagKey.create(Registries.FLUID, tagId))) {
            Item bucket = h.value().getBucket();
            if (bucket != Items.AIR) items.add(bucket);
        }
        return items;
    }

    private static Item itemForBlock(Block block) {
        Item item = block.asItem();
        if (item != Items.AIR) return item;
        return Item.BY_BLOCK.getOrDefault(block, Items.AIR);
    }

    /** 禁用开关生效时，第三方鼓风类型（id 命名空间不是 create）一律不参与风箱。 */
    public static boolean isThirdPartyBlocked(@Nullable ResourceLocation typeId) {
        return typeId != null
                && SyncedServerConfig.isBellowsThirdPartyDisabled()
                && !"create".equals(typeId.getNamespace());
    }

    /**
     * 触媒标签 → 鼓风类型 id。
     *
     * <p>标签路径可能比类型 id 更深：龙+ 用的是
     * {@code create_dragons_plus:fan_processing_catalysts/coloring/blue}，
     * 而类型 id 只到 {@code create_dragons_plus:coloring}。所以从最长前缀开始
     * 逐段砍短，取第一个确实注册过的类型 id（以前见到 '/' 就直接放弃，
     * 导致这类嵌套标签的触媒全被漏掉）。</p>
     */
    @Nullable
    private static ResourceLocation catalystTypeIdFor(ResourceLocation tagId) {
        String path = tagId.getPath();
        for (String prefix : CATALYST_TAG_PREFIXES) {
            if (!path.startsWith(prefix)) continue;
            String candidate = path.substring(prefix.length());
            if (candidate.isEmpty()) return null;
            while (!candidate.isEmpty()) {
                ResourceLocation id = new ResourceLocation(tagId.getNamespace(), candidate);
                if (isRegisteredFanType(id)) return id;
                int slash = candidate.lastIndexOf('/');
                if (slash < 0) return null;
                candidate = candidate.substring(0, slash);
            }
        }
        return null;
    }

    private static void addTypeId(Map<Item, List<ResourceLocation>> map, Item item, ResourceLocation typeId) {
        List<ResourceLocation> ids = map.computeIfAbsent(item, k -> new ArrayList<>());
        if (!ids.contains(typeId)) ids.add(typeId);
    }

    private static void addFluid(Map<ResourceLocation, List<Fluid>> map, ResourceLocation typeId, Fluid fluid) {
        List<Fluid> list = map.computeIfAbsent(typeId, k -> new ArrayList<>());
        if (!list.contains(fluid)) list.add(fluid);
    }

    private static Map<ResourceLocation, List<Fluid>> freezeFluids(Map<ResourceLocation, List<Fluid>> map) {
        Map<ResourceLocation, List<Fluid>> frozen = new HashMap<>();
        map.forEach((k, v) -> frozen.put(k, List.copyOf(v)));
        return Map.copyOf(frozen);
    }

    private static boolean isRegisteredFanType(ResourceLocation id) {
        return CreateBuiltInRegistries.FAN_PROCESSING_TYPE.get(id) != null;
    }

    @Nullable
    public static FanProcessingType getType(ResourceLocation id) {
        if (isThirdPartyBlocked(id)) return null;
        return CreateBuiltInRegistries.FAN_PROCESSING_TYPE.get(id);
    }

    @Nullable
    public static ResourceLocation getTypeId(FanProcessingType type) {
        if (type == null) return null;
        for (ResourceLocation id : CreateBuiltInRegistries.FAN_PROCESSING_TYPE.keySet()) {
            if (CreateBuiltInRegistries.FAN_PROCESSING_TYPE.get(id) == type) {
                return isThirdPartyBlocked(id) ? null : id;
            }
        }
        return null;
    }

    private static void ensureAutoDiscovered() {
        if (AUTO_MAP.isEmpty()) autoDiscover();
    }

    public static List<Fluid> getFluidsFor(ResourceLocation typeId) {
        if (isThirdPartyBlocked(typeId)) return List.of();
        Set<Fluid> out = new LinkedHashSet<>();
        out.addAll(DATA_FLUID_MEDIA.getOrDefault(typeId, List.of()));
        out.addAll(AUTO_FLUID_MEDIA.getOrDefault(typeId, List.of()));
        return List.copyOf(out);
    }

    
    /**
    * 取某个类型的"生效优先级"：数据包 priority 覆盖 > 配置 type override > 类型自身的 getPriority()。
    * 类型未注册时返回 {@link Integer#MIN_VALUE}。
    */
    public static int getEffectivePriority(ResourceLocation typeId) {
        FanProcessingType type = getType(typeId);
        if (type == null) return Integer.MIN_VALUE;
        return getPriority(type, typeId);
    }
}
