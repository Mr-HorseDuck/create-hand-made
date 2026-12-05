package com.alben.createhandmade.compat.modmenu;

import com.alben.createhandmade.ServerConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Mod Menu 里点「配置」打开的原生配置界面：直接编辑 {@link ServerConfig} 的全部配置项。
 *
 * <p>实现方式是**复用原版自己的选项界面**：继承 {@link OptionsSubScreen}，只填
 * {@link #addOptions()}，滚动列表、分组标题、每行「左侧标签 + 右侧控件」的排布、
 * 底部的「完成」按钮全部由原版 {@code OptionsList} / {@code HeaderAndFooterLayout} 提供。
 * 这样外观和行为与「视频设置」「控制」那一票界面完全一致，也自动拿到原版的
 * 滑块拖拽手感、循环按钮、旁白（narration）与 Esc / 尺寸变化的重新布局。</p>
 *
 * <p>每个配置项被包装成一个 {@link OptionInstance}：整数用 {@code IntRange}（原生滑块），
 * 浮点用 {@code UnitDouble.xmap}（原生滑块映射到自己的区间），布尔用
 * {@code OptionInstance.createBoolean}（ON / OFF 循环按钮）。值一改就写回
 * {@code ServerConfig}，点「完成」时落盘。</p>
 *
 * <p>为什么不用 Cloth Config 一类库：配置只有 18 个扁平数值项，{@code ServerConfig}
 * 已经是唯一真相源（含夹紧、序列化、{@code ServerConfigSyncPayload} 同步），
 * 引第三方配置库只会多一层要跟着 MC 版本追的依赖。</p>
 *
 * <p>两条版本线共用这一份代码：26.1.2 与 26.2 的 {@code OptionsSubScreen} /
 * {@code OptionsList} / {@code OptionInstance} 签名逐字一致（只有最后一参的类型名
 * 从 {@code java.util.function.Consumer} 换成了 {@code OptionInstance.ValueUpdateListener}，
 * 两者都是单抽象方法的函数式接口，所以传方法引用在两条线上都能编译）。</p>
 */
public final class CreateHandMadeConfigScreen extends OptionsSubScreen {

    private static final String KEY_PREFIX = "create_hand_made.configuration.";

    public CreateHandMadeConfigScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable(KEY_PREFIX + "title"));
    }

    @Override
    protected void addOptions() {
        String section = null;
        for (ServerConfig.Value<?> value : ServerConfig.allValues()) {
            String owner = sectionOf(value.getPath());
            if (!owner.equals(section)) {
                section = owner;
                list.addHeader(Component.translatable(KEY_PREFIX + "tools." + owner));
            }
            list.addBig(optionFor(value));
        }
    }

    @Override
    public void onClose() {
        ServerConfig.INSTANCE.save();
        super.onClose();
    }

    // ===================== 构造 OptionInstance =====================

    private static OptionInstance<?> optionFor(ServerConfig.Value<?> value) {
        String captionKey = KEY_PREFIX + value.getPath();
        Component description = Component.translatable(KEY_PREFIX + "tools." + sectionOf(value.getPath()) + ".tooltip");

        if (value instanceof ServerConfig.BoolValue boolValue) {
            return OptionInstance.createBoolean(
                    captionKey,
                    OptionInstance.cachedConstantTooltip(description),
                    boolValue.get(),
                    boolValue::set);
        }

        if (value instanceof ServerConfig.IntValue intValue) {
            return new OptionInstance<>(
                    captionKey,
                    OptionInstance.cachedConstantTooltip(description),
                    (caption, current) -> label(caption, String.valueOf(current)),
                    new OptionInstance.IntRange(intValue.min(), intValue.max()),
                    intValue.get(),
                    intValue::set);
        }

        ServerConfig.DoubleValue doubleValue = (ServerConfig.DoubleValue) value;
        double span = doubleValue.max() - doubleValue.min();
        return new OptionInstance<>(
                captionKey,
                OptionInstance.cachedConstantTooltip(description),
                (caption, current) -> label(caption, String.format(Locale.ROOT, "%.3f", current)),
                OptionInstance.UnitDouble.INSTANCE.xmap(
                        percent -> round3(doubleValue.min() + percent * span),
                        current -> (current - doubleValue.min()) / span),
                doubleValue.getD(),
                doubleValue::set);
    }

    /** 行文案：`标签: 值`（原版用同样的拼接方式，见 {@code CommonComponents#optionStatus}）。 */
    private static Component label(Component caption, String value) {
        return caption.copy().append(": ").append(value);
    }

    private static double round3(double value) {
        return Math.round(value * 1000.0D) / 1000.0D;
    }

    /**
     * 从配置路径取出所属工具名：{@code "tools.hand_saw.windup_ticks"} → {@code "hand_saw"}。
     * 分组标题与工具说明的翻译键都靠它拼出来。
     */
    private static String sectionOf(String path) {
        int first = path.indexOf('.');
        int second = path.indexOf('.', first + 1);
        if (first < 0) {
            return path;
        }
        return second < 0 ? path.substring(first + 1) : path.substring(first + 1, second);
    }
}
