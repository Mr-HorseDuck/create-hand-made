package com.alben.createhandmade.recipe;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.recipe.serializer.HandMadeSequencedAssemblyRecipeSerializer;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.Create;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.IAssemblyRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipeSerializer;
import com.simibubi.create.content.processing.sequenced.SequencedRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 手搓专属序列组装（{@code create_hand_made:hand_sequenced_assembly}）。
 *
 * <h2>为什么不直接注册一个 type 复用原版配方</h2>
 * <p>Create 的 {@link SequencedAssemblyRecipe} 把 type 写死在 {@code getType()} 里
 * （返回 {@code AllRecipeTypes.SEQUENCED_ASSEMBLY}），它的三个静态查询入口内部也用
 * <b>Create 自己的 type</b> 去 {@code getAllRecipesFor(...)}。所以「只换注册的 RecipeType」
 * 是做不到的：配方管理器里同一个 {@code Recipe} 实例的 {@code getType()} 决定它挂在哪个桶里，
 * 而查询侧也写死了桶名。</p>
 *
 * <p>因此本类<b>继承</b>原版配方以复用其数据结构（{@code ingredient / sequence / loops /
 * transitionalItem / resultPool} 都是 {@code protected} / {@code public}）、
 * {@code addToTooltip} 的进度提示与 {@code toJson}/{@code toNetwork} 的字段布局，
 * 但把四处「私有逻辑」（步进 {@code getStep} / 命中判定 {@code appliesTo} / 前进 {@code advance}
 * + 结果抽取 {@code rollResult} / 下一步 {@code getNextRecipe}）在子类里重新实现 ——
 * 它们原本都是 {@code private}，无法复用。</p>
 *
 * <h2>过渡物品机制</h2>
 * <p><b>直接复用原版的 NBT 格式</b>：1.20.1 的进度存在物品 NBT 的
 * {@code SequencedAssembly:{id, Step, Progress}} 里（1.21 才改成 DataComponent）。
 * 沿用同一个格式带来两个好处：</p>
 * <ul>
 *   <li>Create 注册的 {@code SequencedAssemblyRecipe.addToTooltip} 会照常显示「第 N / M 步」，
 *       我们一行都不用改；</li>
 *   <li>原版机器<b>拿不到</b>它：机器的 {@code getRecipe(...)} 只遍历
 *       {@code create:sequenced_assembly} 桶，并按 NBT 里的 {@code id} 与「该桶里的配方 id」比较，
 *       我们的 id 不在那个桶里，构不成命中。</li>
 * </ul>
 *
 * <h2>步骤约束</h2>
 * <p>步骤必须是「{@code ProcessingRecipe} + {@code IAssemblyRecipe}」，
 * 本模组的 L3 家族类（{@link HandMadeAssemblyRecipe} 的实现）天然满足。
 * serializer 会额外校验步骤的 {@code type} 必须是本模组的 {@code tool_recipe}，
 * 把「写了 Create 的步骤」这种错误在加载期就报出来，而不是运行时卡住。</p>
 *
 * <p>★ 本文件移植自 1.21.1 分支（0.7.0-beta），按 1.20.1 的 API 改写：
 * 1.21.1 的配方包装层在 1.20.1 不存在（直接用配方实例）、进度用 NBT 而非 DataComponent、
 * {@code ProcessingRecipe} 只有一个泛型参数、流体用 Create 的 {@code FluidIngredient}。</p>
 */
public class HandMadeSequencedAssemblyRecipe extends SequencedAssemblyRecipe {

    /** 进度所在的 NBT 键（与 Create 完全一致，见类注释）。 */
    public static final String NBT_ASSEMBLY = "SequencedAssembly";

    /** 本类自己的 serializer（父类那个字段的类型是 Create 的 serializer，不能放我们的）。 */
    private final HandMadeSequencedAssemblyRecipeSerializer handSerializer;

    public HandMadeSequencedAssemblyRecipe(ResourceLocation id,
                                           HandMadeSequencedAssemblyRecipeSerializer handSerializer) {
        // 父类构造要求一个 Create 的 serializer 实例；我们重写 getSerializer()，
        // 这个值只用于满足父类字段，不会被当作真正的 serializer 使用。
        super(id, sequencedAssemblySerializerRef());
        this.handSerializer = handSerializer;
    }

