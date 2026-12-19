package com.alben.createhandmade.client.config;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.electronwill.nightconfig.core.AbstractConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;

import com.alben.createhandmade.ClientConfig;
import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.network.UpdateServerConfigListPayload;

import net.createmod.catnip.config.ui.ConfigHelper;
import net.createmod.catnip.config.ui.ConfigScreen;
import net.createmod.catnip.config.ui.ConfigScreenList;
import net.createmod.catnip.config.ui.SubMenuConfigScreen;
import net.createmod.catnip.config.ui.entries.BooleanEntry;
import net.createmod.catnip.config.ui.entries.EnumEntry;
import net.createmod.catnip.config.ui.entries.NumberEntry;
import net.createmod.catnip.config.ui.entries.StringEntry;
import net.createmod.catnip.config.ui.entries.SubMenuEntry;
import net.createmod.catnip.gui.ScreenOpener;
import net.createmod.catnip.gui.UIRenderHelper;
import net.createmod.catnip.gui.element.DelegatedStencilElement;
import net.createmod.catnip.gui.element.TextStencilElement;
import net.createmod.catnip.gui.widget.BoxWidget;
import net.createmod.ponder.enums.PonderGuiTextures;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 本地化的「Create 风格」配置界面。
 *
 * <p>Create 的配置界面本体在 Ponder 内嵌的 catnip 里（{@code net.createmod.catnip.config.ui}）。
 * 它的 {@link SubMenuConfigScreen} 直接把配置键名经 {@code toHumanReadable()} 转成英文标签，
 * <b>完全不读语言文件</b>，所以我们原来的 {@code create_hand_made.configuration.*} 翻译在里面是废的。</p>
 *
 * <p>本类的做法：照常让父类 {@code super.init()} 把界面骨架（列表、保存/丢弃/重置按钮、搜索框、
 * 服务端锁图标）全部建好，然后把 {@code list} 里的 entry <b>整体换成本地化版本</b>。
 * 保存/重置/搜索/联机锁的行为全部原样继承，这里只覆盖「entry 怎么造」。</p>
 *
 * <h3>三个必须绕开的坑（改之前先看）</h3>
 * <ol>
 *   <li><b>不要从"只有一个子组"的层进入。</b>
 *       {@code SubMenuConfigScreen.init()} 有个自动下钻：当当前组只有 1 个子组时，它会
 *       {@code ScreenOpener.open(new SubMenuConfigScreen(...))} —— 那是<b>没本地化</b>的原版类。
 *       所以本类的入口是一个自建的「配置类型」根页（通用 / 服务端），而不是直接落到某个 toml 组。</li>
 *   <li><b>{@link ConfigScreen#modID} 必须自己赋值。</b>
 *       它只在 {@code BaseConfigScreen.init()} 和 {@code SubMenuConfigScreen.find()} 里被写；
 *       而 SERVER 配置保存时 {@code saveChanges()} 要用它构造 {@code ServerboundConfigPacket}，
 *       为 null 会在联机保存时 NPE。见 {@link #create(Screen)}。</li>
 *   <li><b>列表类型（{@code List<String>}）必须自己接管保存。</b>
 *       继承来的 {@code saveChanges()} 对 SERVER 类型的每个改动都会发
 *       {@code ServerboundConfigPacket}，而它的 {@code serialize()} 只认
 *       Boolean/Enum/Integer/Float/Double，遇到 List 直接抛异常并<b>中断整轮保存</b>
 *       （其余改动也不会落盘）。所以：列表项用 {@link HandMadeListEntry} 编辑，
 *       保存时先由 {@link #flushListChanges()} 把它们从 {@code ConfigHelper.changes} 里摘出来
 *       单独处理（本地写盘 + 联机时发 {@code UpdateServerConfigListPayload}），再调父类处理标量。</li>
 * </ol>
 *
 * <h3>其他约束</h3>
 * <ul>
 *   <li>标签取自 {@code create_hand_made.configuration.<配置路径>}；查不到时退化成<b>末段</b>键
 *       （{@code enable_tree_felling}、{@code bellows_type_overrides} 这两个历史键就是这么写的），
 *       再查不到才退回 catnip 的英文自动转换。</li>
 *   <li>搜索框由 catnip 实现，只匹配 entry 内部的英文键名，不匹配中文标签（可接受）。</li>
 *   <li>{@code super.init()} 在每次窗口 resize 时也会重跑，本类的重建逻辑同样会重跑；
 *       未保存的改动存在 {@code ConfigHelper.changes}（按路径字符串索引），不会因重建丢失。</li>
 * </ul>
 */
public class HandMadeConfigScreen extends SubMenuConfigScreen {

    /** 语言键前缀；配置路径直接拼在后面。 */
    private static final String LANG_PREFIX = CreateHandMade.MODID + ".configuration.";
    /** 「切换到原版界面」按钮的语言键（两行：标题 + 灰字说明）。 */
    private static final String SWITCH_TO_VANILLA = LANG_PREFIX + "screen_switch_to_vanilla";
    private static final String SWITCH_TO_VANILLA_HINT = LANG_PREFIX + "screen_switch_to_vanilla_hint";

    /** 当前展示的这一层在配置树里的路径，如 {@code tools} / {@code tools.hand_saw}。 */
    private final String pathPrefix;

    /** 本屏绑定的是哪个配置类型；保存时 SERVER 才会给服务端发包（catnip 里按 type 判断）。 */
    private final ModConfig.Type configType;

    private HandMadeConfigScreen(Screen parent, String pathPrefix, ModConfigSpec spec, UnmodifiableConfig group,
                                 ModConfig.Type type) {
        super(parent, labelComponent(pathPrefix).getString(), type, spec, group);
        this.pathPrefix = pathPrefix;
        this.configType = type;
    }

    /**
     * 界面入口：从配置根开始（{@code [tools]} / {@code [guidebook]} / {@code [batch_crafting]} /
     * {@code [debug]} / {@code [api]} / {@code [compat]} 都在这一层）。
     *
     * <p>根组有 6 个顶层项，不会触发 catnip 的"只有一个子组就自动下钻"逻辑（下钻会打开未本地化的
     * {@code SubMenuConfigScreen}），所以直接落在根是安全的。</p>
     *
     * <p>顺手补上 catnip 只在 {@code BaseConfigScreen} 里做的两件事之一：
     * 设置 {@link ConfigScreen#modID}（SERVER 配置保存要用）。</p>
     */
    public static Screen create(Screen parent) {
        ConfigScreen.modID = CreateHandMade.MODID;
        return new HandMadeConfigScreen(parent, "", ServerConfig.SPEC, ServerConfig.SPEC.getValues(),
                ModConfig.Type.SERVER);
    }

    @Override
    protected void init() {
        super.init();

        List<ConfigScreenList.Entry> rebuilt = new ArrayList<>();
        for (UnmodifiableConfig.Entry entry : configGroup.entrySet()) {
            String key = entry.getKey();
            String childPath = pathPrefix.isEmpty() ? key : pathPrefix + "." + key;
            Object value = entry.getValue();

            if (value instanceof AbstractConfig sub) {
                rebuilt.add(new LocSubMenuEntry(this, childPath, spec, sub, configType));
            } else if (value instanceof ModConfigSpec.ConfigValue<?> configValue) {
                rebuilt.add(localValue(childPath, configValue));
            } else {
                // 理论上不会走到这里；给一个纯文本占位，别让界面少一行
                rebuilt.add(new ConfigScreenList.LabeledEntry(labelComponent(childPath).getString()));
            }
        }

        // 与 catnip 的排序一致：值在前，子组在后（值的顺序沿用 toml 里的声明顺序）
        rebuilt.sort(Comparator.comparingInt(e -> e instanceof SubMenuEntry ? 1 : 0));

        list.children().clear();
        list.children().addAll(rebuilt);
        list.search("");

        addStyleSwitchButton();
    }

    /**
     * 右侧第三颗图标按钮：切回 NeoForge 原生配置界面。
     *
     * <p>原版界面有真正的列表编辑器（{@code bellows_type_overrides} 在 catnip 那边只能只读），
     * 所以两条路各留一个入口。点击时把 {@code ClientConfig.useCreateStyle} 写成 false 并存盘，
     * 于是以后点 Mods → Config 直接进原版界面；要回到这个界面，去原版界面的 Client 一节勾回那个布尔值。</p>
     */
    private void addStyleSwitchButton() {
        int listRight = list.getX() + list.getWidth();
        int yCenter = height / 2;

        BoxWidget switchButton = new BoxWidget(listRight + 10, yCenter + 35, 20, 20).withPadding(2, 2)
                .withCallback(this::openVanillaScreen);
        switchButton.showingElement(PonderGuiTextures.ICON_CONFIG_OPEN.asStencil()
                .withElementRenderer(BoxWidget.gradientFactory.apply(switchButton)));
        switchButton.getToolTip().add(Component.translatable(SWITCH_TO_VANILLA));
        switchButton.getToolTip().add(Component.translatable(SWITCH_TO_VANILLA_HINT)
                .withStyle(ChatFormatting.GRAY));

        addRenderableWidget(switchButton);
    }

    /** 记住「改用原版界面」并立刻切过去。 */
    private void openVanillaScreen() {
        ClientConfig.INSTANCE.useCreateStyle.set(false);
        ClientConfig.SPEC.save();

        Screen back = this.parent;
        ModList.get().getModContainerById(CreateHandMade.MODID)
                .ifPresentOrElse(
                        container -> ScreenOpener.open(new ConfigurationScreen(container, back)),
                        () -> ScreenOpener.open(back));
    }

    /** 按运行时值的类型挑一个本地化的 entry。 */
    @SuppressWarnings("unchecked")
    private ConfigScreenList.Entry localValue(String path, ModConfigSpec.ConfigValue<?> configValue) {
        Component label = labelComponent(path);
        ModConfigSpec.ValueSpec valueSpec = spec.getSpec().getRaw(configValue.getPath());
        Object current = configValue.get();

        if (current instanceof Boolean)
            return new LocBooleanEntry(label, (ModConfigSpec.ConfigValue<Boolean>) configValue, valueSpec);
        if (current instanceof Enum<?>)
            return new LocEnumEntry(label, (ModConfigSpec.ConfigValue<Enum<?>>) configValue, valueSpec);
        if (current instanceof Integer)
            return new LocIntEntry(label, (ModConfigSpec.ConfigValue<Integer>) configValue, valueSpec);
        if (current instanceof Double)
            return new LocDoubleEntry(label, (ModConfigSpec.ConfigValue<Double>) configValue, valueSpec);
        if (current instanceof String)
            return new LocStringEntry(label, (ModConfigSpec.ConfigValue<String>) configValue, valueSpec);

        if (current instanceof List<?>)
            return new HandMadeListEntry(label, path, configValue, valueSpec);

        // 未知类型（目前没有）：给一个纯文本占位，别让界面少一行
        return new ConfigScreenList.LabeledEntry(label.getString());
    }

    /**
     * 保存：先把<b>列表型</b>改动单独处理掉，再交给 catnip 处理其余标量。
     *
     * <p>原因见 {@link #flushListChanges()}：catnip 的 {@code ServerboundConfigPacket} 只能承载
     * Boolean/Enum/Integer/Float/Double，List 会抛异常并中断整轮保存。</p>
     */
    @Override
    protected void saveChanges() {
        flushListChanges();
        super.saveChanges();
    }

    /**
     * 处理 {@code ConfigHelper.changes} 里的列表项：本地写入 + 落盘，联机时再发
     * {@link UpdateServerConfigListPayload} 给服务端，最后从 changes 里摘掉，
     * 免得 {@code super.saveChanges()} 拿它去构造承载不了 List 的包。
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void flushListChanges() {
        // 先收集再处理：super.saveChanges() 会遍历同一个 map，边遍历边删会抛
        // ConcurrentModificationException
        List<String> listPaths = new ArrayList<>();
        for (String changedPath : new ArrayList<>(ConfigHelper.changes.keySet())) {
            Object stored = spec.getValues().get(changedPath);
            if (stored instanceof ModConfigSpec.ConfigValue<?> configValue && configValue.get() instanceof List)
                listPaths.add(changedPath);
        }
        if (listPaths.isEmpty())
            return;

        for (String changedPath : listPaths) {
            ModConfigSpec.ConfigValue<List<? extends String>> configValue =
                    spec.getValues().get(changedPath);
            Object pending = ConfigHelper.getValue(changedPath, configValue);
            if (!(pending instanceof List<?> pendingList))
                continue;

            List<String> values = new ArrayList<>();
            for (Object element : pendingList) {
                if (element instanceof String string)
                    values.add(string);
            }

            configValue.set(values);
            configValue.save();
            ConfigHelper.changes.remove(changedPath);

            // 单人同进程已经写进内存了；联机（含开放到局域网）才需要额外告诉服务端
            if (!minecraft.hasSingleplayerServer())
                PacketDistributor.sendToServer(new UpdateServerConfigListPayload(changedPath, values));
        }
    }

    /**
     * 取一条配置路径的显示标签。
     *
     * <p>两级 fallback：全路径 → 末段 → catnip 的英文自动转换。
     * 末段这一级是为了兼容 {@code enable_tree_felling} / {@code bellows_type_overrides}
     * 这两个历史语言键（它们没有带 {@code tools.} 前缀）。</p>
     */
    private static Component labelComponent(String path) {
        if (!path.isEmpty()) {
            String full = LANG_PREFIX + path;
            if (Language.getInstance().has(full))
                return Component.translatable(full);

            String last = path.substring(path.lastIndexOf('.') + 1);
            String shortKey = LANG_PREFIX + last;
            if (Language.getInstance().has(shortKey))
                return Component.translatable(shortKey);

            return Component.literal(ConfigScreen.toHumanReadable(last));
        }

        if (Language.getInstance().has(LANG_PREFIX + "title"))
            return Component.translatable(LANG_PREFIX + "title");
        return Component.literal(CreateHandMade.MODID);
    }

    /** 与 catnip 的标签绘制样式保持一致（左侧强调色渐变）。 */
    static TextStencilElement stencil(Component text) {
        TextStencilElement element = new TextStencilElement(Minecraft.getInstance().font, text.copy());
        element.withElementRenderer((graphics, width, height, alpha) -> UIRenderHelper.angledGradient(graphics, 0, 0,
            height / 2, height, width, UIRenderHelper.COLOR_TEXT_STRONG_ACCENT));
        return element;
    }

    /**
     * 换掉 {@code ValueEntry} 构造器里写死的第一行 tooltip（原来是 {@code Component.literal(英文标签)}）。
     */
    private static void relabelTooltip(ConfigScreenList.LabeledEntry entry, Component text) {
        List<Component> tooltip = entry.getLabelTooltip();
        if (!tooltip.isEmpty())
            tooltip.set(0, text.copy());
    }

    private static class LocBooleanEntry extends BooleanEntry {
        LocBooleanEntry(Component text, ModConfigSpec.ConfigValue<Boolean> value, ModConfigSpec.ValueSpec spec) {
            super(text.getString(), value, spec);
            label = stencil(text);
            relabelTooltip(this, text);
        }
    }

    private static class LocStringEntry extends StringEntry {
        LocStringEntry(Component text, ModConfigSpec.ConfigValue<String> value, ModConfigSpec.ValueSpec spec) {
            super(text.getString(), value, spec);
            label = stencil(text);
            relabelTooltip(this, text);
        }
    }

    private static class LocEnumEntry extends EnumEntry {
        LocEnumEntry(Component text, ModConfigSpec.ConfigValue<Enum<?>> value, ModConfigSpec.ValueSpec spec) {
            super(text.getString(), value, spec);
            label = stencil(text);
            relabelTooltip(this, text);
        }
    }

    private static class LocIntEntry extends NumberEntry.IntegerEntry {
        LocIntEntry(Component text, ModConfigSpec.ConfigValue<Integer> value, ModConfigSpec.ValueSpec spec) {
            super(text.getString(), value, spec);
            label = stencil(text);
            relabelTooltip(this, text);
        }
    }

    private static class LocDoubleEntry extends NumberEntry.DoubleEntry {
        LocDoubleEntry(Component text, ModConfigSpec.ConfigValue<Double> value, ModConfigSpec.ValueSpec spec) {
            super(text.getString(), value, spec);
            label = stencil(text);
            relabelTooltip(this, text);
        }
    }

    /**
     * 子组的按钮行：标签本地化，并把按钮回调改成打开<b>本类</b>（父类写死打开
     * {@code new SubMenuConfigScreen(...)}，那样下一层又会变回英文）。
     *
     * <p>{@code type} 要一路传下去：COMMON 与 SERVER 的保存行为不同（只有 SERVER 发同步包），
     * 而 catnip 的构造器会把 type 记在屏幕对象上，所以每一层都得给对。</p>
     */
    private static class LocSubMenuEntry extends SubMenuEntry {
        LocSubMenuEntry(HandMadeConfigScreen parent, String path, ModConfigSpec spec,
                        UnmodifiableConfig sub, ModConfig.Type type) {
            super(parent, labelComponent(path).getString(), spec, sub);
            label = stencil(labelComponent(path));

            button = new BoxWidget(0, 0, 35, 16)
                .showingElement(PonderGuiTextures.ICON_CONFIG_OPEN.asStencil().at(10, 0))
                .withCallback(() -> ScreenOpener.open(
                        new HandMadeConfigScreen(parent, path, spec, sub, type)));
            button.modifyElement(e -> ((DelegatedStencilElement) e).withElementRenderer(
                BoxWidget.gradientFactory.apply(button)));

            // 父类构造器已经把旧按钮登记进 listeners，这里替换掉，避免同一个位置有两个按钮抢点击
            listeners.removeIf(listener -> listener instanceof BoxWidget);
            listeners.add(button);
        }
    }
}
