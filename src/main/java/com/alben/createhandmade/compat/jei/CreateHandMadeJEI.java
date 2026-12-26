package com.alben.createhandmade.compat.jei;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.bellows.BellowsFanTypes;
import com.alben.createhandmade.compat.jei.category.BellowsCookingCategory;
import com.alben.createhandmade.compat.jei.category.BellowsExclusiveCategory;
import com.alben.createhandmade.compat.jei.category.BellowsHauntingCategory;
import com.alben.createhandmade.compat.jei.category.BellowsSplashingCategory;
import com.alben.createhandmade.compat.jei.category.CrusherMortarCrushingCategory;
import com.alben.createhandmade.compat.jei.category.HandCraftingGloveCategory;
import com.alben.createhandmade.compat.jei.category.HandInfusionGunCategory;
import com.alben.createhandmade.compat.jei.category.HandPressBasinCategory;
import com.alben.createhandmade.compat.jei.category.HandPressDepotCategory;
import com.alben.createhandmade.compat.jei.category.HandSawCategory;
import com.alben.createhandmade.compat.jei.category.HandSequencedAssemblyCategory;
import com.alben.createhandmade.compat.jei.category.HandSawStonecuttingCategory;
import com.alben.createhandmade.compat.jei.category.MortarMillingCategory;
import com.alben.createhandmade.compat.jei.category.PointerApplicationCategory;
import com.alben.createhandmade.compat.jei.category.StirringStaffMixingCategory;
import com.alben.createhandmade.item.ModItems;
import com.alben.createhandmade.recipe.HandMadeCraftingGloveRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 本模组的 JEI 插件入口。
 *
 * <p><b>加载方式</b>：由 {@code fabric.mod.json} 的 {@code "jei_mod_plugin"} entrypoint
 * 拉起来（键名与 Create Fly 自己的 {@code fabric.mod.json} 一致）。因此
 * {@code depends} 里<b>不</b>声明 {@code jei}：没装 JEI 时这个类根本不会被加载，
 * 反向也要求 {@link CreateHandMade} / {@code CreateHandMadeClient} <b>不得</b>引用
 * {@code compat.jei.*}，否则未装 JEI 的客户端会 NoClassDefFoundError。</p>
 *
 * <p><b>当前进度（最终）</b>：17 个 {@code IRecipeType} 里已注册 <b>15 个类别</b> ——
 * 切片 2（单输入多产物家族 7 类：手锯切削、手锯切石、研钵研磨、碾钵粉碎、冲压锤置物台、
 * 风箱缠魂、风箱洗涤）+ 切片 3（工作盆家族 3 类 + 指杆 1 类：冲压锤工作盆、搅拌杖混合、
 * 搅拌杖自动酿造、指杆应用）+ 切片 4（归一化家族 3 类：风箱熔炼、风箱烟熏、灌注枪）+
 * v0.7.0 的手工组装 1 类（{@code HAND_SEQUENCED_ASSEMBLY}）。
 * 剩下 2 个（{@code HAND_PRESS_BASIN_AUTO_SQUARE} / {@code STIRRING_STAFF_AUTO_SHAPELESS}）
 * 因 R5 未注册 —— 判定依据见 {@link #registerCategories} 里的注释。</p>
 *
 * <p><b>注册的三段约定</b>：</p>
 * <ol>
 *   <li>{@code registerCategories}：每个类型一个类别实例；</li>
 *   <li>{@code registerRecipes}：配方一律由类别的静态 {@code getRecipes()} 提供，而那些方法
 *       又只调 {@link JeiRecipeSource}（唯一配方来源）—— 本类<b>不</b>自己抓配方；</li>
 *   <li>{@code registerRecipeCatalysts}：给每个类别挂本模组的工具物品，这样在 JEI 里点亮
 *       「手锯」「研钵」等物品就能反查对应类别。</li>
 * </ol>
 */
@JeiPlugin
public class CreateHandMadeJEI implements IModPlugin {

    /** 插件 UID：与模组 ID 同名，保证 JEI 配置/调试信息里可读。 */
    private static final Identifier UID =
            Identifier.fromNamespaceAndPath(CreateHandMade.MODID, "jei_plugin");

    // 类别实例：注册时直接复用（除 BellowsCookingCategory 的 fanType / 介质字段外都无状态，
    // 文档在各自己类里）。
    private static final HandSawCategory HAND_SAW = new HandSawCategory();
    private static final HandSawStonecuttingCategory HAND_SAW_STONECUTTING =
            new HandSawStonecuttingCategory();
    private static final MortarMillingCategory MORTAR_MILLING = new MortarMillingCategory();
    private static final CrusherMortarCrushingCategory CRUSHER_MORTAR_CRUSHING =
            new CrusherMortarCrushingCategory();
    private static final HandPressDepotCategory HAND_PRESS_DEPOT = new HandPressDepotCategory();
    private static final BellowsHauntingCategory BELLOWS_HAUNTING = new BellowsHauntingCategory();
    private static final BellowsSplashingCategory BELLOWS_SPLASHING = new BellowsSplashingCategory();
    private static final HandPressBasinCategory HAND_PRESS_BASIN = new HandPressBasinCategory();
    private static final StirringStaffMixingCategory STIRRING_STAFF_MIXING =
            new StirringStaffMixingCategory();
    private static final StirringStaffMixingCategory.Brewing STIRRING_STAFF_AUTO_BREWING =
            new StirringStaffMixingCategory.Brewing();
    private static final PointerApplicationCategory POINTER_APPLICATION =
            new PointerApplicationCategory();
    // 归一化家族（切片 4）：一个类两个实例，靠 fanType（鼓风类型 id）+ 介质图标区分。
    private static final BellowsCookingCategory BELLOWS_BLASTING =
            new BellowsCookingCategory(BellowsFanTypes.BLASTING, Items.LAVA_BUCKET);
    private static final BellowsCookingCategory BELLOWS_SMOKING =
            new BellowsCookingCategory(BellowsFanTypes.SMOKING, Items.CAMPFIRE);
    private static final HandInfusionGunCategory HAND_INFUSION_GUN = new HandInfusionGunCategory();
    /** 手工组装（v0.7.0）：本模组工具之间的序列组装，一个类别覆盖全部 6 个工具。 */
    private static final HandSequencedAssemblyCategory HAND_SEQUENCED_ASSEMBLY =
            new HandSequencedAssemblyCategory();
    /** 合成手套 · 手动合成（0.8.1）：原版 {@code crafting} + L3 {@code mode = manual}（副图标置物台）。 */
    private static final HandCraftingGloveCategory HAND_CRAFTING_GLOVE_MANUAL =
            new HandCraftingGloveCategory(ModJeiTypes.HAND_CRAFTING_GLOVE_MANUAL,
                    "jei.create_hand_made.hand_crafting_glove_manual", AllBlocks.DEPOT);
    /** 合成手套 · 无动力合成（0.8.1）：{@code create:mechanical_crafting} + L3 {@code mode = motorless}。 */
    private static final HandCraftingGloveCategory HAND_CRAFTING_GLOVE_MOTORLESS =
            new HandCraftingGloveCategory(ModJeiTypes.HAND_CRAFTING_GLOVE_MOTORLESS,
                    "jei.create_hand_made.hand_crafting_glove_motorless", AllBlocks.MECHANICAL_CRAFTER);

    /**
     * 「风箱 · 第三方类型独占」类别实例（v2 新增）。
     *
     * <p>惰性构建：这些东西的数量取决于<b>数据包 + 第三方模组</b>（每个非内置的
     * {@code fan_type} 一个），只能在 JEI 注册时才问 {@link JeiRecipeSource}。
     * 三处注册（categories / recipes / catalysts）都走同一个缓存列表，
     * 保证三个阶段看到的实例是同一批。</p>
     */
    private List<BellowsExclusiveCategory> exclusiveCategories;

    private List<BellowsExclusiveCategory> exclusiveCategories() {
        if (exclusiveCategories == null) {
            List<BellowsExclusiveCategory> list = new ArrayList<>();
            for (Identifier fanType : JeiRecipeSource.exclusiveFanTypes()) {
                list.add(new BellowsExclusiveCategory(fanType));
            }
            exclusiveCategories = list;
        }
        return exclusiveCategories;
    }

    @Override
    public Identifier getPluginUid() {
        return UID;
    }

    /**
     * 注册配方类别。
     *
     * <p>切片 2 交付的 7 个：手锯切削、手锯切石、研钵研磨、碾钵粉碎、冲压锤置物台、
     * 风箱缠魂、风箱洗涤；切片 3 追加 4 个：冲压锤工作盆、搅拌杖混合、搅拌杖自动酿造、指杆应用
     * （这 4 个由 lead 手动补注册，见 PLAN 的「C 切片3 / 切片4 变更记录」）；切片 4 追加 3 个：
     * 风箱熔炼、风箱烟熏、灌注枪。{@code addRecipeCategories} 是变长参数，可以直接把实例传进去。</p>
     *
     * <p><b>R5：26.1 无工作台→工作盆转换入口，待后续</b> —— 所以
     * {@code HAND_PRESS_BASIN_AUTO_SQUARE}（#5 自动摆放）与
     * {@code STIRRING_STAFF_AUTO_SHAPELESS}（#10 自动无序合成）两个类型<b>本期不注册</b>
     * （{@link ModJeiTypes} 里两个常量保留，UID 留给以后）。判定依据（{@code javap -p} 实测
     * {@code com.zurrtum.create.content.processing.basin.BasinRecipe} 的<b>全部</b>成员）：
     * 静态方法只有 {@code matchCraftingRecipe(BasinInput, ShapelessRecipe|ShapedRecipe, Level)}、
     * {@code applyCraftingRecipe(...)}、{@code tryCraft(...)}、{@code prepareCraft(...)}、
     * {@code prepareFluidCraft(...)}、{@code addRecipeRemainder(...)}，字段只有
     * {@code SHAPED_CACHE} / {@code SHAPELESS_CACHE}（都是
     * {@code Map<CraftingRecipe, List<SizedIngredient>>} 缓存）——
     * <b>没有任何 {@code convertShaped} / {@code convertShapeless} 之类的
     * 「工作台配方 → {@code BasinRecipe}」转换方法</b>（上游 NeoForge 1.21.1 有）。而这两个类型的
     * 泛型是 {@code RecipeHolder<BasinRecipe>}，需要的是一个 {@code BasinRecipe} 实例；
     * {@code CraftingRecipe} 并不实现它，26.1 也没有把工作台配方包成 {@code BasinRecipe} 的入口。
     * 不许自造 3×3 布局或自造 {@code BasinRecipe} 包装：那会显示游戏里并不存在的配方。
     * 游戏内这两个能力（冲压锤压 4/9 合 1、搅拌杖跑无序合成）本身仍照常工作，
     * JEI 里玩家可以看原版合成类别。</p>
     */
    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        // 配置 compat.enable_jei = false 时完全不注册：后续 registerRecipes / registerRecipeCatalysts 也直接跳过。
        if (!compatEnabled()) {
            CreateHandMade.LOGGER.info(
                    "[HandMade-JEI] disabled by compat.enable_jei = false; skipping all recipe registration");
            return;
        }
        registration.addRecipeCategories(
                HAND_SAW,
                HAND_SAW_STONECUTTING,
                MORTAR_MILLING,
                CRUSHER_MORTAR_CRUSHING,
                HAND_PRESS_DEPOT,
                BELLOWS_HAUNTING,
                BELLOWS_SPLASHING,
                HAND_PRESS_BASIN,
                STIRRING_STAFF_MIXING,
                STIRRING_STAFF_AUTO_BREWING,
                POINTER_APPLICATION,
                BELLOWS_BLASTING,
                BELLOWS_SMOKING,
                HAND_INFUSION_GUN,
                HAND_SEQUENCED_ASSEMBLY,
                HAND_CRAFTING_GLOVE_MANUAL,
                HAND_CRAFTING_GLOVE_MOTORLESS);
        // v2：每个「非内置鼓风类型」的风箱独占类别（数量运行时才知道，见 exclusiveCategories()）。
        List<BellowsExclusiveCategory> exclusive = exclusiveCategories();
        if (!exclusive.isEmpty()) {
            registration.addRecipeCategories(exclusive.toArray(new IRecipeCategory<?>[0]));
        }
    }

    /**
     * 注册各类别的配方集合。
     *
     * <p>{@code addRecipes} 收的是 {@code java.util.List}（不是 {@code Collection}），
     * 而各家族的 {@code getRecipes()} 已经返回 {@code List}，直接传即可。</p>
     */
    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (!compatEnabled()) {
            return;
        }
        // ★ 逐类别 try/catch（0.8.1）：JEI 的 PluginLoader 只在整个插件这一层 catch，
        //   一个类别的 addRecipes 抛异常（畸形配方等）会让**整份**注册被当成「插件失败」跳过。
        //   这里隔断：坏一个只丢一页，其余类别照常注册。
        registerSafely(registration, ModJeiTypes.HAND_SAW_CUTTING, HandSawCategory::getRecipes);
        registerSafely(registration, ModJeiTypes.HAND_SAW_STONECUTTING,
                HandSawStonecuttingCategory::getRecipes);
        registerSafely(registration, ModJeiTypes.MORTAR_MILLING, MortarMillingCategory::getRecipes);
        registerSafely(registration, ModJeiTypes.CRUSHER_MORTAR_CRUSHING,
                CrusherMortarCrushingCategory::getRecipes);
        registerSafely(registration, ModJeiTypes.HAND_PRESS_DEPOT, HandPressDepotCategory::getRecipes);
        registerSafely(registration, ModJeiTypes.BELLOWS_HAUNTING, BellowsHauntingCategory::getRecipes);
        registerSafely(registration, ModJeiTypes.BELLOWS_SPLASHING, BellowsSplashingCategory::getRecipes);
        registerSafely(registration, ModJeiTypes.HAND_PRESS_BASIN, HandPressBasinCategory::getRecipes);
        registerSafely(registration, ModJeiTypes.STIRRING_STAFF_MIXING,
                StirringStaffMixingCategory::getRecipes);
        registerSafely(registration, ModJeiTypes.STIRRING_STAFF_AUTO_BREWING,
                StirringStaffMixingCategory.Brewing::getRecipes);
        registerSafely(registration, ModJeiTypes.POINTER_APPLICATION,
                PointerApplicationCategory::getRecipes);
        // 归一化家族：熔炼 / 烟熏共用 BellowsCookingCategory，靠鼓风类型 id 决定数据源与显示类型。
        registerSafely(registration, ModJeiTypes.BELLOWS_BLASTING,
                () -> BellowsCookingCategory.getRecipes(BellowsFanTypes.BLASTING));
        registerSafely(registration, ModJeiTypes.BELLOWS_SMOKING,
                () -> BellowsCookingCategory.getRecipes(BellowsFanTypes.SMOKING));
        registerSafely(registration, ModJeiTypes.HAND_INFUSION_GUN,
                HandInfusionGunCategory::getRecipes);
        registerSafely(registration, ModJeiTypes.HAND_SEQUENCED_ASSEMBLY,
                HandSequencedAssemblyCategory::getRecipes);
        // 合成手套两页（0.8.1）：同一个配方池按 mode / 来源分流。
        registerSafely(registration, ModJeiTypes.HAND_CRAFTING_GLOVE_MANUAL,
                CreateHandMadeJEI::collectCraftingGloveManualRecipes);
        registerSafely(registration, ModJeiTypes.HAND_CRAFTING_GLOVE_MOTORLESS,
                CreateHandMadeJEI::collectCraftingGloveMotorlessRecipes);
        // v2：第三方鼓风类型的独占配方（每个类型一个类别）。
        for (BellowsExclusiveCategory category : exclusiveCategories()) {
            registerSafely(registration, category.getRecipeType(),
                    () -> BellowsExclusiveCategory.getRecipes(category.getFanType()));
        }
    }

    /**
     * 注册「催化剂」：让玩家点游戏内物品能反查到手作工具的类别。
     *
     * <p>手锯两个类别（切削 / 切石）共用同一个物品 —— 就像游戏里同一个手锯既能切削也能切石。
     * 风箱四个类别（熔炼 / 烟熏 / 缠魂 / 洗涤）同理，都挂 {@code ModItems.BELLOWS}；
     * 灌注枪挂 {@code ModItems.INFUSION_GUN}。</p>
     */
    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (!compatEnabled()) {
            return;
        }
        registration.addCraftingStation(ModJeiTypes.HAND_SAW_CUTTING, ModItems.HAND_SAW);
        registration.addCraftingStation(ModJeiTypes.HAND_SAW_STONECUTTING, ModItems.HAND_SAW);
        registration.addCraftingStation(ModJeiTypes.MORTAR_MILLING, ModItems.MORTAR);
        registration.addCraftingStation(ModJeiTypes.CRUSHER_MORTAR_CRUSHING, ModItems.CRUSHER_MORTAR);
        registration.addCraftingStation(ModJeiTypes.HAND_PRESS_DEPOT, ModItems.PRESS_HAMMER);
        registration.addCraftingStation(ModJeiTypes.BELLOWS_HAUNTING, ModItems.BELLOWS);
        registration.addCraftingStation(ModJeiTypes.BELLOWS_SPLASHING, ModItems.BELLOWS);
        registration.addCraftingStation(ModJeiTypes.HAND_PRESS_BASIN, ModItems.PRESS_HAMMER);
        registration.addCraftingStation(ModJeiTypes.STIRRING_STAFF_MIXING, ModItems.STIRRING_STAFF);
        registration.addCraftingStation(ModJeiTypes.STIRRING_STAFF_AUTO_BREWING,
                ModItems.STIRRING_STAFF);
        registration.addCraftingStation(ModJeiTypes.POINTER_APPLICATION, ModItems.POINTER);
        registration.addCraftingStation(ModJeiTypes.BELLOWS_BLASTING, ModItems.BELLOWS);
        registration.addCraftingStation(ModJeiTypes.BELLOWS_SMOKING, ModItems.BELLOWS);
        registration.addCraftingStation(ModJeiTypes.HAND_INFUSION_GUN, ModItems.INFUSION_GUN);
        // 手工组装：6 个可做步骤的工具都能反查这个类别（工作盆类工具不能当步骤执行器，不挂）。
        registration.addCraftingStation(ModJeiTypes.HAND_SEQUENCED_ASSEMBLY, ModItems.PRESS_HAMMER);
        registration.addCraftingStation(ModJeiTypes.HAND_SEQUENCED_ASSEMBLY, ModItems.HAND_SAW);
        registration.addCraftingStation(ModJeiTypes.HAND_SEQUENCED_ASSEMBLY, ModItems.MORTAR);
        registration.addCraftingStation(ModJeiTypes.HAND_SEQUENCED_ASSEMBLY, ModItems.CRUSHER_MORTAR);
        registration.addCraftingStation(ModJeiTypes.HAND_SEQUENCED_ASSEMBLY, ModItems.POINTER);
        registration.addCraftingStation(ModJeiTypes.HAND_SEQUENCED_ASSEMBLY, ModItems.INFUSION_GUN);
        // 0.8.1：合成手套两页都由手套本身触发。
        registration.addCraftingStation(ModJeiTypes.HAND_CRAFTING_GLOVE_MANUAL,
                ModItems.CRAFTING_GLOVE);
        registration.addCraftingStation(ModJeiTypes.HAND_CRAFTING_GLOVE_MOTORLESS,
                ModItems.CRAFTING_GLOVE);
        // v2：第三方类型的独占类别同样由风箱触发。
        for (BellowsExclusiveCategory category : exclusiveCategories()) {
            registration.addCraftingStation(category.getRecipeType(), ModItems.BELLOWS);
        }
    }

    // ==================== 0.8.1 新增：安全注册 + 手套两页 ====================

    /**
     * 逐类别 try/catch 注册（0.8.1 上游新增的护栏）。
     *
     * <p>JEI 的 PluginLoader 只在整个插件这一层 catch：某个类别因为畸形配方抛异常
     * （例如上游 0.8.1 修的 {@code getIngredients().get(0)} 越界）会让<b>整份</b>注册
     * 被当成「插件失败」跳过。这里隔断到单个类别：坏一个只丢一页，其余照常。</p>
     */
    private static <T> void registerSafely(IRecipeRegistration registration, IRecipeType<T> type,
                                           Supplier<List<T>> recipes) {
        try {
            registration.addRecipes(type, recipes.get());
        } catch (Throwable t) {
            CreateHandMade.LOGGER.warn("JEI: failed to register recipes for {}; skipped", type, t);
        }
    }

    /** {@code compat.enable_jei} 开关（读失败时按 true，保持老行为）。 */
    private static boolean compatEnabled() {
        try {
            return ServerConfig.INSTANCE.compatEnableJei.get();
        } catch (Throwable t) {
            return true;
        }
    }

    /** 合成手套 · 手动合成（原版 {@code crafting} + L3 {@code mode = manual}）。 */
    private static List<RecipeHolder<Recipe<CraftingInput>>> collectCraftingGloveManualRecipes() {
        return collectCraftingGloveRecipes(HandMadeCraftingGloveRecipe.Mode.MANUAL);
    }

    /** 合成手套 · 无动力合成（{@code create:mechanical_crafting} + L3 {@code mode = motorless}）。 */
    private static List<RecipeHolder<Recipe<CraftingInput>>> collectCraftingGloveMotorlessRecipes() {
        return collectCraftingGloveRecipes(HandMadeCraftingGloveRecipe.Mode.MOTORLESS);
    }

    /**
     * 手套两页共用的收集器：按 {@code mode} 把手套候选集分成两堆。
     *
     * <p>「无动力合成」收 {@code create:mechanical_crafting} 与 {@code mode = motorless} 的 L3；
     * 「手动合成」照抄 Create 的 {@code automatic_shaped} 页过滤规则 —— 有序配方全收，
     * 无序配方只收原料种类为 1 的。这只是<b>展示</b>过滤，游戏内匹配仍然接受全部
     * {@code CraftingRecipe}。</p>
     */
    @SuppressWarnings("unchecked")
    private static List<RecipeHolder<Recipe<CraftingInput>>> collectCraftingGloveRecipes(
            HandMadeCraftingGloveRecipe.Mode mode) {
        List<RecipeHolder<Recipe<CraftingInput>>> result = new ArrayList<>();
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return result;
        }
        for (RecipeHolder<?> holder : HandMadeRecipePool.getBaseRecipes(HandMadeTool.CRAFTING_GLOVE, level)) {
            Object value = holder.value();
            if (!(value instanceof Recipe<?> recipe)) {
                continue;
            }
            boolean isL3 = recipe instanceof HandMadeCraftingGloveRecipe;
            boolean isMotorless = recipe instanceof MechanicalCraftingRecipe;
            boolean belongs = isL3
                    ? ((HandMadeCraftingGloveRecipe) recipe).mode() == mode
                    : (mode == HandMadeCraftingGloveRecipe.Mode.MOTORLESS) == isMotorless;
            if (!belongs) {
                continue;
            }
            // 对齐 Create 的「自动合成」页：手动合成只看 shaped + 单原料 shapeless
            if (mode == HandMadeCraftingGloveRecipe.Mode.MANUAL
                    && !(recipe instanceof ShapedRecipe)
                    && recipe.placementInfo().ingredients().size() != 1) {
                continue;
            }
            result.add(new RecipeHolder<>(holder.id(), (Recipe<CraftingInput>) recipe));
        }
        return result;
    }
}