    private static SequencedAssemblyRecipeSerializer sequencedAssemblySerializerRef() {
        return AllRecipeTypes.SEQUENCED_ASSEMBLY.getSerializer();
    }

    /** 本模组自己的配方类型（泛型版，方便 {@code getAllRecipesFor}）。 */
    @SuppressWarnings("unchecked")
    public static RecipeType<HandMadeSequencedAssemblyRecipe> recipeType() {
        return (RecipeType<HandMadeSequencedAssemblyRecipe>) (RecipeType<?>) HandMadeRecipeTypes
                .HAND_SEQUENCED_ASSEMBLY.get();
    }

    @Override
    public RecipeType<?> getType() {
        return recipeType();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return handSerializer;
    }

    // ==================== 解析（由 serializer 调用，必须写在子类里才能写 protected 字段） ====================

    /**
     * 从 JSON 组装配方。
     *
     * <p>字段布局与 Create 的 {@code SequencedAssemblyRecipeSerializer#readFromJson} 完全一致；
     * 唯一的差别是<b>步骤解析带空守卫</b>：Create 直接 {@code getIngredients().set(0, ...)}，
     * 纯流体步骤（没有物品输入）会抛 {@code IndexOutOfBoundsException} 让整个 RecipeManager 加载失败。</p>
     */
    public static HandMadeSequencedAssemblyRecipe fromJson(ResourceLocation id, JsonObject json,
                                                    HandMadeSequencedAssemblyRecipeSerializer serializer) {
        HandMadeSequencedAssemblyRecipe recipe = new HandMadeSequencedAssemblyRecipe(id, serializer);

        recipe.ingredient = Ingredient.fromJson(json.get("ingredient"));
        recipe.transitionalItem =
                ProcessingOutput.deserialize(GsonHelper.getAsJsonObject(json, "transitionalItem"));

        JsonArray steps = GsonHelper.getAsJsonArray(json, "sequence");
        for (int i = 0; i < steps.size(); i++) {
            recipe.getSequence().add(parseStep(id, steps.get(i).getAsJsonObject(),
                    recipe, i));
        }

        for (JsonElement je : GsonHelper.getAsJsonArray(json, "results")) {
            recipe.resultPool.add(ProcessingOutput.deserialize(je));
        }
        if (GsonHelper.isValidNode(json, "loops")) {
            recipe.loops = GsonHelper.getAsInt(json, "loops");
        }
        return recipe;
    }

