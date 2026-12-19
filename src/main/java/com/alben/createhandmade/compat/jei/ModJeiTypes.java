package com.alben.createhandmade.compat.jei;

import com.alben.createhandmade.recipe.HandMadeBellowsRecipe;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.simibubi.create.compat.jei.category.BlockCuttingCategory.CondensedBlockCuttingRecipe;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.kinetics.crusher.AbstractCrushingRecipe;
import com.simibubi.create.content.kinetics.deployer.DeployerApplicationRecipe;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import com.simibubi.create.content.kinetics.press.PressingRecipe;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.kinetics.fan.processing.HauntingRecipe;
import com.simibubi.create.content.kinetics.fan.processing.SplashingRecipe;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

public class ModJeiTypes {

    public static final RecipeType<RecipeHolder<CuttingRecipe>> HAND_SAW_CUTTING =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "hand_saw_cutting"));

    /**
     * 手锯 · 切石（原版 {@code minecraft:stonecutting} + 本模组的 L3
     * {@code create_hand_made:stonecutting_recipe}）。
     *
     * <p><b>泛型为什么绑 {@link CondensedBlockCuttingRecipe}：</b>本类别复用的是 Create 的
     * {@code BlockCuttingCategory}（{@code CreateRecipeCategory<CondensedBlockCuttingRecipe>}），
     * 而 {@code CreateRecipeCategory.Info<T>} 要求
     * {@code RecipeType<RecipeHolder<T>>} 与收集器的 {@code Supplier<List<RecipeHolder<T>>>}
     * 泛型一致。所以这里绑的是<b>显示类型</b>（Create 的折叠配方类），不是本模组自己的
     * {@code HandMadeStonecuttingRecipe} —— 后者由收集器在运行时经
     * {@code BlockCuttingCategory.condenseRecipes(...)} 折进前者。</p>
     */
    public static final RecipeType<RecipeHolder<CondensedBlockCuttingRecipe>> HAND_SAW_STONECUTTING =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "hand_saw_stonecutting"));

    /** 冲压锤 · 置物台 / 传送带 */
    public static final RecipeType<RecipeHolder<PressingRecipe>> HAND_PRESS_DEPOT =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "hand_press_depot"));

    /** 冲压锤 · 工作盆 · 打包（COMPACTING） */
    public static final RecipeType<RecipeHolder<BasinRecipe>> HAND_PRESS_BASIN =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "hand_press_basin"));

    /** 冲压锤 · 工作盆 · 自动摆放（4/9 合 1） ★ 新增 */
    public static final RecipeType<RecipeHolder<BasinRecipe>> HAND_PRESS_BASIN_AUTO_SQUARE =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "hand_press_basin_auto_square"));

    /** 灌注枪 · 注液 */
    public static final RecipeType<RecipeHolder<FillingRecipe>> HAND_INFUSION_GUN =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "hand_infusion_gun"));

    /** 研钵 · 研磨 */
    public static final RecipeType<RecipeHolder<MillingRecipe>> MORTAR_MILLING =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "mortar_milling"));

    /**
     * 碾钵 · 粉碎 + 研磨。
     *
     * <p>类型用 {@link AbstractCrushingRecipe} 而不是 {@code CrushingRecipe}：
     * 它是 CRUSHING 与 MILLING 两类的共同父类（Create 自己的
     * {@code CrushingCategory} / {@code MillingCategory} 用的也是它），
     * 这样本类别能同时容纳两种配方 —— 与游戏内碾钵「先粉碎、后研磨」的实际能力一致。
     * UID 保持不变。</p>
     */
    public static final RecipeType<RecipeHolder<AbstractCrushingRecipe>> CRUSHER_MORTAR_CRUSHING =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "crusher_mortar_crushing"));

    /** 搅拌杖 · 混合（MIXING） */
    public static final RecipeType<RecipeHolder<BasinRecipe>> STIRRING_STAFF_MIXING =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "stirring_staff_mixing"));

    /** 搅拌杖 · 自动无序合成 ★ 新增 */
    public static final RecipeType<RecipeHolder<BasinRecipe>> STIRRING_STAFF_AUTO_SHAPELESS =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "stirring_staff_auto_shapeless"));

    /** 搅拌杖 · 自动酿造 ★ 新增 */
    public static final RecipeType<RecipeHolder<BasinRecipe>> STIRRING_STAFF_AUTO_BREWING =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "stirring_staff_auto_brewing"));

    /** 指杆 · 物品应用 */
    public static final RecipeType<RecipeHolder<ItemApplicationRecipe>> POINTER_APPLICATION =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "pointer_application"));

    /** 风箱 · 熔炼 */
    public static final RecipeType<RecipeHolder<AbstractCookingRecipe>> BELLOWS_BLASTING =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "bellows_blasting"));

    /** 风箱 · 烟熏 */
    public static final RecipeType<RecipeHolder<AbstractCookingRecipe>> BELLOWS_SMOKING =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "bellows_smoking"));

    /** 风箱 · 缠魂 */
    public static final RecipeType<RecipeHolder<HauntingRecipe>> BELLOWS_HAUNTING =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "bellows_haunting"));

    /** 风箱 · 洗涤 */
    public static final RecipeType<RecipeHolder<SplashingRecipe>> BELLOWS_SPLASHING =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "bellows_splashing"));

    /**
     * 风箱 · 第三方兼容（T11 B6/B7）：{@code create_hand_made:bellows_recipe} 里
     * {@code fan_type} 属于<b>第三方模组</b>（命名空间不是 {@code create}）的配方。
     *
     * <p>与上面 4 个 {@code BELLOWS_*} 的区别：那 4 个绑定的是 Create 的配方类
     * （{@code AbstractCookingRecipe} / {@code HauntingRecipe} / {@code SplashingRecipe}），
     * 因为它们要复用 Create 的类别布局、并把本模组的 L3 配方包成显示代理；
     * 本类别直接以 {@code HandMadeBellowsRecipe} 为泛型 —— 它本身是
     * {@code StandardProcessingRecipe} 子类，能自己提供原料与产物，无需代理。</p>
     *
     * <p>原版 4 种类型<b>不收</b>（B7）：它们在各自的类别里已经显示过，重复收会变成两页同样的配方。</p>
     */
    public static final RecipeType<RecipeHolder<HandMadeBellowsRecipe>> BELLOWS_EXCLUSIVE =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "bellows_exclusive"));

    /**
     * 手搓流水线（{@code create_hand_made:hand_sequenced_assembly}）。
     *
     * <p>泛型直接绑 {@link HandMadeSequencedAssemblyRecipe}：它继承 Create 的
     * {@code SequencedAssemblyRecipe}，本身就能提供起始原料、步骤序列与结果池，
     * 不需要像压床/注液那样做显示代理。</p>
     *
     * <p><b>为什么是独立类别而不是复用 Create 的序列组装类别</b>：JEI 的
     * {@code RecipeType} 在注册期固定，一个类别只能收一种 type；且 Create 的类别绑定了
     * 压床/注液器/机械锯/部署器的动画子类别，对纯手搓步骤没有意义。</p>
     */
    public static final RecipeType<RecipeHolder<HandMadeSequencedAssemblyRecipe>> HAND_SEQUENCED_ASSEMBLY =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "hand_sequenced_assembly"));

    /**
     * 合成手套 · <b>手动合成</b>（原版 {@code minecraft:crafting} + 本模组 L3
     * {@code crafting_glove_recipe} 里 {@code mode = manual} 的那些）。
     *
     * <p>对应 Create 的 {@code automatic_shaped} 页（用户："把其注册的'自动合成'和'动力合成'
     * 都抄一遍，也作为两个配方页显示，分别对应叫'手动合成'和'无动力合成'"）。
     * 泛型绑 {@link CraftingRecipe} —— Create 的 {@code MechanicalCraftingCategory} 也是这个泛型，
     * 所以本模组的类别能直接复用它的网格布局。</p>
     */
    public static final RecipeType<RecipeHolder<CraftingRecipe>> HAND_CRAFTING_GLOVE_MANUAL =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "hand_crafting_glove_manual"));

    /**
     * 合成手套 · <b>无动力合成</b>（Create 的 {@code create:mechanical_crafting} +
     * 本模组 L3 {@code crafting_glove_recipe} 里 {@code mode = motorless} 的那些）。
     *
     * <p>对应 Create 的 {@code mechanical_crafting} 页。</p>
     */
    public static final RecipeType<RecipeHolder<CraftingRecipe>> HAND_CRAFTING_GLOVE_MOTORLESS =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath("create_hand_made", "hand_crafting_glove_motorless"));
}