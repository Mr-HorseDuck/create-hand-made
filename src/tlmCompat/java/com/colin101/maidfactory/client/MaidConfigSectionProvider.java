package com.colin101.maidfactory.client;

import com.alben.createhandmade.client.config.ConfigCategorySpec;
import com.alben.createhandmade.client.config.ConfigOption;
import com.alben.createhandmade.client.config.ConfigSectionProvider;
import com.colin101.maidfactory.MaidConfig;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 女仆配置的「配置界面数据源」：给自绘界面交出 3 页可调项，<b>不画任何东西</b>。
 *
 * <p>放在 tlmCompat sourceSet（依赖方向 tlmCompat → main），主代码用
 * {@code Class.forName("com.colin101.maidfactory.client.MaidConfigSectionProvider")}
 * + {@link ConfigSectionProvider} 接口拿到它，所以主代码不需要引用女仆配置类，
 * 没装 TLM 时也不会 NoClassDefFoundError。</p>
 *
 * <p>为什么拆成 4 页：自绘界面右侧<b>不滚动</b>（见 {@code HandMadeConfigScreen}），
 * 一页按 4 项左右最稳（窗口矮的时候 7 行会顶到「完成」按钮上）。</p>
 *
 * <p>0.7.0 起本类取代了原来的 {@code MaidClothConfigIntegration}——模组不再依赖 Cloth Config。</p>
 */
public class MaidConfigSectionProvider implements ConfigSectionProvider {

    private static final String P = "config.create_hand_made.";
    private static final String CAT = P + "category.";

    @Override
    public List<ConfigCategorySpec> categories() {
        List<ConfigCategorySpec> categories = new ArrayList<>(4);
        categories.add(basics());
        categories.add(cooldownsOne());
        categories.add(cooldownsTwo());
        categories.add(tools());
        return categories;
    }

    // ==================== 基础 ====================

    private ConfigCategorySpec basics() {
        // 搜索半径在配置里是 Double，界面按整数调（格），读写时转换
        ConfigOption.Int searchRadius = new ConfigOption.Int(
                label("maid.search_radius"), tooltip("maid.search_radius"),
                1, 32, 8,
                () -> MaidConfig.INSTANCE.maidSearchRadius.get().intValue(),
                value -> MaidConfig.INSTANCE.maidSearchRadius.set((double) value));

        ConfigOption.Int particleLevel = new ConfigOption.Int(
                label("maid.particle_level"), tooltip("maid.particle_level"),
                1, 5, 3,
                MaidConfig.INSTANCE.maidParticleLevel::get,
                MaidConfig.INSTANCE.maidParticleLevel::set);

        return new ConfigCategorySpec(Component.translatable(CAT + "maid.basics"),
                List.of(searchRadius, particleLevel));
    }

    // ==================== 冷却 ====================

    private ConfigCategorySpec cooldownsOne() {
        return new ConfigCategorySpec(Component.translatable(CAT + "maid.cooldowns"), List.of(
                cooldown("press_hammer_cooldown", 1, 200, 16, MaidConfig.INSTANCE.maidPressHammerCooldown),
                cooldown("infusion_gun_cooldown", 1, 200, 16, MaidConfig.INSTANCE.maidInfusionGunCooldown),
                cooldown("hand_saw_cooldown", 1, 400, 20, MaidConfig.INSTANCE.maidHandSawCooldown),
                cooldown("bellows_cooldown", 1, 200, 16, MaidConfig.INSTANCE.maidBellowsCooldown)
        ));
    }

    private ConfigCategorySpec cooldownsTwo() {
        return new ConfigCategorySpec(Component.translatable(CAT + "maid.cooldowns_2"), List.of(
                cooldown("pointer_deploy_cooldown", 1, 200, 16, MaidConfig.INSTANCE.maidPointerDeployCooldown),
                cooldown("stirring_staff_cooldown", 1, 200, 16, MaidConfig.INSTANCE.maidStirringStaffCooldown),
                cooldown("mortar_cooldown", 1, 400, 60, MaidConfig.INSTANCE.maidMortarCooldown)
        ));
    }

    // ==================== 工具开关 ====================

    private ConfigCategorySpec tools() {
        return new ConfigCategorySpec(Component.translatable(CAT + "maid.tools"), List.of(
                toggle("press_hammer", MaidConfig.INSTANCE.maidEnablePressHammer),
                toggle("infusion_gun", MaidConfig.INSTANCE.maidEnableInfusionGun),
                toggle("hand_saw", MaidConfig.INSTANCE.maidEnableHandSaw),
                toggle("stirring_staff", MaidConfig.INSTANCE.maidEnableStirringStaff),
                toggle("mortar", MaidConfig.INSTANCE.maidEnableMortar),
                toggle("crusher_mortar", MaidConfig.INSTANCE.maidEnableCrusherMortar),
                toggle("bellows", MaidConfig.INSTANCE.maidEnableBellows),
                toggle("pointer", MaidConfig.INSTANCE.maidEnablePointer)
        ));
    }

    private ConfigOption.Bool toggle(String path,
                                     net.minecraftforge.common.ForgeConfigSpec.BooleanValue value) {
        return new ConfigOption.Bool(label("maid.enable_" + path), tooltip("maid.enable_" + path),
                true, value::get, value::set);
    }

    private ConfigOption.Int cooldown(String path, int min, int max, int defaultValue,
                                      net.minecraftforge.common.ForgeConfigSpec.IntValue value) {
        return new ConfigOption.Int(label("maid." + path), tooltip("maid." + path),
                min, max, defaultValue, value::get, value::set);
    }

    // ==================== 落盘 ====================

    /**
     * 只有 {@code MaidConfig}（SERVER，存档 {@code serverconfig/}）—— 只有单人存档里才加载过，
     * 多人游戏里客户端不该去写它。
     */
    @Override
    public void save(boolean serverConfigsLoaded) {
        if (serverConfigsLoaded) {
            MaidConfig.SPEC.save();
        }
    }

    // ==================== 辅助 ====================

    private static Component label(String path) {
        return Component.translatable(P + path);
    }

    /** 女仆配置的说明都是单行 {@code .tooltip}。 */
    private static List<Component> tooltip(String path) {
        return List.of(Component.translatable(P + path + ".tooltip"));
    }
}
