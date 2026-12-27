package com.alben.createhandmade.recipe;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.ServerConfig;
import com.zurrtum.create.AllRecipeTypes;
import com.zurrtum.create.content.fluids.transfer.FillingRecipe;
import com.zurrtum.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import com.zurrtum.create.content.kinetics.crusher.CrushingRecipe;
import com.zurrtum.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.zurrtum.create.content.kinetics.millstone.MillingRecipe;
import com.zurrtum.create.content.kinetics.mixer.PotionRecipe;
import com.zurrtum.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.zurrtum.create.content.kinetics.press.PressingRecipe;
import com.zurrtum.create.content.kinetics.saw.CuttingRecipe;
import com.zurrtum.create.content.processing.basin.BasinRecipe;
import com.zurrtum.create.infrastructure.config.AllConfigs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 手工工具的「基础配方池」——游戏内工具与 JEI 类别的统一配方来源。
 *
 * <p>只负责收集候选列表，不做任何 input 匹配。</p>
 */
public final class HandMadeRecipePool {

    private HandMadeRecipePool() {
    }

    /** 候选池的排列顺序。 */
    public enum Order {
        /**
         * 配方管理器的全局顺序，序列组装步骤前置
         * （{@link #prioritizeSequencedSteps}）—— 等价于改造前所有工具的默认行为。
         */
        GLOBAL,
        /** 按「宽×高」降序：合成手套要「最大配方优先」。 */
        AREA_DESC
    }

    /**
     * 池缓存的键。
     *
     * <p>三个维度缺一不可：工具决定收集规则；{@link HandMadeRecipeFilters#revision()} 管
     * 过滤表增删与数据包重载；{@link RecipeManager} 的身份管换存档 / 重开服务器
     * （配方管理器的对象换了，配方表就是另一份）。{@code order} 也进键，因为同一工具的
     * 两种排列会得到不同列表。</p>
     */
    private record PoolKey(HandMadeTool tool, int revision, int managerId, Order order) {
    }

    private static final Map<PoolKey, List<RecipeHolder<?>>> POOL_CACHE = new ConcurrentHashMap<>();
    private static final int POOL_CACHE_LIMIT = 64;

    public static List<RecipeHolder<?>> getBaseRecipes(HandMadeTool tool, Level level) {
        return getBaseRecipes(tool, level, Order.GLOBAL);
    }

    /**
     * 手工工具的候选配方池（带缓存）。
     *
     * <p>命中后返回不可变列表：调用方要排序就自己 {@code new ArrayList<>(...)}，
     * 要过滤就自己再包一层 —— 千万别原地改，那是全局共享的那一份。</p>
     *
     * <p>唯一的失效盲区是 Create 自己的服务端配置（{@code allowShapedSquareInPress} 等）：
     * 它们由 Create 在启动时读取，运行期改动不会经过本缓存，与改造前的行为差异仅在
     * 「改完不重启」这一种情况下才有意义。</p>
     */
    public static List<RecipeHolder<?>> getBaseRecipes(HandMadeTool tool, Level level, Order order) {
        if (level == null) {
            return List.of();
        }
        RecipeManager manager = recipeManager(level);
        PoolKey key = new PoolKey(tool, HandMadeRecipeFilters.revision(),
                manager == null ? 0 : System.identityHashCode(manager), order);
        List<RecipeHolder<?>> cached = POOL_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        List<RecipeHolder<?>> built = buildBaseRecipes(tool, level, order);
        if (POOL_CACHE.size() > POOL_CACHE_LIMIT) {
            // 与 HandSawRecipeCache 同样的策略：满了整体清空，不维护 LRU。
            POOL_CACHE.clear();
        }
        List<RecipeHolder<?>> prior = POOL_CACHE.putIfAbsent(key, built);
        return prior != null ? prior : built;
    }

