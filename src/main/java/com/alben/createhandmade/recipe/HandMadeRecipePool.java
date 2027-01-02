package com.alben.createhandmade.recipe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.kinetics.crusher.CrushingRecipe;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import com.simibubi.create.content.kinetics.press.PressingRecipe;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 手搓配方池 —— L2 过滤层。
 *
 * <pre>
 *   L1 = 工具默认继承的 Create 配方
 *   L2 = 过滤层（数据包 + KubeJS 两个来源）
 *   L3 = 独占配方，已迁移到独立 RecipeType（create_hand_made:tool_recipe 等），
 *        不再经过本类
 * </pre>
 */
public class HandMadeRecipePool {

    // ================= L2: 过滤（数据包来源） =================

    private static final Map<ToolType, Set<ResourceLocation>> FILTER_MAP = new ConcurrentHashMap<>();

    // ================= L2: 过滤（KubeJS 来源） =================

    private static final Map<ToolType, Set<ResourceLocation>> KUBEJS_FILTER_MAP = new ConcurrentHashMap<>();
    private static final Map<ToolType, Set<String>> KUBEJS_MOD_FILTER_MAP = new ConcurrentHashMap<>();

    // ================= 生命周期 =================
    // ★ 数据包重载和 KubeJS 脚本重载是两条独立链路，/reload 时不保证先后，
    //   所以两张表必须分开清 —— 合并清会把对方刚填进去的过滤静默抹掉。

    /** 清空<b>数据包</b>来源的过滤表。只由 HandMadeRecipeLoader 在资源重载时调用。 */
    public static void resetData() {
        FILTER_MAP.clear();
        // 资源重载 = 配方集可能已变，反查表必须一起失效
        invalidateIdCache();
    }

    /** 同步条目前缀：KubeJS 按配方 id 的过滤。 */
    private static final String KUBE_PREFIX = "kube:";
    /** 同步条目前缀：KubeJS 按 mod namespace 的过滤。 */
    private static final String KUBE_MOD_PREFIX = "kubemod:";

    /**
     * 导出三张 L2 过滤表（数据包 + KubeJS id + KubeJS mod），只给同步用（见 {@code FilterSyncPacket}）：
     * 客户端联机时读不到服务端的数据包、也不会跑服务端的 KubeJS 脚本，必须由服务端把表发过去，
     * 否则 JEI/EMI 会把被屏蔽的配方当成可用。
     *
     * <p>条目格式：数据包来源 {@code "<tool id>|<配方 id>"}；KubeJS 来源带前缀
     * {@code "kube:<tool id>|<配方 id>"} / {@code "kubemod:<tool id>|<mod namespace>"}。</p>
     */
    public static List<String> exportFilters() {
        List<String> out = new ArrayList<>();
        FILTER_MAP.forEach((tool, ids) -> {
            if (tool == null || ids == null) return;
            for (ResourceLocation id : ids) {
                if (id == null) continue;
                out.add(tool.id + "|" + id);
            }
        });
        KUBEJS_FILTER_MAP.forEach((tool, ids) -> {
            if (tool == null || ids == null) return;
            for (ResourceLocation id : ids) {
                if (id == null) continue;
                out.add(KUBE_PREFIX + tool.id + "|" + id);
            }
        });
        KUBEJS_MOD_FILTER_MAP.forEach((tool, mods) -> {
            if (tool == null || mods == null) return;
            for (String mod : mods) {
                if (mod == null || mod.isEmpty()) continue;
                out.add(KUBE_MOD_PREFIX + tool.id + "|" + mod);
            }
        });
        // 排序只为让包体稳定（同一张表每次发出来的字节一样，便于排查）
        out.sort(String::compareTo);
        return List.copyOf(out);
    }

