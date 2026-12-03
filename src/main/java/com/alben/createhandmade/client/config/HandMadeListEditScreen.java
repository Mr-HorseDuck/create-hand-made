package com.alben.createhandmade.client.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.createmod.catnip.config.ui.ConfigHelper;
import net.createmod.catnip.config.ui.ConfigScreen;
import net.createmod.catnip.config.ui.ConfigScreenList;
import net.createmod.catnip.config.ui.ConfigTextField;
import net.createmod.catnip.gui.UIRenderHelper;
import net.createmod.catnip.gui.element.DelegatedStencilElement;
import net.createmod.catnip.gui.element.TextStencilElement;
import net.createmod.catnip.gui.widget.BoxWidget;
import net.createmod.ponder.enums.PonderGuiTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 列表型配置的逐行编辑器（Create 风格），由 {@link HandMadeListEntry} 打开。
 *
 * <p>每行一个输入框 + 删除按钮，底部是「新增一行 / 完成 / 取消 / 恢复默认」。点「完成」时把内容
 * 写进 {@link ConfigHelper#changes}（与标量走同一条路），真正落盘/发给服务端发生在父界面的保存按钮。</p>
 *
 * <p>做成独立界面而不是塞一行文本，是因为 {@code bellows_type_overrides} 默认就有 5 条规则，
 * 单行输入框（catnip 的数字/字符串框只有 40~200 像素宽）根本看不清内容。</p>
 */
public class HandMadeListEditScreen extends ConfigScreen {

    private static final int ROW_HEIGHT = 22;

    private static final String TITLE = "create_hand_made.configuration.list_editor.title";
    private static final String HINT = "create_hand_made.configuration.list_editor.hint_row";
    private static final String ADD = "create_hand_made.configuration.list_editor.add";
    private static final String DONE = "create_hand_made.configuration.list_editor.done";
    private static final String CANCEL = "create_hand_made.configuration.list_editor.cancel";
    private static final String RESET = "create_hand_made.configuration.list_editor.reset";
    private static final String REMOVE = "create_hand_made.configuration.list_editor.remove";
    private static final String ROW_HINT = "item_id=fan_type   |   item_id=none";

    private final Screen parentScreen;
    private final Component display;
    private final String path;
    private final ModConfigSpec.ConfigValue<List<? extends String>> value;
    private final ModConfigSpec.ValueSpec valueSpec;
    private final List<String> working = new ArrayList<>();

    private ConfigScreenList list;

    public HandMadeListEditScreen(Screen parentScreen, Component display, String path,
                                  ModConfigSpec.ConfigValue<List<? extends String>> value,
                                  ModConfigSpec.ValueSpec valueSpec) {
        super(parentScreen);
        this.parentScreen = parentScreen;
        this.display = display;
        this.path = path;
        this.value = value;
        this.valueSpec = valueSpec;

        // 未保存的改动优先（父界面上可能已经改过但还没点保存）
        List<? extends String> pending = ConfigHelper.getValue(path, value);
        if (pending != null)
            working.addAll(pending);
    }

    @Override
    protected void init() {
        super.init();

        int listWidth = Math.min(width - 60, 360);
        list = new ConfigScreenList(minecraft, listWidth, height - 92, 46, ROW_HEIGHT);
        list.setX(width / 2 - list.getWidth() / 2);
        addRenderableWidget(list);
        rebuildRows();

        int buttonY = height - 30;
        int buttonWidth = Math.max(58, Math.min(96, (width - 60) / 4));
        int gap = 6;
        int total = buttonWidth * 4 + gap * 3;
        int x = Math.max(4, width / 2 - total / 2);

        addRenderableWidget(textButton(x, buttonY, buttonWidth, ADD, this::addRow));
        x += buttonWidth + gap;
        addRenderableWidget(textButton(x, buttonY, buttonWidth, DONE, this::commit));
        x += buttonWidth + gap;
        addRenderableWidget(textButton(x, buttonY, buttonWidth, CANCEL, this::cancel));
        x += buttonWidth + gap;
        addRenderableWidget(textButton(x, buttonY, buttonWidth, RESET, this::resetToDefault));
    }

    private void rebuildRows() {
        list.children().clear();
        for (int i = 0; i < working.size(); i++)
            list.children().add(new RuleRow(i));
    }

    private void addRow() {
        working.add("");
        rebuildRows();
        list.setScrollAmount(list.getMaxScroll());
    }

    private void commit() {
        List<String> cleaned = new ArrayList<>();
        for (String row : working) {
            String trimmed = row == null ? "" : row.trim();
            if (!trimmed.isEmpty())
                cleaned.add(trimmed);
        }
        ConfigHelper.setValue(path, value, List.copyOf(cleaned), null);
        minecraft.setScreen(parentScreen);
    }

    private void cancel() {
        minecraft.setScreen(parentScreen);
    }

    @SuppressWarnings("unchecked")
    private void resetToDefault() {
        List<? extends String> defaults = (List<? extends String>) valueSpec.getDefault();
        working.clear();
        if (defaults != null)
            working.addAll(defaults);
        rebuildRows();
    }

    private BoxWidget textButton(int x, int y, int widgetWidth, String langKey, Runnable action) {
        BoxWidget widget = new BoxWidget(x, y, widgetWidth, 18);
        TextStencilElement text = new TextStencilElement(Minecraft.getInstance().font,
                Component.translatable(langKey)).centered(true, true);
        widget.showingElement(text);
        text.withElementRenderer(BoxWidget.gradientFactory.apply(widget));
        widget.withCallback(action);
        return widget;
    }

    @Override
    protected void renderWindow(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        graphics.drawCenteredString(minecraft.font, Component.translatable(TITLE, display),
                width / 2, 18, UIRenderHelper.COLOR_TEXT.getFirst().getRGB());
        graphics.drawCenteredString(minecraft.font, Component.translatable(HINT),
                width / 2, height - 48, UIRenderHelper.COLOR_TEXT_DARKER.getFirst().getRGB());
    }

    @Override
    public void onClose() {
        cancel();
    }

    @Override
    public GuiEventListener getFocused() {
        if (ConfigScreenList.currentText != null)
            return ConfigScreenList.currentText;

        return super.getFocused();
    }

    /** 一行：行号 + 输入框 + 上移/下移 + 删除。 */
    private class RuleRow extends ConfigScreenList.Entry {

        private final int index;
        private final ConfigTextField field;
        private final BoxWidget up;
        private final BoxWidget down;
        private final BoxWidget remove;

        RuleRow(int index) {
            this.index = index;

            field = new ConfigTextField(Minecraft.getInstance().font, 0, 0, 200, ROW_HEIGHT - 6);
            field.setMaxLength(300);
            field.setValue(working.get(index));
            field.setHint(ROW_HINT);
            // setValue 会把光标放到末尾，导致长规则只看到尾巴；挪回开头，从物品 id 开始读
            field.moveCursorToStart(false);
            field.setResponder(text -> {
                if (index < working.size())
                    working.set(index, text);
                field.setTextColor(isPlausible(text)
                        ? UIRenderHelper.COLOR_TEXT.getFirst().getRGB()
                        : 0xFFFF5555);
            });

            // 顺序有意义（同一物品/类型以第一条为准），所以要能上下挪
            up = smallButton("↑", 0);
            up.active = index > 0;
            up.withCallback(() -> move(-1));
            down = smallButton("↓", 0);
            down.active = index < working.size() - 1;
            down.withCallback(() -> move(1));

            remove = new BoxWidget(0, 0, 18, 18).withPadding(2, 2)
                    .showingElement(PonderGuiTextures.ICON_DISABLE.asStencil());
            remove.modifyElement(element -> ((DelegatedStencilElement) element)
                    .withElementRenderer(BoxWidget.gradientFactory.apply(remove)));
            remove.withCallback(() -> {
                if (index < working.size()) {
                    working.remove(index);
                    rebuildRows();
                }
            });
            remove.getToolTip().add(Component.translatable(REMOVE));

            listeners.add(field);
            listeners.add(up);
            listeners.add(down);
            listeners.add(remove);
        }

        private BoxWidget smallButton(String glyph, int unused) {
            BoxWidget widget = new BoxWidget(0, 0, 16, 18);
            TextStencilElement text = new TextStencilElement(Minecraft.getInstance().font, glyph)
                    .centered(true, true);
            widget.showingElement(text);
            text.withElementRenderer(BoxWidget.gradientFactory.apply(widget));
            return widget;
        }

        private void move(int delta) {
            int target = index + delta;
            if (target < 0 || target >= working.size())
                return;
            Collections.swap(working, index, target);
            rebuildRows();
        }

        /** 只做「看起来像不像一条规则」的提示，真正的校验在配置加载器与服务端。 */
        private boolean isPlausible(String text) {
            if (text == null || text.isBlank())
                return true;
            int eq = text.indexOf('=');
            return eq > 0 && eq < text.length() - 1;
        }

        @Override
        public void tick() {
            super.tick();
            up.tick();
            down.tick();
            remove.tick();
        }

        @Override
        public void render(GuiGraphics graphics, int index, int y, int x, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float partialTicks) {
            graphics.drawString(Minecraft.getInstance().font, String.valueOf(this.index + 1),
                    x + 2, y + height / 2 - 4, UIRenderHelper.COLOR_TEXT_DARKER.getFirst().getRGB(), false);

            int buttonsRight = 58;
            field.setX(x + 24);
            field.setY(y + 3);
            field.setWidth(Math.max(40, width - 24 - buttonsRight - 4));
            field.setHeight(height - 6);
            field.render(graphics, mouseX, mouseY, partialTicks);

            int bx = x + width - buttonsRight + 2;
            up.setX(bx);
            up.setY(y + 3);
            up.setHeight(height - 6);
            up.render(graphics, mouseX, mouseY, partialTicks);

            down.setX(bx + 16);
            down.setY(y + 3);
            down.setHeight(height - 6);
            down.render(graphics, mouseX, mouseY, partialTicks);

            remove.setX(bx + 34);
            remove.setY(y + 2);
            remove.setHeight(height - 4);
            remove.render(graphics, mouseX, mouseY, partialTicks);
        }

        @Override
        public Component getNarration() {
            return CommonComponents.EMPTY;
        }
    }
}