    /**
     * 解析一步，并完成「步骤继承序列组装上下文」。
     *
     * <p>与 {@code SequencedRecipe#fromJson} 等价，区别只有两点：
     * ① 显式要求 {@code type} 是本模组的 {@code tool_recipe}（否则报错信息会说清楚）；
     * ② {@code ingredients[0]} 的改写带空守卫。</p>
     */
    private static SequencedRecipe<?> parseStep(ResourceLocation parentId, JsonObject stepJson,
                                                HandMadeSequencedAssemblyRecipe parent, int index) {
        ResourceLocation stepId =
                new ResourceLocation(parentId.getNamespace(), parentId.getPath() + "_step_" + index);

        String type = GsonHelper.getAsString(stepJson, "type", "");
        // 手搓工具家族走 tool_recipe，风箱走 bellows_recipe（它按 fan_type 归类，没有 tool 字段）
        if (!type.equals(HandMadeRecipeTypes.TOOL_RECIPE_ID)
                && !type.equals(HandMadeRecipeTypes.BELLOWS_RECIPE_ID)) {
            throw new JsonParseException("Step " + index + " of " + parentId
                    + " must be a " + HandMadeRecipeTypes.TOOL_RECIPE_ID
                    + " (a hand tool recipe) or a " + HandMadeRecipeTypes.BELLOWS_RECIPE_ID
                    + " (a bellows recipe), got: " + type);
        }

        Recipe<?> parsed = RecipeManager.fromJson(stepId, stepJson, ICondition.IContext.EMPTY);
        if (!(parsed instanceof ProcessingRecipe<?> recipe) || !(parsed instanceof IAssemblyRecipe assembly)) {
            throw new JsonParseException("Step " + index + " of " + parentId
                    + " is not a ProcessingRecipe with assembly support");
        }
        if (!assembly.supportsAssembly()) {
            throw new JsonParseException("Step " + index + " of " + parentId
                    + " does not support sequenced assembly");
        }

        // ★ 工作盆家族没有「推进器」：压盆 / 搅杖的步骤进了流水线也永远不会前进
        //   （手搓工具查流水线时只认置物台 / 传送带 / 副手 / 直接使用那几条路径）。
        //   与其让它"能加载但永远卡住"，不如在加载期直接报错说清楚。
        if (recipe instanceof HandMadeToolRecipeLike like && !assembleableTool(like.getTool())) {
            throw new JsonParseException("Step " + index + " of " + parentId
                    + " uses tool '" + (like.getTool() == null ? "unknown" : like.getTool().id)
                    + "', which has no sequenced-assembly executor (basin steps are not supported)."
                    + " Use a depot / belt / offhand tool such as press_hammer_depot instead.");
        }

        // ★ 加载期预警（移植自 1.21.1 分支 0.8.1-beta 的 warnAboutOutputLimit）：
        //   这一步声明的 results 超过该配方类的 getMaxOutputCount() 时，
        //   Create 的 ProcessingRecipe#validate 会就这一步报出超限（1.20.1 的 validate 只打 WARN，
        //   1.21 会直接拒绝该配方）。在这里先点名是哪一步、声明了几条、上限多少，
        //   作者能把这条日志和随后的 validate 报告对上号。口径与 validate() 一致：总数含 results[0]。
        warnAboutOutputLimit(index, recipe);

        // ★ 空守卫：纯流体步骤没有第 0 个物品槽，set(0, ...) 会抛 IndexOutOfBounds
        if (!recipe.getIngredients().isEmpty()) {
            Ingredient transit = Ingredient.of(parent.getTransitionalItem());
            recipe.getIngredients().set(0, index == 0
                    ? Ingredient.merge(List.of(transit, parent.getIngredient()))
                    : transit);
        }
        return new SequencedRecipe<>(recipe);
    }

    /**
     * 步骤的 {@code results} 是否超过了该配方类的 {@code getMaxOutputCount()}。
     *
     * <p><b>为什么在加载期就 WARN</b>：超限时 Create 的 {@code ProcessingRecipe#validate()} 会就这一步
     * 报出 {@code "has more item outputs (N) than supported (M)"}（1.21 分支是拒绝加载该配方；
     * 1.20.1 的 validate 只打 WARN，但同样说明上限口径对不上）。这里提前点名是哪一步，
     * 和 validate 的报告并排出现在日志里好对上；真正的校验仍由 {@code validate()} 负责，不搬校验。</p>
     *
     * <p>口径与 {@code validate()} 一致：<b>总数含 {@code results[0]}（过渡物品）</b>。
     * 提示里把「副产物格数 = 上限 − 1」也算出来，作者不用自己减。</p>
     */
    private static void warnAboutOutputLimit(int stepIndex, ProcessingRecipe<?> stepRecipe) {
        int declared = stepRecipe.getRollableResults().size();
        int limit = HandMadeAssembly.stepOutputLimit(stepRecipe);
        if (declared <= limit) {
            return;
        }
        CreateHandMade.LOGGER.warn(
                "[hand_sequenced_assembly] step #{} declares {} results but {} only supports {} -- "
                        + "results[0] is the transitional item, so at most {} byproduct(s) can be listed here. "
                        + "(1.20.1 ProcessingRecipe#validate only logs this; the recipe still loads.)",
                stepIndex + 1, declared, stepRecipe.getClass().getSimpleName(), limit, Math.max(limit - 1, 0));
    }

