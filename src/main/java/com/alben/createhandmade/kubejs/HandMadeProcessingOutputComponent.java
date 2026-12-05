package com.alben.createhandmade.kubejs;

import com.alben.createhandmade.CreateHandMade;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import dev.latvian.mods.kubejs.item.ItemStackJS;
import dev.latvian.mods.kubejs.item.OutputItem;
import dev.latvian.mods.kubejs.recipe.ItemMatch;
import dev.latvian.mods.kubejs.recipe.OutputReplacement;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.ReplacementMatch;
import dev.latvian.mods.kubejs.recipe.component.ComponentRole;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import dev.latvian.mods.kubejs.util.UtilsJS;
import dev.latvian.mods.rhino.Wrapper;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * 带概率的产物组件（{@code create_hand_made:processing_output}），值类型是 Create 的
 * {@link ProcessingOutput}。
 *
 * <h3>为什么需要它</h3>
 * <p>KubeJS 1.20.1（2001.x）默认给每个配方类型只配一份"一个 JSON 对象"的通用 schema，
 * {@code results} 走 KubeJS 自己的物品组件 —— 那个组件不认识 {@code chance}，写出配方时
 * 概率会被静默抹平成 1.0。本组件把读写换成 Create 自己的
 * {@link ProcessingOutput#serialize()} / {@link ProcessingOutput#deserialize(JsonElement)}，
 * 于是 {@code chance} 会原样进出 JSON。</p>
 *
 * <p><b>与 1.21 那份的区别：</b>Create 1.20.1（6.0.8）的 {@code ProcessingOutput} 还没有
 * {@code CODEC_NEW}，只有 Gson 版的 {@code serialize()} / {@code deserialize()} —— 所以这里
 * 直接调这两个方法，不用 codec。</p>
 *
 * <h3>支持的脚本写法</h3>
 * <ul>
 *   <li>{@code ProcessingOutput}（即 KubeJS Create 的 {@code CreateItem.of(item, chance)}）—— 原样使用；</li>
 *   <li>{@code ItemStack} / {@code Item} / {@code '2x minecraft:gold_nugget'} —— 概率 1.0；</li>
 *   <li>{@code {item: 'minecraft:gold_nugget', chance: 0.25}} —— 显式概率（没装 KubeJS Create 也能写）；</li>
 *   <li>{@code {output: 'minecraft:gold_nugget', chance: 0.25}} —— 同上，{@code output} 是别名。</li>
 * </ul>
 *
 * <p>本文件只在装了 KubeJS 时才会被加载（{@code kubejs.plugins.txt} → KubeJS 反射实例化
 * {@link HandMadeKubeJS}），因此可以放心 import KubeJS 的类。</p>
 */
public final class HandMadeProcessingOutputComponent implements RecipeComponent<ProcessingOutput> {

    /** 组件 id；在 {@code recipe_schema} 里以这个字符串名引用。 */
    public static final String COMPONENT_TYPE = CreateHandMade.MODID + ":processing_output";

    /** 无状态，直接单例。 */
    public static final HandMadeProcessingOutputComponent INSTANCE = new HandMadeProcessingOutputComponent();

    private static final String CHANCE_FIELD = "chance";
    private static final String OUTPUT_FIELD = "output";

    private HandMadeProcessingOutputComponent() {}

    @Override
    public String componentType() {
        return COMPONENT_TYPE;
    }

    /** 产物：参与 {@code event.replaceOutput(...)} 之类的批量替换。 */
    @Override
    public ComponentRole role() {
        return ComponentRole.OUTPUT;
    }

    @Override
    public Class<?> componentClass() {
        return ProcessingOutput.class;
    }

    @Override
    public JsonElement write(RecipeJS recipe, ProcessingOutput value) {
        return isEmpty(value) ? ProcessingOutput.EMPTY.serialize() : value.serialize();
    }

    @Override
    public ProcessingOutput read(RecipeJS recipe, Object from) {
        Object value = unwrap(from);

        if (value == null) {
            return ProcessingOutput.EMPTY;
        }

        if (value instanceof ProcessingOutput output) {
            return output;
        }

        if (value instanceof ItemStack stack) {
            return stack.isEmpty() ? ProcessingOutput.EMPTY : new ProcessingOutput(stack, 1F);
        }

        // KubeJS Create 的 CreateItem.of('...', 0.25) 就是这个类型 —— 概率在 chance 字段里，
        // 直接交给 ItemStackJS 会把它抹掉，所以必须在这里先接住。
        if (value instanceof OutputItem outputItem) {
            if (outputItem.item.isEmpty()) {
                return ProcessingOutput.EMPTY;
            }

            float chance = outputItem.hasChance()
                    ? (float) Mth.clamp(outputItem.getChance(), 1.0E-4, 1.0)
                    : 1F;
            return new ProcessingOutput(outputItem.item, chance);
        }

        if (value instanceof ItemLike item) {
            ItemStack stack = new ItemStack(item);
            return stack.isEmpty() ? ProcessingOutput.EMPTY : new ProcessingOutput(stack, 1F);
        }

        if (value instanceof JsonObject json) {
            if (json.has(CHANCE_FIELD)) {
                return withChance(ItemStackJS.of(json.has(OUTPUT_FIELD) ? json.get(OUTPUT_FIELD) : json),
                        json.get(CHANCE_FIELD));
            }

            return ProcessingOutput.deserialize(json);
        }

        if (value instanceof Map<?, ?> map && map.containsKey(CHANCE_FIELD)) {
            return withChance(ItemStackJS.of(map.containsKey(OUTPUT_FIELD) ? map.get(OUTPUT_FIELD) : map),
                    map.get(CHANCE_FIELD));
        }

        if (value instanceof JsonElement json && json.isJsonPrimitive()) {
            // 单个字符串（'2x minecraft:gold_nugget'）—— 当成普通物品、概率 1.0
            return plain(ItemStackJS.of(json.getAsString()));
        }

        return plain(ItemStackJS.of(value));
    }

    /**
     * 只要"确实带着概率"就把优先级抢过来，避免 either / 物品组件把
     * {@code {item:..., chance:...}} 当成普通物品解析、然后静默丢掉概率。
     */
    @Override
    public boolean hasPriority(RecipeJS recipe, Object from) {
        Object value = unwrap(from);

        return value instanceof ProcessingOutput
                || value instanceof OutputItem outputItem && outputItem.hasChance()
                || value instanceof JsonObject json && json.has(CHANCE_FIELD)
                || value instanceof Map<?, ?> map && map.containsKey(CHANCE_FIELD);
    }

    @Override
    public boolean isOutput(RecipeJS recipe, ProcessingOutput value, ReplacementMatch match) {
        return match instanceof ItemMatch itemMatch && !isEmpty(value) && itemMatch.contains(value.getStack());
    }

    /**
     * 批量替换（如 {@code event.replaceOutput(...)}）时<b>保留原概率</b> —— 否则一次替换就会把
     * {@code chance: 0.25} 悄悄变成 1.0。
     */
    @Override
    public ProcessingOutput replaceOutput(RecipeJS recipe, ProcessingOutput original, ReplacementMatch match,
                                         OutputReplacement with) {
        if (!isOutput(recipe, original, match)) {
            return original;
        }

        Object replaced = with.replaceOutput(recipe, match, OutputReplacement.of(original.getStack()));
        ItemStack stack = replaced instanceof OutputItem outputItem
                ? outputItem.item
                : ItemStackJS.of(unwrap(replaced));

        if (stack.isEmpty()) {
            return original;
        }

        // 同一个物品、同样数量 —— 视为没变，避免给配方打上"已修改"标记
        if (ItemStack.isSameItemSameTags(stack, original.getStack())
                && stack.getCount() == original.getStack().getCount()) {
            return original;
        }

        return new ProcessingOutput(stack, original.getChance());
    }

    @Override
    public String checkEmpty(RecipeKey<ProcessingOutput> key, ProcessingOutput value) {
        return isEmpty(value) ? "Output '" + key.name + "' can't be empty!" : "";
    }

    @Override
    public String toString() {
        return componentType();
    }

    /** 普通物品 → 产物，概率 1.0。 */
    private static ProcessingOutput plain(ItemStack stack) {
        return stack == null || stack.isEmpty() ? ProcessingOutput.EMPTY : new ProcessingOutput(stack, 1F);
    }

    /** 物品 + 概率 → 产物；概率越界（{@code <= 0}）当场说清楚，而不是留给 Create 抛晦涩错误。 */
    private static ProcessingOutput withChance(@Nullable ItemStack stack, @Nullable Object rawChance) {
        if (stack == null || stack.isEmpty()) {
            return ProcessingOutput.EMPTY;
        }

        double parsed = Mth.clamp(UtilsJS.parseDouble(rawChance, 1.0), 0.0, 1.0);

        if (parsed <= 0.0) {
            throw new IllegalArgumentException("Create's processing output chance must be greater than 0 (got "
                    + rawChance + "); omit the output entirely instead");
        }

        return new ProcessingOutput(stack, (float) parsed);
    }

    private static boolean isEmpty(@Nullable ProcessingOutput value) {
        return value == null || value == ProcessingOutput.EMPTY || value.getStack().isEmpty();
    }

    /** Rhino 传进来的值可能还包着一层 {@link Wrapper}，先剥掉再判断类型。 */
    private static Object unwrap(@Nullable Object from) {
        while (from instanceof Wrapper wrapper) {
            from = wrapper.unwrap();
        }

        return from;
    }


}