    private static List<RecipeHolder<?>> buildBaseRecipes(HandMadeTool tool, Level level, Order order) {
        List<RecipeHolder<?>> base = switch (tool) {
            case PRESS_HAMMER_BASIN -> collectPressHammerBasin(level);
            case PRESS_HAMMER_AUTO_SQUARE -> collectPressHammerAutoSquare(level);
            case PRESS_HAMMER_DEPOT -> collectPressHammerDepot(level);
            case MORTAR -> collectMortar(level);
            case CRUSHER_MORTAR -> collectCrusherMortar(level);
            case HAND_SAW -> collectHandSaw(level);
            case HAND_SAW_STONECUTTING -> collectHandSawStonecutting(level);
            case STIRRING_STAFF -> collectStirringStaff(level);
            case STIRRING_STAFF_AUTO_SHAPELESS -> collectStirringStaffAutoShapeless(level);
            case STIRRING_STAFF_AUTO_BREWING -> collectStirringStaffAutoBrewing(level);
            case POINTER -> collectPointer(level);
            case INFUSION_GUN -> collectInfusionGun(level);
            case CRAFTING_GLOVE -> collectCraftingGlove(level);
        };

        collectExclusiveRecipes(tool, level, base);

        int beforeAppend = base.size();
        base = HandMadeRecipeRegistry.appendExclusive(tool, base);
        int beforeFilter = base.size();
        base.removeIf(holder -> !isSequencedStep(holder)
                && HandMadeRecipeFilters.isDisabled(tool, holder.id().identifier()));
        int afterFilter = base.size();
        verboseRecipe(() -> "getBaseRecipes " + tool + ": collected=" + beforeAppend
                + ", afterExclusive=" + beforeFilter + ", afterL2Filter=" + afterFilter);
        CreateHandMade.debug("getBaseRecipes {}: {} -> {} (L2 filter {} -> {})",
                tool, beforeAppend, afterFilter, beforeFilter, afterFilter);

        List<RecipeHolder<?>> ordered = order == Order.AREA_DESC
                ? sortedByAreaDesc(base)
                : prioritizeSequencedSteps(base);
        return List.copyOf(ordered);
    }

    /** 「最大配方优先」：按 宽×高 降序排一遍（合成手套用）。 */
    private static List<RecipeHolder<?>> sortedByAreaDesc(List<RecipeHolder<?>> base) {
        List<RecipeHolder<?>> copy = new ArrayList<>(base);
        copy.sort((a, b) -> Integer.compare(area(b.value()), area(a.value())));
        return copy;
    }

    /** 配方的「宽×高」；无序合成记 1（占一格），其它配方记 0（排最后）。 */
    private static int area(Recipe<?> recipe) {
        if (recipe instanceof ShapedRecipe shaped) {
            return Math.max(1, shaped.getWidth() * shaped.getHeight());
        }
        if (recipe instanceof ShapelessRecipe) {
            return 1;
        }
        return 0;
    }

    /** 配方查询详细日志，仅当 {@code debug.verbose_recipe = true} 时才拼字符串。 */
    private static void verboseRecipe(Supplier<String> message) {
        try {
            if (ServerConfig.INSTANCE.debugVerboseRecipe.get()) {
                CreateHandMade.LOGGER.info("[HandMade-Debug] {}", message.get());
            }
        } catch (Throwable ignored) {
            // 配置未加载：静默
        }
    }

    /**
     * 手工序列组装展开出来的步骤配方（见 {@link HandMadeSequencedAssemblyRecipe}）。
     * 26.1/26.2 的 Create 把展开结果登记在 {@code SequencedAssemblyRecipe.GENERATE_RECIPES}；
     * 26.3 删掉了那张表，改为 {@code RecipeLoader.addRecipe} 逐个入队注册，生成 id 形如
     * {@code create:sequenced_assembly_<n>_<物品路径>_<序号>}（见
     * {@code SequencedAssemblyRecipe$SequencedAssemblyRecipeMapCodec}）。这里按生成 id 判断，
     * 与展开后的配方 {@code RecipeManager} 里存的是同一批。
     */
    private static boolean isSequencedStep(RecipeHolder<?> holder) {
        Identifier id = holder.id().identifier();
        return "create".equals(id.getNamespace()) && id.getPath().startsWith("sequenced_assembly_");
    }

    /** 步骤配方排到最前：同一输入既能普通加工、又能推进序列组装时，先走序列组装。 */
    private static List<RecipeHolder<?>> prioritizeSequencedSteps(List<RecipeHolder<?>> base) {
        boolean hasStep = false;
        for (RecipeHolder<?> holder : base) {
            if (isSequencedStep(holder)) {
                hasStep = true;
                break;
            }
        }
        if (!hasStep) {
            return base;
        }
        List<RecipeHolder<?>> ordered = new ArrayList<>(base.size());
        for (RecipeHolder<?> holder : base) {
            if (isSequencedStep(holder)) {
                ordered.add(holder);
            }
        }
        for (RecipeHolder<?> holder : base) {
            if (!isSequencedStep(holder)) {
                ordered.add(holder);
            }
        }
        return ordered;
    }

