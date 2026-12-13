package com.alben.createhandmade.api;

import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.item.BellowsItem;
import com.alben.createhandmade.item.CrusherMortarItem;
import com.alben.createhandmade.item.HandSawItem;
import com.alben.createhandmade.item.InfusionGunItem;
import com.alben.createhandmade.item.MortarItem;
import com.alben.createhandmade.item.PointerItem;
import com.alben.createhandmade.item.PressHammerItem;
import com.alben.createhandmade.item.StirringStaffItem;
import com.alben.createhandmade.item.contents.InfusionGunContents;
import com.alben.createhandmade.item.contents.MortarContents;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.logistics.filter.FilterItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
// PORT NOTE: 原先这五行是 net.minecraftforge.fluids.FluidStack / IFluidHandler /
// PORT NOTE: net.minecraftforge.items.IItemHandler / ItemStackHandler / wrapper.RecipeWrapper。
// PORT NOTE: porting_lib 2.3.13 已无 IItemHandler/IFluidHandler 接口（全量 jar tf 扫描确认）：
// PORT NOTE:   - 物品处理器 -> SlottedStackStorage（有 getStackInSlot/setStackInSlot/insertSlot/extractSlot/getSlotCount）
// PORT NOTE:   - 流体处理器 -> Fabric Transfer API 的 Storage<FluidVariant>
// PORT NOTE:     （不用 porting_lib 的 FluidTank：它是 SingleVariantStorage 的具体子类，不能当能力查询的返回类型）
import io.github.fabricators_of_create.porting_lib.fluids.FluidStack;
import io.github.fabricators_of_create.porting_lib.transfer.item.ItemStackHandler;
import io.github.fabricators_of_create.porting_lib.transfer.item.RecipeWrapper;
import io.github.fabricators_of_create.porting_lib.transfer.item.SlottedStackStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Create: Hand Made 对外 API 的稳定入口。
 *
 * <p>跨模组请优先绑定本类：这里的签名视为稳定，内部转发到具体工具类。
 * 需要新能力时在本类新增方法，不破坏已有调用方。</p>
 *
 * <p>{@link #API_VERSION} 破坏性变更时递增；新增方法不算破坏性变更。</p>
 *
 * <p>本类提供<b>查询 / 读写组件</b>级别能力，以及<b>受控的写操作入口</b>
 * （执行加工、注入/存储流体、应用鼓风等）。写操作的副作用见各方法 Javadoc，
 * 调用方必须保证在服务端调用。</p>
 *
 * <p><b>线程与调用环境</b>：写操作必须在<b>服务端主线程</b>调用 —— 它们会改方块实体、物品栏、
 * 触发上游配方与事件；在客户端调用一律返回 {@link HandMadeResult#CLIENT_SIDE}，不产生副作用。
 * 查询方法可以在任意线程调用（内部缓存都是并发安全的不可变快照 / volatile 换表），但取到的
 * {@link net.minecraft.world.item.crafting.Recipe} 与 {@code ItemStack} 仍请只在对应
 * {@code Level} 的线程上使用。</p>
 *
 * <p>本 API 自 0.6.1 起提供；0.7.1.1 新增的方法与类都标了 {@code @since 0.7.1.1}。</p>
 */
public final class CreateHandMadeApi {

    /**
     * API 契约版本。
     *
     * <p>3：写操作返回类型从 {@code boolean} 改为 {@link HandMadeResult}，并新增
     * {@code simulate} 预演重载；{@code findStirringRecipe} 新增按坐标取的重载；
     * 成功后会发 {@link HandMadeToolUsedEvent}。</p>
     *
     * <p>2：{@link #recipesFor} 等查询的返回列表改为**不可变**（此前是可变的 ArrayList，
     * 调用方就地排序不会报错，现在会抛 {@code UnsupportedOperationException}）；
     * 所有写操作在客户端调用时改为静默拒绝（返回 {@code CLIENT_SIDE}），不再有副作用；
     * {@code mortarContents} 与 {@code infusionGunContents} 统一为永不返回 null。</p>
     */
    public static final int API_VERSION = 3;

    private CreateHandMadeApi() {
    }

    // ==================== 配方查询 ====================

    /**
     * 某工具在给定世界里可用的全部基础配方（L1 + L3，顺序即游戏内的查询优先顺序）。
     *
     * <p>转发到 {@link HandMadeRecipePool#getBaseRecipes}，和 1.21 语义一致：
     * L1 按工具对应的 Create RecipeType 全量拉取，L3 按 tool 字段过滤，
     * 不调 {@code matches()}，不依赖输入物品。</p>
     *
     * <p><b>不含 L2 过滤</b>：数据包 / KubeJS 禁用的配方仍在列表里。要拿到最终可用列表请用
     * {@link #recipesForFiltered}；只想知道"这件物品能不能加工"请用 {@link #findRecipeFor}。</p>
     */
    public static List<Recipe<?>> recipesFor(ToolType tool, Level level) {
        if (level == null) return List.of();
        // ★ 返回不可变列表，和 recipesForFiltered / handSawRecipes 保持一致：
        //   以前这里返回可变的 ArrayList，调用方既能改也能传出去，容易踩到"改完影响别人"的坑。
        return List.copyOf(HandMadeRecipePool.getBaseRecipes(tool, level));
    }

    /**
     * 同 {@link #recipesFor}，但把被数据包 / KubeJS（L2）禁用的配方剔除掉。
     *
     * <p>这是"到底能做什么"的口径。反查索引（配方 → ID）由
     * {@link HandMadeRecipePool} 按 RecipeManager 缓存、资源重载时失效，重复调用不会每次重建；
     * 但它仍会完整遍历一遍候选列表，别放在每 tick 的热路径里。</p>
     */
    public static List<Recipe<?>> recipesForFiltered(ToolType tool, Level level) {
        List<Recipe<?>> base = HandMadeRecipePool.getBaseRecipes(tool, level);
        if (base.isEmpty()) return List.of();
        // applyFilter 已保证返回不可变列表，这里不再 List.copyOf（那会把刚建好的列表
        // 整表再拷一遍，无过滤时等于白做两次分配）。
        return HandMadeRecipePool.applyFilter(tool, level, base);
    }

    /**
     * 按输入物品查配方：这件物品在该工具下走哪个配方；没有则 null。
     *
     * <p>内部已经把 {@code ItemStackHandler} + {@link RecipeWrapper} 组装好、按游戏内
     * 优先顺序跑完 {@code matches}，接入方不必碰 Forge 的 Container 细节。</p>
     *
     * <p>能回答"只看一件物品"的工具：手锯切削、手锯切石、冲压锤（Depot）、研钵、碾钵。
     * 其余工具返回 null，因为它们光看一件物品判不出来：</p>
     * <ul>
     *   <li>{@code PRESS_HAMMER_BASIN} / {@code STIRRING_STAFF} 要整盆材料 —— 用
     *       {@link #pressBasin} / {@link #findStirringRecipe}；</li>
     *   <li>{@code INFUSION_GUN} 还要看枪里/罐里的流体；</li>
     *   <li>{@code POINTER} 要"被加工物 + 手持工具"两件输入 —— 用
     *       {@link #findPointerRecipe}；</li>
     *   <li>{@code BELLOWS} 要指定介质类型 —— 用 {@link #bellowsCanProcess}。</li>
     * </ul>
     */
    @Nullable
    public static Recipe<?> findRecipeFor(ToolType tool, Level level, ItemStack input) {
        if (level == null || input == null || input.isEmpty()) return null;

        // 逐个工具走它自己的查找器：优先级、额外特判、L2 过滤都和游戏内一致
        return switch (tool) {
            case HAND_SAW -> {
                List<Recipe<?>> cutting = HandSawItem.getCuttingRecipes(level, input);
                yield cutting.isEmpty() ? null : cutting.get(0);
            }
            case HAND_SAW_STONECUTTING -> firstMatch(tool, recipesFor(tool, level), input, level);
            case PRESS_HAMMER_DEPOT -> PressHammerItem.findPressingRecipe(level, input);
            case MORTAR -> MortarItem.findRecipe(level, input);
            case CRUSHER_MORTAR -> CrusherMortarItem.findRecipe(level, input);
            default -> null;
        };
    }

    /**
     * 和 {@link #findRecipeFor} 一样按输入物品查配方，但连**配方 ID 一起返回**。
     *
     * <p>1.20.1 的 {@link Recipe} 不是 {@code RecipeHolder}，光拿配方本体没法知道它叫什么，
     * 于是调用方想「记下我匹配到了哪条」「按 ID 做黑名单/统计」时都要自己再反查一次。
     * 这个方法把反查做掉了；动态配方没有稳定 ID，此时 {@link RecipeMatch#id()} 为 null。</p>
     *
     * <p>能回答"只看一件物品"的工具与 {@link #findRecipeFor} 完全一致，其余工具返回
     * {@code null}。</p>
     *
     * <p>0.7.1.1 新增，向后兼容。</p>
     *
     * @since 0.7.1.1
     */
    @Nullable
    public static RecipeMatch findRecipeMatchFor(ToolType tool, Level level, ItemStack input) {
        Recipe<?> recipe = findRecipeFor(tool, level, input);
        if (recipe == null) return null;
        return new RecipeMatch(recipe, HandMadeRecipePool.recipeIdOf(level, recipe));
    }

    // ==================== 工具类型 ====================

    /**
     * 这件物品是不是手搓工具；是的话返回它的**主**工具类型，否则 {@code null}。
     *
     * <p>以前接入方只能自己写 {@code instanceof PressHammerItem …} 十连，而且冲压锤的
     * 「工作盆 / 置物台」两条路径（{@code PRESS_HAMMER_BASIN} / {@code PRESS_HAMMER_DEPOT}）
     * 在物品上是同一个东西，外部根本拆不出来。这个入口统一处理：</p>
     *
     * <ul>
     *   <li>冲压锤 → {@code PRESS_HAMMER_DEPOT}（"手里拿着它，对着一格"的默认语义）；</li>
     *   <li>手锯 → {@code HAND_SAW}（切石那条留给 {@link #toolTypesOf} / 显式传
     *       {@code HAND_SAW_STONECUTTING}）；</li>
     *   <li>其余工具一一对应。</li>
     * </ul>
     *
     * <p>想拿到"这件物品能走的所有类型"用 {@link #toolTypesOf}。</p>
     *
     * @since 0.7.1.1
     */
    @Nullable
    public static ToolType toolTypeOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        // 注意：Java 17 不支持 switch 的类型模式，这里只能 instanceof 链
        var item = stack.getItem();
        if (item instanceof HandSawItem) return ToolType.HAND_SAW;
        if (item instanceof PressHammerItem) return ToolType.PRESS_HAMMER_DEPOT;
        if (item instanceof MortarItem) return ToolType.MORTAR;
        if (item instanceof CrusherMortarItem) return ToolType.CRUSHER_MORTAR;
        if (item instanceof StirringStaffItem) return ToolType.STIRRING_STAFF;
        if (item instanceof InfusionGunItem) return ToolType.INFUSION_GUN;
        if (item instanceof PointerItem) return ToolType.POINTER;
        if (item instanceof BellowsItem) return ToolType.BELLOWS;
        return null;
    }

    /**
     * 这件物品能走的所有工具类型（只有手锯和冲压锤是多个，其余与
     * {@link #toolTypeOf} 相同）；非手搓工具返回空列表。
     *
     * <p>手锯同时是 {@code HAND_SAW} 与 {@code HAND_SAW_STONECUTTING}，
     * 两条路径的 L2 过滤（数据包 / KubeJS 禁用表）是分开的，所以做"这件物品被禁了没"
     * 这类判断时必须逐个类型查。</p>
     *
     * @since 0.7.1.1
     */
    public static List<ToolType> toolTypesOf(ItemStack stack) {
        ToolType primary = toolTypeOf(stack);
        if (primary == null) return List.of();
        return switch (primary) {
            case HAND_SAW -> List.of(ToolType.HAND_SAW, ToolType.HAND_SAW_STONECUTTING);
            case PRESS_HAMMER_DEPOT -> List.of(ToolType.PRESS_HAMMER_BASIN, ToolType.PRESS_HAMMER_DEPOT);
            default -> List.of(primary);
        };
    }

    /**
     * 便利判断：{@code toolTypeOf(stack) != null}。
     *
     * @since 0.7.1.1
     */
    public static boolean isHandMadeTool(ItemStack stack) {
        return toolTypeOf(stack) != null;
    }

    /**
     * 在给定配方列表里按顺序找第一个能匹配 {@code input} 的配方。
     *
     * <p>1.20.1 的 {@code Recipe} 是 {@code Recipe<C extends Container>}，用通配符持有后
     * 不能直接调 {@code matches}，这里做一次受控的 raw 转换；列表全部来自本模组的
     * RecipeManager 查询，容器形状与 {@link RecipeWrapper} 兼容。</p>
     */
    @Nullable
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Recipe<?> firstMatch(ToolType tool, List<Recipe<?>> recipes, ItemStack input, Level level) {
        if (recipes.isEmpty()) return null;

        ItemStackHandler handler = new ItemStackHandler(1);
        handler.setStackInSlot(0, input.copyWithCount(1));
        RecipeWrapper wrapper = new RecipeWrapper(handler);

        for (Recipe<?> recipe : recipes) {
            // ★ 就地过滤：以前先 recipesForFiltered 造一份完整列表，只为了取第一条命中。
            //   isAvailable 与 applyFilter 判定口径一致（动态配方无 ID → 不禁），
            //   顺序也一致，所以结果等价，但不再分配两个 List。
            if (!HandMadeRecipePool.isAvailable(tool, level, recipe)) continue;
            if (((Recipe) recipe).matches(wrapper, level)) return recipe;
        }
        return null;
    }

    /** 该配方是否被数据包 / KubeJS 的过滤器对本工具禁用。 */
    public static boolean isRecipeDisabled(ToolType tool, ResourceLocation recipeId) {
        return HandMadeRecipePool.isRecipeDisabled(tool, recipeId);
    }

    /**
     * 反查配方 ID（1.20.1 的裸 {@link Recipe} 没有 {@code id()}）。
     *
     * <p>内部按 {@link net.minecraft.world.item.crafting.RecipeManager} 缓存了一张
     * 「配方 → ID」表，资源 / 脚本重载时自动失效，所以可以放心在循环里对每条配方调用；
     * 不要自己写 {@code getRecipeIds() + byKey()} 反查，那是 O(n²)。</p>
     *
     * <p>动态配方（如 {@code SequencedAssemblyRecipe}）没有稳定 ID，返回 {@code null}。</p>
     */
    @Nullable
    public static ResourceLocation recipeIdOf(Level level, Recipe<?> recipe) {
        if (level == null) return null;
        return HandMadeRecipePool.recipeIdOf(level, recipe);
    }

    // ==================== 风箱介质 ====================

    /** 该物品能充当哪些风箱处理类型。 */
    public static List<ResourceLocation> bellowsMediaTypes(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return List.of();
        return List.copyOf(BellowsMediaRegistry.resolveAll(stack));
    }

    /** 该物品是否能作为风箱介质。 */
    public static boolean isBellowsMedia(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return BellowsMediaRegistry.isMedia(stack);
    }

    /** 某风箱处理类型对应的介质物品列表。 */
    public static List<ItemStack> bellowsMediaItems(ResourceLocation typeId) {
        if (typeId == null) return List.of();
        return List.copyOf(BellowsMediaRegistry.getMediaFor(typeId));
    }

    /** 某风箱处理类型是否被配置禁用。 */
    public static boolean isBellowsTypeDisabled(ResourceLocation typeId) {
        if (typeId == null) return false;
        return BellowsMediaRegistry.isTypeDisabled(typeId);
    }

    // ==================== 灌注枪 ====================

    /** 灌注枪容量（mB），跟随服务端配置 {@code [tools.infusion_gun] capacity}。 */
    public static int infusionGunCapacity() {
        return InfusionGunContents.capacity();
    }

    /** 读灌注枪内的流体（永不返回 null；空枪返回 FluidStack.EMPTY）。 */
    public static InfusionGunContents infusionGunContents(ItemStack gun) {
        if (gun == null || gun.isEmpty()) return new InfusionGunContents(FluidStack.EMPTY);
        return InfusionGunItem.getContents(gun);
    }

    /** 写灌注枪内的流体；contents 为空时移除组件。 */
    public static void setInfusionGunContents(ItemStack gun, @Nullable InfusionGunContents contents) {
        if (gun == null || gun.isEmpty()) return;
        InfusionGunItem.setContents(gun, contents);
    }

    /** 读取世界里某个位置的流体源（只读，不消耗、不改变世界）。 */
    public static FluidStack fluidSourceAt(Level level, BlockPos pos) {
        if (level == null || pos == null) return FluidStack.EMPTY;
        return InfusionGunItem.getFluidFromSource(level, pos);
    }

    // ==================== 研钵 / 碾钵 ====================

    /**
     * 读研钵内的内容物。
     *
     * <p>与 {@link #infusionGunContents} 语义一致：<b>永不返回 null</b>，空碗返回
     * {@code new MortarContents(ItemStack.EMPTY)}，判空用 {@code contents.isEmpty()}。</p>
     *
     * <p>（2.0 之前这里会返回 null，和灌注枪那边要写两套判空，已统一。）</p>
     */
    public static MortarContents mortarContents(ItemStack stack) {
        return MortarContents.fromStackOrEmpty(stack);
    }

    /** 写研钵内的内容物；传 null 表示清空。 */
    public static void setMortarContents(ItemStack stack, @Nullable MortarContents contents) {
        if (stack == null || stack.isEmpty()) return;
        if (contents == null) {
            MortarContents.clearFromStack(stack);
        } else {
            contents.writeToStack(stack);
        }
    }

    /** 按当前配置计算这次加工需要多少 tick（不含起手）。 */
    public static int mortarProcessingTicks(boolean crusherMortar) {
        // 走 HandMadeConfig 门面 = 走 SyncedServerConfig：客户端拿到的是服务端同步下来的权威值，
        // 而不是本地 SERVER 配置的默认值（多人游戏里后者根本读不到）。
        return crusherMortar
                ? HandMadeConfig.crusherMortarProcessingTicks()
                : HandMadeConfig.mortarProcessingTicks();
    }

    // ==================== 手锯 ====================

    /**
     * 手锯在某输入上可用的切削配方（L1 + L3，顺序即游戏内优先顺序）。
     *
     * <p><b>返回的列表不可变</b>（内部按「配方表 + 输入物品」缓存，直接复用同一实例，
     * 所以调用方不要就地修改）。想改顺序请自己拷贝一份。</p>
     */
    public static List<Recipe<?>> handSawRecipes(Level level, ItemStack input) {
        return HandSawItem.getCuttingRecipes(level, input);
    }

    // ==================== 冲压锤 ====================

    /** 冲压锤在某输入上可用的压制配方；无匹配返回 null。 */
    @Nullable
    public static Recipe<?> findPressingRecipe(Level level, ItemStack input) {
        if (level == null || input == null || input.isEmpty()) return null;
        return PressHammerItem.findPressingRecipe(level, input);
    }

    /**
     * 冲压锤工作盆冲压。
     *
     * <p>消耗输入、产出、播放粒子/音效。<b>只在服务端生效</b>，客户端调用返回
     * {@link HandMadeResult#CLIENT_SIDE}。</p>
     *
     * @param filter 过滤产物，null 表示不过滤
     * @return 具体结果；{@code false} 时代的"没反应"被拆成 NO_INPUT / NO_RECIPE / FILTERED_OUT 等
     */
    public static HandMadeResult pressBasin(Level level, BlockPos pos, @Nullable FilterItemStack filter) {
        return pressBasin(level, pos, filter, false);
    }

    /**
     * 同 {@link #pressBasin(Level, BlockPos, FilterItemStack)}，但可以**预演**。
     *
     * @param simulate true = 只判定不执行，不改工作盆内容、不播特效。
     *                 返回 {@link HandMadeResult#SUCCESS} 表示"真跑会成功"
     */
    public static HandMadeResult pressBasin(Level level, BlockPos pos,
                                            @Nullable FilterItemStack filter, boolean simulate) {
        if (level == null || pos == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;
        HandMadeResult result = PressHammerItem.tryPressBasin(level, pos, filter, simulate);
        return result;
    }

    /**
     * 冲压锤传送带 / 置物台冲压（batchSize = 1）。
     *
     * <p><b>只在服务端生效</b>，客户端调用返回 {@link HandMadeResult#CLIENT_SIDE}。</p>
     */
    public static HandMadeResult pressTransported(Level level, BlockPos pos,
                                                  @Nullable FilterItemStack filter) {
        return pressTransported(level, pos, filter, 1, false);
    }

    /**
     * 冲压锤传送带 / 置物台冲压，可指定批量与预演。
     *
     * @param batchSize 本次最多处理多少份（由调用方根据批量加工附魔决定）
     * @param simulate  true = 只判定"有没有可加工的配方"，不摇结果、不改物品
     */
    public static HandMadeResult pressTransported(Level level, BlockPos pos,
                                                  @Nullable FilterItemStack filter,
                                                  int batchSize, boolean simulate) {
        if (level == null || pos == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;
        HandMadeResult result = PressHammerItem.tryPressTransported(level, pos, filter, batchSize, simulate);
        return result;
    }

    // ==================== 研钵 / 碾钵（写操作） ====================

    /**
     * 研钵 / 碾钵一次性研磨。
     *
     * <p>消耗输入、产出结果、扣耐久、播放粒子/音效。<b>只在服务端生效</b>。</p>
     *
     * @param crusherMortar true 走碾钵，false 走研钵
     * @param filter        过滤产物，null 表示不过滤
     */
    public static HandMadeResult grindMortarOnce(Level level, LivingEntity entity, ItemStack mortar,
                                                 @Nullable SlottedStackStorage inputInv,
                                                 @Nullable SlottedStackStorage outputInv,
                                                 @Nullable FilterItemStack filter,
                                                 boolean crusherMortar) {
        return grindMortarOnce(level, entity, mortar, inputInv, outputInv, filter, crusherMortar, false);
    }

    /**
     * 同 {@link #grindMortarOnce}，但可以**预演**。
     *
     * @param simulate true = 只判定「有候选材料 + 有配方 + 过滤器放行」，不取料、不摇结果、不扣耐久
     */
    public static HandMadeResult grindMortarOnce(Level level, LivingEntity entity, ItemStack mortar,
                                                 @Nullable SlottedStackStorage inputInv,
                                                 @Nullable SlottedStackStorage outputInv,
                                                 @Nullable FilterItemStack filter,
                                                 boolean crusherMortar, boolean simulate) {
        if (level == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;
        if (entity == null || mortar == null || mortar.isEmpty()) return HandMadeResult.INVALID_TARGET;
        HandMadeResult result = crusherMortar
                ? CrusherMortarItem.tryGrindOnce(level, entity, mortar, inputInv, outputInv, filter, simulate)
                : MortarItem.tryGrindOnce(level, entity, mortar, inputInv, outputInv, filter, simulate);
        return result;
    }

    // ==================== 灌注枪（写操作） ====================

    /**
     * 方块在该位置的流体处理器；无返回 null。只读查询，不改变世界。
     *
     * // PORT NOTE: Forge 版返回 IFluidHandler（Block#getCapability(ForgeCapabilities.FLUID_HANDLER)）。
     * // PORT NOTE: Fabric 对位是 Transfer API 的 Storage<FluidVariant>（FluidStorage.SIDED.find），
     * // PORT NOTE: 这里直接透传 InfusionGunItem.getFluidHandler 的返回类型。
     */
    @Nullable
    public static Storage<FluidVariant> fluidHandlerAt(Level level, BlockPos pos) {
        if (level == null || pos == null) return null;
        return InfusionGunItem.getFluidHandler(level, pos);
    }

    /**
     * 灌注枪对传送带物品注入。
     *
     * <p><b>只在服务端调用。</b>消耗枪内流体、转化传送带物品、扣耐久、广播粒子。</p>
     *
     * @param filter 过滤产物，null 表示不过滤
     * @return 是否成功注入
     */
    public static HandMadeResult injectItems(Level level, BlockPos pos, LivingEntity entity,
                                             ItemStack gun, @Nullable FilterItemStack filter) {
        return injectItems(level, pos, entity, gun, filter, false);
    }

    /**
     * 同 {@link #injectItems}，但可以**预演**。
     *
     * @param simulate true = 只扫描"有没有能注入的物品"，不耗流体、不改物品、不扣耐久
     */
    public static HandMadeResult injectItems(Level level, BlockPos pos, LivingEntity entity,
                                             ItemStack gun, @Nullable FilterItemStack filter,
                                             boolean simulate) {
        if (level == null || pos == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;
        if (entity == null || gun == null || gun.isEmpty()) return HandMadeResult.INVALID_TARGET;
        HandMadeResult result = InfusionGunItem.tryInjectItems(level, pos, entity, gun, filter, simulate);
        return result;
    }

    /**
     * 灌注枪把流体存入方块。
     *
     * <p>扣耐久、播放音效。<b>只在服务端生效</b>。</p>
     */
    public static HandMadeResult storeFluid(Level level, BlockPos pos, LivingEntity entity, ItemStack gun) {
        return storeFluid(level, pos, entity, gun, false);
    }

    /**
     * 同 {@link #storeFluid}，但可以**预演**。
     *
     * @param simulate true = 只用 SIMULATE 动作问一次"这里能不能装"，不倒流体、不扣耐久
     */
    public static HandMadeResult storeFluid(Level level, BlockPos pos, LivingEntity entity,
                                            ItemStack gun, boolean simulate) {
        if (level == null || pos == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;
        if (entity == null || gun == null || gun.isEmpty()) return HandMadeResult.INVALID_TARGET;
        HandMadeResult result = InfusionGunItem.tryStoreFluid(level, pos, entity, gun, simulate);
        return result;
    }

    /**
     * 灌注枪从方块抽取一 tick 流体。
     *
     * <p><b>只在服务端生效。</b>首次成功抽取时扣耐久。</p>
     *
     * <p>⚠ 这个操作是<b>逐 tick 的增量</b>动作（灌注枪物品每 tick 调一次），返回"失败原因"对调用方
     * 没什么意义，所以保持 {@code void}、也没有 simulate 版本。要预判能不能抽，用
     * {@link #fluidSourceAt} 看目标有没有流体、用 {@link #infusionGunContents} 看枪还剩多少空间。</p>
     */
    public static void extractFluidTick(Level level, BlockPos pos, LivingEntity entity,
                                        ItemStack gun, int rate) {
        // ★ 写操作只认服务端：客户端调用会改动本地状态（幻影物品 / 耐久不同步），直接拒绝
        if (level == null || level.isClientSide || pos == null) return;
        if (entity == null || gun == null || gun.isEmpty()) return;
        InfusionGunItem.tryExtractTick(level, pos, entity, gun, rate);
    }

    // ==================== 指杆 ====================

    /** 指杆：在某目标上、用某工具执行的应用配方；无匹配返回 null。 */
    @Nullable
    public static Recipe<?> findPointerRecipe(Level level, ItemStack target, ItemStack tool) {
        if (level == null || target == null || target.isEmpty()) return null;
        if (tool == null || tool.isEmpty()) return null;
        return PointerItem.findRecipe(level, target, tool);
    }

    /** 该配方是否是指杆可执行的应用配方。 */
    public static boolean isPointerApplicationRecipe(@Nullable Recipe<?> recipe) {
        return PointerItem.isApplicationRecipe(recipe);
    }

    // ==================== 搅拌杖 ====================

    /** 搅拌杖在工作盆上可用的混合配方；无匹配返回 null。 */
    @Nullable
    public static Recipe<?> findStirringRecipe(Level level, BasinBlockEntity basin) {
        if (level == null || basin == null) return null;
        return StirringStaffItem.findMatchingRecipe(level, basin);
    }

    /**
     * 同 {@link #findStirringRecipe(Level, BasinBlockEntity)}，但按坐标取，调用方不必先拿到
     * {@code BasinBlockEntity}（那样就得 import Create 的类）。
     *
     * @return 该位置不是工作盆 / 没有匹配配方时返回 null
     */
    @Nullable
    public static Recipe<?> findStirringRecipe(Level level, BlockPos pos) {
        if (level == null || pos == null) return null;
        if (!(level.getBlockEntity(pos) instanceof BasinBlockEntity basin)) return null;
        return StirringStaffItem.findMatchingRecipe(level, basin);
    }

    // ==================== 风箱 ====================

    /** 风箱介质能否处理某物品。只读查询。 */
    public static boolean bellowsCanProcess(Level level, ItemStack media, FanProcessingType type) {
        if (level == null || media == null || media.isEmpty() || type == null) return false;
        return BellowsItem.canProcess(level, media, type);
    }

    /**
     * 风箱对目标应用鼓风效果。
     *
     * <p>跨模组触发上游效果，可能转化物品。<b>只在服务端生效</b>。</p>
     */
    public static HandMadeResult applyBellows(Level level, BlockPos pos, FanProcessingType type) {
        return applyBellows(level, pos, type, false);
    }

    /**
     * 同 {@link #applyBellows}，但可以**预演**。
     *
     * @param simulate true = 只扫描"有没有能处理的物品"，不改物品、不播粒子
     */
    public static HandMadeResult applyBellows(Level level, BlockPos pos, FanProcessingType type,
                                              boolean simulate) {
        if (level == null || pos == null || type == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;
        HandMadeResult result = BellowsItem.applyToTarget(level, pos, type, simulate);
        return result;
    }

    // ==================== 通用 ====================

    /**
     * 扣 1 点工具耐久。只在服务端调用。
     *
     * <p>0.7.1.1 起<b>对任何物品都生效</b>：以前这里写死转发 {@code InfusionGunItem.damageGun}，
     * 传自己的物品进来执行的其实是灌注枪那套逻辑，语义完全不清楚；现在统一走
     * {@link ToolDamage#breakTool}，灌注枪的行为不变（它同样转发到这里）。</p>
     */
    public static void damageTool(ItemStack stack, LivingEntity entity) {
        // ★ 写操作只认服务端：客户端调用会改动本地状态（幻影物品 / 耐久不同步），直接拒绝
        if (stack == null || stack.isEmpty() || entity == null) return;
        if (entity.level().isClientSide) return;
        ToolDamage.breakTool(stack, entity);
    }
}