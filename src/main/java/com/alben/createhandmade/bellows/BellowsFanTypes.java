package com.alben.createhandmade.bellows;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.zurrtum.create.api.registry.CreateRegistries;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * 鼓风类型 id 的常量与编解码（T11 批次 1：{@code fan_type} 由 4 值枚举改成类型 id）。
 *
 * <p><b>为什么不再用枚举：</b>0.6.3 起风箱吃的不只是 Create 自带的四种鼓风 ——
 * 第三方模组（Create: Dragons Plus / DnD / CMC 等）往
 * {@code CreateRegistries.FAN_PROCESSING_TYPE} 里注册的类型也要能写进
 * {@code bellows_recipe} 的 {@code fan_type}。枚举封不住这层扩展，所以一律用
 * {@link Identifier}。</p>
 *
 * <p><b>向后兼容：</b>0.6.2 及更早的数据包写的是裸名（{@code "blasting"}），
 * 解析时补上 {@code create:} 命名空间；完整 id（{@code "create:blasting"}、
 * {@code "dndesires:fan_freezing"}）原样接受。</p>
 */
public final class BellowsFanTypes {

    /** Create 的命名空间（四种内置鼓风都在这里）。 */
    public static final String CREATE_NAMESPACE = "create";

    public static final Identifier BLASTING = createId("blasting");
    public static final Identifier SMOKING = createId("smoking");
    public static final Identifier HAUNTING = createId("haunting");
    public static final Identifier SPLASHING = createId("splashing");

    /** 四种内置鼓风，顺序即「默认优先级顺序」（与 Create 自己的一致）。 */
    public static final List<Identifier> BUILT_IN = List.of(BLASTING, SMOKING, HAUNTING, SPLASHING);

    /** 旧数据包里的裸名 → 内置类型 id。 */
    private static final Map<String, Identifier> LEGACY_NAMES = Map.of(
            "blasting", BLASTING,
            "smoking", SMOKING,
            "haunting", HAUNTING,
            "splashing", SPLASHING);

    /**
     * {@code fan_type} 的 JSON 码编解码。
     *
     * <p>只做「字符串 → id」这一步，不查注册表：配方对象的构造不该依赖注册表状态，
     * 「类型是否存在」由配方匹配 / 使用时的 {@code getValue} 决定（未知类型自然不生效）。</p>
     */
    public static final Codec<Identifier> CODEC = Codec.STRING.comapFlatMap(
            raw -> {
                Identifier id = tryParse(raw);
                return id == null
                        ? DataResult.error(() -> "Invalid 'fan_type': '" + raw
                                + "' is not a valid resource location (use 'namespace:path', e.g. 'create:blasting')")
                        : DataResult.success(id);
            },
            Identifier::toString);

    /** 网络同步用的流编解码（读写字符串，与 JSON 侧同一套补全规则）。 */
    public static final StreamCodec<ByteBuf, Identifier> STREAM_CODEC =
            ByteBufCodecs.STRING_UTF8.map(BellowsFanTypes::parseOrThrow, Identifier::toString);

    private BellowsFanTypes() {
    }

    public static Identifier createId(String path) {
        return Identifier.fromNamespaceAndPath(CREATE_NAMESPACE, path);
    }

    public static boolean isBuiltIn(@Nullable Identifier id) {
        return id != null && BUILT_IN.contains(id);
    }

    /**
     * 这个 id 是否真的注册到了 {@code create:fan_processing_type} 注册表。
     *
     * <p>数据包 / 第三方模组都可能写出「不存在的类型」，用它把这类条目挡在 JEI 之外，
     * 免得玩家点开一个什么都不做的配方。</p>
     */
    public static boolean isRegistered(@Nullable Identifier id) {
        return id != null && CreateRegistries.FAN_PROCESSING_TYPE.getValue(id) != null;
    }

    /**
     * 宽松解析：裸名（{@code "blasting"}）补 {@code create:} 命名空间，其余按标准 id 解析。
     *
     * @return 解析失败返回 {@code null}（不抛异常）
     */
    @Nullable
    public static Identifier tryParse(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return null;
        }
        Identifier legacy = LEGACY_NAMES.get(text);
        if (legacy != null) {
            return legacy;
        }
        Identifier id = Identifier.tryParse(text);
        if (id == null) {
            return null;
        }
        // Identifier#tryParse 会把裸名补成 minecraft:<name>；内置四种鼓风实际在 create: 下，
        // 所以 "minecraft:blasting" 这种「忘写命名空间」的写法也顺手纠正掉。
        if ("minecraft".equals(id.getNamespace())) {
            Identifier correct = LEGACY_NAMES.get(id.getPath());
            if (correct != null) {
                return correct;
            }
        }
        return id;
    }

    private static Identifier parseOrThrow(String raw) {
        Identifier id = tryParse(raw);
        if (id == null) {
            throw new io.netty.handler.codec.DecoderException("Invalid fan_type id: '" + raw + "'");
        }
        return id;
    }
}