    /**
     * 这个工具在流水线上有没有「把过渡物品推进一格」的执行路径。
     *
     * <p>只有查过 {@link #getStepRecipe} 的六个工具算数 —— 冲压锤（置物台 / 传送带）、手锯、研钵、
     * 碾钵、灌注枪、指杆。工作盆家族（压盆 / 搅杖）与风箱没有这条路径，写进步骤只会「能加载但永远卡住」。</p>
     */
    private static boolean assembleableTool(@Nullable ToolType tool) {
        if (tool == null) {
            return false;
        }
        return switch (tool) {
            case PRESS_HAMMER_DEPOT, HAND_SAW, HAND_SAW_STONECUTTING, MORTAR, CRUSHER_MORTAR,
                 POINTER, INFUSION_GUN -> true;
            case PRESS_HAMMER_BASIN, STIRRING_STAFF, BELLOWS, CRAFTING_GLOVE -> false;
        };
    }

    // ==================== 步进逻辑（父类里都是 private，这里重新实现） ====================

    /**
     * 当前进度（0 起）。没有 NBT 即第 0 步。
     *
     * <p>钳位范围是「总步数 − 1」，总步数 = {@code sequence.size() × loops} —— 不是
     * {@code sequence.size() − 1}：{@code advance} 拿这个值做收尾判定
     * {@code (step + 1) / size >= loops}，钳到每圈末尾会让 {@code loops > 1} 的配方
     * 永远收不了尾（Step 写到 size 后被钳回 size-1，再写回 size，死循环在过渡物品上）。</p>
     *
     * <p>钳位只为挡住 /give 手改的 NBT、或配方改过 steps/loops 之后的旧物品（审计 R8）；
     * {@link #getNextStep} 再用 {@code % sequence.size()} 取这一圈对应的步骤。</p>
     */
    public int getStepFor(ItemStack input) {
        if (!input.hasTag() || !input.getTag().contains(NBT_ASSEMBLY)) {
            return 0;
        }
        int step = input.getTag().getCompound(NBT_ASSEMBLY).getInt("Step");
        int size = getSequence().size();
        if (size <= 0) {
            return 0;
        }
        long total = (long) size * Math.max(1, getLoops());
        int max = (int) Math.max(0L, Math.min(total, Integer.MAX_VALUE) - 1L);
        return Math.min(Math.max(0, step), max);
    }

    /** 这个物品是否属于本食谱（已在流程中 → 看 id；否则看起始原料）。 */
    public boolean appliesTo(ResourceLocation id, ItemStack input) {
        if (input.hasTag() && input.getTag().contains(NBT_ASSEMBLY)) {
            CompoundTag assembly = input.getTag().getCompound(NBT_ASSEMBLY);
            return getTransitionalItem().getItem() == input.getItem()
                    && assembly.getString("id").equals(id.toString());
        }
        return getIngredient().test(input);
    }

    /** 下一个要执行的步骤；序列为空时返回 {@code null}（调用方负责判空）。 */
    @Nullable
    public SequencedRecipe<?> getNextStep(ItemStack input) {
        List<SequencedRecipe<?>> sequence = getSequence();
        if (sequence.isEmpty()) {
            return null;
        }
        return sequence.get(getStepFor(input) % sequence.size());
    }

    /**
     * 前进一格：返回「带着新进度的过渡物品」；走完最后一圈则从结果池里抽产物。
     *
     * <p>与 Create 的 {@code advance} 等价（含 {@code (step + 1) / size >= loops} 的收尾判定），
     * NBT 键名也完全一致 —— 这样原版的 tooltip 处理器才能读出进度。</p>
     */
    public ItemStack advance(ItemStack input) {
        int step = getStepFor(input);
        int size = getSequence().size();
        int loops = getLoops();
        if (size <= 0) {
            return input.copy();
        }
        if ((step + 1) / size >= loops) {
            return rollResult();
        }

        ItemStack advanced = getTransitionalItem().copy();
        advanced.setCount(1);
        CompoundTag tag = advanced.getOrCreateTag();
        CompoundTag assembly = new CompoundTag();
        assembly.putString("id", getId().toString());
        assembly.putInt("Step", step + 1);
        assembly.putFloat("Progress", (step + 1f) / (size * loops));
        tag.put(NBT_ASSEMBLY, assembly);
        advanced.setTag(tag);
        return advanced;
    }

