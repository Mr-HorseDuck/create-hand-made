package com.alben.createhandmade.compat.jei;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.config.ClientConfig;
import com.alben.createhandmade.config.SyncedServerConfig;
import com.alben.createhandmade.compat.jei.category.BellowsCookingCategory;
import com.alben.createhandmade.compat.jei.category.BellowsHauntingCategory;
import com.alben.createhandmade.compat.jei.category.BellowsSplashingCategory;
import com.alben.createhandmade.compat.jei.category.CrusherMortarCrushingCategory;
import com.alben.createhandmade.compat.jei.category.HandCraftingGloveCategory;
import com.alben.createhandmade.compat.jei.category.HandInfusionGunCategory;
import com.alben.createhandmade.compat.jei.category.HandPressBasinCategory;
import com.alben.createhandmade.compat.jei.category.HandPressDepotCategory;
import com.alben.createhandmade.compat.jei.category.HandSawCategory;
import com.alben.createhandmade.compat.jei.category.HandSawStonecuttingCategory;
import com.alben.createhandmade.compat.jei.category.HandSequencedAssemblyCategory;
import com.alben.createhandmade.compat.jei.category.MortarMillingCategory;
import com.alben.createhandmade.compat.jei.category.PointerApplicationCategory;
import com.alben.createhandmade.compat.jei.category.StirringStaffMixingCategory;
import com.alben.createhandmade.registry.ModItems;
import com.alben.createhandmade.recipe.HandMadeCraftingGloveRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.alben.createhandmade.recipe.HandMadeToolRecipeLike;
import com.alben.createhandmade.recipe.ToolType;
import com.alben.createhandmade.compat.jei.category.BellowsExclusiveCategory;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.compat.jei.CreateJEI;
import com.simibubi.create.compat.jei.DoubleItemIcon;
import com.simibubi.create.compat.jei.EmptyBackground;
import com.simibubi.create.compat.jei.category.BlockCuttingCategory;
import com.simibubi.create.compat.jei.category.BlockCuttingCategory.CondensedBlockCuttingRecipe;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.compat.jei.category.SpoutCategory;
import com.simibubi.create.content.fluids.potion.PotionMixingRecipes;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import com.simibubi.create.content.kinetics.crusher.AbstractCrushingRecipe;
import com.simibubi.create.content.kinetics.crusher.CrushingRecipe;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.simibubi.create.content.kinetics.fan.processing.HauntingRecipe;
import com.simibubi.create.content.kinetics.fan.processing.SplashingRecipe;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.kinetics.press.PressingRecipe;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.infrastructure.config.AllConfigs;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraftforge.items.wrapper.RecipeWrapper;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

@JeiPlugin
public class CreateHandMadeJEI implements IModPlugin {

    private static final ResourceLocation UID =
            new ResourceLocation(CreateHandMade.MODID, "jei_plugin");