    @SafeVarargs
    public static List<RecipeHolder<?>> mergeInGlobalOrder(Level level, List<RecipeHolder<?>>... lists) {
        Set<RecipeHolder<?>> subset = Collections.newSetFromMap(new IdentityHashMap<>());
        for (List<RecipeHolder<?>> list : lists) {
            if (list != null) {
                subset.addAll(list);
            }
        }

        List<RecipeHolder<?>> result = new ArrayList<>(subset.size());
        RecipeManager manager = recipeManager(level);
        if (manager == null) {
            return result;
        }

        for (RecipeHolder<?> holder : manager.getRecipes()) {
            if (subset.contains(holder)) {
                result.add(holder);
            }
        }
        return result;
    }

    // ==================== 冲压锤 ====================

    private static List<RecipeHolder<?>> collectPressHammerBasin(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();
        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.COMPACTING)) {
            if (holder.value() instanceof BasinRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    private static List<RecipeHolder<?>> collectPressHammerAutoSquare(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();

        if (!AllConfigs.server().recipes.allowShapedSquareInPress.get()) {
            return result;
        }

        for (RecipeHolder<?> holder : recipesOfType(level, RecipeType.CRAFTING)) {
            if (!(holder.value() instanceof CraftingRecipe crafting)) continue;
            if (!MechanicalPressBlockEntity.canCompress(crafting)) continue;
            if (AllRecipeTypes.shouldIgnoreInAutomation(holder)) continue;
            result.add(holder);
        }
        return result;
    }

    private static List<RecipeHolder<?>> collectPressHammerDepot(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();
        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.PRESSING)) {
            if (holder.value() instanceof PressingRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    // ==================== 研钵 / 碾钵 ====================

    private static List<RecipeHolder<?>> collectMortar(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();
        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.MILLING)) {
            if (holder.value() instanceof MillingRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    private static List<RecipeHolder<?>> collectCrusherMortar(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();

        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.CRUSHING)) {
            if (holder.value() instanceof CrushingRecipe) {
                result.add(holder);
            }
        }
        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.MILLING)) {
            if (holder.value() instanceof MillingRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    // ==================== 手锯 ====================

    private static List<RecipeHolder<?>> collectHandSaw(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();
        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.CUTTING)) {
            if (holder.value() instanceof CuttingRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    private static List<RecipeHolder<?>> collectHandSawStonecutting(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();

        if (!createAllowsStonecutting()) {
            return result;
        }

        for (RecipeHolder<?> holder : recipesOfType(level, RecipeType.STONECUTTING)) {
            if (holder.value() instanceof StonecutterRecipe) {
                result.add(holder);
            }
        }

        for (RecipeHolder<?> holder : recipesOfType(level, HandMadeRecipeTypes.STONECUTTING_RECIPE.getType())) {
            if (holder.value() instanceof HandMadeStonecuttingRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    private static boolean createAllowsStonecutting() {
        var server = AllConfigs.server();
        return server != null && server.recipes.allowStonecuttingOnSaw.get();
    }

    // ==================== 搅拌杖 ====================

    private static List<RecipeHolder<?>> collectStirringStaff(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();
        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.MIXING)) {
            if (holder.value() instanceof BasinRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    private static List<RecipeHolder<?>> collectStirringStaffAutoShapeless(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();

        if (!AllConfigs.server().recipes.allowShapelessInMixer.get()) {
            return result;
        }

        for (RecipeHolder<?> holder : recipesOfType(level, RecipeType.CRAFTING)) {
            if (!(holder.value() instanceof CraftingRecipe crafting)) continue;
            if (crafting instanceof ShapedRecipe) continue;
            if (crafting.placementInfo().ingredients().size() <= 1) continue;
            if (MechanicalPressBlockEntity.canCompress(crafting)) continue;
            if (AllRecipeTypes.shouldIgnoreInAutomation(holder)) continue;
            result.add(holder);
        }
        return result;
    }

    private static List<RecipeHolder<?>> collectStirringStaffAutoBrewing(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();

        if (!AllConfigs.server().recipes.allowBrewingInMixer.get()) {
            return result;
        }

        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.POTION)) {
            if (holder.value() instanceof PotionRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    // ==================== 指杆 / 灌注枪 ====================

    private static List<RecipeHolder<?>> collectPointer(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();

        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.DEPLOYING)) {
            if (holder.value() instanceof ItemApplicationRecipe) {
                result.add(holder);
            }
        }
        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.ITEM_APPLICATION)) {
            if (holder.value() instanceof ItemApplicationRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    private static List<RecipeHolder<?>> collectInfusionGun(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();
        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.FILLING)) {
            if (holder.value() instanceof FillingRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    // ==================== 合成手套 ====================

    /**
     * 合成手套 · 网格合成。
     *
     * <p><b>与 Create 动力合成器（Mechanical Crafter）的对应关系：</b>Create 的合成器按
     * 「先 {@code RecipeType.CRAFTING}（原版有序/无序），再 {@code create:mechanical_crafting}」
     * 两段查配方，本方法按同样的顺序返回候选，所以“同一份摆法同时命中两类配方时谁先被选中”
     * 与 Create 一致。</p>
     *
     * <p><b>烟花限制 &amp; automation 过滤不做：</b>那两步是 Create 给机器留的出口，手套是手工
     * 工具，和 JEI 展示的候选集保持一致更有用 —— 与 {@link #collectPressHammerAutoSquare} 的取舍相同。</p>
     *
     * <p><b>独占（L3）配方：</b>{@link HandMadeRecipeTypes#CRAFTING_GLOVE_RECIPE} 类型下的
     * {@link HandMadeCraftingGloveRecipe} 在最后追加 —— 它们与原版/Create 配方一样进同一个
     * 候选集，但 Create 的机器永远读不到。</p>
     */
    private static List<RecipeHolder<?>> collectCraftingGlove(Level level) {
        List<RecipeHolder<?>> result = new ArrayList<>();

        // ① 原版有序 / 无序（含其它模组写进 minecraft:crafting 的配方）
        for (RecipeHolder<?> holder : recipesOfType(level, RecipeType.CRAFTING)) {
            if (holder.value() instanceof CraftingRecipe && !(holder.value() instanceof MechanicalCraftingRecipe)) {
                result.add(holder);
            }
        }

        // ② Create 机械合成配方（create:mechanical_crafting）
        for (RecipeHolder<?> holder : recipesOfType(level, AllRecipeTypes.MECHANICAL_CRAFTING)) {
            if (holder.value() instanceof MechanicalCraftingRecipe) {
                result.add(holder);
            }
        }

        // ③ L3 独占（create_hand_made:crafting_glove_recipe）
        //    不走 supportsExclusiveRecipes（那份清单管的是 tool_recipe 的 tool 字段）；
        //    本类型自己有独立的 RecipeType，所以在这里按 type 收。
        for (RecipeHolder<?> holder : recipesOfType(level, HandMadeRecipeTypes.CRAFTING_GLOVE_RECIPE.getType())) {
            if (holder.value() instanceof HandMadeCraftingGloveRecipe) {
                result.add(holder);
            }
        }
        return result;
    }

    // ==================== L3 ====================

    private static void collectExclusiveRecipes(HandMadeTool tool, Level level, List<RecipeHolder<?>> out) {
        if (!supportsExclusiveRecipes(tool)) {
            return;
        }

        for (RecipeHolder<?> holder : recipesOfType(level, HandMadeRecipeTypes.TOOL_RECIPE.getType())) {
            if (!(holder.value() instanceof HandMadeToolRecipeLike exclusive)) {
                continue;
            }
            if (!acceptsExclusiveRecipe(tool, exclusive.getTool())) {
                continue;
            }
            out.add(holder);
        }
    }

    private static boolean supportsExclusiveRecipes(HandMadeTool tool) {
        return tool == HandMadeTool.PRESS_HAMMER_BASIN
                || tool == HandMadeTool.STIRRING_STAFF
                || tool == HandMadeTool.MORTAR
                || tool == HandMadeTool.CRUSHER_MORTAR
                || tool == HandMadeTool.PRESS_HAMMER_DEPOT
                || tool == HandMadeTool.HAND_SAW
                || tool == HandMadeTool.INFUSION_GUN
                || tool == HandMadeTool.POINTER;
    }

    private static boolean acceptsExclusiveRecipe(HandMadeTool tool, @Nullable HandMadeTool owner) {
        if (owner == null) {
            return false;
        }
        if (owner == tool) {
            return true;
        }
        return tool == HandMadeTool.CRUSHER_MORTAR && owner == HandMadeTool.MORTAR;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<RecipeHolder<?>> recipesOfType(Level level, RecipeType<?> type) {
        List<RecipeHolder<?>> result = new ArrayList<>();
        RecipeManager manager = recipeManager(level);
        if (manager == null) {
            return result;
        }
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            if (holder.value().getType() == type) {
                result.add(holder);
            }
        }
        return result;
    }

    /** 26.1 起配方只在服务端可用；客户端拿不到全量配方。 */
    @Nullable
    private static RecipeManager recipeManager(@Nullable Level level) {
        if (level == null || level.isClientSide()) {
            return null;
        }
        MinecraftServer server = level.getServer();
        return server == null ? null : server.getRecipeManager();
    }
}
