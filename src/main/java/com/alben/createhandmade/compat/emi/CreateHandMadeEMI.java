package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.registry.ModItems;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * ★ EMI 原生插件（不是 JEMI）。
 *
 * <p>为什么不用 JEMI：本模组只在编译期依赖 JEI（{@code mezz.jei:jei-*-api} 是
 * {@code compileOnly}），jar 里没有任何 JEI 类；而 JEMI 是 EMI 内置的
 * 「把 JEI 插件翻译成 EMI 配方」的桥，它需要运行时真的存在 JEI 才会生效。
 * 于是「只装 EMI」的玩家以前看不到本模组的任何配方。这里直接按 EMI 的 API 写一遍，
 * 与 JEI 侧互不依赖，两边同时装也不会重复（EMI 里 JEMI 只会去翻译 JEI 插件对象，
 * 我们没注册 JEI 插件给 EMI，见 {@code #JEMI 屏蔽说明}）。</p>
 *
 * <p>数据源与 JEI 侧共用 {@code HandMadeRecipePool} 等工具类，配方内容天然一致。</p>
 */
@EmiEntrypoint
public class CreateHandMadeEMI implements EmiPlugin {

    @Override
    public void register(EmiRegistry registry) {
        if (!compatEnabled()) {
            CreateHandMade.LOGGER.info("[HandMade-EMI] 已在配置中关闭（disable.emi = true），跳过全部注册");
            return;
        }
        registerCategories(registry);

        // 配方池要读 Level（L1 走 RecipeManager、L3 走本模组自己的类型）。
        // EMI 的插件在「进入世界、配方同步完成」之后才被调用，此时 level 一定存在；
        // 万一为空（比如某些整合包在标题界面就预热 EMI），只注册分类、不塞配方，不会崩。
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            CreateHandMade.LOGGER.warn("[HandMade-EMI] 注册时还没有 Level，跳过配方收集");
            return;
        }

        HandSawEmi.register(registry, level);
        HandSawStonecuttingEmi.register(registry, level);
        PressEmi.register(registry, level);
        MortarEmi.register(registry, level);
        StirringStaffEmi.register(registry, level);
        PointerEmi.register(registry, level);
        BellowsEmi.register(registry, level);
        CraftingGloveEmi.register(registry, level);
        if (!HandMadeRecipePool.isL3RecipesDisabled()) {
            SequencedAssemblyEmi.register(registry, level);
        }
    }

    private static boolean compatEnabled() {
        try {
            // 客户端本地配置：disable.emi（默认 false = 启用）
            return !com.alben.createhandmade.config.ClientConfig.INSTANCE.disableEmi.get();
        } catch (Throwable t) {
            return true;
        }
    }

    private static void registerCategories(EmiRegistry registry) {
        addCategory(registry, EmiCategories.HAND_SAW_CUTTING);
        addCategory(registry, EmiCategories.HAND_SAW_STONECUTTING);
        addCategory(registry, EmiCategories.HAND_PRESS_DEPOT);
        addCategory(registry, EmiCategories.HAND_PRESS_BASIN);
        addCategory(registry, EmiCategories.HAND_PRESS_BASIN_AUTO_SQUARE);
        addCategory(registry, EmiCategories.HAND_INFUSION_GUN);
        addCategory(registry, EmiCategories.MORTAR_MILLING);
        addCategory(registry, EmiCategories.CRUSHER_MORTAR_CRUSHING);
        addCategory(registry, EmiCategories.STIRRING_STAFF_MIXING);
        addCategory(registry, EmiCategories.STIRRING_STAFF_AUTO_SHAPELESS);
        addCategory(registry, EmiCategories.STIRRING_STAFF_AUTO_BREWING);
        addCategory(registry, EmiCategories.POINTER_APPLICATION);
        addCategory(registry, EmiCategories.BELLOWS_BLASTING);
        addCategory(registry, EmiCategories.BELLOWS_SMOKING);
        addCategory(registry, EmiCategories.BELLOWS_HAUNTING);
        addCategory(registry, EmiCategories.BELLOWS_SPLASHING);
        addCategory(registry, EmiCategories.HAND_CRAFTING_GLOVE_MANUAL);
        addCategory(registry, EmiCategories.HAND_CRAFTING_GLOVE_MOTORLESS);
        // 禁用第三方风箱兼容时不注册「风箱 · 第三方兼容」分类页（配方收集也跳）
        if (!com.alben.createhandmade.config.SyncedServerConfig.isBellowsThirdPartyDisabled()) {
            addCategory(registry, EmiCategories.BELLOWS_EXCLUSIVE);
        }
        // 禁用三层配方系统时不注册「手搓流水线」分类页
        if (!HandMadeRecipePool.isL3RecipesDisabled()) {
            addCategory(registry, EmiCategories.HAND_SEQUENCED_ASSEMBLY);
        }

        // 工作台（EMI 的「这个分类用什么工具」）——每种工具只挂到自己能用的分类上
        workstation(registry, EmiCategories.HAND_SAW_CUTTING, ModItems.HAND_SAW.get());
        workstation(registry, EmiCategories.HAND_SAW_STONECUTTING, ModItems.HAND_SAW.get());
        workstation(registry, EmiCategories.HAND_PRESS_DEPOT, ModItems.PRESS_HAMMER.get());
        workstation(registry, EmiCategories.HAND_PRESS_BASIN, ModItems.PRESS_HAMMER.get());
        workstation(registry, EmiCategories.HAND_PRESS_BASIN_AUTO_SQUARE, ModItems.PRESS_HAMMER.get());
        workstation(registry, EmiCategories.HAND_INFUSION_GUN, ModItems.INFUSION_GUN.get());
        workstation(registry, EmiCategories.MORTAR_MILLING, ModItems.MORTAR.get());
        workstation(registry, EmiCategories.CRUSHER_MORTAR_CRUSHING, ModItems.CRUSHER_MORTAR.get());
        workstation(registry, EmiCategories.STIRRING_STAFF_MIXING, ModItems.STIRRING_STAFF.get());
        workstation(registry, EmiCategories.STIRRING_STAFF_AUTO_SHAPELESS, ModItems.STIRRING_STAFF.get());
        workstation(registry, EmiCategories.STIRRING_STAFF_AUTO_BREWING, ModItems.STIRRING_STAFF.get());
        workstation(registry, EmiCategories.POINTER_APPLICATION, ModItems.POINTER.get());
        workstation(registry, EmiCategories.BELLOWS_BLASTING, ModItems.BELLOWS.get());
        workstation(registry, EmiCategories.BELLOWS_SMOKING, ModItems.BELLOWS.get());
        workstation(registry, EmiCategories.BELLOWS_HAUNTING, ModItems.BELLOWS.get());
        workstation(registry, EmiCategories.BELLOWS_SPLASHING, ModItems.BELLOWS.get());
        workstation(registry, EmiCategories.HAND_CRAFTING_GLOVE_MANUAL, ModItems.CRAFTING_GLOVE.get());
        workstation(registry, EmiCategories.HAND_CRAFTING_GLOVE_MOTORLESS, ModItems.CRAFTING_GLOVE.get());
        if (!com.alben.createhandmade.config.SyncedServerConfig.isBellowsThirdPartyDisabled()) {
            workstation(registry, EmiCategories.BELLOWS_EXCLUSIVE, ModItems.BELLOWS.get());
        }
        if (!HandMadeRecipePool.isL3RecipesDisabled()) {
            workstation(registry, EmiCategories.HAND_SEQUENCED_ASSEMBLY, ModItems.PRESS_HAMMER.get());
            workstation(registry, EmiCategories.HAND_SEQUENCED_ASSEMBLY, ModItems.HAND_SAW.get());
            workstation(registry, EmiCategories.HAND_SEQUENCED_ASSEMBLY, ModItems.INFUSION_GUN.get());
            workstation(registry, EmiCategories.HAND_SEQUENCED_ASSEMBLY, ModItems.POINTER.get());
            workstation(registry, EmiCategories.HAND_SEQUENCED_ASSEMBLY, ModItems.MORTAR.get());
            workstation(registry, EmiCategories.HAND_SEQUENCED_ASSEMBLY, ModItems.CRUSHER_MORTAR.get());
        }
    }

    private static void addCategory(EmiRegistry registry, EmiRecipeCategory category) {
        registry.addCategory(category);
    }

    private static void workstation(EmiRegistry registry, EmiRecipeCategory category,
                                    net.minecraft.world.level.ItemLike item) {
        registry.addWorkstation(category, EmiStack.of(new ItemStack(item)));
    }
}