    /** 结果池的加权随机（与 Create 的私有 {@code rollResult} 一致）。 */
    private ItemStack rollResult() {
        float totalWeight = 0;
        for (ProcessingOutput entry : resultPool) {
            totalWeight += entry.getChance();
        }
        float number = Create.RANDOM.nextFloat() * totalWeight;
        for (ProcessingOutput entry : resultPool) {
            number -= entry.getChance();
            if (number < 0) {
                return entry.getStack().copy();
            }
        }
        return ItemStack.EMPTY;
    }

    // ==================== 查询入口（供手搓工具使用） ====================

    /**
     * 找出「这个物品当前该做的那一步」，并把「前进后的产物」强制设为第 0 个产物。
     *
     * <p>做法与 Create 的
     * {@code SequencedAssemblyRecipe#getRecipe(Level, ItemStack, RecipeType, Class)} 完全对称，
     * 区别只是遍历 {@link #recipeType()} 这个桶（原版遍历 Create 的桶）。</p>
     *
     * @param recipeClass 期望的步骤配方类（本模组某个 L3 家族类）
     * @return 命中时返回该步骤配方实例（其 {@code rollResults()} 会产出前进后的过渡物品）
     */
    public static <R extends ProcessingRecipe<?>> Optional<R> getStepRecipe(
            Level level, ItemStack item, Class<R> recipeClass) {
        // 禁用三层配方系统：整条手搓流水线不再推进（调用方回落到 Create 原生路径）
        if (HandMadeRecipePool.isL3RecipesDisabled()) return Optional.empty();

        StepHit hit = lookupStep(level, item, recipeClass).orElse(null);
        if (hit == null) {
            return Optional.empty();
        }

        attachForcedResult(hit, item);
        return Optional.of(recipeClass.cast(hit.step()));
    }

    /**
     * 给共享的步骤配方挂上「强制下一产物 = 从 {@code input} 推进一步」。
     *
     * <p>supplier <b>不自动清空</b>：同一件输入的同一轮加工会连着 roll 多次 —— 手锯批量逐份摇、
     * 过滤器预摇 + 正式摇、研钵/碾钵批量循环、灌注枪逐份注入 —— 每一次都得拿到推进后的产物。
     * 取一次就自清的话，第二份起退回步骤 JSON 的 {@code results[0]}（未推进的过渡物品）。
     * 不再需要这份 forced 结果时，由下一次 {@link #getStepRecipe} 覆盖，或调用方显式
     * {@code enforceNextResult(null)} 撤销（见 {@code BellowsItem.stepFanTypeOf}）。</p>
     *
     * <p>捕获的是 {@code input} 的副本：调用方随后可能 shrink 掉原料栈本身。</p>
     */
    private static void attachForcedResult(StepHit hit, ItemStack input) {
        ProcessingRecipe<?> step = hit.step();
        HandMadeSequencedAssemblyRecipe owner = hit.recipe();
        ItemStack snapshot = input.copy();
        step.enforceNextResult(() -> owner.advance(snapshot));
    }

    /**
     * 给「从缓存里取出的步骤配方」重新挂上强制产物（手锯 {@code CUTTING_CACHE} 的命中路径用）。
     *
     * <p>forced 结果是按当前输入物品的 Step 现算的，而缓存里存的是共享的步骤实例；
     * 缓存命中时不会走 {@link #getStepRecipe}，所以这里按当前输入补挂一次。</p>
     */
    public static void rearmStepRecipes(Level level, ItemStack item, List<Recipe<?>> cached) {
        if (HandMadeRecipePool.isL3RecipesDisabled()) {
            return;
        }
        for (Recipe<?> r : cached) {
            if (!(r instanceof HandMadeAssemblyStep) || !(r instanceof ProcessingRecipe<?> step)) {
                continue;
            }
            StepHit hit = lookupStep(level, item, step.getClass()).orElse(null);
            if (hit != null && hit.step() == step) {
                attachForcedResult(hit, item);
            }
        }
    }