    /**
     * 客户端收到同步后<b>整体替换</b>三张 L2 过滤表（数据包 + KubeJS id + KubeJS mod）。
     *
     * <p>服务端是权威：本地（客户端）本来就不该有自己的数据包过滤，也跑不了服务端的 KubeJS 过滤事件，
     * 所以这里是「清空 + 按前缀重建」而不是「累加」。</p>
     */
    public static void importFilters(Collection<String> entries) {
        FILTER_MAP.clear();
        KUBEJS_FILTER_MAP.clear();
        KUBEJS_MOD_FILTER_MAP.clear();
        if (entries != null) {
            for (String entry : entries) {
                if (entry == null) continue;
                int bar = entry.indexOf('|');
                if (bar <= 0 || bar == entry.length() - 1) continue;
                String left = entry.substring(0, bar);
                String right = entry.substring(bar + 1);
                if (left.startsWith(KUBE_MOD_PREFIX)) {
                    ToolType tool = ToolType.byId(left.substring(KUBE_MOD_PREFIX.length()));
                    if (tool != null) {
                        KUBEJS_MOD_FILTER_MAP.computeIfAbsent(tool, t -> ConcurrentHashMap.newKeySet()).add(right);
                    }
                } else if (left.startsWith(KUBE_PREFIX)) {
                    ToolType tool = ToolType.byId(left.substring(KUBE_PREFIX.length()));
                    ResourceLocation id = ResourceLocation.tryParse(right);
                    if (tool != null && id != null) {
                        KUBEJS_FILTER_MAP.computeIfAbsent(tool, t -> ConcurrentHashMap.newKeySet()).add(id);
                    }
                } else {
                    ToolType tool = ToolType.byId(left);
                    ResourceLocation id = ResourceLocation.tryParse(right);
                    if (tool != null && id != null) {
                        FILTER_MAP.computeIfAbsent(tool, t -> ConcurrentHashMap.newKeySet()).add(id);
                    }
                }
            }
        }
        // 过滤结果变了：反查表与上层缓存一起作废
        invalidateIdCache();
    }

    /** 清空<b>KubeJS</b> 来源的过滤表。只由 HandMadeKubeJS#onServerReload 调用。 */
    public static void resetKubeJS() {
        KUBEJS_FILTER_MAP.clear();
        KUBEJS_MOD_FILTER_MAP.clear();
        invalidateIdCache();
    }

    /** 全清（数据包 + KubeJS）。仅供调试 / 测试，正常重载链路请用上面两个方法。 */
    public static void reset() {
        resetData();
        resetKubeJS();
    }

    // ================= 版本号：供上层缓存判失效 =================
    // ★ 任何会让「查询结果」变化的事件都应 +1：过滤器增删（会改变 L2 结果）、
    //   资源/脚本重载（会改变配方集）、RecipeManager 换实例（已由各自缓存单独判）。
    //   上层缓存（例如 HandSawItem 的切削配方缓存）只比对版本号，不关心具体是什么变了。

    private static volatile int cacheEpoch;

    /** 当前版本号。上层缓存把它和 RecipeManager 身份一起作为失效条件。 */
    public static int cacheEpoch() {
        return cacheEpoch;
    }

    private static void bumpEpoch() {
        cacheEpoch++;
    }

    // ================= 配方 → ID 反查缓存 =================
    // ★ applyFilter 每过滤一条配方都要知道它的 ID。原实现每次调用都用
    //   manager.getRecipeIds() + byKey() 把整张配方表遍历一遍（几千条哈希查找），
    //   而 applyFilter 会被 JEI 类别构建、工具每次使用、第三方行为每 tick 调用，
    //   热路径上反复重建同一张表纯属浪费。这里做成「单个 RecipeManager 一份」的缓存。
    //
    //   失效时机：
    //   - 换了 RecipeManager 实例（主菜单→世界、单人服务端 ↔ 客户端）
    //   - 资源/脚本重载（见 resetData / resetKubeJS）——客户端重载是 replaceRecipes，
    //     manager 实例不变、内容变了，只靠身份比对会读到过期表，所以必须显式失效。

    /**
     * 「配方 → ID」反查表，<b>按 manager 分成多槽</b>。
     *
     * <p>原来是单个 volatile 槽：单人存档里集成服务端与客户端是两个不同的 RecipeManager，
     * 两边交替查询会把对方的表顶掉，于是每次切换都要重建整张表（几千条哈希）。
     * 现在按 manager 身份分槽，用 {@link WeakHashMap} 兜住生命周期——manager 被回收，
     * 对应的表跟着消失，不会把旧存档的表攒在内存里。</p>
     *
     * <p>并发写同一个 key 时可能各建一份，{@code putIfAbsent} 语义上只留第一份，
     * 内容等价，不存在「半成品被读到」的窗口。</p>
     */
    private static final Map<RecipeManager, Map<Recipe<?>, ResourceLocation>> ID_CACHES =
            Collections.synchronizedMap(new WeakHashMap<>());

