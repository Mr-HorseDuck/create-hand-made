package com.alben.createhandmade.bellows;

import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * 把鼓风类型 id（{@code dndesires:sanding}）尽量换成<b>翻译好的名字</b>（"批量磨砂" / "Bulk Sanding"）。
 *
 * <h2>为什么不能直接查 API</h2>
 * <p>Create 的 {@code FanProcessingType} 接口<b>没有</b>「显示名 / 翻译键」这一项（只有
 * {@code canProcess} / {@code process} / {@code affectEntity} / {@code spawnProcessingParticles} /
 * {@code getPriority} / {@code parse}），所以类型 id 是唯一稳定的标识 —— 我们在 JEI 里显示的一直是它。</p>
 *
 * <p>不过各模组在给「批量加工」配方起名时形成了一套语言键习惯，可以拿来当"译名"用：</p>
 * <ul>
 *   <li><b>Create 本体 / 更多触媒</b>：{@code <ns>.recipe.fan_<type>}
 *       （{@code create.recipe.fan_washing} = "批量洗涤"、
 *       {@code create_more_catalysts.recipe.fan_sand_blow} = "批量扬砂"）；</li>
 *   <li><b>龙+</b>：{@code recipe.<ns>.fan_<type>}
 *       （{@code recipe.create_dragons_plus.fan_freezing} = "批量冷冻"）；</li>
 *   <li><b>梦想与欲望</b>：它把自己的类型写在 <b>create 命名空间</b>下
 *       （{@code create.recipe.fan_sanding} = "Bulk Sanding"）。</li>
 * </ul>
 *
 * <p>所以这里按「三段式」依次探测，全都命中不了就返回 {@code null}，由调用方退回原始 id ——
 * <b>绝不</b>硬编一张映射表（那样每加一个模组就得改代码）。</p>
 *
 * <h2>几个路径特例</h2>
 * <ul>
 *   <li>Create 的洗涤类型叫 {@code create:splashing}，但语言键是 {@code fan_washing}；</li>
 *   <li>龙+ 的染色类型是 {@code coloring_red} 这种「基础名 + 后缀」，语言键只有 {@code fan_coloring}，
 *       所以精确路径查不到时再去掉尾部一段重试（{@code coloring_red} → {@code coloring}）。</li>
 * </ul>
 *
 * <p>读的是 {@link Language}（客户端已合并"当前语言 + 英文兜底"，所以中文客户端里遇到没翻译的模组
 * 会显示英文名而不是裸 id）。专用服务器上它只有原版表，命中不了就回落 id ——
 * 反正那段文本只在客户端 tooltip / JEI 里渲染。</p>
 */
public final class BellowsFanTypeNames {

    /** 三种语言键命名习惯（ns, path → key）。顺序 = 优先级。 */
    private static final List<BiFunction<String, String, String>> KEY_FORMATS = List.of(
            // Create 本体 / 更多触媒：create.recipe.fan_washing
            (ns, path) -> ns + ".recipe.fan_" + path,
            // 龙+：recipe.create_dragons_plus.fan_freezing
            (ns, path) -> "recipe." + ns + ".fan_" + path,
            // 梦想与欲望：类型注册在 dndesires，但语言键挂在 create 命名空间下
            (ns, path) -> "create.recipe.fan_" + path);

    private BellowsFanTypeNames() {
    }

    /**
     * 找一个能用的语言键。
     *
     * @return 已存在的语言键；一个都没命中则 {@code null}
     */
    @Nullable
    public static String findKey(ResourceLocation typeId) {
        Language language = Language.getInstance();
        String namespace = typeId.getNamespace();

        for (String path : candidatePaths(typeId.getPath())) {
            for (BiFunction<String, String, String> format : KEY_FORMATS) {
                String key = format.apply(namespace, path);
                if (language.has(key)) {
                    return key;
                }
            }
        }

        return null;
    }

    /**
     * 路径的候选写法（按优先级）：
     * 原样 → 洗涤别名（{@code splashing} 的语言键是 {@code fan_washing}）→ 去掉尾部一段
     * （{@code coloring_red} → {@code coloring}）。
     */
    private static List<String> candidatePaths(String path) {
        List<String> out = new ArrayList<>(3);
        out.add(path);

        if (path.contains("splashing")) {
            String alias = path.replace("splashing", "washing");
            if (!alias.equals(path)) {
                out.add(alias);
            }
        }

        int cut = path.lastIndexOf('_');
        if (cut > 0) {
            String trimmed = path.substring(0, cut);
            if (!out.contains(trimmed)) {
                out.add(trimmed);
            }
        }

        return out;
    }
}