    private final List<CreateRecipeCategory<?>> allCategories = new ArrayList<>();
    private IIngredientManager ingredientManager;

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        allCategories.clear();
        // 客户端配置 disable.jei = true 时完全不注册：allCategories 留空，
        // registerRecipes / registerRecipeCatalysts 里的 forEach 自然什么都不做。
        if (!compatEnabled()) {
            CreateHandMade.LOGGER.info("[HandMade-JEI] 已在配置中关闭（disable.jei = true），跳过全部配方注册");
            return;
        }
        // ==================== 手锯切削 ====================
        CreateRecipeCategory.Info<CuttingRecipe> handSawInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.HAND_SAW_CUTTING,
                Component.translatable("jei.create_hand_made.hand_saw"),
                new EmptyBackground(177, 55),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.HAND_SAW.get()),
                        () -> new ItemStack(Items.OAK_LOG)),
                CreateHandMadeJEI::collectHandSawRecipes,
                List.of(() -> new ItemStack(ModItems.HAND_SAW.get()))
        );
        allCategories.add(new HandSawCategory(handSawInfo));

        // ==================== 手锯切石 ====================
        CreateRecipeCategory.Info<CondensedBlockCuttingRecipe> handSawStonecuttingInfo =
                new CreateRecipeCategory.Info<>(
                        ModJeiTypes.HAND_SAW_STONECUTTING,
                        Component.translatable("jei.create_hand_made.hand_saw_stonecutting"),
                        new EmptyBackground(177, 70),
                        new DoubleItemIcon(
                                () -> new ItemStack(ModItems.HAND_SAW.get()),
                                () -> new ItemStack(Items.STONECUTTER)),
                        CreateHandMadeJEI::collectHandSawStonecuttingRecipes,
                        List.of(() -> new ItemStack(ModItems.HAND_SAW.get()))
                );
        allCategories.add(new HandSawStonecuttingCategory(handSawStonecuttingInfo));

        // ==================== 冲压锤 · 置物台 ====================
        CreateRecipeCategory.Info<PressingRecipe> handPressDepotInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.HAND_PRESS_DEPOT,
                Component.translatable("jei.create_hand_made.hand_press_depot"),
                new EmptyBackground(177, 55),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.PRESS_HAMMER.get()),
                        () -> new ItemStack(AllItems.IRON_SHEET.get())),
                CreateHandMadeJEI::collectPressingRecipes,
                List.of(
                        () -> new ItemStack(ModItems.PRESS_HAMMER.get()),
                        () -> new ItemStack(AllBlocks.DEPOT.get()),
                        () -> new ItemStack(AllItems.BELT_CONNECTOR.get()))
        );
        allCategories.add(new HandPressDepotCategory(handPressDepotInfo));

        // ==================== 冲压锤 · 工作盆（打包） ====================
        CreateRecipeCategory.Info<BasinRecipe> handPressBasinInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.HAND_PRESS_BASIN,
                Component.translatable("jei.create_hand_made.hand_press_basin"),
                new EmptyBackground(177, 103),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.PRESS_HAMMER.get()),
                        () -> new ItemStack(AllBlocks.BASIN.get())),
                CreateHandMadeJEI::collectCompactingRecipes,
                List.of(
                        () -> new ItemStack(ModItems.PRESS_HAMMER.get()),
                        () -> new ItemStack(AllBlocks.BASIN.get()))
        );
        allCategories.add(HandPressBasinCategory.standard(handPressBasinInfo));

        // ==================== 冲压锤 · 工作盆（自动摆放） ====================
        CreateRecipeCategory.Info<BasinRecipe> handPressBasinAutoSquareInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.HAND_PRESS_BASIN_AUTO_SQUARE,
                Component.translatable("jei.create_hand_made.hand_press_basin_auto_square"),
                new EmptyBackground(177, 85),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.PRESS_HAMMER.get()),
                        () -> new ItemStack(Items.CRAFTING_TABLE)),
                CreateHandMadeJEI::collectAutoSquareRecipes,
                List.of(
                        () -> new ItemStack(ModItems.PRESS_HAMMER.get()),
                        () -> new ItemStack(AllBlocks.BASIN.get()))
        );
        allCategories.add(HandPressBasinCategory.autoSquare(handPressBasinAutoSquareInfo));

        // ==================== 灌注枪 · 注液 ====================
        CreateRecipeCategory.Info<FillingRecipe> handInfusionGunInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.HAND_INFUSION_GUN,
                Component.translatable("jei.create_hand_made.hand_infusion_gun"),
                new EmptyBackground(177, 70),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.INFUSION_GUN.get()),
                        () -> new ItemStack(Items.WATER_BUCKET)),
                this::collectInfusionGunRecipes,
                List.of(
                        () -> new ItemStack(ModItems.INFUSION_GUN.get()),
                        () -> new ItemStack(AllBlocks.DEPOT.get()),
                        () -> new ItemStack(AllItems.BELT_CONNECTOR.get()))
        );
        allCategories.add(new HandInfusionGunCategory(handInfusionGunInfo));

        // ==================== 研钵 · 研磨 ====================
        CreateRecipeCategory.Info<AbstractCrushingRecipe> mortarMillingInfo =
                new CreateRecipeCategory.Info<>(
                        ModJeiTypes.MORTAR_MILLING,
                        Component.translatable("jei.create_hand_made.mortar_milling"),
                        new EmptyBackground(177, 55),
                        new DoubleItemIcon(
                                () -> new ItemStack(ModItems.MORTAR.get()),
                                () -> new ItemStack(AllItems.WHEAT_FLOUR.get())),
                        CreateHandMadeJEI::collectMillingRecipes,
                        List.of(() -> new ItemStack(ModItems.MORTAR.get()))
                );
        allCategories.add(new MortarMillingCategory(mortarMillingInfo));

        // ==================== 碾钵 · 粉碎（含研磨备选） ====================
        CreateRecipeCategory.Info<AbstractCrushingRecipe> crusherMortarCrushingInfo =
                new CreateRecipeCategory.Info<>(
                        ModJeiTypes.CRUSHER_MORTAR_CRUSHING,
                        Component.translatable("jei.create_hand_made.crusher_mortar_crushing"),
                        new EmptyBackground(177, 70),
                        new DoubleItemIcon(
                                () -> new ItemStack(ModItems.CRUSHER_MORTAR.get()),
                                () -> new ItemStack(AllItems.CRUSHED_GOLD.get())),
                        CreateHandMadeJEI::collectCrushingRecipes,
                        List.of(() -> new ItemStack(ModItems.CRUSHER_MORTAR.get()))
                );
        allCategories.add(new CrusherMortarCrushingCategory(crusherMortarCrushingInfo));

        // ==================== 搅拌杖 · 混合 ====================
        CreateRecipeCategory.Info<BasinRecipe> stirringStaffInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.STIRRING_STAFF_MIXING,
                Component.translatable("jei.create_hand_made.stirring_staff_mixing"),
                new EmptyBackground(177, 103),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.STIRRING_STAFF.get()),
                        () -> new ItemStack(AllBlocks.BASIN.get())),
                CreateHandMadeJEI::collectMixingRecipes,
                List.of(
                        () -> new ItemStack(ModItems.STIRRING_STAFF.get()),
                        () -> new ItemStack(AllBlocks.BASIN.get()))
        );
        allCategories.add(StirringStaffMixingCategory.standard(stirringStaffInfo));

        // ==================== 搅拌杖 · 自动无序合成 ====================
        CreateRecipeCategory.Info<BasinRecipe> stirringStaffAutoShapelessInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.STIRRING_STAFF_AUTO_SHAPELESS,
                Component.translatable("jei.create_hand_made.stirring_staff_auto_shapeless"),
                new EmptyBackground(177, 85),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.STIRRING_STAFF.get()),
                        () -> new ItemStack(Items.CRAFTING_TABLE)),
                CreateHandMadeJEI::collectAutoShapelessRecipes,
                List.of(
                        () -> new ItemStack(ModItems.STIRRING_STAFF.get()),
                        () -> new ItemStack(AllBlocks.BASIN.get()))
        );
        allCategories.add(StirringStaffMixingCategory.autoShapeless(stirringStaffAutoShapelessInfo));

        // ==================== 搅拌杖 · 自动酿造 ====================
        CreateRecipeCategory.Info<BasinRecipe> stirringStaffAutoBrewingInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.STIRRING_STAFF_AUTO_BREWING,
                Component.translatable("jei.create_hand_made.stirring_staff_auto_brewing"),
                new EmptyBackground(177, 103),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.STIRRING_STAFF.get()),
                        () -> new ItemStack(Items.BREWING_STAND)),
                CreateHandMadeJEI::collectAutoBrewingRecipes,
                List.of(
                        () -> new ItemStack(ModItems.STIRRING_STAFF.get()),
                        () -> new ItemStack(AllBlocks.BASIN.get()))
        );
        allCategories.add(StirringStaffMixingCategory.autoBrewing(stirringStaffAutoBrewingInfo));

        // ==================== 指杆 · 应用 ====================
        CreateRecipeCategory.Info<ItemApplicationRecipe> pointerApplicationInfo =
                new CreateRecipeCategory.Info<>(
                        ModJeiTypes.POINTER_APPLICATION,
                        Component.translatable("jei.create_hand_made.pointer_application"),
                        new EmptyBackground(177, 70),
                        new DoubleItemIcon(
                                () -> new ItemStack(ModItems.POINTER.get()),
                                () -> new ItemStack(AllBlocks.DEPOT.get())),
                        CreateHandMadeJEI::collectPointerRecipes,
                        List.of(
                                () -> new ItemStack(ModItems.POINTER.get()),
                                () -> new ItemStack(AllBlocks.DEPOT.get()),
                                () -> new ItemStack(AllItems.BELT_CONNECTOR.get()))
                );
        allCategories.add(new PointerApplicationCategory(pointerApplicationInfo));

        // ==================== 风箱 · 熔炼 ====================
        CreateRecipeCategory.Info<AbstractCookingRecipe> bellowsBlastingInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.BELLOWS_BLASTING,
                Component.translatable("jei.create_hand_made.bellows_blasting"),
                new EmptyBackground(177, 70),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.BELLOWS.get()),
                        () -> new ItemStack(Items.LAVA_BUCKET)),
                CreateHandMadeJEI::collectBellowsBlastingRecipes,
                List.of(
                        () -> new ItemStack(ModItems.BELLOWS.get()),
                        () -> new ItemStack(AllBlocks.DEPOT.get()),
                        () -> new ItemStack(AllItems.BELT_CONNECTOR.get()))
        );
        allCategories.add(new BellowsCookingCategory(bellowsBlastingInfo,
                () -> BellowsMediaRegistry.getMediaFor(AllFanProcessingTypes.BLASTING)));

        // ==================== 风箱 · 烟熏 ====================
        CreateRecipeCategory.Info<AbstractCookingRecipe> bellowsSmokingInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.BELLOWS_SMOKING,
                Component.translatable("jei.create_hand_made.bellows_smoking"),
                new EmptyBackground(177, 70),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.BELLOWS.get()),
                        () -> new ItemStack(Items.CAMPFIRE)),
                CreateHandMadeJEI::collectBellowsSmokingRecipes,
                List.of(
                        () -> new ItemStack(ModItems.BELLOWS.get()),
                        () -> new ItemStack(AllBlocks.DEPOT.get()),
                        () -> new ItemStack(AllItems.BELT_CONNECTOR.get()))
        );
        allCategories.add(new BellowsCookingCategory(bellowsSmokingInfo,
                () -> BellowsMediaRegistry.getMediaFor(AllFanProcessingTypes.SMOKING)));

        // ==================== 风箱 · 缠魂 ====================
        CreateRecipeCategory.Info<HauntingRecipe> bellowsHauntingInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.BELLOWS_HAUNTING,
                Component.translatable("jei.create_hand_made.bellows_haunting"),
                new EmptyBackground(177, 70),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.BELLOWS.get()),
                        () -> new ItemStack(Items.SOUL_CAMPFIRE)),
                CreateHandMadeJEI::collectBellowsHauntingRecipes,
                List.of(
                        () -> new ItemStack(ModItems.BELLOWS.get()),
                        () -> new ItemStack(AllBlocks.DEPOT.get()),
                        () -> new ItemStack(AllItems.BELT_CONNECTOR.get()))
        );
        allCategories.add(new BellowsHauntingCategory(bellowsHauntingInfo,
                () -> BellowsMediaRegistry.getMediaFor(AllFanProcessingTypes.HAUNTING)));

        // ==================== 风箱 · 洗涤 ====================
        CreateRecipeCategory.Info<SplashingRecipe> bellowsSplashingInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.BELLOWS_SPLASHING,
                Component.translatable("jei.create_hand_made.bellows_splashing"),
                new EmptyBackground(177, 70),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.BELLOWS.get()),
                        () -> new ItemStack(Items.WATER_BUCKET)),
                CreateHandMadeJEI::collectBellowsSplashingRecipes,
                List.of(
                        () -> new ItemStack(ModItems.BELLOWS.get()),
                        () -> new ItemStack(AllBlocks.DEPOT.get()),
                        () -> new ItemStack(AllItems.BELT_CONNECTOR.get()))
        );
                allCategories.add(new BellowsSplashingCategory(bellowsSplashingInfo,
                () -> BellowsMediaRegistry.getMediaFor(AllFanProcessingTypes.SPLASHING)));

            // ==================== 风箱 · 第三方兼容 ====================
        CreateRecipeCategory.Info<HandMadeRecipes.Bellows> bellowsExclusiveInfo =
                new CreateRecipeCategory.Info<HandMadeRecipes.Bellows>(
                        ModJeiTypes.BELLOWS_EXCLUSIVE,
                        Component.translatable("jei.create_hand_made.bellows_exclusive"),
                        new EmptyBackground(177, 85),
                        new DoubleItemIcon(
                                () -> new ItemStack(ModItems.BELLOWS.get()),
                                () -> new ItemStack(Items.FIRE_CHARGE)),
                        BellowsExclusiveCategory::collectThirdPartyRecipes,
                        List.of(
                                () -> new ItemStack(ModItems.BELLOWS.get()),
                                () -> new ItemStack(AllBlocks.DEPOT.get()),
                                () -> new ItemStack(AllItems.BELT_CONNECTOR.get()))
                );
        CreateHandMade.LOGGER.info("[HandMade-JEI] before exclusive add, size={}", allCategories.size());
        // 禁用第三方风箱兼容时不注册该分类页（配方收集也一并跳过）
        if (!SyncedServerConfig.isBellowsThirdPartyDisabled()) {
            allCategories.add(new BellowsExclusiveCategory(bellowsExclusiveInfo));
        }
        CreateHandMade.LOGGER.info("[HandMade-JEI] after exclusive add, size={}", allCategories.size());      
        CreateHandMade.LOGGER.info("[HandMade-JEI] before register, size={}", allCategories.size());
        // ==================== 手工组装（L3 独占序列组装） ====================
        // 独立 RecipeType：create_hand_made:hand_sequenced_assembly。
        // 机器读不到它，只有本模组的手搓工具会推进；JEI 里单独一页展示
        // 「起始原料 → 每一步用的工具 + 额外原料 → 产物」。
        CreateRecipeCategory.Info<HandMadeSequencedAssemblyRecipe> handSequencedAssemblyInfo =
                new CreateRecipeCategory.Info<>(
                        ModJeiTypes.HAND_SEQUENCED_ASSEMBLY,
                        Component.translatable("jei.create_hand_made.hand_sequenced_assembly"),
                        // 与 Create 自己的序列组装类别同尺寸（180×115），坐标系可以逐像素对照
                        new EmptyBackground(180, 115),
                        new DoubleItemIcon(
                                () -> new ItemStack(AllItems.PRECISION_MECHANISM.get()),
                                () -> new ItemStack(AllItems.BRASS_HAND.get())),
                        CreateHandMadeJEI::collectHandSequencedAssemblyRecipes,
                        List.<java.util.function.Supplier<? extends ItemStack>>of(
                                () -> new ItemStack(ModItems.PRESS_HAMMER.get()),
                                () -> new ItemStack(ModItems.HAND_SAW.get()),
                                () -> new ItemStack(ModItems.INFUSION_GUN.get()),
                                () -> new ItemStack(ModItems.POINTER.get()),
                                () -> new ItemStack(ModItems.MORTAR.get()),
                                () -> new ItemStack(ModItems.CRUSHER_MORTAR.get()),
                                () -> new ItemStack(AllBlocks.DEPOT.get()),
                                () -> new ItemStack(AllItems.BELT_CONNECTOR.get()))
                );
        // 禁用三层配方系统时不注册该分类页
        if (!HandMadeRecipePool.isL3RecipesDisabled()) {
            allCategories.add(new HandSequencedAssemblyCategory(handSequencedAssemblyInfo));
        }

        // 合成手套两页：手动（原版 crafting + L3 manual）/ 无动力（mechanical_crafting + L3 motorless）
        // 版式与 Create 动力合成器类别一致（网格 + 置物台小图 + 置物台数量），见 HandCraftingGloveCategory
        CreateRecipeCategory.Info<CraftingRecipe> handCraftingGloveManualInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.HAND_CRAFTING_GLOVE_MANUAL,
                Component.translatable("jei.create_hand_made.hand_crafting_glove_manual"),
                new EmptyBackground(177, 107),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.CRAFTING_GLOVE.get()),
                        () -> new ItemStack(AllBlocks.DEPOT.get())),
                CreateHandMadeJEI::collectCraftingGloveManualRecipes,
                List.<java.util.function.Supplier<? extends ItemStack>>of(
                        () -> new ItemStack(ModItems.CRAFTING_GLOVE.get()),
                        () -> new ItemStack(AllBlocks.DEPOT.get()))
        );
        allCategories.add(new HandCraftingGloveCategory(handCraftingGloveManualInfo));

        CreateRecipeCategory.Info<CraftingRecipe> handCraftingGloveMotorlessInfo = new CreateRecipeCategory.Info<>(
                ModJeiTypes.HAND_CRAFTING_GLOVE_MOTORLESS,
                Component.translatable("jei.create_hand_made.hand_crafting_glove_motorless"),
                new EmptyBackground(177, 107),
                new DoubleItemIcon(
                        () -> new ItemStack(ModItems.CRAFTING_GLOVE.get()),
                        () -> new ItemStack(AllBlocks.MECHANICAL_CRAFTER.get())),
                CreateHandMadeJEI::collectCraftingGloveMotorlessRecipes,
                List.<java.util.function.Supplier<? extends ItemStack>>of(
                        () -> new ItemStack(ModItems.CRAFTING_GLOVE.get()),
                        () -> new ItemStack(AllBlocks.DEPOT.get()))
        );
        allCategories.add(new HandCraftingGloveCategory(handCraftingGloveMotorlessInfo));

        registration.addRecipeCategories(allCategories.toArray(CreateRecipeCategory[]::new));
        
    }

        private static boolean compatEnabled() {
        try {
            // 客户端本地配置：disable.jei（默认 false = 启用）
            return !ClientConfig.INSTANCE.disableJei.get();
        } catch (Throwable t) {
            return true;
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        this.ingredientManager = registration.getIngredientManager();
        allCategories.forEach(c -> c.registerRecipes(registration));
    }

    // ==================== 配方收集 ====================
        @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        // ★ disable.jei 时连催化剂也不注入：registerRecipeCatalysts 与 registerCategories 是两次独立的
        //   for-each 回调，JEI 无条件调用；以前只门控了分类，第三方鼓风类别里照样被塞进风箱催化剂（审计 P2 #12）
        if (!compatEnabled()) return;
        allCategories.forEach(c -> c.registerCatalysts(registration));
        registerThirdPartyFanCatalysts(registration);
    }

    
    /**
     * 把风箱注册成第三方模组鼓风类别的催化剂。
     *
     * <p>遍历 Create 的 FAN_PROCESSING_TYPE 注册表拼候选 UID
     * （{@code <ns>:fan_<name>} 和 {@code <ns>:<name>}），
     * 再用 {@code getAllRecipeTypes} 匹配 JEI 已注册的类别。</p>
     *
     * <p>不用 {@code getRecipeType(uid)}：JEI 15.20.0.106 对不存在的 UID 可能抛异常。</p>
     */
    private void registerThirdPartyFanCatalysts(IRecipeCatalystRegistration registration) {
        // disable.bellows_third_party：第三方鼓风兼容被关掉时，不要再往第三方模组的
        // 鼓风类别里塞风箱催化剂（分类本身已经在 registerCategories 里跳过了，
        // 但催化剂这条路径以前没门控，关掉开关后仍会污染别人的类别页）。
        if (SyncedServerConfig.isBellowsThirdPartyDisabled()) {
            return;
        }
        ItemStack bellows = new ItemStack(ModItems.BELLOWS.get());
        Set<ResourceLocation> registered = new HashSet<>();

        // 候选 UID
        Set<ResourceLocation> candidates = new HashSet<>();
        for (ResourceLocation fanTypeId : com.simibubi.create.api.registry.CreateBuiltInRegistries
                .FAN_PROCESSING_TYPE.keySet()) {
            String ns = fanTypeId.getNamespace();
            String name = fanTypeId.getPath();
            if (ns.equals("create") && List.of("blasting", "smoking", "haunting", "splashing").contains(name)) {
                continue;
            }
            candidates.add(new ResourceLocation(ns, "fan_" + name));
            candidates.add(new ResourceLocation(ns, name));
        }

        // 遍历 JEI 已注册类别，用候选集合匹配
        for (mezz.jei.api.recipe.RecipeType<?> type : registration.getJeiHelpers()
                .getAllRecipeTypes().toList()) {
            ResourceLocation uid = type.getUid();
            if (!candidates.contains(uid)) continue;
            if (!registered.add(uid)) continue;

            registration.addRecipeCatalyst(bellows, type);

            // 反推 fan_type id，注册介质
            ResourceLocation fanTypeId = uid.getPath().startsWith("fan_")
                    ? new ResourceLocation(uid.getNamespace(), uid.getPath().substring(4))
                    : uid;
            for (ItemStack media : BellowsMediaRegistry.getMediaFor(fanTypeId)) {
                if (!media.isEmpty()) {
                    registration.addRecipeCatalyst(media, type);
                }
            }
        }

        if (CreateHandMade.LOGGER.isDebugEnabled()) {
            CreateHandMade.LOGGER.debug(
                    "[HandMade] Registered bellows catalyst into {} third-party fan categories: {}",
                    registered.size(), registered);
        }
    }

    /**
     * 手锯切削：L1（CuttingRecipe）+ L3（HandMadeRecipes.Cutting extends CuttingRecipe）。
     */
    private static List<CuttingRecipe> collectHandSawRecipes() {
        List<CuttingRecipe> result = new ArrayList<>();

        // L1：Create 的切削
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.CUTTING.getType())) {
            if (r instanceof CuttingRecipe c) result.add(c);
        }

        // L3：独立 type（HandMadeRecipes.Cutting 也是 CuttingRecipe 子类）
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (Recipe<?> r : level.getRecipeManager()
                    .getAllRecipesFor(HandMadeRecipeTypes.TOOL_RECIPE.get())) {
                if (!(r instanceof CuttingRecipe c)) continue;
                if (!(r instanceof HandMadeToolRecipeLike like)) continue;
                if (like.getTool() != ToolType.HAND_SAW) continue;
                result.add(c);
            }
        }

        return filtered(ToolType.HAND_SAW, result);
    }

    /**
     * 手锯切石：L1（原版 minecraft:stonecutting）+ L3（HandMadeRecipes.Stonecutting）。
     */
    private static List<CondensedBlockCuttingRecipe> collectHandSawStonecuttingRecipes() {
        List<Recipe<?>> recipes = new ArrayList<>();

        // ★ 与服务端同一道门：Create 的 allowStonecuttingOnSaw 关掉时，手锯一条切石都做不了，
        //   查看器里也不该列出（L3 那条在 HandMadeRecipePool 里已经跟着这个开关走，
        //   但 L1 是从 Create 的罐装配方里直接捞的，以前没过滤）。
        if (!allowsStonecutting()) {
            return List.of();
        }

        // L1：原版切石
        for (Recipe<?> r : CreateJEI.getTypedRecipes(RecipeType.STONECUTTING)) {
            if (r instanceof StonecutterRecipe) recipes.add(r);
        }

        // L3：独立 type 的切石
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (HandMadeRecipes.Stonecutting r : level.getRecipeManager()
                    .getAllRecipesFor(HandMadeRecipeTypes.STONECUTTING_RECIPE.get())) {
                recipes.add(r);
            }
        }

        return BlockCuttingCategory.condenseRecipes(
                filtered(ToolType.HAND_SAW_STONECUTTING, recipes));
    }

    /** 与 {@code HandMadeRecipePool} / {@code HandSawItem} 同一判定；配置未加载时按开启处理。 */
    private static boolean allowsStonecutting() {
        try {
            return com.simibubi.create.infrastructure.config.AllConfigs.server()
                    .recipes.allowStonecuttingOnSaw.get();
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * 冲压锤 · 置物台：L1（PressingRecipe）+ L3（HandMadeRecipes.Pressing extends PressingRecipe）。
     */
    private static List<PressingRecipe> collectPressingRecipes() {
        List<PressingRecipe> result = new ArrayList<>();

        // L1
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.PRESSING.getType())) {
            if (r instanceof PressingRecipe p) result.add(p);
        }

        // L3
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (Recipe<?> r : level.getRecipeManager()
                    .getAllRecipesFor(HandMadeRecipeTypes.TOOL_RECIPE.get())) {
                if (!(r instanceof PressingRecipe p)) continue;
                if (!(r instanceof HandMadeToolRecipeLike like)) continue;
                if (like.getTool() != ToolType.PRESS_HAMMER_DEPOT) continue;
                result.add(p);
            }
        }

        return filtered(ToolType.PRESS_HAMMER_DEPOT, result);
    }

    private static List<BasinRecipe> collectCompactingRecipes() {
        List<BasinRecipe> result = new ArrayList<>();
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.COMPACTING.getType())) {
            if (r instanceof BasinRecipe b) result.add(b);
        }
        return filtered(ToolType.PRESS_HAMMER_BASIN, result);
    }

    private static List<BasinRecipe> collectAutoSquareRecipes() {
        List<BasinRecipe> result = new ArrayList<>();
        if (!AllConfigs.server().recipes.allowShapedSquareInPress.get()) return result;

        // 转换后的 BasinRecipe 是临时对象、不在 RecipeManager 里（反查不到 ID），
        // 所以要在转换前按「原始合成配方」的 ID 过 L2。
        var level = Minecraft.getInstance().level;

        for (Recipe<?> r : CreateJEI.getTypedRecipes(RecipeType.CRAFTING)) {
            if (!(r instanceof CraftingRecipe cr)) continue;
            if (cr instanceof MechanicalCraftingRecipe) continue;
            if (!MechanicalPressBlockEntity.canCompress(cr)) continue;
            if (AllRecipeTypes.shouldIgnoreInAutomation(cr)) continue;
            if (level != null
                    && !HandMadeRecipePool.isAvailable(ToolType.PRESS_HAMMER_BASIN, level, cr)) {
                continue;
            }
            result.add(BasinRecipe.convertShapeless(cr));
        }
        return result;
    }

    /**
     * 灌注枪 · 注液：L1（FillingRecipe）+ L3（HandMadeRecipes.Filling extends FillingRecipe）。
     */
    private List<FillingRecipe> collectInfusionGunRecipes() {
        List<FillingRecipe> result = new ArrayList<>();

        // L1
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.FILLING.getType())) {
            if (r instanceof FillingRecipe f) result.add(f);
        }
        if (ingredientManager != null) {
            SpoutCategory.consumeRecipes(result::add, ingredientManager);
        }

        // L3
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (Recipe<?> r : level.getRecipeManager()
                    .getAllRecipesFor(HandMadeRecipeTypes.TOOL_RECIPE.get())) {
                if (!(r instanceof FillingRecipe f)) continue;
                if (!(r instanceof HandMadeToolRecipeLike like)) continue;
                if (like.getTool() != ToolType.INFUSION_GUN) continue;
                result.add(f);
            }
        }

        return filtered(ToolType.INFUSION_GUN, result);
    }

    /**
     * 研钵研磨：L1（MillingRecipe）+ L3（HandMadeRecipes.Crushing）
     * 公共父类型是 AbstractCrushingRecipe。
     */
    private static List<AbstractCrushingRecipe> collectMillingRecipes() {
        List<AbstractCrushingRecipe> result = new ArrayList<>();

        // L1：Create 的 MILLING
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.MILLING.getType())) {
            if (r instanceof AbstractCrushingRecipe m) result.add(m);
        }

        // L3：独立 type（tool=mortar）
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (Recipe<?> r : level.getRecipeManager()
                    .getAllRecipesFor(HandMadeRecipeTypes.TOOL_RECIPE.get())) {
                if (!(r instanceof AbstractCrushingRecipe acr)) continue;
                if (!(r instanceof HandMadeToolRecipeLike like)) continue;
                if (like.getTool() != ToolType.MORTAR) continue;
                result.add(acr);
            }
        }

        return filtered(ToolType.MORTAR, result);
    }

    /**
     * 碾钵粉碎：L1（CrushingRecipe + MillingRecipe）+ L3（HandMadeRecipes.Crushing）。
     */
    private static List<AbstractCrushingRecipe> collectCrushingRecipes() {
        List<AbstractCrushingRecipe> result = new ArrayList<>();

        // L1：Create 的 CRUSHING
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.CRUSHING.getType())) {
            if (r instanceof AbstractCrushingRecipe c) result.add(c);
        }
        // L1：Create 的 MILLING（备选）
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.MILLING.getType())) {
            if (r instanceof AbstractCrushingRecipe m) result.add(m);
        }

        // L3：独立 type（tool=crusher_mortar 或 mortar）
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (Recipe<?> r : level.getRecipeManager()
                    .getAllRecipesFor(HandMadeRecipeTypes.TOOL_RECIPE.get())) {
                if (!(r instanceof AbstractCrushingRecipe acr)) continue;
                if (!(r instanceof HandMadeToolRecipeLike like)) continue;
                ToolType owner = like.getTool();
                if (owner != ToolType.CRUSHER_MORTAR && owner != ToolType.MORTAR) continue;
                result.add(acr);
            }
        }

        return filtered(ToolType.CRUSHER_MORTAR, result);
    }

    private static List<BasinRecipe> collectMixingRecipes() {
        List<BasinRecipe> result = new ArrayList<>();
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.MIXING.getType())) {
            if (r instanceof BasinRecipe b) result.add(b);
        }
        return filtered(ToolType.STIRRING_STAFF, result);
    }

    private static List<BasinRecipe> collectAutoShapelessRecipes() {
        List<BasinRecipe> result = new ArrayList<>();
        if (!AllConfigs.server().recipes.allowShapelessInMixer.get()) return result;

        // 同 collectAutoSquareRecipes：转换产物没有配方 ID，按原始合成配方判 L2
        var level = Minecraft.getInstance().level;

        for (Recipe<?> r : CreateJEI.getTypedRecipes(RecipeType.CRAFTING)) {
            if (!(r instanceof CraftingRecipe cr)) continue;
            if (cr instanceof ShapedRecipe) continue;
            if (cr.getIngredients().size() <= 1) continue;
            if (MechanicalPressBlockEntity.canCompress(cr)) continue;
            if (AllRecipeTypes.shouldIgnoreInAutomation(cr)) continue;
            if (level != null
                    && !HandMadeRecipePool.isAvailable(ToolType.STIRRING_STAFF, level, cr)) {
                continue;
            }
            result.add(BasinRecipe.convertShapeless(cr));
        }
        return result;
    }

    private static List<BasinRecipe> collectAutoBrewingRecipes() {
        List<BasinRecipe> result = new ArrayList<>();
        if (!AllConfigs.server().recipes.allowBrewingInMixer.get()) return result;

        result.addAll(PotionMixingRecipes.ALL);
        return result;
    }

    /**
     * 指杆 · 应用：L1（ItemApplicationRecipe）+ L3（HandMadeRecipes.Application extends ItemApplicationRecipe）。
     */
    private static List<ItemApplicationRecipe> collectPointerRecipes() {
        List<ItemApplicationRecipe> result = new ArrayList<>();

        // L1：Create 的 DEPLOYING
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.DEPLOYING.getType())) {
            if (r instanceof ItemApplicationRecipe ra) result.add(ra);
        }
        // L1：Create 的 ITEM_APPLICATION
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.ITEM_APPLICATION.getType())) {
            if (r instanceof ItemApplicationRecipe ra) result.add(ra);
        }

        // L3：独立 type
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (Recipe<?> r : level.getRecipeManager()
                    .getAllRecipesFor(HandMadeRecipeTypes.TOOL_RECIPE.get())) {
                if (!(r instanceof ItemApplicationRecipe iar)) continue;
                if (!(r instanceof HandMadeToolRecipeLike like)) continue;
                if (like.getTool() != ToolType.POINTER) continue;
                result.add(iar);
            }
        }

        return filtered(ToolType.POINTER, result);
    }


    /**
     * 手工组装：直接取 {@code create_hand_made:hand_sequenced_assembly} 这个桶。
     *
     * <p>与本类其余收集器不同：那些要拼 L1（Create 原生配方）+ L3（本模组独占），
     * 而序列组装本身就是我们自己的类型，桶里全是自己的配方，不需要代理或去重。</p>
     */
    private static List<HandMadeSequencedAssemblyRecipe> collectHandSequencedAssemblyRecipes() {
        if (HandMadeRecipePool.isL3RecipesDisabled()) return List.of();
        var level = Minecraft.getInstance().level;
        if (level == null) return List.of();
        return new ArrayList<>(level.getRecipeManager()
                .getAllRecipesFor(HandMadeSequencedAssemblyRecipe.recipeType()));
    }

    /**
     * 合成手套 · 手动合成页：原版有序/无序配方 + L3 {@code crafting_glove_recipe}（{@code mode = manual}）。
     *
     * <p>手动页只收「能照着网格摆出来」的配方：有序配方（{@link ShapedRecipe}）与单原料无序配方
     * （{@code getIngredients().size() == 1}，手套按 1×1 网格找它）。多原料无序配方需要玩家
     * 自己猜顺序，手套的手动模式不按无序集合匹配，所以不显示。</p>
     */
    private static List<CraftingRecipe> collectCraftingGloveManualRecipes() {
        return collectCraftingGloveRecipes(HandMadeCraftingGloveRecipe.Mode.MANUAL);
    }

    /**
     * 合成手套 · 无动力合成页：{@code create:mechanical_crafting} + L3 {@code mode = motorless}。
     *
     * <p>这些配方需要「动力合成器级」的网格（可不镜像 / 可任意尺寸），手套只是照着网格
     * 执行，所以单独一页与手动页区分。</p>
     */
    private static List<CraftingRecipe> collectCraftingGloveMotorlessRecipes() {
        return collectCraftingGloveRecipes(HandMadeCraftingGloveRecipe.Mode.MOTORLESS);
    }

    private static List<CraftingRecipe> collectCraftingGloveRecipes(HandMadeCraftingGloveRecipe.Mode mode) {
        List<CraftingRecipe> result = new ArrayList<>();
        var level = Minecraft.getInstance().level;
        if (level == null) return result;
        // 与游戏内同一口径：先过 L2（数据包 / KubeJS 禁用），再按 mode 分堆
        for (Recipe<?> value : filtered(ToolType.CRAFTING_GLOVE,
                HandMadeRecipePool.collectCraftingGlove(level))) {
            if (!(value instanceof CraftingRecipe crafting)) continue;
            boolean isL3 = value instanceof HandMadeCraftingGloveRecipe;
            boolean isMotorless = value instanceof MechanicalCraftingRecipe;
            boolean belongs = isL3
                    ? ((HandMadeCraftingGloveRecipe) value).mode() == mode
                    : (mode == HandMadeCraftingGloveRecipe.Mode.MOTORLESS) == isMotorless;
            if (!belongs) continue;
            // 手动页不显示多原料无序配方（手套按网格摆，无序集合没有可摆的格位）
            if (mode == HandMadeCraftingGloveRecipe.Mode.MANUAL
                    && !(crafting instanceof ShapedRecipe)
                    && crafting.getIngredients().size() != 1) continue;
            result.add(crafting);
        }
        return result;
    }
    /**
     * 按 tool id 过一遍 L2（数据包 + KubeJS 过滤器）。
     *
     * <p>JEI 类别是玩家"照着摆料"的依据。这里不过滤的话，整合包禁掉的配方仍然会显示，
     * 玩家照做必然没反应 —— 工具侧早就按 L2 拒绝执行，两边口径必须一致。</p>
     *
     * <p>配方 ID 反查走 {@link HandMadeRecipePool#isAvailable}（内部有缓存表），
     * 所以可以对整个列表逐条调用。{@code level == null}（主菜单 / 尚未进入世界）时原样返回：
     * 那时没有类别在渲染，也没有 RecipeManager 可反查。</p>
     */
    private static <T extends Recipe<?>> List<T> filtered(ToolType tool, List<T> recipes) {
        if (recipes.isEmpty()) return recipes;

        var level = Minecraft.getInstance().level;
        if (level == null) return recipes;

        List<T> kept = new ArrayList<>(recipes.size());
        for (T recipe : recipes) {
            if (HandMadeRecipePool.isAvailable(tool, level, recipe)) kept.add(recipe);
        }
        return kept;
    }

    private static List<AbstractCookingRecipe> collectBellowsBlastingRecipes() {
        List<AbstractCookingRecipe> result = new ArrayList<>();
        var level = Minecraft.getInstance().level;
        if (level == null) return result;
        // ★ 与 Create 自己的 fan_blasting 页同口径（审计 P3 #38）：高炉配方全收（剔除不可自动化的），
        //   熔炼配方只补「高炉没有的输入」，并剔除不可自动化的。风箱走 FanProcessingType#canProcess，
        //   它按 AllRecipeTypes.CAN_BE_AUTOMATED 过滤（*_manual_only 或 serializer 带
        //   automation_ignore 标签的配方不可自动化）。以前直接全量 addAll：矿石类同时有熔炼与高炉
        //   配方的物品每条显示两遍，数据包里的 *_manual_only 配方列出来了风箱却做不了。
        List<BlastingRecipe> blasting = level.getRecipeManager().getAllRecipesFor(RecipeType.BLASTING);
        List<Ingredient> blastingInputs = new ArrayList<>();
        for (AbstractCookingRecipe recipe : blasting) {
            if (AllRecipeTypes.shouldIgnoreInAutomation(recipe)) continue;
            result.add(recipe);
            if (!recipe.getIngredients().isEmpty()) {
                blastingInputs.add(recipe.getIngredients().get(0));
            }
        }
        for (AbstractCookingRecipe recipe : level.getRecipeManager().getAllRecipesFor(RecipeType.SMELTING)) {
            if (AllRecipeTypes.shouldIgnoreInAutomation(recipe)) continue;
            if (matchesAnyIngredient(recipe, blastingInputs)) continue;
            result.add(recipe);
        }
        return result;
    }

    private static List<AbstractCookingRecipe> collectBellowsSmokingRecipes() {
        List<AbstractCookingRecipe> result = new ArrayList<>();
        var level = Minecraft.getInstance().level;
        if (level == null) return result;
        for (AbstractCookingRecipe recipe : level.getRecipeManager().getAllRecipesFor(RecipeType.SMOKING)) {
            // 烟熏页照 Create fan_smoking 的 removeNonAutomation()：不可自动化的配方风箱做不了，不列
            if (AllRecipeTypes.shouldIgnoreInAutomation(recipe)) continue;
            result.add(recipe);
        }
        return result;
    }

    /** 该配方的主原料是否与给定原料之一有共同物品（熔炼 / 高炉去重用；两边通常都只有 1 个原料）。 */
    private static boolean matchesAnyIngredient(AbstractCookingRecipe recipe, List<Ingredient> others) {
        if (others.isEmpty() || recipe.getIngredients().isEmpty()) return false;
        ItemStack[] items = recipe.getIngredients().get(0).getItems();
        if (items.length == 0) return false;
        for (Ingredient other : others) {
            for (ItemStack stack : items) {
                if (other.test(stack)) return true;
            }
        }
        return false;
    }

    private static List<HauntingRecipe> collectBellowsHauntingRecipes() {
        List<HauntingRecipe> result = new ArrayList<>();
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.HAUNTING.getType())) {
            if (r instanceof HauntingRecipe h) result.add(h);
        }
        return result;
    }

    private static List<SplashingRecipe> collectBellowsSplashingRecipes() {
        List<SplashingRecipe> result = new ArrayList<>();
        for (Recipe<?> r : CreateJEI.getTypedRecipes(AllRecipeTypes.SPLASHING.getType())) {
            if (r instanceof SplashingRecipe s) result.add(s);
        }
        return result;
    }
}