    /** 让「配方 → ID」反查表失效，下次 applyFilter 重新构建。 */
    public static void invalidateIdCache() {
        ID_CACHES.clear();
        // 顺带丢掉基础配方缓存：配方对象本身也会被整批换掉，留着只是白占内存。
        // （正确性不依赖这一行 —— epoch 已经变了，下次查询同样会重建。）
        BASE_CACHE.clear();
        bumpEpoch();
    }

    /** 反查某条配方的 ID（走缓存）。找不到返回 null——例如动态生成的配方。 */
    @Nullable
    public static ResourceLocation recipeIdOf(Level level, Recipe<?> recipe) {
        if (recipe == null) return null;
        return idMapOf(level).get(recipe);
    }

    private static Map<Recipe<?>, ResourceLocation> idMapOf(Level level) {
        RecipeManager manager = level.getRecipeManager();

        Map<Recipe<?>, ResourceLocation> cached = ID_CACHES.get(manager);
        if (cached != null) return cached;

        Map<Recipe<?>, ResourceLocation> built = new IdentityHashMap<>();
        manager.getRecipeIds().forEach(id -> manager.byKey(id).ifPresent(r -> built.put(r, id)));

        // 先算后写：并发时最多多建一份，读者拿到的永远是建完的表。
        ID_CACHES.put(manager, built);
        return built;
    }

    // ================= L2: 数据包添加过滤 =================

    public static void addFilter(ToolType tool, Collection<ResourceLocation> ids) {
        boolean changed = FILTER_MAP.computeIfAbsent(tool, t -> ConcurrentHashMap.newKeySet()).addAll(ids);
        if (changed) bumpEpoch();
    }

    // ================= L2: KubeJS 添加过滤 =================

    /** 清空 KubeJS 过滤表（语义等同 {@link #resetKubeJS()}，保留旧名）。 */
    public static void clearKubeJSFilters() {
        resetKubeJS();
    }

    /** 添加一条 KubeJS 过滤（精确配方 ID） */
    public static void addKubeJSFilter(ToolType tool, ResourceLocation recipeId) {
        if (isKubeJsDisabled()) return;
        if (KUBEJS_FILTER_MAP.computeIfAbsent(tool, t -> ConcurrentHashMap.newKeySet()).add(recipeId)) {
            bumpEpoch();
        }
    }

    /** 添加一条 KubeJS 过滤（整个 namespace） */
    public static void addKubeJSFilterByMod(ToolType tool, String modId) {
        if (isKubeJsDisabled()) return;
        if (KUBEJS_MOD_FILTER_MAP.computeIfAbsent(tool, t -> ConcurrentHashMap.newKeySet()).add(modId)) {
            bumpEpoch();
        }
    }

        // ================= 1.21 对齐：getBaseRecipes =================

    /** 按 RecipeType 全量拉取，不调 matches。1.20.1 返回裸 Recipe。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<Recipe<?>> recipesOfType(Level level, RecipeType<?> type) {
        return new ArrayList<>(level.getRecipeManager().getAllRecipesFor((RecipeType) type));
    }

    /** 该工具是否有自己的 L3 独占配方类（与 serializer 的分派表同步）。 */
    private static boolean supportsExclusiveRecipes(ToolType tool) {
        return tool == ToolType.PRESS_HAMMER_BASIN
                || tool == ToolType.STIRRING_STAFF
                || tool == ToolType.MORTAR
                || tool == ToolType.CRUSHER_MORTAR
                || tool == ToolType.PRESS_HAMMER_DEPOT
                || tool == ToolType.HAND_SAW
                || tool == ToolType.INFUSION_GUN
                || tool == ToolType.POINTER;
    }

