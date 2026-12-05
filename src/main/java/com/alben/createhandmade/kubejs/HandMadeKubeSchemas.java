package com.alben.createhandmade.kubejs;

import com.alben.createhandmade.CreateHandMade;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import dev.latvian.mods.kubejs.fluid.InputFluid;
import dev.latvian.mods.kubejs.fluid.OutputFluid;
import dev.latvian.mods.kubejs.item.InputItem;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.FluidComponents;
import dev.latvian.mods.kubejs.recipe.component.ItemComponents;
import dev.latvian.mods.kubejs.recipe.component.NumberComponent;
import dev.latvian.mods.kubejs.recipe.component.StringComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;
import dev.latvian.mods.kubejs.recipe.schema.RecipeComponentFactoryRegistryEvent;
import dev.latvian.mods.kubejs.recipe.schema.RegisterRecipeSchemasEvent;
import net.minecraft.resources.ResourceLocation;

/**
 * 本模组的 KubeJS 配方 schema（Java 版，KubeJS 2001.x / MC 1.20.1）。
 *
 * <h3>为什么必须用 Java 写</h3>
 * <p>KubeJS 1.20.1 <b>没有</b> {@code data/<ns>/kubejs/recipe_schema/*.json} 这套静态基线，
 * 也不支持 1.21 才有的 {@code typeOverride} 虚拟类型。它对每个配方序列化器只自动配一份
 * "单个 JSON 对象"的通用 schema —— 也就是说，不写本类的话
 * {@code event.recipes.create_hand_made.tool_recipe(...)} 根本无法按位置传参，{@code results}
 * 里的 {@code chance} 也会被抹平。所以两个 schema 都在这里整份定义。</p>
 *
 * <h3>注册出来的东西</h3>
 * <ul>
 *   <li>组件 {@code create_hand_made:processing_output} —— 能带概率的产物
 *       （见 {@link HandMadeProcessingOutputComponent}）；</li>
 *   <li>{@code create_hand_made:tool_recipe} 的 schema：<br>
 *       {@code event.recipes.create_hand_made.tool_recipe(tool, results, ingredients)}；</li>
 *   <li>{@code create_hand_made:bellows_recipe} 的 schema：<br>
 *       {@code event.recipes.create_hand_made.bellows_recipe(fan_type, results, ingredients)}。</li>
 * </ul>
 *
 * <h3>键名与 Create 的 JSON 完全一致</h3>
 * <p>{@code tool} / {@code fan_type} / {@code results} / {@code ingredients} /
 * {@code fluid_ingredients} / {@code fluid_results} / {@code processing_time} /
 * {@code heat_requirement} —— 这几把键就是 {@code ProcessingRecipeSerializer} 直接读的那几个。
 * 物品原料与流体原料刻意分成两把键（{@code ingredients} / {@code fluid_ingredients}），
 * 因为 1.20.1 的 Create 就是分开读的；1.21 那份把两者合成一个 {@code ingredients} 是本模组
 * 自己写出的合并形状，两者不可互换。</p>
 *
 * <h3>脚本里的额外写法</h3>
 * <p>KubeJS 2001 会按 {@link RecipeKey#preferred(String) preferred} 名自动生成链式方法，但
 * <b>没有</b> {@code setOpFunction} —— 所以 1.21 文档里的 {@code .heated()} 在 1.20.1 要写成
 * {@code .heatRequirement('heated')}（或 {@code .set('heat_requirement', 'heated')}）。</p>
 *
 * <pre>{@code
 * event.recipes.create_hand_made.tool_recipe(
 *     'hand_saw',
 *     [CreateItem.of('minecraft:gold_nugget', 0.5), '2x minecraft:iron_nugget'],
 *     ['minecraft:iron_ingot']
 * ).processingTime(40)
 * }</pre>
 */
final class HandMadeKubeSchemas {

