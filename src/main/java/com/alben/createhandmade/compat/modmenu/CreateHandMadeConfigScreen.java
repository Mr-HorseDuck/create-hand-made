package com.alben.createhandmade.compat.modmenu;

import com.alben.createhandmade.ServerConfig;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Mod Menu 里点「配置」打开的原生界面：直接编辑 {@link ServerConfig} 的全部配置项。
 *
 * <p>为什么不用 Cloth Config 一类的库：本模组的配置只有 18 个扁平数值项，
 * 自己的 {@link ServerConfig} 已经是唯一真相源（含夹紧、序列化、网络同步），
 * 引一个第三方配置库只会多一层需要跟着 MC 版本追的依赖。</p>
 *
 * <p>为什么用「翻页」而不是滚动列表：26.x 的列表基类（{@code ContainerObjectSelectionList}
 * 及其 Entry）在这条线上改过渲染管线，而 {@code Button} / {@code StringWidget} 的
 * 行为完全稳定。整屏只用这两类控件，等于零渲染 API 耦合——26.1.2 与 26.2 共用一份代码。</p>
 *
 * <p>数值项的步进量按各自区间取 1/50，避免「范围 0~1200 却只能 +1」这种反人类手感。</p>
 */
public final class CreateHandMadeConfigScreen extends Screen {

    private static final int ROW_HEIGHT = 20;
    private static final int ROW_SPACING = 2;
    private static final int LABEL_WIDTH = 214;
    private static final int STEP_WIDTH = 20;
    private static final int DONE_WIDTH = 120;

    /** 每步进量 = 区间 / 该值（配合 min/max 使用）。 */
    private static final double STEPS_PER_RANGE = 50.0D;

    private final Screen parent;

    /** 值变化后需要重设文案的控件；每次 {@link #rebuild()} 重建。 */
    private final List<Runnable> refreshers = new ArrayList<>();

    private HeaderAndFooterLayout layout;
    private int page;

    public CreateHandMadeConfigScreen(Screen parent) {
        super(Component.translatable("create_hand_made.configuration.title"));
        this.parent = parent;
    }

    // ===================== 生命周期 =====================

    @Override
    protected void init() {
        rebuild();
    }

    /**
     * 26.x 的 {@code Screen.init(int,int)} 只在首次初始化时调用 {@link #init()}，
     * 之后的分辨率变化只调这里——所以布局必须保住引用、能重新 arrange。
     */
    @Override
    protected void repositionElements() {
        if (layout != null) {
            layout.arrangeElements();
        }
    }

    @Override
    public void onClose() {
        ServerConfig.INSTANCE.save();
        if (minecraft != null) {
            // 26.2 删掉了 Minecraft#setScreen，改叫 setScreenAndShow（内部 = Gui#setScreen + renderFrame(false)）。
            // 这个方法在 26.1.2 上也在，所以两条线用同一份代码（差一个方法名就得维护两版，不值）。
            minecraft.setScreenAndShow(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ===================== 构建 =====================

    private void rebuild() {
        clearWidgets();
        refreshers.clear();

        List<ServerConfig.Value<?>> values = ServerConfig.allValues();
        int perPage = Math.max(3, (height - 120) / (ROW_HEIGHT + ROW_SPACING));
        int pages = Math.max(1, (values.size() + perPage - 1) / perPage);
        if (page >= pages) {
            page = pages - 1;
        }

        layout = new HeaderAndFooterLayout(this);
        layout.addTitleHeader(title, font);

        LinearLayout contents = LinearLayout.vertical().spacing(ROW_SPACING);
        contents.addChild(new StringWidget(
                Component.translatable("create_hand_made.configuration.tools.tooltip"), font));

        int from = page * perPage;
        int to = Math.min(values.size(), from + perPage);
        for (int i = from; i < to; i++) {
            contents.addChild(buildRow(values.get(i)));
        }
        layout.addToContents(contents);

        layout.addToFooter(buildFooter(pages));

        layout.visitWidgets(this::addRenderableWidget);
        layout.arrangeElements();
    }

    private LinearLayout buildFooter(int pages) {
        LinearLayout footer = LinearLayout.horizontal().spacing(4);

        Button previous = Button.builder(Component.literal("<"), button -> {
            if (page > 0) {
                page--;
                rebuild();
            }
        }).width(STEP_WIDTH).build();
        previous.active = page > 0;

        Button next = Button.builder(Component.literal(">"), button -> {
            if (page < pages - 1) {
                page++;
                rebuild();
            }
        }).width(STEP_WIDTH).build();
        next.active = page < pages - 1;

        footer.addChild(previous);
        footer.addChild(new StringWidget(Component.literal((page + 1) + " / " + pages), font));
        footer.addChild(next);
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(DONE_WIDTH).build());
        return footer;
    }

    private LinearLayout buildRow(ServerConfig.Value<?> value) {
        LinearLayout row = LinearLayout.horizontal().spacing(2);

        if (value instanceof ServerConfig.BoolValue boolValue) {
            Button toggle = Button.builder(labelFor(value), button -> {
                boolValue.set(!boolValue.get());
                refresh();
            }).width(LABEL_WIDTH + 2 * STEP_WIDTH + 4).build();
            refreshers.add(() -> toggle.setMessage(labelFor(value)));
            row.addChild(toggle);
            return row;
        }

        StringWidget label = new StringWidget(LABEL_WIDTH, ROW_HEIGHT, labelFor(value), font);
        refreshers.add(() -> label.setMessage(labelFor(value)));

        row.addChild(Button.builder(Component.literal("-"), button -> step(value, -1)).width(STEP_WIDTH).build());
        row.addChild(label);
        row.addChild(Button.builder(Component.literal("+"), button -> step(value, +1)).width(STEP_WIDTH).build());
        return row;
    }

    private void refresh() {
        for (Runnable refresher : refreshers) {
            refresher.run();
        }
    }

    // ===================== 值操作 =====================

    private void step(ServerConfig.Value<?> value, int direction) {
        if (value instanceof ServerConfig.IntValue intValue) {
            int range = Math.abs(intValue.max() - intValue.min());
            int delta = Math.max(1, (int) Math.round(range / STEPS_PER_RANGE));
            intValue.set(intValue.get() + direction * delta);
        } else if (value instanceof ServerConfig.DoubleValue doubleValue) {
            double range = Math.abs(doubleValue.max() - doubleValue.min());
            double delta = range / STEPS_PER_RANGE;
            // 保留三位小数：0.05 的倍数不会因为浮点误差显示成 0.30000000000000004
            double next = Math.round((doubleValue.getD() + direction * delta) * 1000.0D) / 1000.0D;
            doubleValue.set(next);
        }
        refresh();
    }

    private static Component labelFor(ServerConfig.Value<?> value) {
        Component name = Component.translatable("create_hand_made.configuration." + value.getPath());
        return name.copy().append(": ").append(valueFor(value));
    }

    private static Component valueFor(ServerConfig.Value<?> value) {
        if (value instanceof ServerConfig.BoolValue boolValue) {
            return Component.translatable(boolValue.get()
                    ? "create_hand_made.configuration.value.on"
                    : "create_hand_made.configuration.value.off");
        }
        if (value instanceof ServerConfig.DoubleValue doubleValue) {
            return Component.literal(String.format(Locale.ROOT, "%.3f", doubleValue.getD()));
        }
        return Component.literal(String.valueOf(value.get()));
    }
}
