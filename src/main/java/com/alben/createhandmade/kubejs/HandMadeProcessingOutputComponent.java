package com.alben.createhandmade.kubejs;

import com.alben.createhandmade.CreateHandMade;
import com.google.gson.JsonObject;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import dev.latvian.mods.kubejs.plugin.builtin.wrapper.ItemWrapper;
import dev.latvian.mods.kubejs.plugin.builtin.wrapper.StringUtilsWrapper;
import dev.latvian.mods.kubejs.recipe.RecipeScriptContext;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponentType;
import dev.latvian.mods.kubejs.recipe.component.SimpleRecipeComponent;
import dev.latvian.mods.kubejs.recipe.component.UniqueIdBuilder;
import dev.latvian.mods.kubejs.recipe.filter.RecipeMatchContext;
import dev.latvian.mods.kubejs.recipe.match.ItemMatch;
import dev.latvian.mods.kubejs.recipe.match.ReplacementMatchInfo;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.Wrapper;
import dev.latvian.mods.rhino.type.TypeInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * 带概率的产物组件（{@code create_hand_made:processing_output}），值类型是 Create 的
 * {@link ProcessingOutput}。
 *
 * <p><b>为什么需要它：</b>KubeJS 原生的 {@code item_stack} 组件的 codec 是
 * {@code ItemStack.STRICT_CODEC}，它<b>不认识</b> {@code chance} 字段 —— 写出配方时只会
 * 输出 {@code {id, count}}，概率被静默抹平成 1.0（见 {@code docs/RECIPE_API.md} 的
 * "KubeJS 目前写不了产物概率"）。本组件把 codec 换成 Create 自己的
 * {@link ProcessingOutput#CODEC_NEW}，于是 {@code chance} 会原样进出 JSON。</p>
 *
 * <p><b>为什么值类型直接用 {@code ProcessingOutput}：</b>KubeJS Create 的脚本 API
 * {@code CreateItem.of(item, chance)} 返回的<b>就是</b> {@link ProcessingOutput}
 * （见 {@code dev.latvian.mods.kubejs.create.wrapper.KubeCreateOutput}）。直接对齐这个类型，
 * 本模组就不需要反射、也不需要编译期依赖 kubejs_create —— 只要求运行时装了它，
 * 开关在 {@link HandMadeKubeSchemas}。</p>
 *
 * <p><b>JSON 形状</b>（Create 6.0.3+ 的 {@code CODEC_NEW}）：</p>
 * <pre>{@code
 * { "id": "minecraft:gold_nugget", "count": 1, "components": {...}, "chance": 0.25 }
 * }</pre>
 * <p>{@code id} 是物品 id（旧格式的 {@code item} 键仍由 {@code CODEC_OLD} 兼容<b>读取</b>，
 * 但不再写出）；{@code chance} 用 {@code ExtraCodecs.POSITIVE_FLOAT} 校验，
 * <b>必须大于 0</b> —— 想要"永远不出"就不写这个产物。</p>
 *
 * <p>本文件只在安装了 KubeJS 时才会被加载（{@code kubejs.plugins.txt} → KubeJS 反射实例化
 * {@link HandMadeKubeJSPlugin}），因此可以放心 import KubeJS 的类；主模组的
 * {@code recipe} / {@code item} 包<b>不</b>反向依赖本包。</p>
 */
public class HandMadeProcessingOutputComponent extends SimpleRecipeComponent<ProcessingOutput> {

    /** 组件 id；用本模组命名空间，避免和 KubeJS Create 的 {@code create:processing_output} 撞车。 */
    public static final ResourceLocation COMPONENT_ID =
            ResourceLocation.fromNamespaceAndPath(CreateHandMade.MODID, "processing_output");

    private static final TypeInfo TYPE_INFO = TypeInfo.of(ProcessingOutput.class);

    /** 单例类型（unit）：schema JSON / Java 都按这个 id 引用。 */
    public static final RecipeComponentType<ProcessingOutput> TYPE =
            RecipeComponentType.unit(COMPONENT_ID, HandMadeProcessingOutputComponent::new);

    private static final String CHANCE_FIELD = "chance";
    private static final String OUTPUT_FIELD = "output";

    public HandMadeProcessingOutputComponent(RecipeComponentType<?> type) {
        // 直接用 Create 的 codec：JSON 形状因此和 Create 原生处理配方完全一致，不必自己拼字段
        super(type, ProcessingOutput.CODEC_NEW, TYPE_INFO);
    }

    /**
     * 把脚本里给的值转成 {@link ProcessingOutput}。
     *
     * <p>支持的写法：</p>
     * <ul>
     *   <li>{@code ProcessingOutput}（即 {@code CreateItem.of(item, chance)} 的返回值）—— 原样使用；</li>
     *   <li>{@code ItemStack} / {@code Item} / {@code '2x minecraft:gold_ingot'} —— 概率按 1.0；</li>
     *   <li>{@code {id: 'x', chance: 0.25}} 或 {@code {output: 'x', chance: 0.25}} —— 显式概率
     *       （这样即使没装 KubeJS Create 也能写概率，调试与降级都用得上）；</li>
     *   <li>其它一律交给 {@link ItemWrapper#wrap}，读不出来时由 KubeJS 报错并指出是哪个组件。</li>
     * </ul>
     */
    @Override
    public ProcessingOutput wrap(RecipeScriptContext cx, Object from) {
        var ctx = cx.cx();
        var value = unwrap(from);

        return switch (value) {
            case null -> ProcessingOutput.EMPTY;
            case ProcessingOutput output -> output;
            case ItemStack stack -> stack.isEmpty() ? ProcessingOutput.EMPTY : new ProcessingOutput(stack, 1F);
            case ItemLike item -> {
                var stack = new ItemStack(item);
                yield stack.isEmpty() ? ProcessingOutput.EMPTY : new ProcessingOutput(stack, 1F);
            }
            case JsonObject json when json.has(CHANCE_FIELD) -> withChance(
                    ItemWrapper.wrap(ctx, json.has(OUTPUT_FIELD) ? json.get(OUTPUT_FIELD) : json),
                    json.get(CHANCE_FIELD));
            case Map<?, ?> map when map.containsKey(CHANCE_FIELD) -> withChance(
                    ItemWrapper.wrap(ctx, map.containsKey(OUTPUT_FIELD) ? map.get(OUTPUT_FIELD) : map),
                    map.get(CHANCE_FIELD));
            default -> {
                var stack = ItemWrapper.wrap(ctx, value);
                yield stack.isEmpty() ? ProcessingOutput.EMPTY : new ProcessingOutput(stack, 1F);
            }
        };
    }

    /** 物品 + 概率 → 产物；概率越界（{@code <= 0}）当场说清楚，而不是留给 codec 抛晦涩错误。 */
    private static ProcessingOutput withChance(ItemStack stack, @Nullable Object rawChance) {
        if (stack.isEmpty()) {
            return ProcessingOutput.EMPTY;
        }

        var chance = (float) Mth.clamp(StringUtilsWrapper.parseDouble(rawChance, 1.0), 0.0, 1.0);

        if (chance <= 0F) {
            throw new IllegalArgumentException("Create's processing output chance must be greater than 0 (got "
                    + rawChance + "); omit the output entirely instead");
        }

        return new ProcessingOutput(stack, chance);
    }

    /**
     * 只要"确实带着概率"就把优先级抢过来，避免 {@code either} 组件把
     * {@code {id:..., chance:...}} 当成普通物品解析、然后静默丢掉概率。
     */
    @Override
    public boolean hasPriority(RecipeMatchContext cx, Object from) {
        var value = unwrap(from);

        return value instanceof ProcessingOutput
                || value instanceof JsonObject json && json.has(CHANCE_FIELD)
                || value instanceof Map<?, ?> map && map.containsKey(CHANCE_FIELD);
    }

    @Override
    public boolean matches(RecipeMatchContext cx, ProcessingOutput value, ReplacementMatchInfo match) {
        return match.match() instanceof ItemMatch m && !isEmpty(value) && m.matches(cx, value.getStack(), match.exact());
    }

    /**
     * 批量替换（如 {@code event.replaceOutput(...)}）时<b>保留原概率</b> —— 否则一次替换就会把
     * {@code chance: 0.25} 悄悄变成 1.0（KubeJS Create 上游也专门修过这个）。
     */
    @Override
    public ProcessingOutput replace(RecipeScriptContext cx, ProcessingOutput original, ReplacementMatchInfo match, Object with) {
        if (!matches(cx, original, match)) {
            return original;
        }

        if (with instanceof ProcessingOutput output) {
            return output;
        }

        var wrapped = wrap(cx, with);

        if (wrapped == ProcessingOutput.EMPTY || wrapped.getStack().isEmpty()) {
            return original;
        }

        // 同一个物品、同样的组件、同样的数量 —— 视为没变，避免给配方打上"已修改"标记
        if (ItemStack.isSameItemSameComponents(wrapped.getStack(), original.getStack())
                && wrapped.getStack().getCount() == original.getStack().getCount()) {
            return original;
        }

        return new ProcessingOutput(wrapped.getStack(), original.getChance());
    }

    @Override
    public boolean isEmpty(ProcessingOutput value) {
        return value == null || value == ProcessingOutput.EMPTY || value.getStack().isEmpty();
    }

    @Override
    public void buildUniqueId(UniqueIdBuilder builder, ProcessingOutput value) {
        if (!isEmpty(value)) {
            builder.append(BuiltInRegistries.ITEM.getKey(value.getStack().getItem()));
        }
    }

    /** Rhino 传进来的值可能还包着一层 {@link Wrapper}，先剥掉再判断类型。 */
    private static Object unwrap(@Nullable Object from) {
        while (from instanceof Wrapper w) {
            from = w.unwrap();
        }

        return from;
    }
}