    private static final String TOOL_FIELD = "tool";
    private static final String FAN_TYPE_FIELD = "fan_type";
    private static final String RESULTS_FIELD = "results";
    private static final String INGREDIENTS_FIELD = "ingredients";
    private static final String FLUID_INGREDIENTS_FIELD = "fluid_ingredients";
    private static final String FLUID_RESULTS_FIELD = "fluid_results";
    private static final String PROCESSING_TIME_FIELD = "processing_time";
    private static final String HEAT_REQUIREMENT_FIELD = "heat_requirement";

    /** 上一次记日志时的状态；只在状态变化时打日志，避免每次数据包重载都刷一行。 */
    private static volatile boolean logged;

    private HandMadeKubeSchemas() {}

    /** 注册概率产物组件（{@code create_hand_made:processing_output}）。 */
    static void registerComponents(RecipeComponentFactoryRegistryEvent event) {
        event.register(HandMadeProcessingOutputComponent.COMPONENT_TYPE,
                HandMadeProcessingOutputComponent.INSTANCE);
    }

    /**
     * 覆写 {@code tool_recipe} / {@code bellows_recipe} 的 schema。
     *
     * <p>调用点是 {@code KubeJSPlugin#registerRecipeSchemas}。KubeJS 先在
     * {@code RecipeNamespace#getAll()} 里按已注册的序列化器铺一遍默认 schema，再问插件 ——
     * 所以这里的注册（{@code LinkedHashMap.put}）一定覆盖掉那份默认的。</p>
     */
    static void registerSchemas(RegisterRecipeSchemasEvent event) {
        // 工具配方：与 Create 的 JSON 键一一对应；tool / results / ingredients 必填，
        // 流体与时长、加热可选（可选键必须排在必填键之后，RecipeSchema 构造器会校验）。
        RecipeKey<String> tool = StringComponent.ANY.key(TOOL_FIELD);
        RecipeKey<ProcessingOutput[]> results = HandMadeProcessingOutputComponent.INSTANCE.asArray()
                .key(RESULTS_FIELD);
        RecipeKey<InputItem[]> ingredients = ItemComponents.INPUT_ARRAY.key(INGREDIENTS_FIELD);
        RecipeKey<InputFluid[]> fluidIngredients = FluidComponents.INPUT_ARRAY
                .key(FLUID_INGREDIENTS_FIELD)
                .optional(new InputFluid[0]);
        RecipeKey<OutputFluid[]> fluidResults = FluidComponents.OUTPUT_ARRAY
                .key(FLUID_RESULTS_FIELD)
                .optional(new OutputFluid[0]);
        RecipeKey<Integer> processingTime = NumberComponent.ANY_INT
                .key(PROCESSING_TIME_FIELD)
                .preferred("processingTime")
                .optional(0);
        RecipeKey<String> heatRequirement = StringComponent.ANY
                .key(HEAT_REQUIREMENT_FIELD)
                .preferred("heatRequirement")
                .optional("none");

        event.register(recipeId("tool_recipe"), new RecipeSchema(
                tool, results, ingredients, fluidIngredients, fluidResults, processingTime, heatRequirement));

        // 风箱配方：只有鼓风类型 + 物品产物 + 物品原料（没有时长 / 加热 / 流体）
        RecipeKey<String> fanType = StringComponent.ANY.key(FAN_TYPE_FIELD);

        event.register(recipeId("bellows_recipe"), new RecipeSchema(fanType, results, ingredients));
    }

    private static ResourceLocation recipeId(String path) {
        return new ResourceLocation(CreateHandMade.MODID, path);
    }

    /** 状态日志：只在开关状态变化时打一行，方便排查"脚本里没有这个函数"。 */
    static void logState(boolean enabled) {
        if (logged == enabled) {
            return;
        }

        logged = enabled;

        if (enabled) {
            CreateHandMade.LOGGER.info("[KubeJS] registered chance-capable tool_recipe / bellows_recipe schemas "
                    + "and the create_hand_made:processing_output component");
        }
    }
}