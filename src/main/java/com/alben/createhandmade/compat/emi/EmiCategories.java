package com.alben.createhandmade.compat.emi;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.registry.ModItems;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Supplier;

/**
 * ★ EMI 分类表。
 *
 * <p>一个「分类」= EMI 侧边栏里的一栏，等价于 JEI 的一个 recipe category。
 * 分类 id 与 JEI 侧一一对应（{@code create_hand_made:<path>}），
 * 加载后各自对应一套配方；显示名走 {@link Category#getName()} 覆写，
 * 复用 JEI 那套语言键（{@code jei.create_hand_made.<path>}），不需要新增 lang 条目。</p>
 *
 * <p>图标用「工具 + 目标物」的双图标观感做不到（EMI 只收一个 {@code EmiRenderable}），
 * 这里统一取工具本体当图标；具体配方页里再用槽位体现工具是被使用的物品。</p>
 */
public final class EmiCategories {

    public static final EmiRecipeCategory HAND_SAW_CUTTING =
            category("hand_saw", () -> new ItemStack(ModItems.HAND_SAW.get()));

    public static final EmiRecipeCategory HAND_SAW_STONECUTTING =
            category("hand_saw_stonecutting", () -> new ItemStack(ModItems.HAND_SAW.get()));

    public static final EmiRecipeCategory HAND_PRESS_DEPOT =
            category("hand_press_depot", () -> new ItemStack(ModItems.PRESS_HAMMER.get()));

    public static final EmiRecipeCategory HAND_PRESS_BASIN =
            category("hand_press_basin", () -> new ItemStack(AllBlocks.BASIN.get()));

    public static final EmiRecipeCategory HAND_PRESS_BASIN_AUTO_SQUARE =
            category("hand_press_basin_auto_square", () -> new ItemStack(Items.CRAFTING_TABLE));

    public static final EmiRecipeCategory HAND_INFUSION_GUN =
            category("hand_infusion_gun", () -> new ItemStack(ModItems.INFUSION_GUN.get()));

    public static final EmiRecipeCategory MORTAR_MILLING =
            category("mortar_milling", () -> new ItemStack(ModItems.MORTAR.get()));

    public static final EmiRecipeCategory CRUSHER_MORTAR_CRUSHING =
            category("crusher_mortar_crushing", () -> new ItemStack(ModItems.CRUSHER_MORTAR.get()));

    public static final EmiRecipeCategory STIRRING_STAFF_MIXING =
            category("stirring_staff_mixing", () -> new ItemStack(ModItems.STIRRING_STAFF.get()));

    public static final EmiRecipeCategory STIRRING_STAFF_AUTO_SHAPELESS =
            category("stirring_staff_auto_shapeless", () -> new ItemStack(Items.CRAFTING_TABLE));

    public static final EmiRecipeCategory STIRRING_STAFF_AUTO_BREWING =
            category("stirring_staff_auto_brewing", () -> new ItemStack(Items.BREWING_STAND));

    public static final EmiRecipeCategory POINTER_APPLICATION =
            category("pointer_application", () -> new ItemStack(ModItems.POINTER.get()));

    public static final EmiRecipeCategory BELLOWS_BLASTING =
            category("bellows_blasting", () -> new ItemStack(Items.LAVA_BUCKET));

    public static final EmiRecipeCategory BELLOWS_SMOKING =
            category("bellows_smoking", () -> new ItemStack(Items.CAMPFIRE));

    public static final EmiRecipeCategory BELLOWS_HAUNTING =
            category("bellows_haunting", () -> new ItemStack(Items.SOUL_CAMPFIRE));

    public static final EmiRecipeCategory BELLOWS_SPLASHING =
            category("bellows_splashing", () -> new ItemStack(Items.WATER_BUCKET));

    public static final EmiRecipeCategory BELLOWS_EXCLUSIVE =
            category("bellows_exclusive", () -> new ItemStack(Items.FIRE_CHARGE));

    public static final EmiRecipeCategory HAND_SEQUENCED_ASSEMBLY =
            category("hand_sequenced_assembly", () -> new ItemStack(AllItems.PRECISION_MECHANISM.get()));

    public static final EmiRecipeCategory HAND_CRAFTING_GLOVE_MANUAL =
            category("hand_crafting_glove_manual", () -> new ItemStack(ModItems.CRAFTING_GLOVE.get()));

    public static final EmiRecipeCategory HAND_CRAFTING_GLOVE_MOTORLESS =
            category("hand_crafting_glove_motorless", () -> new ItemStack(ModItems.CRAFTING_GLOVE.get()));

    /** 工作盆相关的几个分类统一用工作盆当「简化图标」也行，先不折腾。 */
    private EmiCategories() {
    }

    private static EmiRecipeCategory category(String path, Supplier<ItemStack> icon) {
        return new Category(id(path), EmiStack.of(icon.get()));
    }

    /**
     * EMI 默认按 {@code emi.category.<命名空间>.<路径>} 找分类名，
     * 我们没配那些键（只有 JEI 那套），所以直接改写 {@link #getName()} 复用
     * {@code jei.create_hand_made.<路径>} —— 一份翻译两处用，改名字不会漂移。
     */
    private static final class Category extends EmiRecipeCategory {

        private final String nameKey;

        private Category(ResourceLocation id, EmiStack icon) {
            super(id, icon);
            this.nameKey = "jei.create_hand_made." + id.getPath();
        }

        @Override
        public Component getName() {
            return Component.translatable(nameKey);
        }
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(CreateHandMade.MODID, path);
    }

    /** 供配方 id 使用：{@code create_hand_made:emi/<category>/<序号>}。 */
    static ResourceLocation recipeId(String category, String key) {
        return new ResourceLocation(CreateHandMade.MODID, "emi/" + category + "/" + key);
    }

    /** 兜底：给没有 id 的动态配方一个稳定 key。 */
    static ResourceLocation recipeId(String category, int index) {
        return recipeId(category, "recipe_" + index);
    }

    /**
     * 给已经有 id 的原配方换上 EMI 专属前缀。
     *
     * <p>EMI 的配方 id 是全局唯一的；同一条原配方可能同时出现在两个分类里
     * （比如原版合成配方既进合成手套「手动合成」页，又被冲压锤「自动压方」页镜像；
     * 切削 vs 切石同理），所以除了 {@code emi/} 前缀还必须带上分类名，
     * 否则两页拿到同一个 EMI 配方 id，后注册的那条会被 EMI 直接吞掉。</p>
     */
    static ResourceLocation unique(String category, ResourceLocation base) {
        return new ResourceLocation(base.getNamespace(),
                "emi/" + category + "/" + base.getPath());
    }
}
