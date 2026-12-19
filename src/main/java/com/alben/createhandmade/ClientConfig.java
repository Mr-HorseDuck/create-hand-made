package com.alben.createhandmade;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * 客户端配置（{@code config/create_hand_made-client.toml}）：只影响本机界面，不参与服务端同步。
 *
 * <p>目前只有一个开关：配置界面用哪种风格。</p>
 *
 * <h3>为什么需要一个开关</h3>
 * <p>Create（catnip）风格界面好看，但它的 entry 只有 bool / 枚举 / 数字 / 字符串四类，
 * {@code bellows_type_overrides} 这种列表项只能显示成只读提示；而 NeoForge 原生界面有真正的
 * 列表编辑器（增删、上下移）。默认用 NeoForge 原生界面（也是大多数玩家在 Mods → Config
 * 里预期看到的页面）；Create 风格作为可选项保留。</p>
 *
 * <p>入口有两处：</p>
 * <ul>
 *   <li>原版界面的「Client」一节里的这个布尔值——勾上就切到 Create 风格，下次打开生效（默认 false = 原版界面）；</li>
 *   <li>Create 风格界面右侧的图标按钮「切换到原版界面」——点了会把这个开关写回 false，之后不再打开 Create 界面。</li>
 * </ul>
 */
public class ClientConfig {

    public static final ClientConfig INSTANCE;
    public static final ModConfigSpec SPEC;

    /** 是否使用 Create（catnip）风格的配置界面；false 则用 NeoForge 原生界面。 */
    public final ModConfigSpec.BooleanValue useCreateStyle;

    static {
        Pair<ClientConfig, ModConfigSpec> pair = new ModConfigSpec.Builder().configure(ClientConfig::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    private ClientConfig(ModConfigSpec.Builder builder) {
        useCreateStyle = builder
                .comment("Use the Create-style (catnip) config screen for this mod.",
                        "OFF (default): vanilla NeoForge screen -- plainer, but it has a real list editor",
                        "     (needed for 'bellows_type_overrides', a List<String>) and it is the screen",
                        "     most players expect under Mods -> Config.",
                        "ON: Create-style screen -- nicer looking, has search, per-value reset,",
                        "    and lets an opped player edit the server config while connected.",
                        "Takes effect the next time you open the config screen.",
                        "Can also be switched from the Create-style screen: the icon button on the right side.")
                .translation("create_hand_made.configuration.use_create_style")
                .define("use_create_style", false);
    }
}