    // ==================== 查询缓存（审计 R5） ====================
    // getStepRecipe 原来每次调用都 getAllRecipesFor(recipeType()) —— 把整个手搓流水线桶
    // 拷一份 —— 再逐条 appliesTo。它挂在「工具每次使用」和「物品还能不能再推进一步」上，
    // 严重点每 tick 都问。结果只取决于（RecipeManager 实例，配方集版本，输入物品，步骤类）
    // 四者，所以按这四者缓存「命中哪条配方」；命中之后那步 enforceNextResult 仍每次重挂。

    private record StepHit(HandMadeSequencedAssemblyRecipe recipe, ProcessingRecipe<?> step) {}

    private record StepLookup(Object manager, int epoch, Map<String, Optional<StepHit>> hits) {}

    /** 一次缓存最多记多少种输入；到顶整表丢弃重建（避免被大量中间物品撑爆）。 */
    private static final int STEP_CACHE_MAX = 256;

    private static volatile StepLookup stepLookup;

    private static Optional<StepHit> lookupStep(Level level, ItemStack item, Class<?> recipeClass) {
        RecipeManager manager = level.getRecipeManager();
        int epoch = HandMadeRecipePool.cacheEpoch();

        StepLookup cache = stepLookup;
        if (cache == null || cache.manager() != manager || cache.epoch() != epoch) {
            // 换了 manager 或配方集/过滤器变了：整表作废重来
            cache = new StepLookup(manager, epoch, new ConcurrentHashMap<>());
            stepLookup = cache;
        }
        Map<String, Optional<StepHit>> hits = cache.hits();

        String key = recipeClass.getSimpleName() + '|'
                + BuiltInRegistries.ITEM.getKey(item.getItem()) + '|'
                + (item.hasTag() ? item.getTag().toString() : "");
        Optional<StepHit> cached = hits.get(key);
        if (cached != null) {
            return cached;
        }

        Optional<StepHit> computed = computeStep(level, item, recipeClass);
        if (hits.size() >= STEP_CACHE_MAX) {
            hits.clear();
        }
        hits.put(key, computed);
        return computed;
    }

    private static Optional<StepHit> computeStep(Level level, ItemStack item, Class<?> recipeClass) {
        List<HandMadeSequencedAssemblyRecipe> all =
                level.getRecipeManager().getAllRecipesFor(recipeType());

        for (HandMadeSequencedAssemblyRecipe recipe : all) {
            if (!recipe.appliesTo(recipe.getId(), item)) {
                continue;
            }
            SequencedRecipe<?> next = recipe.getNextStep(item);
            if (next == null) {
                continue;
            }
            ProcessingRecipe<?> step = next.getRecipe();
            if (!recipeClass.isInstance(step)) {
                continue;
            }
            return Optional.of(new StepHit(recipe, step));
        }
        return Optional.empty();
    }

    /** 该物品是否正处在我们的手搓流水线上（用于 tooltip / 调试）。 */
    public static boolean isHandMadeAssemblyItem(Level level, ItemStack item) {
        if (HandMadeRecipePool.isL3RecipesDisabled()) return false;
        if (!item.hasTag() || !item.getTag().contains(NBT_ASSEMBLY)) {
            return false;
        }
        String rawId = item.getTag().getCompound(NBT_ASSEMBLY).getString("id");
        ResourceLocation id = ResourceLocation.tryParse(rawId);
        if (id == null) {
            return false;
        }
        return level.getRecipeManager()
                .byKey(id)
                .map(holder -> holder instanceof HandMadeSequencedAssemblyRecipe)
                .orElse(false);
    }

    // ==================== 网络同步（供 serializer 直接搬字段） ====================

    /** 写入序列的公共字段（字段布局与 {@link #fromNetwork} 一一对应）。 */
    public void writeFieldsTo(net.minecraft.network.FriendlyByteBuf buffer) {
        getIngredient().toNetwork(buffer);
        buffer.writeVarInt(getSequence().size());
        getSequence().forEach(step -> writeStep(buffer, step));
        buffer.writeVarInt(resultPool.size());
        resultPool.forEach(output -> output.write(buffer));
        transitionalItem.write(buffer);
        buffer.writeInt(getLoops());
    }