    /** 某条独占配方（归属 owner）是否应该进入 tool 的候选集。 */
    private static boolean acceptsExclusiveRecipe(ToolType tool, @Nullable ToolType owner) {
        if (owner == null) return false;
        if (owner == tool) return true;
        // 碾钵 = 研钵的升级版：L1 层它能读 MILLING，L3 层同理
        return tool == ToolType.CRUSHER_MORTAR && owner == ToolType.MORTAR;
    }

    /** 从 TOOL_RECIPE 全量收 L3，按 tool 字段过滤。 */
    private static void collectExclusiveRecipes(ToolType tool, Level level, List<Recipe<?>> out) {
        if (isL3RecipesDisabled()) return;
        if (!supportsExclusiveRecipes(tool)) return;

        for (Recipe<?> r : recipesOfType(level, HandMadeRecipeTypes.TOOL_RECIPE.get())) {
            if (!(r instanceof HandMadeToolRecipeLike like)) continue;
            if (!acceptsExclusiveRecipe(tool, like.getTool())) continue;
            out.add(r);
        }
    }

    /** 跟随 Create 的 allowStonecuttingOnSaw 配置。 */
    private static boolean allowsStonecutting() {
        try {
            var server = com.simibubi.create.infrastructure.config.AllConfigs.server();
            if (server == null) return true;
            return server.recipes.allowStonecuttingOnSaw.get();
        } catch (Throwable t) {
            return true;
        }
    }
    // ================= L1 + 缓存：基础配方 =================
    // ★ getBaseRecipes 原来每次都新建 ArrayList、把对应 RecipeType 整表遍历一遍，
    //   有独占配方的工具还要再遍历一遍 tool_recipe。它挂在 API（recipesFor /
    //   recipesForFiltered / findRecipeFor）和 JEI 类别构建上，一次界面刷新会问十几次。
    //   结果只取决于三件事：配方集（RecipeManager 实例 + cacheEpoch）、工具类型、
    //   以及切石那个配置门控 —— 所以按 tool 存一份，任一变化就重建。
    //   返回的列表是不可变的，调用方拿到的是同一个实例，不要再外面包 List.copyOf。

    private record BaseCache(RecipeManager manager, int epoch, boolean stonecutting, List<Recipe<?>> recipes) {}

    private static final Map<ToolType, BaseCache> BASE_CACHE = new ConcurrentHashMap<>();

    /**
     * 某工具类型下所有基础配方。
     *
     * <p>语义和 1.21 一致：独立 L3 type（stonecutting）由对应 case 收，
     * 通用 L3 type（tool_recipe）在 switch 之后统一收。</p>
     *
     * <p>1.20.1 的 {@link ToolType} 没有 AUTO_SQUARE / AUTO_SHAPELESS / AUTO_BREWING，
     * 这三个自动类别走 {@code PRESS_HAMMER_BASIN} / {@code STIRRING_STAFF} 的 L2 过滤，
     * 由 JEI 各自类别单独收集，不在本方法的返回范围内。</p>
     *
     * <p>★ 返回的是缓存下来的<b>不可变</b>列表（同一 tool 多次调用拿到同一实例），
     * 要改动请自己拷贝一份。</p>
     */
    public static List<Recipe<?>> getBaseRecipes(ToolType tool, Level level) {
        if (level == null) return List.of();

        RecipeManager manager = level.getRecipeManager();
        int epoch = cacheEpoch;
        // 切石那条是唯一受外部配置（Create 的 allowStonecuttingOnSaw）影响的，
        // 其余工具恒为 false，保证 key 稳定。
        boolean stonecutting = tool == ToolType.HAND_SAW_STONECUTTING && allowsStonecutting();

        BaseCache cached = BASE_CACHE.get(tool);
        if (cached != null
                && cached.manager() == manager
                && cached.epoch() == epoch
                && cached.stonecutting() == stonecutting) {
            return cached.recipes();
        }

        // ★ 先算后写：并发时最多多算一次，不会让别的线程读到半成品
        List<Recipe<?>> built = List.copyOf(collectBaseRecipes(tool, level, stonecutting));
        verbose("base recipes rebuilt for " + tool + ": " + built.size()
                + " (stonecutting config=" + stonecutting + ")");
        BASE_CACHE.put(tool, new BaseCache(manager, epoch, stonecutting, built));
        return built;
    }

