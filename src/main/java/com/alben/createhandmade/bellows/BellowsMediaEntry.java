package com.alben.createhandmade.bellows;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Optional;

/**
 * 风箱介质数据文件（{@code data/<ns>/bellows_media/*.json}）。
 *
 * <p>{@code ingredients} / {@code fluids} / {@code catalysts} 里每项都是一个「选择器」字符串，
 * 与 26.1 的配方物品格式一致：</p>
 * <ul>
 *   <li>{@code "minecraft:lava_bucket"} —— 单个物品</li>
 *   <li>{@code "#c:buckets/lava"} —— 物品标签</li>
 * </ul>
 *
 * <p>刻意**不**直接用 {@code Ingredient.CODEC}：数据包重载走的是无注册表的
 * {@code JsonOps}，而 {@code Ingredient.CODEC} 内部的 {@code HolderSetCodec}
 * 需要 registry 才能把 id 解析成 {@code Holder}。这里先存原始字符串，
 * 真正匹配时再去 {@code BuiltInRegistries} 查，既避开该限制，也让标签在
 * 标签重载之后才被解析。</p>
 *
 * <p><b>v2 新增字段</b>（对应上游 0.6.3 的介质体系）：</p>
 * <ul>
 *   <li>{@code type} —— 鼓风类型 id（不再是枚举名，允许 {@code "dndesires:fan_freezing"}）；</li>
 *   <li>{@code fluids} —— 流体 id 列表：该流体本身是介质，它的桶物品也算介质；</li>
 *   <li>{@code catalysts} —— 一个<b>催化剂标签</b> id（不带 {@code #}），标签里的方块/物品/流体
 *       全部算这个类型的介质，语义与 Create 自己的 {@code fan_processing_catalysts/<type>} 一致；</li>
 *   <li>{@code priority} —— 同一类型被多个文件声明时取最大值，值越大越优先（见
 *       {@link BellowsMediaRegistry#priorityOf})。</li>
 * </ul>
 */
public record BellowsMediaEntry(Identifier processingTypeId,
                                List<String> ingredients,
                                List<String> fluids,
                                Optional<String> catalysts,
                                int priority) {

    public static final Codec<BellowsMediaEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("type").forGetter(BellowsMediaEntry::processingTypeId),
            Codec.STRING.listOf().optionalFieldOf("ingredients", List.of())
                    .forGetter(BellowsMediaEntry::ingredients),
            Codec.STRING.listOf().optionalFieldOf("fluids", List.of())
                    .forGetter(BellowsMediaEntry::fluids),
            Codec.STRING.optionalFieldOf("catalysts")
                    .forGetter(BellowsMediaEntry::catalysts),
            Codec.INT.optionalFieldOf("priority", 0)
                    .forGetter(BellowsMediaEntry::priority)
    ).apply(i, BellowsMediaEntry::new));

    /** 这个文件是否至少给了一条可用内容（只有一个 {@code type} 的空文件直接跳过）。 */
    public boolean isEmpty() {
        return ingredients.isEmpty() && fluids.isEmpty() && catalysts.isEmpty();
    }
}