    /**
     * 写一个步骤：只写「步骤配方自己的 serializer id + 该 serializer 的负载」。
     *
     * <p><b>为什么不用 Create 的 {@code SequencedRecipe#writeToBuffer}：</b>它内部把
     * {@code recipe.getSerializer()} 强转成 {@code ProcessingRecipeSerializer} 再写，而本模组的
     * {@code create_hand_made:tool_recipe} / {@code bellows_recipe} 的 serializer 只是普通的
     * {@code RecipeSerializer}（按 tool 字段分派到家族 delegate，见 {@code HandMadeToolRecipeSerializer}）。
     * 那样写会在配方包编码时抛 {@code ClassCastException}（读回侧 Create 的
     * {@code readFromBuffer} 还会按 {@code instanceof ProcessingRecipeSerializer} 直接拒绝），
     * 客户端登录 / {@code /reload} 时就是断连。这里改成按已注册的 serializer 走通用
     * {@code toNetwork/fromNetwork}，两边都只认自己写下的格式。</p>
     */
    private static void writeStep(net.minecraft.network.FriendlyByteBuf buffer, SequencedRecipe<?> step) {
        Recipe<?> wrapped = step.getRecipe();
        RecipeSerializer<?> serializer = wrapped.getSerializer();
        ResourceLocation serializerId = ForgeRegistries.RECIPE_SERIALIZERS.getKey(serializer);
        if (serializerId == null) {
            throw new JsonParseException("step recipe uses an unregistered serializer: "
                    + serializer.getClass().getName());
        }
        buffer.writeResourceLocation(serializerId);
        writeStepPayload(buffer, serializer, wrapped);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void writeStepPayload(net.minecraft.network.FriendlyByteBuf buffer,
                                         RecipeSerializer<?> serializer, Recipe<?> recipe) {
        ((RecipeSerializer) serializer).toNetwork(buffer, recipe);
    }

    /** 读一个步骤，与 {@link #writeStep} 对称。 */
    private static SequencedRecipe<?> readStep(net.minecraft.network.FriendlyByteBuf buffer) {
        ResourceLocation serializerId = buffer.readResourceLocation();
        RecipeSerializer<?> serializer = ForgeRegistries.RECIPE_SERIALIZERS.getValue(serializerId);
        if (serializer == null) {
            throw new JsonParseException("unknown step recipe serializer: " + serializerId);
        }
        Recipe<?> wrapped = readStepPayload(buffer, serializer, serializerId);
        if (!(wrapped instanceof ProcessingRecipe<?> processing)) {
            throw new JsonParseException("step recipe is not a ProcessingRecipe: " + serializerId);
        }
        @SuppressWarnings({"unchecked", "rawtypes"})
        SequencedRecipe<?> step = new SequencedRecipe(processing);
        return step;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Recipe<?> readStepPayload(net.minecraft.network.FriendlyByteBuf buffer,
                                             RecipeSerializer<?> serializer, ResourceLocation serializerId) {
        return (Recipe<?>) ((RecipeSerializer) serializer).fromNetwork(serializerId, buffer);
    }

    /** 从网络包读回（顺序与 {@link #writeFieldsTo} 一致；同样必须写在子类里才能写 protected 字段）。 */
    public static HandMadeSequencedAssemblyRecipe fromNetwork(ResourceLocation id,
                                                       net.minecraft.network.FriendlyByteBuf buffer,
                                                       HandMadeSequencedAssemblyRecipeSerializer serializer) {
        HandMadeSequencedAssemblyRecipe recipe = new HandMadeSequencedAssemblyRecipe(id, serializer);
        recipe.ingredient = Ingredient.fromNetwork(buffer);

        int size = buffer.readVarInt();
        for (int i = 0; i < size; i++) {
            recipe.getSequence().add(readStep(buffer));
        }
        size = buffer.readVarInt();
        for (int i = 0; i < size; i++) {
            recipe.resultPool.add(ProcessingOutput.read(buffer));
        }
        recipe.transitionalItem = ProcessingOutput.read(buffer);
        recipe.loops = buffer.readInt();
        return recipe;
    }
}
