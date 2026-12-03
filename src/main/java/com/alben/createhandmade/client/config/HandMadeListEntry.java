package com.alben.createhandmade.client.config;

import java.util.ArrayList;
import java.util.List;

import net.createmod.catnip.config.ui.ConfigHelper;
import net.createmod.catnip.config.ui.ConfigScreenList;
import net.createmod.catnip.gui.ScreenOpener;
import net.createmod.catnip.gui.element.DelegatedStencilElement;
import net.createmod.catnip.gui.widget.BoxWidget;
import net.createmod.ponder.enums.PonderGuiTextures;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 列表型配置（当前只有 {@code bellows_type_overrides}）在 Create 风格界面里的一行。
 *
 * <p>catnip 的 entry 只有 bool / 枚举 / 数字 / 字符串四类，列表会被它退化成
 * {@code "Impl missing - ArrayList"} 一行。这里自己实现一行：标签 + 右侧「编辑」按钮，
 * 点开 {@link HandMadeListEditScreen} 逐行编辑；悬停提示里带配置注释与当前内容预览。</p>
 *
 * <p>改动先进 {@link ConfigHelper#changes}（和标量一样），点界面上的保存时才由
 * {@link HandMadeConfigScreen#saveChanges()} 走我们自己的包提交给服务端 —— catnip 自带的
 * {@code ServerboundConfigPacket} 承载不了 List。</p>
 */
public class HandMadeListEntry extends ConfigScreenList.LabeledEntry {

    /** 右侧编辑按钮的边长（与其它 icon 按钮一致）。 */
    private static final int BUTTON = 20;
    /** 悬停提示里最多预览几条现有规则。 */
    private static final int PREVIEW_ROWS = 6;

    private static final String HINT = "create_hand_made.configuration.list_editor.hint";
    private static final String MORE = "create_hand_made.configuration.list_editor.hint_more";

    private final Component display;
    private final String path;
    private final ModConfigSpec.ConfigValue<List<? extends String>> value;
    private final ModConfigSpec.ValueSpec valueSpec;
    private final BoxWidget editButton;

    @SuppressWarnings("unchecked")
    public HandMadeListEntry(Component display, String path, ModConfigSpec.ConfigValue<?> configValue,
                             ModConfigSpec.ValueSpec valueSpec) {
        super(display.getString(), path);
        this.display = display;
        this.path = path;
        this.value = (ModConfigSpec.ConfigValue<List<? extends String>>) configValue;
        this.valueSpec = valueSpec;
        this.label = HandMadeConfigScreen.stencil(display);

        buildTooltip(display, valueSpec, ConfigHelper.getValue(path, this.value));

        editButton = new BoxWidget(0, 0, BUTTON, BUTTON)
                .showingElement(PonderGuiTextures.ICON_CONFIG_OPEN.asStencil());
        editButton.modifyElement(element -> ((DelegatedStencilElement) element)
                .withElementRenderer(BoxWidget.gradientFactory.apply(editButton)));
        editButton.withCallback(this::openEditor);
        listeners.add(editButton);
    }

    private void buildTooltip(Component display, ModConfigSpec.ValueSpec valueSpec, List<? extends String> current) {
        labelTooltip.add(display.copy().withStyle(ChatFormatting.WHITE));

        String comment = valueSpec.getComment();
        if (comment != null && !comment.isEmpty()) {
            for (String line : comment.split("\n")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || line.startsWith("Range"))
                    continue;
                labelTooltip.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
            }
        }

        List<String> rules = nonBlank(current);
        labelTooltip.add(Component.translatable(HINT, rules.size()).withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < Math.min(rules.size(), PREVIEW_ROWS); i++)
            labelTooltip.add(Component.literal("• " + rules.get(i)).withStyle(ChatFormatting.DARK_GRAY));
        if (rules.size() > PREVIEW_ROWS)
            labelTooltip.add(Component.translatable(MORE, rules.size() - PREVIEW_ROWS)
                    .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static List<String> nonBlank(List<? extends String> source) {
        List<String> out = new ArrayList<>();
        if (source == null)
            return out;
        for (String element : source) {
            if (element != null && !element.trim().isEmpty())
                out.add(element.trim());
        }
        return out;
    }

    private void openEditor() {
        Minecraft mc = Minecraft.getInstance();
        ScreenOpener.open(new HandMadeListEditScreen(mc.screen, display, path, value, valueSpec));
    }

    @Override
    protected void setEditable(boolean editable) {
        editButton.active = editable;
        editButton.updateGradientFromState();
    }

    @Override
    public void tick() {
        super.tick();
        editButton.tick();
    }

    @Override
    public void render(GuiGraphics graphics, int index, int y, int x, int width, int height,
                       int mouseX, int mouseY, boolean hovered, float partialTicks) {
        super.render(graphics, index, y, x, width, height, mouseX, mouseY, hovered, partialTicks);

        editButton.setX(x + width - BUTTON - 4);
        editButton.setY(y + 1);
        editButton.setHeight(height - 2);
        editButton.render(graphics, mouseX, mouseY, partialTicks);
    }
}
