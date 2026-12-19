package com.alben.createhandmade.kubejs;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.mojang.datafixers.util.Either;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.ComponentRole;
import dev.latvian.mods.kubejs.recipe.component.FluidStackComponent;
import dev.latvian.mods.kubejs.recipe.component.IngredientComponent;
import dev.latvian.mods.kubejs.recipe.component.NumberComponent;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponentTypeRegistry;
import dev.latvian.mods.kubejs.recipe.component.SizedFluidIngredientComponent;
import dev.latvian.mods.kubejs.recipe.component.StringComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchemaRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 本模组的 KubeJS 配方 schema（Java 版）—— <b>只在装了 KubeJS Create 时才注册</b>。
 *
 * <h3>为什么需要 Java 版</h3>
 * <p>模组自带的 {@code data/create_hand_made/kubejs/recipe_schema/*.json} 是"无附加依赖"的基线：
 * 它们把 {@code results} 声明成 KubeJS 原生的 {@code item_stack} 组件，而那个组件写不出
 * {@code chance}（会被静默抹平成 1.0）。要支持概率，需要换成能带 {@code chance} 的组件：
 * 1.21.1 的 KubeJS Create 自带 {@code create:processing_output}，其 codec 正是 Create 的
 * {@code ProcessingOutput.CODEC_NEW}，本类在反射拿到它后直接引用。</p>
 *
 * <p>而 schema 是<b>静态数据</b>，没法在 JSON 里写"装了 KubeJS Create 才生效"。所以：</p>
 * <ul>
 *   <li>没装 KubeJS Create → 保持 JSON 基线不动（脚本只能靠 {@code event.custom} 写概率）；</li>
 *   <li>装了 → 本类在 {@code KubeJSPlugin#registerRecipeSchemas} 里用同名 schema <b>覆盖</b>掉
 *       JSON 那份（KubeJS 的 {@code RecipeNamespace} 是 {@code LinkedHashMap}，后注册的
 *       {@code put} 直接替换），并额外注册 8 个工具专属类型。</li>
 * </ul>
 *
 * <h3>为什么门槛是"装了 KubeJS Create"而不是"装了 KubeJS"</h3>
 * <p>真正的诉求是让作者能写 {@code CreateItem.of(item, chance)}。这个全局名是
 * KubeJS Create 通过 {@code bindings.add("CreateItem", KubeCreateOutput.class)} 注入的
 * （见其 {@code KubeJSCreatePlugin#registerBindings}），返回值正是 Create 的
 * {@code ProcessingOutput}。没装它，脚本里写 {@code CreateItem} 会直接 {@code ReferenceError}，
 * 所以我们也不注册这套语法糖 —— 让错误停在"作者抄了别人的脚本"这一层，
 * 而不是由我们伪造一个同名 API 去掩盖。</p>
 *
 * <h3>注册出来的东西</h3>
 * <ul>
 *   <li>{@code event.recipes.create_hand_made.tool_recipe(tool, results, ingredients)}
 *       —— 与基线同名同顺序，只是 {@code results} 现在能带概率；</li>
 *   <li>{@code event.recipes.create_hand_made.bellows_recipe(fan_type, results, ingredients)}
 *       —— 同上；</li>
 *   <li>8 个工具专属类型 {@code event.recipes.create_hand_made.<tool_id>(results, ingredients)}，
 *       {@code tool} 字段由 schema 自动写入，作者不用再手写。</li>
 * </ul>
 * <pre>{@code
 * event.recipes.create_hand_made.hand_saw(
 *     [CreateItem.of('minecraft:gold_nugget', 0.5), '2x minecraft:iron_nugget'],
 *     ['minecraft:iron_ingot']
 * )
 * }</pre>
 *
 * <p><b>工具专属类型的实现方式：</b>它们不是新的 RecipeType（没有任何 serializer 对应
 * {@code create_hand_made:hand_saw}），而是 KubeJS 的"虚拟类型"——{@link RecipeSchema#typeOverride}
 * 指向真正的 {@code create_hand_made:tool_recipe}。KubeJS 用
 * {@code RecipeSchemaType.serializerKey = typeOverride == null ? id : typeOverride} 决定写进
 * JSON 的 {@code type}，所以产出物仍是一条普通的 {@code tool_recipe}，现有三种加载路径
 * （配方池 / JEI / 序列组装引用）完全不用改。</p>
 *
 * <p><b>RecipeKey 必须复用同一实例：</b>KubeJS 的 {@code RecipeComponentValueMap} 用
 * {@code holder.key == key}（<b>引用</b>比较）取值，所以 {@code setOpFunction(...)} 必须拿到
 * 建 schema 时用的那几个 key 对象 —— 本类的 key 都是"建一次、全部 schema 共用"。</p>
 */
final class HandMadeKubeSchemas {

    /** KubeJS Create 的 mod id。 */
    private static final String KUBEJS_CREATE_MOD_ID = "kubejs_create";

    private static final String TOOL_FIELD = "tool";
    private static final String RESULTS_FIELD = "results";
    private static final String INGREDIENTS_FIELD = "ingredients";
    private static final String PROCESSING_TIME_FIELD = "processing_time";
    private static final String HEAT_REQUIREMENT_FIELD = "heat_requirement";

    /** 上一次记日志时的状态；只在状态变化时打日志，避免每次数据包重载都刷一行。 */
    private static volatile Boolean loggedState;

    private HandMadeKubeSchemas() {
    }

    /** 软前置开关：装了 KubeJS（本插件才跑得起来）+ KubeJS Create 才返回 true。 */
    static boolean isCreateAddonLoaded() {
        return ModList.get().isLoaded(KUBEJS_CREATE_MOD_ID);
    }

    /** 注册概率产物组件；本版本不需要额外组件（KubeJS Create 原生已提供）。 */
    static void registerComponents(RecipeComponentTypeRegistry registry) {
        if (!isCreateAddonLoaded()) {
            logState(false);
            return;
        }

        logState(true);
    }

    /**
     * 覆盖 {@code tool_recipe} / {@code bellows_recipe} 的 schema，并注册 8 个工具专属类型。
     *
     * <p>调用点：{@code KubeJSPlugin#registerRecipeSchemas}，由 KubeJS 在
     * {@code RecipeSchemaStorage.fireEvents} 里执行 —— 顺序是"先读 JSON schema、再问插件"，
     * 所以这里的注册一定覆盖掉同名的那份基线。</p>
     */
    static void registerSchemas(RecipeSchemaRegistry registry) {
        if (!isCreateAddonLoaded()) {
            return;
        }

        // 1.21.1 的 KubeJS Create 自带原生 {@code create:processing_output}
        // （dev.latvian.mods.kubejs.create.recipe.ProcessingOutputRecipeComponent，
        //  codec 同样是 ProcessingOutput.CODEC_NEW）。拿不到它就不注册覆盖：保留 JSON 基线
        // （item_stack 组件，会抹平 chance），而不是注册一个指向未注册组件的 schema 让整个
        // 数据包加载失败。
        if (nativeOutputTypeOrNull() == null) {
            CreateHandMade.LOGGER.warn("[KubeJS] create:processing_output component unavailable; "
                    + "keeping the JSON baseline schemas (chance outputs will be flattened)");
            return;
        }

        var chanceResults = chanceResultsKey();
        var chanceOnlyResults = chanceOnlyResultsKey();
        var mixedIngredients = mixedIngredientsKey();
        var ingredients = ingredientsKey();
        var processingTime = processingTimeKey();
        var heatRequirement = heatRequirementKey();

        // ---- tool_recipe：与 JSON 基线同键、同顺序、同默认值，只有 results 换了组件 ----
        var toolRecipe = new RecipeSchema(
                toolKey(),
                chanceResults,
                mixedIngredients,
                processingTime,
                heatRequirement);

        toolRecipe.setOpFunction("heated", heatRequirement, "heated");
        toolRecipe.setOpFunction("superheated", heatRequirement, "superheated");

        registry.register(ResourceLocation.fromNamespaceAndPath(CreateHandMade.MODID, "tool_recipe"), toolRecipe);

        // ---- bellows_recipe：风箱不支持流体产物，也没有时长 / 加热 ----
        registry.register(ResourceLocation.fromNamespaceAndPath(CreateHandMade.MODID, "bellows_recipe"),
                new RecipeSchema(
                        StringComponent.STRING.instance().key("fan_type", ComponentRole.OTHER),
                        chanceOnlyResults,
                        ingredients));

        // ---- 8 个工具专属类型：event.recipes.create_hand_made.<tool_id>(results, ingredients) ----
        var toolRecipeId = ResourceLocation.fromNamespaceAndPath(CreateHandMade.MODID, "tool_recipe");

        for (var tool : exclusiveRecipeTools()) {
            var toolId = tool.name().toLowerCase(Locale.ROOT);

            // tool 写死成本工具：optional + exclude（不进构造参数）+ alwaysWrite（建配方时就写进 JSON）。
            // 等价于 JSON schema 的 "override_keys"，但 event.custom 路径也能吃到这个默认值。
            var fixedToolKey = StringComponent.STRING.instance()
                    .key(TOOL_FIELD, ComponentRole.INPUT)
                    .optional(toolId)
                    .exclude()
                    .alwaysWrite();

            var schema = new RecipeSchema(
                    fixedToolKey,
                    chanceResults,
                    mixedIngredients,
                    processingTime,
                    heatRequirement);

            schema.typeOverride = toolRecipeId;
            schema.setOpFunction("heated", heatRequirement, "heated");
            schema.setOpFunction("superheated", heatRequirement, "superheated");

            registry.register(ResourceLocation.fromNamespaceAndPath(CreateHandMade.MODID, toolId), schema);
        }
    }

    /** 支持 L3 独占配方的工具；清单的唯一定义在 {@link HandMadeRecipePool#supportsExclusiveRecipes}。 */
    private static List<HandMadeTool> exclusiveRecipeTools() {
        return Arrays.stream(HandMadeTool.values())
                .filter(HandMadeRecipePool::supportsExclusiveRecipes)
                .toList();
    }

    // ==================== 键 ====================

    private static RecipeKey<String> toolKey() {
        return StringComponent.STRING.instance().key(TOOL_FIELD, ComponentRole.INPUT);
    }

    /**
     * 产物：{@code either(fluid_stack, create:processing_output)}（KubeJS Create 原生组件）。
     *
     * <p>顺序照着 KubeJS Create 的 {@code create:base/processing} 抄（流体在左）；
     * 物品/概率值进右侧的 {@code ProcessingOutput}（{@code CreateItem.of(...)} 返回的就是它）。</p>
     */
    private static RecipeKey<List<Either<FluidStack, ProcessingOutput>>> chanceResultsKey() {
        return FluidStackComponent.FLUID_STACK.instance()
                .or(nativeOutputType().instance())
                .asList()
                .key(RESULTS_FIELD, ComponentRole.OUTPUT);
    }

    /** 纯物品产物（风箱不支持流体产物）。 */
    private static RecipeKey<List<ProcessingOutput>> chanceOnlyResultsKey() {
        return nativeOutputType().instance()
                .asList()
                .key(RESULTS_FIELD, ComponentRole.OUTPUT);
    }

    /**
     * KubeJS Create 的 {@code create:processing_output} 组件（1.21.1 原生，codec 是
     * {@code ProcessingOutput.CODEC_NEW}）。通过反射拿，避免编译期依赖 kubejs_create ——
     * 没装它时本类根本不会被调用（{@link #isCreateAddonLoaded()} 早退）。
     *
     * @throws IllegalStateException 原生组件不可用；调用方应先 {@link #nativeOutputTypeOrNull()} 判断
     */
    private static dev.latvian.mods.kubejs.recipe.component.RecipeComponentType<ProcessingOutput> nativeOutputType() {
        var type = nativeOutputTypeOrNull();
        if (type == null) {
            throw new IllegalStateException("create:processing_output component unavailable");
        }
        return type;
    }

    /** 同 {@link #nativeOutputType()}，但不可用时返回 {@code null}（不抛异常、不打日志）。 */
    @SuppressWarnings("unchecked")
    @Nullable
    private static dev.latvian.mods.kubejs.recipe.component.RecipeComponentType<ProcessingOutput> nativeOutputTypeOrNull() {
        try {
            Class<?> cls = Class.forName("dev.latvian.mods.kubejs.create.recipe.ProcessingOutputRecipeComponent");
            java.lang.reflect.Field typeField = cls.getField("TYPE");
            return (dev.latvian.mods.kubejs.recipe.component.RecipeComponentType<ProcessingOutput>)
                    typeField.get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 物品或流体原料：{@code either(ingredient, flat_sized_fluid_ingredient)}，与 JSON 基线一致。 */
    private static RecipeKey<List<Either<Ingredient, SizedFluidIngredient>>> mixedIngredientsKey() {
        return IngredientComponent.INGREDIENT.instance()
                .or(SizedFluidIngredientComponent.FLAT.instance())
                .asList()
                .key(INGREDIENTS_FIELD, ComponentRole.INPUT);
    }

    /** 纯物品原料（风箱）。 */
    private static RecipeKey<List<Ingredient>> ingredientsKey() {
        return IngredientComponent.INGREDIENT.instance()
                .asList()
                .key(INGREDIENTS_FIELD, ComponentRole.INPUT);
    }

    /** 时长：可选、默认 0；链式函数名与 JSON 基线一致（{@code .processingTime(n)} / {@code .time(n)}）。 */
    private static RecipeKey<Integer> processingTimeKey() {
        return NumberComponent.NON_NEGATIVE_INT.instance()
                .key(PROCESSING_TIME_FIELD, ComponentRole.INPUT)
                .functionNames("processingTime", "time")
                .optional(0);
    }

    /** 加热要求：可选、默认 {@code none}；{@code .heated()} / {@code .superheated()} 见调用处。 */
    private static RecipeKey<String> heatRequirementKey() {
        return StringComponent.STRING.instance()
                .key(HEAT_REQUIREMENT_FIELD, ComponentRole.INPUT)
                .optional("none");
    }

    // ==================== 日志 ====================

    private static void logState(boolean enabled) {
        if (loggedState != null && loggedState == enabled) {
            return;
        }

        loggedState = enabled;

        if (enabled) {
            CreateHandMade.LOGGER.info("[KubeJS] kubejs_create detected: registering chance-capable tool_recipe / "
                    + "bellows_recipe schemas + {} per-tool recipe functions (CreateItem.of is available)",
                    exclusiveRecipeTools().size());
        } else {
            CreateHandMade.LOGGER.info("[KubeJS] kubejs_create not installed: skipping chance-capable recipe schemas "
                    + "and per-tool functions. Chance outputs still work through datapack JSON or "
                    + "event.custom({...}); install KubeJS Create to use CreateItem.of(...)");
        }
    }
}
