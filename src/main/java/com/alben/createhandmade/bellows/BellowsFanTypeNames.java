package com.alben.createhandmade.bellows;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * 风箱步骤「鼓风类型」的语言键探测。
 *
 * <p>鼓风类型不是本模组的东西：Create 内置四个（{@code blasting} / {@code smoking} /
 * {@code haunting} / {@code splashing}），第三方模组还会注册自己的（{@code coloring_red}、
 * {@code ending} …）。所以步骤描述里的名字不能写死翻译 —— 要按各家习惯去猜键名：</p>
 *
 * <ol>
 *   <li>{@code <ns>.recipe.fan_<path>} —— Create: Dragons Plus、Create: More Catalysts 等新式写法；</li>
 *   <li>{@code recipe.<ns>.fan_<path>} —— Create Fly 26.x 的写法；</li>
 *   <li>{@code create.recipe.fan_<path>} —— Create 1.21 的写法（命名空间固定 {@code create}）。</li>
 * </ol>
 *
 * <p>路径还会试三种形态：原样（{@code blasting}）→ {@code splashing} 的 Create Fly 别名
 * {@code washing} → 去掉最后一段（{@code coloring_red} → {@code coloring}）。
 * 全都查不到就返回 {@code null}，调用方退回字面 id。</p>
 *
 * <p><b>客户端专用</b>：只应在 JEI / 工具 tooltip 这类屏幕代码里调用。</p>
 */
public final class BellowsFanTypeNames {

    private BellowsFanTypeNames() {
    }

    /** 探测本客户端能显示的类型名；查不到返回 {@code null}。 */
    @Nullable
    public static String findKey(@Nullable Identifier typeId) {
        if (typeId == null) {
            return null;
        }
        String namespace = typeId.getNamespace();
        for (String path : candidatePaths(typeId.getPath())) {
            String k1 = namespace + ".recipe.fan_" + path;
            if (has(k1)) {
                return k1;
            }
            String k2 = "recipe." + namespace + ".fan_" + path;
            if (has(k2)) {
                return k2;
            }
            String k3 = "create.recipe.fan_" + path;
            if (has(k3)) {
                return k3;
            }
        }
        return null;
    }

    /** 直接拿 {@link Component}；查不到时用字面 id，{@code null} 用 "?"。 */
    public static Component displayName(@Nullable Identifier typeId) {
        if (typeId == null) {
            return Component.literal("?");
        }
        String key = findKey(typeId);
        return key != null
                ? Component.translatable(key)
                : Component.literal(typeId.getNamespace() + ":" + typeId.getPath());
    }

    private static boolean has(String key) {
        // 26.2 removed I18n.exists; Language.has is the equivalent check.
        return Language.getInstance().has(key);
    }

    private static String[] candidatePaths(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        String alias = "splashing".equals(lower) ? "washing" : lower;
        String trimmed = lower;
        int cut = lower.lastIndexOf('_');
        if (cut > 0) {
            trimmed = lower.substring(0, cut);
        }
        if (trimmed.equals(lower) && alias.equals(lower)) {
            return new String[]{lower};
        }
        return trimmed.equals(lower) || trimmed.equals(alias)
                ? new String[]{lower, alias}
                : new String[]{lower, alias, trimmed};
    }
}