    private static List<Recipe<?>> collectBaseRecipes(ToolType tool, Level level, boolean stonecutting) {
        List<Recipe<?>> result = new ArrayList<>();
        switch (tool) {
            case HAND_SAW -> {
                for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.CUTTING.getType())) {
                    if (r instanceof CuttingRecipe) result.add(r);
                }
            }
            case HAND_SAW_STONECUTTING -> {
                // 门控：跟随 Create 的 allowStonecuttingOnSaw（已在入口处取好）
                if (stonecutting) {
                    for (Recipe<?> r : recipesOfType(level, RecipeType.STONECUTTING)) {
                        if (r instanceof StonecutterRecipe) result.add(r);
                    }
                    if (!isL3RecipesDisabled()) {
                        for (Recipe<?> r : recipesOfType(level, HandMadeRecipeTypes.STONECUTTING_RECIPE.get())) {
                            if (r instanceof HandMadeRecipes.Stonecutting) result.add(r);
                        }
                    }
                }
            }
            case PRESS_HAMMER_DEPOT -> {
                for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.PRESSING.getType())) {
                    if (r instanceof PressingRecipe) result.add(r);
                }
            }
            case PRESS_HAMMER_BASIN -> {
                for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.COMPACTING.getType())) {
                    if (r instanceof BasinRecipe) result.add(r);
                }
            }
            case INFUSION_GUN -> {
                for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.FILLING.getType())) {
                    if (r instanceof FillingRecipe) result.add(r);
                }
            }
            case MORTAR -> {
                for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.MILLING.getType())) {
                    if (r instanceof MillingRecipe) result.add(r);
                }
            }
            case CRUSHER_MORTAR -> {
                for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.CRUSHING.getType())) {
                    if (r instanceof CrushingRecipe) result.add(r);
                }
                for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.MILLING.getType())) {
                    if (r instanceof MillingRecipe) result.add(r);
                }
            }
            case STIRRING_STAFF -> {
                for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.MIXING.getType())) {
                    if (r instanceof BasinRecipe) result.add(r);
                }
            }
            case POINTER -> {
                for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.DEPLOYING.getType())) {
                    if (r instanceof ItemApplicationRecipe) result.add(r);
                }
                for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.ITEM_APPLICATION.getType())) {
                    if (r instanceof ItemApplicationRecipe) result.add(r);
                }
            }
            case BELLOWS -> {
                // 风箱无 L1，只有 L3
            }
            case CRAFTING_GLOVE -> collectCraftingGlove(level, result);
        }

        // 通用 L3：switch 之后统一收
        collectExclusiveRecipes(tool, level, result);
        return result;
    }

    /**
     * 合成手套的完整候选集（JEI 与外部查询用）：原版 crafting + Create 机械合成 + L3 手套配方。
     *
     * <p>等价于 {@code getBaseRecipes(ToolType.CRAFTING_GLOVE, level)}，直接走 {@code BASE_CACHE} ——
     * 之前这里每次都重新 scan 一遍整张 crafting 表，而 JEI/EMI 的两个手套页各要一份，
     * 每次界面刷新就重复扫四遍（审计 R6）。</p>
     *
     * <p>★ 返回的是缓存里的<b>不可变</b>列表，调用方只读；要改自己拷贝。</p>
     */
    public static List<Recipe<?>> collectCraftingGlove(Level level) {
        if (level == null) {
            return List.of();
        }
        return getBaseRecipes(ToolType.CRAFTING_GLOVE, level);
    }

    /**
     * 合成手套 · 网格合成（移植自 1.21.1 分支 0.8.1-beta 的 {@code collectCraftingGlove}）。
     *
     * <p>候选顺序与 Create 动力合成器一致：原版 {@code RecipeType.CRAFTING}（不含 Create 的
     * {@code MechanicalCraftingRecipe}，它们在 ② 收）→ {@code create:mechanical_crafting}
     * → 本模组 L3 独占 {@code crafting_glove_recipe}。手套的 {@code matches} 对三类都做了
     * 适配（见 {@code CraftingGloveItem#matchesGrid}）。</p>
     */
    private static void collectCraftingGlove(Level level, List<Recipe<?>> out) {
        // ① 原版有序 / 无序（含其它模组写进 minecraft:crafting 的配方）
        for (Recipe<?> r : recipesOfType(level, RecipeType.CRAFTING)) {
            if (r instanceof CraftingRecipe && !(r instanceof com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe)) {
                out.add(r);
            }
        }

        // ② Create 机械合成配方（create:mechanical_crafting）
        for (Recipe<?> r : recipesOfType(level, AllRecipeTypes.MECHANICAL_CRAFTING.getType())) {
            if (r instanceof com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe) {
                out.add(r);
            }
        }

        // ③ L3 独占（create_hand_made:crafting_glove_recipe）
        //    不进 supportsExclusiveRecipes（那份清单管的是 tool_recipe 的 tool 字段）；
        //    本类型自己有独立的 RecipeType，所以在这里按 type 收。
        if (!isL3RecipesDisabled()) {
            for (Recipe<?> r : recipesOfType(level, HandMadeRecipeTypes.CRAFTING_GLOVE_RECIPE.get())) {
                if (r instanceof HandMadeCraftingGloveRecipe) {
                    out.add(r);
                }
            }
        }
    }

    
    // ================= 禁用分区（禁用开关的统一判定） =================

    /** {@code disable.kubejs}：KubeJS 联动是否被禁用（服务端权威，经同步镜像取值）。 */
    public static boolean isKubeJsDisabled() {
        return com.alben.createhandmade.config.SyncedServerConfig.isKubeJsDisabled();
    }

    /** {@code disable.l3_recipes}：三层配方系统是否整体禁用。 */
    public static boolean isL3RecipesDisabled() {
        return com.alben.createhandmade.config.SyncedServerConfig.isL3RecipesDisabled();
    }

    /** 这条配方是否属于本模组自有的三层配方（四类独立 RecipeType 之一）。 */
    public static boolean isL3Recipe(Recipe<?> recipe) {
        if (recipe == null) return false;
        RecipeType<?> type = recipe.getType();
        return type == HandMadeRecipeTypes.STONECUTTING_RECIPE.get()
                || type == HandMadeRecipeTypes.TOOL_RECIPE.get()
                || type == HandMadeRecipeTypes.BELLOWS_RECIPE.get()
                || type == HandMadeRecipeTypes.HAND_SEQUENCED_ASSEMBLY.get()
                || type == HandMadeRecipeTypes.CRAFTING_GLOVE_RECIPE.get();
    }

    /** 这条 L3 配方是否应因 {@code disable.l3_recipes} 被忽略。L1 配方恒为 false。 */
    public static boolean isL3Blocked(Recipe<?> recipe) {
        return isL3RecipesDisabled() && isL3Recipe(recipe);
    }

    /** {@code disable.l3_recipes} 或配方被判定为不可用这两种情况的合称，供调用点统一使用。 */
    public static boolean isL3BlockedOrUnavailable(ToolType tool, Level level, Recipe<?> recipe) {
        return isL3Blocked(recipe) || !isAvailable(tool, level, recipe);
    }

    /** 某配方是否被数据包 / KubeJS 的过滤器对本工具禁用。 */
    public static boolean isRecipeDisabled(ToolType tool, ResourceLocation recipeId) {
        Set<ResourceLocation> dataFilter = FILTER_MAP.get(tool);
        if (dataFilter != null && dataFilter.contains(recipeId)) return true;

        // 禁用 KubeJS 联动时，KubeJS 来源的过滤表整体忽略（读时守卫，避免残留条目继续生效）
        if (isKubeJsDisabled()) return false;

        Set<ResourceLocation> kubeFilter = KUBEJS_FILTER_MAP.get(tool);
        if (kubeFilter != null && kubeFilter.contains(recipeId)) return true;

        Set<String> kubeModFilter = KUBEJS_MOD_FILTER_MAP.get(tool);
        if (kubeModFilter != null && kubeModFilter.contains(recipeId.getNamespace())) return true;

        return false;
    }

    /**
     * 单条配方对该工具是否可用（含 L2 过滤）。
     *
     * <p>给「L3 段命中即返回」这类查询用。以前 L2 只作用于 L1，工具照旧执行被数据包 /
     * KubeJS 禁用的独占配方 —— 与 {@code recipesForFiltered} 的口径对不上。现在两层一致，
     * 独占配方也能用同一套过滤器禁掉。</p>
     *
     * <p>★ 零分配实现：以前是 {@code applyFilter(tool, level, List.of(recipe)).isEmpty()}，
     * 每次调用都要创建一个单元素 List 和一个 ArrayList，只为回答一个布尔。而它挂在
     * 每个工具的 L3 循环里（每个候选配方一次），第三方行为每冷却窗口都会走到。
     * 现在直接查「这条配方的 ID 是否被禁用」，语义完全等价：</p>
     * <ul>
     *   <li>动态配方（{@code SequencedAssemblyRecipe} 等）没有稳定 ID，{@link #recipeIdOf}
     *       返回 null，过滤器本来就管不到它 → 视为可用；</li>
     *   <li>有 ID 的走 {@link #isRecipeDisabled}，判定条件与 {@code applyFilter} 逐条一致。</li>
     * </ul>
     */
    public static boolean isAvailable(ToolType tool, Level level, Recipe<?> recipe) {
        if (recipe == null || level == null) return false;

        // 禁用三层配方系统：所有 L3 独占配方一律不可用（L1 配方不受影响）
        if (isL3Blocked(recipe)) return false;

        ResourceLocation id = recipeIdOf(level, recipe);
        if (id == null) return true;   // 动态配方没有 ID，禁不掉
        return !isRecipeDisabled(tool, id);
    }

    // ================= L2: 应用过滤 =================

    /**
     * 对 L1 结果应用 L2 过滤（数据包 + KubeJS 双来源）
     */
    public static List<Recipe<?>> applyFilter(ToolType tool, Level level, List<? extends Recipe<?>> recipes) {
        Set<ResourceLocation> dataFilter = FILTER_MAP.get(tool);
        boolean kubeJsDisabled = isKubeJsDisabled();
        Set<ResourceLocation> kubeFilter = kubeJsDisabled ? null : KUBEJS_FILTER_MAP.get(tool);
        Set<String> kubeModFilter = kubeJsDisabled ? null : KUBEJS_MOD_FILTER_MAP.get(tool);

        boolean hasDataFilter = dataFilter != null && !dataFilter.isEmpty();
        boolean hasKubeFilter = kubeFilter != null && !kubeFilter.isEmpty();
        boolean hasKubeModFilter = kubeModFilter != null && !kubeModFilter.isEmpty();

        // 三种过滤都没有 → 直接返回不可变视图（不复制元素）。
        // 入参是 BASE_CACHE 里的不可变列表，第三方也可能传自己的列表；只套一层
        // unmodifiableList 既能保持「返回值不可变」的约定，又不产生 ArrayList 拷贝。
        if (!hasDataFilter && !hasKubeFilter && !hasKubeModFilter) {
            return Collections.unmodifiableList(recipes);
        }

        Map<Recipe<?>, ResourceLocation> idMap = idMapOf(level);

        List<Recipe<?>> result = new ArrayList<>();
        for (Recipe<?> r : recipes) {
            ResourceLocation id = idMap.get(r);
            if (id != null) {
                // 数据包过滤
                if (hasDataFilter && dataFilter.contains(id)) continue;
                // KubeJS 精确过滤
                if (hasKubeFilter && kubeFilter.contains(id)) continue;
                // KubeJS 按 namespace 过滤
                if (hasKubeModFilter && kubeModFilter.contains(id.getNamespace())) continue;
            }
            result.add(r);
        }
        verbose("filter " + tool + ": " + recipes.size() + " -> " + result.size()
                + " (data=" + hasDataFilter + ", kubeId=" + hasKubeFilter
                + ", kubeMod=" + hasKubeModFilter + ")");
        return Collections.unmodifiableList(result);
    }

    /** 配方查询详细日志，仅当配置 {@code [debug] verbose_recipe = true} 时输出。 */
    private static void verbose(String message) {
        try {
            if (com.alben.createhandmade.Config.INSTANCE.debugVerboseRecipe.get()) {
                com.alben.createhandmade.CreateHandMade.LOGGER.info("[HandMade-Debug] {}", message);
            }
        } catch (Throwable ignored) {
            // 配置未加载时静默
        }
    }
}
