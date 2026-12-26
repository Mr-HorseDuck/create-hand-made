package com.alben.createhandmade.api;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.alben.createhandmade.ModDataComponents;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.item.BellowsItem;
import com.alben.createhandmade.item.CraftingGloveItem;
import com.alben.createhandmade.item.CrusherMortarItem;
import com.alben.createhandmade.item.HandSawItem;
import com.alben.createhandmade.item.InfusionGunContents;
import com.alben.createhandmade.item.InfusionGunItem;
import com.alben.createhandmade.item.MortarContents;
import com.alben.createhandmade.item.MortarItem;
import com.alben.createhandmade.item.PointerItem;
import com.alben.createhandmade.item.PressHammerItem;
import com.alben.createhandmade.item.StirringStaffItem;
import com.alben.createhandmade.recipe.HandMadeRecipeFilters;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.zurrtum.create.content.kinetics.fan.processing.FanProcessingType;
import com.zurrtum.create.content.logistics.depot.DepotBlockEntity;
import com.zurrtum.create.content.processing.basin.BasinBlockEntity;
import com.zurrtum.create.foundation.recipe.CreateSingleStackRollableRecipe;
import com.zurrtum.create.infrastructure.fluids.FluidStack;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * Create: Hand Made 对外 API 的<b>稳定入口</b>。
 *
 * <h3>为什么需要这一层</h3>
 * <p>各工具类里的查询与执行方法已经是 {@code public static}，可以直接调用；但那些方法的名字、
 * 返回类型会随内部重构而变。<b>跨模组请优先绑定本类</b>：这里的签名视为稳定，内部再转发到具体工具类。
 * 需要新的查询能力时，在本类新增方法即可，不会破坏已有调用方。</p>
 *
 * <h3>稳定性承诺</h3>
 * <ul>
 *   <li>{@link #API_VERSION} 每次破坏性变更递增；新增方法不算破坏性变更。</li>
 *   <li>{@link #recipesFor} / {@link #recipesForFiltered} 返回<b>不可变</b>列表，且已按游戏内
 *       优先顺序排好。遍历时不要试图修改它。</li>
 *   <li>所有写操作在客户端调用都会被拒绝（返回 {@link HandMadeResult#CLIENT_SIDE}），
 *       内部也不会改世界；只有 {@code isSuccess()} 为真才表示真的动了手。</li>
 *   <li>预演（{@code simulate = true}）不消耗、不改物品、不播特效、不发事件。</li>
 * </ul>
 *
 * <h3>写操作的入口与返回</h3>
 * <p>写操作统一返回 {@link HandMadeResult}（而不是 boolean），并且每个都带 {@code simulate} 重载。
 * 每个写操作成功后都会在服务端发一次 {@link HandMadeToolUsedEvent}（可用配置
 * {@code [api] fire_tool_used_events} 关掉）。</p>
 *
 * <table>
 *   <tr><th>方法</th><th>作用</th></tr>
 *   <tr><td>{@link #pressBasin}</td><td>用冲压锤压工作盆</td></tr>
 *   <tr><td>{@link #pressTransported}</td><td>用冲压锤压置物台 / 传送带上的物品</td></tr>
 *   <tr><td>{@link #grindMortarOnce}</td><td>研钵 / 碾钵磨一次</td></tr>
 *   <tr><td>{@link #injectItems}</td><td>灌注枪把流体注进传送带上的物品</td></tr>
 *   <tr><td>{@link #storeFluid}</td><td>灌注枪把流体放入容器</td></tr>
 *   <tr><td>{@link #applyBellows}</td><td>风箱对传送带上的物品应用鼓风类型</td></tr>
 * </table>
 *
 * <p><b>Fabric 移植说明：</b>上游（NeoForge）0.8.1 的 {@code fluidHandlerAt} 依赖
 * {@code Capabilities.FluidHandler.BLOCK}，Fabric 侧没有等价能力系统，故本类不提供该方法；
 * 需要判断某格有没有流体容器时请用 {@link #fluidSourceAt} 或 Create 的
 * {@code FluidHelper#getFluidInventory}。</p>
 */
public final class CreateHandMadeApi {

    /** API 版本：破坏性变更时递增。v2 引入结果枚举与预演；v3 引入事件与工具类型查询。 */
    public static final int API_VERSION = 3;

    private CreateHandMadeApi() {
    }

    // ==================== 配方查询 ====================

    /**
     * 某工具在给定世界里可用的全部基础配方（顺序即游戏内的查询优先顺序；不可变列表）。
     *
     * <p>配方池已把 L2（数据包）过滤算在内，所以本方法返回的已经是"能用"的列表；
     * 与 {@link #recipesForFiltered} 等价。</p>
     */
    public static List<RecipeHolder<?>> recipesFor(HandMadeTool tool, Level level) {
        // tool 也要判 null：下游 HandMadeRecipePool.getBaseRecipes 是 switch(tool) 且没有 default，
        // tool 为 null 时直接 NPE。
        if (tool == null || level == null) {
            return List.of();
        }
        return List.copyOf(HandMadeRecipePool.getBaseRecipes(tool, level));
    }

    /** 同 {@link #recipesFor}（配方池已含 L2 过滤）。 */
    public static List<RecipeHolder<?>> recipesForFiltered(HandMadeTool tool, Level level) {
        return recipesFor(tool, level);
    }

    /**
     * 按输入物品查配方：这件物品在该工具下走哪个配方；没有则 null。
     *
     * <p>能回答"只看一件物品"的工具：手锯切削、手锯切石、冲压锤（Depot）、研钵、碾钵。
     * 其余工具返回 null（它们需要整盆材料 / 两件输入 / 流体 / 介质类型）。</p>
     */
    @Nullable
    public static RecipeHolder<?> findRecipeFor(HandMadeTool tool, Level level, ItemStack input) {
        if (level == null || input == null || input.isEmpty() || tool == null) {
            return null;
        }

        return switch (tool) {
            case HAND_SAW -> {
                List<RecipeHolder<? extends Recipe<?>>> cutting = HandSawItem.getCuttingRecipes(level, input);
                yield cutting.isEmpty() ? null : cutting.get(0);
            }
            case HAND_SAW_STONECUTTING -> firstMatch(recipesFor(tool, level), input, level);
            case PRESS_HAMMER_DEPOT -> PressHammerItem.findPressingRecipe(level, input);
            case MORTAR -> MortarItem.findMillingRecipe(level, new SingleRecipeInput(input.copyWithCount(1)));
            case CRUSHER_MORTAR -> CrusherMortarItem.findRecipe(level, input);
            default -> null;
        };
    }

    /**
     * 和 {@link #findRecipeFor} 一样按输入物品查配方，但连配方 ID 一起返回。
     *
     * <p>能回答"只看一件物品"的工具与 {@link #findRecipeFor} 一致，其余工具返回 {@code null}。</p>
     */
    @Nullable
    public static RecipeMatch findRecipeMatchFor(HandMadeTool tool, Level level, ItemStack input) {
        RecipeHolder<?> recipe = findRecipeFor(tool, level, input);
        if (recipe == null) {
            return null;
        }
        return new RecipeMatch(recipe, recipeIdOf(level, recipe));
    }

    /** 在给定配方列表里按顺序找第一个能匹配 {@code input} 的配方（配方池已做 L2 过滤）。 */
    @Nullable
    private static RecipeHolder<?> firstMatch(List<RecipeHolder<?>> recipes, ItemStack input, Level level) {
        if (recipes.isEmpty()) {
            return null;
        }

        RecipeInput wrapper = new SingleRecipeInput(input.copyWithCount(1));
        for (RecipeHolder<?> holder : recipes) {
            if (matches(holder, wrapper, level)) {
                return holder;
            }
        }
        return null;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static boolean matches(RecipeHolder<?> holder, RecipeInput input, Level level) {
        Recipe recipe = holder.value();
        try {
            return recipe.matches(input, level);
        } catch (ClassCastException e) {
            // 配方要求的容器类型与单品输入不兼容 ⇒ 不是"只看一件物品"的配方
            return false;
        }
    }

    /** 该配方是否被数据包的过滤器对本工具禁用。 */
    public static boolean isRecipeDisabled(HandMadeTool tool, Identifier recipeId) {
        if (tool == null || recipeId == null) {
            return false;
        }
        return HandMadeRecipeFilters.isDisabled(tool, recipeId);
    }

    /** 这件配方在游戏里的 ID。 */
    @Nullable
    public static Identifier recipeIdOf(Level level, RecipeHolder<?> recipe) {
        if (level == null || recipe == null) {
            return null;
        }
        return recipe.id().identifier();
    }

    // ==================== 工具类型 ====================

    /**
     * 某物品对应的手搓工具类型（只看物品，不看上下文；非手搓工具返回 null）。
     *
     * <p>冲压锤返回 {@link HandMadeTool#PRESS_HAMMER_DEPOT}（"对着一格"的默认语义），
     * 想拿它全部可走的类型用 {@link #toolTypesOf}。</p>
     */
    @Nullable
    public static HandMadeTool toolTypeOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        var item = stack.getItem();
        if (item instanceof HandSawItem) {
            return HandMadeTool.HAND_SAW;
        }
        if (item instanceof PressHammerItem) {
            return HandMadeTool.PRESS_HAMMER_DEPOT;
        }
        if (item instanceof MortarItem) {
            return HandMadeTool.MORTAR;
        }
        if (item instanceof CrusherMortarItem) {
            return HandMadeTool.CRUSHER_MORTAR;
        }
        if (item instanceof StirringStaffItem) {
            return HandMadeTool.STIRRING_STAFF;
        }
        if (item instanceof InfusionGunItem) {
            return HandMadeTool.INFUSION_GUN;
        }
        if (item instanceof PointerItem) {
            return HandMadeTool.POINTER;
        }
        if (item instanceof CraftingGloveItem) {
            return HandMadeTool.CRAFTING_GLOVE;
        }
        return null;
    }

    /** 某物品能走的所有手搓工具类型（只有手锯和冲压锤是多个）；非手搓工具返回空列表。 */
    public static List<HandMadeTool> toolTypesOf(ItemStack stack) {
        HandMadeTool primary = toolTypeOf(stack);
        if (primary == null) {
            return List.of();
        }
        return switch (primary) {
            case HAND_SAW -> List.of(HandMadeTool.HAND_SAW, HandMadeTool.HAND_SAW_STONECUTTING);
            case PRESS_HAMMER_DEPOT -> List.of(HandMadeTool.PRESS_HAMMER_BASIN, HandMadeTool.PRESS_HAMMER_DEPOT);
            default -> List.of(primary);
        };
    }

    /** 这件物品是不是手搓工具。 */
    public static boolean isHandMadeTool(ItemStack stack) {
        return toolTypeOf(stack) != null;
    }

    // ==================== 风箱介质 ====================

    /** 该物品能充当哪些风箱处理类型（id 列表，可能为空；不可变）。 */
    public static List<Identifier> bellowsMediaTypes(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return List.of();
        }
        return List.copyOf(BellowsMediaRegistry.resolveAll(stack));
    }

    /** 该物品是否能作为风箱介质。 */
    public static boolean isBellowsMedia(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return BellowsMediaRegistry.isMedia(stack);
    }

    /** 某风箱处理类型对应的介质物品列表（不可变）。 */
    public static List<ItemStack> bellowsMediaItems(Identifier typeId) {
        if (typeId == null) {
            return List.of();
        }
        return List.copyOf(BellowsMediaRegistry.getMediaFor(typeId));
    }

    /** 某风箱处理类型是否被配置禁用。 */
    public static boolean isBellowsTypeDisabled(Identifier typeId) {
        if (typeId == null) {
            return false;
        }
        return BellowsMediaRegistry.isTypeDisabled(typeId);
    }

    // ==================== 灌注枪 ====================

    /** 灌注枪容量（mB）。随配置 {@code tools.infusion_gun.capacity} 变化。 */
    public static int infusionGunCapacity() {
        return InfusionGunContents.capacityMb();
    }

    /** 读灌注枪内的流体（永不返回 null；空枪返回空内容）。 */
    public static InfusionGunContents infusionGunContents(ItemStack gun) {
        if (gun == null || gun.isEmpty()) {
            return new InfusionGunContents(FluidStack.EMPTY);
        }
        return InfusionGunItem.getContents(gun);
    }

    /** 写灌注枪内的流体；contents 为空时会移除组件（纯空枪不会留下空组件）。 */
    public static void setInfusionGunContents(ItemStack gun, @Nullable InfusionGunContents contents) {
        if (gun == null || gun.isEmpty()) {
            return;
        }
        InfusionGunItem.setContents(gun, contents);
    }

    /** 读取世界里某个位置的流体源（只读，不消耗、不改变世界）。 */
    public static FluidStack fluidSourceAt(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return FluidStack.EMPTY;
        }
        return InfusionGunItem.getFluidFromSource(level, pos);
    }

    // ==================== 研钵 / 碾钵 ====================

    /** 读研钵内的内容物（永不返回 null；空碗返回空内容）。 */
    public static MortarContents mortarContents(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return new MortarContents(ItemStack.EMPTY, 0);
        }
        MortarContents contents = stack.get(ModDataComponents.MORTAR_CONTENTS);
        return contents != null ? contents : new MortarContents(ItemStack.EMPTY, 0);
    }

    /** 写研钵内的内容物；传 null 表示清空。 */
    public static void setMortarContents(ItemStack stack, @Nullable MortarContents contents) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (contents == null) {
            stack.remove(ModDataComponents.MORTAR_CONTENTS);
        } else {
            stack.set(ModDataComponents.MORTAR_CONTENTS, contents);
        }
    }

    /** 按当前配置计算这次加工需要多少 tick（不含起手）。 */
    public static int mortarProcessingTicks(MortarContents contents, boolean crusherMortar) {
        return MortarItem.processingTicks(contents, crusherMortar);
    }

    // ==================== 手锯 / 冲压锤 的查询 ====================

    /** 手锯在某输入上可用的切削配方（不可变，顺序即游戏内优先顺序）。 */
    public static List<RecipeHolder<?>> handSawRecipes(Level level, ItemStack input) {
        if (level == null || input == null || input.isEmpty()) {
            return List.of();
        }
        return List.copyOf(HandSawItem.getCuttingRecipes(level, input));
    }

    /** 冲压锤在某输入上可用的压制配方；无匹配返回 null。 */
    @Nullable
    public static RecipeHolder<?> findPressingRecipe(Level level, ItemStack input) {
        if (level == null || input == null || input.isEmpty()) {
            return null;
        }
        return PressHammerItem.findPressingRecipe(level, input);
    }

    // ==================== 写操作（带预演） ====================

    /** 冲压工作盆。返回结果枚举；不会在客户端生效。 */
    public static HandMadeResult pressBasin(Level level, BlockPos pos, @Nullable ItemStack tool) {
        return pressBasin(level, pos, tool, false);
    }

    /** 冲压工作盆；simulate = true 时只判定、不改工作盆、不播特效。 */
    public static HandMadeResult pressBasin(Level level, BlockPos pos, @Nullable ItemStack tool, boolean simulate) {
        return PressHammerItem.tryPressBasin(level, pos, tool != null ? tool : ItemStack.EMPTY, simulate);
    }

    /** 冲压置物台 / 传送带。 */
    public static HandMadeResult pressTransported(Level level, BlockPos pos, @Nullable ItemStack tool) {
        return pressTransported(level, pos, tool, false);
    }

    /** 冲压置物台 / 传送带；simulate = true 时只判定、不改物品。 */
    public static HandMadeResult pressTransported(Level level, BlockPos pos, @Nullable ItemStack tool,
                                                  boolean simulate) {
        return PressHammerItem.tryPressTransported(level, pos, tool != null ? tool : ItemStack.EMPTY, simulate);
    }

    /** 手锯切一次；副手物品是原料。 */
    public static HandMadeResult cutWithSaw(Level level, Player player, ItemStack saw) {
        return cutWithSaw(level, player, saw, false);
    }

    /** 手锯切一次；simulate = true 时只判定。 */
    public static HandMadeResult cutWithSaw(Level level, Player player, ItemStack saw, boolean simulate) {
        return HandSawItem.executeCut(level, player, saw, simulate);
    }

    /** 指杆处理置物台（executeDepotProcess）；只在服务端生效。 */
    public static boolean usePointerOnDepot(Player player, Level level, BlockPos pos, ItemStack tool, ItemStack held,
                                            RecipeHolder<?> recipe, DepotBlockEntity depot) {
        if (level == null || level.isClientSide() || player == null || pos == null || recipe == null || depot == null) {
            return false;
        }
        PointerItem.executeDepotProcess(player, level, pos, tool, held, recipe, depot);
        return true;
    }

    // ==================== 研钵 / 碾钵（写操作） ====================

    /** 研磨 / 碾磨一次（耐久照常扣，成功时发工具使用事件）。 */
    public static HandMadeResult grindMortarOnce(Level level, LivingEntity entity, ItemStack mortar,
                                                 boolean crusherMortar) {
        return grindMortarOnce(level, entity, mortar, crusherMortar, false);
    }

    /**
     * 研磨 / 碾磨一次；simulate = true 时只判定。
     *
     * <p>输入取实体副手的第一件可加工物品；产出直接进实体（玩家）物品栏或掉落。
     * 本移植没有外部输入/输出容器的研磨入口，所以这里只认副手。</p>
     *
     * <p><b>26.1 适配：</b>Create Fly 26.1.x 没有 {@code ProcessingRecipe} 基类与
     * {@code rollResults(RandomSource)}；这里的步骤配方统一走
     * {@link CreateSingleStackRollableRecipe#assemble(SingleRecipeInput,
     * net.minecraft.util.RandomSource)} 掷概率。</p>
     */
    public static HandMadeResult grindMortarOnce(Level level, LivingEntity entity, ItemStack mortar,
                                                 boolean crusherMortar, boolean simulate) {
        if (level == null || entity == null || mortar == null || mortar.isEmpty()) {
            return HandMadeResult.INVALID_TARGET;
        }
        if (level.isClientSide()) {
            return HandMadeResult.CLIENT_SIDE;
        }

        ItemStack input = entity.getOffhandItem();
        if (input.isEmpty()) {
            return HandMadeResult.NO_INPUT;
        }

        RecipeHolder<?> recipe = crusherMortar
                ? CrusherMortarItem.findRecipe(level, input)
                : MortarItem.findMillingRecipe(level, new SingleRecipeInput(input.copyWithCount(1)));
        if (recipe == null) {
            return HandMadeResult.NO_RECIPE;
        }
        if (!(recipe.value() instanceof CreateSingleStackRollableRecipe rollable)) {
            return HandMadeResult.NO_RECIPE;
        }

        if (simulate) {
            return HandMadeResult.SUCCESS;
        }

        List<ItemStack> results = rollable.assemble(new SingleRecipeInput(input.copyWithCount(1)), level.getRandom());
        input.shrink(1);
        for (ItemStack result : results) {
            if (result.isEmpty()) {
                continue;
            }
            if (entity instanceof Player player) {
                player.getInventory().placeItemBackInInventory(result, Prediction.SERVER_ONLY);
            } else if (level instanceof ServerLevel serverLevel) {
                entity.spawnAtLocation(serverLevel, result);
            }
        }
        level.playSound(null, entity.blockPosition(),
                SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 1f,
                2.0f + (level.getRandom().nextFloat() - 0.5f) * 0.2f);
        ToolDamage.breakTool(mortar, entity);
        ToolUseEvents.post(crusherMortar ? HandMadeTool.CRUSHER_MORTAR : HandMadeTool.MORTAR,
                level, entity.blockPosition(), mortar, ItemStack.EMPTY);
        return HandMadeResult.SUCCESS;
    }

    // ==================== 灌注枪（写操作） ====================

    /** 灌注枪把流体注入传送带物品。 */
    public static HandMadeResult injectItems(Level level, BlockPos pos, LivingEntity entity, ItemStack gun) {
        return injectItems(level, pos, entity, gun, false);
    }

    /** 灌注枪把流体注入传送带物品；simulate = true 时只判定。 */
    public static HandMadeResult injectItems(Level level, BlockPos pos, LivingEntity entity, ItemStack gun,
                                             boolean simulate) {
        if (level == null || pos == null || gun == null || gun.isEmpty()) {
            return HandMadeResult.INVALID_TARGET;
        }
        if (level.isClientSide()) {
            return HandMadeResult.CLIENT_SIDE;
        }
        if (!(entity instanceof Player player)) {
            return HandMadeResult.INVALID_TARGET;
        }
        InfusionGunContents contents = InfusionGunItem.getContents(gun);
        if (contents.isEmpty()) {
            return HandMadeResult.NO_FLUID;
        }

        if (simulate) {
            boolean can = InfusionGunItem.canInjectItemsAt(level, pos, contents);
            return can ? HandMadeResult.SUCCESS : HandMadeResult.NO_RECIPE;
        }
        return InfusionGunItem.tryInjectItems(level, pos, player, gun)
                ? HandMadeResult.SUCCESS
                : HandMadeResult.NO_RECIPE;
    }

    /** 灌注枪把流体放入容器。 */
    public static HandMadeResult storeFluid(Level level, BlockPos pos, LivingEntity entity, ItemStack gun) {
        return storeFluid(level, pos, entity, gun, false);
    }

    /** 灌注枪把流体放入容器；simulate = true 时只判定。 */
    public static HandMadeResult storeFluid(Level level, BlockPos pos, LivingEntity entity, ItemStack gun,
                                            boolean simulate) {
        if (level == null || pos == null || gun == null || gun.isEmpty()) {
            return HandMadeResult.INVALID_TARGET;
        }
        if (level.isClientSide()) {
            return HandMadeResult.CLIENT_SIDE;
        }
        if (!(entity instanceof Player player)) {
            return HandMadeResult.INVALID_TARGET;
        }
        InfusionGunContents contents = InfusionGunItem.getContents(gun);
        if (contents.isEmpty()) {
            return HandMadeResult.NO_FLUID;
        }

        if (simulate) {
            // 只读问一次"这里能不能装"：不倒流体、不扣耐久
            return InfusionGunItem.canStoreFluidAt(level, pos, gun)
                    ? HandMadeResult.SUCCESS
                    : HandMadeResult.NO_SPACE;
        }
        return InfusionGunItem.tryStoreFluid(level, pos, player, gun)
                ? HandMadeResult.SUCCESS
                : HandMadeResult.NO_SPACE;
    }

    /**
     * 灌注枪从方块容器抽取一 tick 的流体（按 rate 累积）。
     *
     * <p>写操作、只在服务端生效，没有 simulate 版本。</p>
     */
    public static void extractFluidTick(Level level, BlockPos pos, LivingEntity entity, ItemStack gun, int rate) {
        if (level == null || level.isClientSide() || pos == null) {
            return;
        }
        if (entity == null || gun == null || gun.isEmpty()) {
            return;
        }
        InfusionGunItem.tryExtractTick(level, pos, entity, gun, rate);
    }

    // ==================== 指杆 / 搅拌杖 / 风箱 的查询 ====================

    /** 指杆：在某目标上、用某工具执行的应用配方；无匹配返回 null。 */
    @Nullable
    public static RecipeHolder<?> findPointerRecipe(Level level, ItemStack target, ItemStack tool) {
        if (level == null || target == null || target.isEmpty()) {
            return null;
        }
        if (tool == null || tool.isEmpty()) {
            return null;
        }
        return PointerItem.findRecipe(level, target, tool);
    }

    /** 该配方是否是指杆可执行的应用配方。 */
    public static boolean isPointerApplicationRecipe(@Nullable RecipeHolder<?> recipe) {
        return PointerItem.isApplicationRecipe(recipe);
    }

    /** 搅拌杖在工作盆上可用的混合配方；无匹配返回 null。 */
    @Nullable
    public static RecipeHolder<?> findStirringRecipe(Level level, BasinBlockEntity basin) {
        if (level == null || basin == null) {
            return null;
        }
        return StirringStaffItem.findMatchingRecipe(level, basin);
    }

    /** 同 {@link #findStirringRecipe}，但按坐标取（该位置不是工作盆时返回 null）。 */
    @Nullable
    public static RecipeHolder<?> findStirringRecipe(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return null;
        }
        if (!(level.getBlockEntity(pos) instanceof BasinBlockEntity basin)) {
            return null;
        }
        return StirringStaffItem.findMatchingRecipe(level, basin);
    }

    /**
     * 风箱能否用指定鼓风类型加工某物品。只读查询。
     *
     * <p>L3（{@code create_hand_made:bellows_recipe}）优先，L1 的 {@code type.canProcess} 兜底，
     * 与游戏内风箱的选型口径一致；传入的应是「待加工的物品」，不是介质。</p>
     */
    public static boolean bellowsCanProcess(Level level, ItemStack item, FanProcessingType type) {
        if (level == null || item == null || item.isEmpty() || type == null) {
            return false;
        }
        return BellowsItem.canProcess(level, item, type);
    }

    /** 风箱对传送带上的物品应用鼓风（需要介质解析出的候选类型）。 */
    public static HandMadeResult applyBellows(Level level, BlockPos pos, List<Identifier> candidateIds,
                                              @Nullable Identifier preferred) {
        return applyBellows(level, pos, candidateIds, preferred, false);
    }

    /** 风箱对目标应用鼓风；simulate = true 时只判定。 */
    public static HandMadeResult applyBellows(Level level, BlockPos pos, List<Identifier> candidateIds,
                                              @Nullable Identifier preferred, boolean simulate) {
        if (level == null || pos == null || candidateIds == null || candidateIds.isEmpty()) {
            return HandMadeResult.INVALID_TARGET;
        }
        if (level.isClientSide()) {
            return HandMadeResult.CLIENT_SIDE;
        }
        if (simulate) {
            return BellowsItem.canApply(level, pos, candidateIds, preferred)
                    ? HandMadeResult.SUCCESS
                    : HandMadeResult.NO_RECIPE;
        }
        boolean ok = BellowsItem.applyToTarget(level, pos, candidateIds, preferred, null, 1);
        return ok ? HandMadeResult.SUCCESS : HandMadeResult.NO_RECIPE;
    }

    /** 扣 1 点工具耐久；只在服务端生效。 */
    public static void damageTool(ItemStack stack, LivingEntity entity) {
        if (stack == null || stack.isEmpty() || entity == null) {
            return;
        }
        if (entity.level().isClientSide()) {
            return;
        }
        ToolDamage.breakTool(stack, entity);
    }
}
