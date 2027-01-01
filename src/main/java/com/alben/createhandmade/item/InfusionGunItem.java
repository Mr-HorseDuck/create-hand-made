package com.alben.createhandmade.item;

import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.item.contents.InfusionGunContents;
import com.alben.createhandmade.network.FluidParticlesPacket;
import com.alben.createhandmade.network.ModNetwork;
import com.alben.createhandmade.api.HandMadeResult;
import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.ToolType;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.foundation.fluid.FluidIngredient;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.fluids.transfer.GenericItemFilling;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.logistics.filter.FilterItemStack;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.fluid.FluidHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
// PORT NOTE: Forge 的 fluids.FluidStack / IFluidHandler / ForgeCapabilities / LazyOptional
// 换成 Porting Lib 流体栈 + Fabric Transfer API（Storage<FluidVariant> / FluidStorage.SIDED）。
// PORT NOTE: droplet 81000 = 1 bucket（1 mB == 81 droplet）；本文件里出现的流体量一律 droplet，
// mB <-> droplet 的唯一换算点在 InfusionGunContents.capacityMb()/capacity()。
import io.github.fabricators_of_create.porting_lib.entity.events.PlayerEvents;
import io.github.fabricators_of_create.porting_lib.fluids.FluidStack;
import io.github.fabricators_of_create.porting_lib.transfer.item.ItemStackHandler;
import io.github.fabricators_of_create.porting_lib.transfer.item.RecipeWrapper;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

// PORT NOTE: Forge 的 @Mod.EventBusSubscriber 自动注册改为显式 register()，
// 由主入口调用（本类 static 块也兜底调用一次，幂等）。
public class InfusionGunItem extends Item {

    private static final int LONG_PRESS_THRESHOLD = 4;
    private static final int EXTRACT_RATE = 50;
    private static final int SLOW_EXTRACT_RATE = 25;
    private static final int SLOW_EXTRACT_INTERVAL = 8;
    // PORT NOTE: 原 Forge 的 10000 (mB) 累计上限 -> droplet 等价 10000 * 81
    private static final long MAX_PENDING_EXTRACT_DROPLETS = 10_000L * 81L;
    private static final int FLUID_BLOCK_PICKUP_TICKS = 40;
    // PORT NOTE: 原 Forge 值 1000 (mB) -> droplet 等价：1000 * 81 = 81000（正好 1 bucket）
    private static final int FLUID_BLOCK_AMOUNT = 81_000;
    private static final float FILL_SOUND_VOLUME = 0.7f;

    private static final Map<UUID, PressInfo> PRESSING = new HashMap<>();
    // PORT NOTE: 值是 droplet（原 Forge 是 mB 的 int），故改成 Long
    private static final Map<UUID, Long> PENDING_EXTRACT = new HashMap<>();
    private static final Map<UUID, Boolean> EXTRACT_DAMAGED = new HashMap<>();
    private static final Set<UUID> PICKUP_TRIGGERED = new HashSet<>();

    public record PressInfo(BlockPos pos, InteractionMode mode, Direction face) {
        public enum InteractionMode { CONTAINER, FLUID_BLOCK }
    }

    public InfusionGunItem(Properties properties) {
        super(properties);
    }

    // PORT NOTE: Forge 的 IForgeItem#getEnchantmentValue(ItemStack) 在 Fabric/原版无对应重载，
    // 退回 vanilla 的 Item#getEnchantmentValue()（无参）。这里返回常量，丢掉 stack 参数无行为差异。
    @Override
    public int getEnchantmentValue() {
        return 15;
    }

    // ================= 事件注册（替代 Forge 的 @Mod.EventBusSubscriber） =================

    private static boolean REGISTERED;

    /** PORT NOTE: 幂等注册，主入口调用一次即可。 */
    public static void register() {
        if (REGISTERED) return;
        REGISTERED = true;

        UseBlockCallback.EVENT.register(InfusionGunItem::onRightClickBlock);
        PlayerEvents.LOGGED_OUT.register(InfusionGunItem::onPlayerLogout);
    }

    static {
        register();
    }

    // ================= 拦截右键 =================

    /**
     * PORT NOTE: Forge 的 {@code PlayerInteractEvent.RightClickBlock} + {@code setUseBlock(DENY)}
     * → Fabric {@link UseBlockCallback}。返回非 PASS 会短路整个 useItemOn，所以命中拦截时
     * 手动补调 {@code use(...)}（等价于原事件管线里「方块被拒、物品使用照走」）。
     */
    public static InteractionResult onRightClickBlock(Player player, Level level, InteractionHand hand,
                                                      BlockHitResult hitResult) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(player.getMainHandItem().getItem() instanceof InfusionGunItem)) return InteractionResult.PASS;

        ItemStack gun = player.getMainHandItem();
        BlockPos pos = hitResult.getBlockPos();
        Direction face = hitResult.getDirection();

        if (!canInteractAt(level, pos, face, gun)) return InteractionResult.PASS;

        InteractionResultHolder<ItemStack> result = player.getMainHandItem().use(level, player, hand);
        return result.getResult();
    }

    private static boolean canInteractAt(Level level, BlockPos pos, Direction face, ItemStack gun) {
        if (isFluidSource(level, pos)) return true;

        Storage<FluidVariant> fluidHandler = getFluidHandler(level, pos);
        if (fluidHandler != null) {
            InfusionGunContents contents = getContents(gun);
            if (!contents.isEmpty()) return true;
            // PORT NOTE: Forge 逐 tank 检查 getFluidInTank(i)；Fabric 用 StorageUtil 找任意已存资源
            FluidVariant stored = StorageUtil.findStoredResource(fluidHandler);
            if (stored != null && !stored.isBlank()) return true;
        }

        InfusionGunContents contents = getContents(gun);
        if (!contents.isEmpty() && canInjectItemsAt(level, pos, contents)) {
            return true;
        }

        if (!contents.isEmpty() && contents.amount() >= FLUID_BLOCK_AMOUNT) {
            if (canReplaceWithSource(level.getBlockState(pos.relative(face)))) return true;
        }

        return false;
    }

    /**
     * PORT NOTE: 原 Forge 「be.getCapability(ForgeCapabilities.FLUID_HANDLER)」→ Fabric
     * {@code FluidStorage.SIDED.find(level, pos, null)}。返回类型随之变成
     * {@link Storage}&lt;{@link FluidVariant}&gt;（与 api/CreateHandMadeApi#fluidHandlerAt 对齐）。
     */
    @Nullable
    public static Storage<FluidVariant> getFluidHandler(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) == null) return null;
        return FluidStorage.SIDED.find(level, pos, null);
    }

    // ================= use =================

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack gun = player.getItemInHand(hand);

        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK) {
            // 准心没指到方块：潜行右键把枪里的液体倒掉（clear_on_sneak 可关）。
            // 放在这里而不是更靠后，是因为抽液 / 放液体源 / 注液三支都要求 hit 是方块，
            // 清空与它们天然互斥，不会抢走任何既有操作。
            if (player.isShiftKeyDown() && clearOnSneakEnabled() && !getContents(gun).isEmpty()) {
                return clearContents(level, player, gun);
            }
            return InteractionResultHolder.pass(gun);
        }

        BlockPos pos = hit.getBlockPos();
        Direction face = hit.getDirection();

        if (!canInteractAt(level, pos, face, gun)) {
            return InteractionResultHolder.pass(gun);
        }

        if (!level.isClientSide) {
            // ★ 长按分支判定（与 1.21 一致）：潜行时优先流体方块；不潜行时优先容器
            PressInfo.InteractionMode mode;
            if (player.isShiftKeyDown()) {
                mode = isFluidSource(level, pos)
                        ? PressInfo.InteractionMode.FLUID_BLOCK
                        : PressInfo.InteractionMode.CONTAINER;
            } else if (getFluidHandler(level, pos) != null) {
                mode = PressInfo.InteractionMode.CONTAINER;
            } else if (isFluidSource(level, pos)) {
                mode = PressInfo.InteractionMode.FLUID_BLOCK;
            } else {
                mode = PressInfo.InteractionMode.CONTAINER;   // 兜底
            }

            PRESSING.put(player.getUUID(), new PressInfo(pos, mode, face));
        }

        player.startUsingItem(hand);
        return InteractionResultHolder.consume(gun);
    }

    // ================= 清空（对着空气潜行右键） =================

    /**
     * 是否允许「对着空气潜行右键清空枪内液体」。
     *
     * <p>读取失败（配置未加载 / 客户端早期调用）时按开启处理，与
     * {@link InfusionGunContents#capacity()} 同一套防御风格。</p>
     */
    private static boolean clearOnSneakEnabled() {
        try {
            return com.alben.createhandmade.Config.INSTANCE.infusionGunClearOnSneak.get();
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * 把枪里的液体直接作废并发一行 actionbar 提示。
     *
     * <p>只有服务端改 NBT 与发消息：客户端只回 {@code consume} 让手臂不挥，
     * 避免「本地清空 → 服务端回滚」的闪动。</p>
     */
    private static InteractionResultHolder<ItemStack> clearContents(Level level, Player player, ItemStack gun) {
        InfusionGunContents contents = getContents(gun);
        if (contents.isEmpty()) {
            return InteractionResultHolder.pass(gun);
        }

        if (level.isClientSide) {
            return InteractionResultHolder.consume(gun);
        }

        // ★ 先取快照再清空，否则提示里没有流体名与数量
        FluidStack fluid = contents.fluid().copy();
        int amount = contents.amountMb();   // PORT NOTE: 提示里显示 mB

        setContents(gun, null);

        player.displayClientMessage(Component.translatable(
                        "item.create_hand_made.infusion_gun.cleared",
                        fluid.getDisplayName(),
                        amount)
                .withStyle(ChatFormatting.GREEN), true);

        return InteractionResultHolder.consume(gun);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    // ================= 长按 =================

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) return;
        if (level.isClientSide) return;

        PressInfo info = PRESSING.get(player.getUUID());
        if (info == null) return;

        int usedTicks = getUseDuration(stack) - remainingTicks;
        if (usedTicks < 3) return;

        if (info.mode() == PressInfo.InteractionMode.CONTAINER) {
            boolean sneaking = player.isShiftKeyDown();
            if (sneaking) {
                if (usedTicks % SLOW_EXTRACT_INTERVAL != 0) return;
                tryExtractTick(level, info.pos(), player, stack, SLOW_EXTRACT_RATE);
            } else {
                tryExtractTick(level, info.pos(), player, stack, EXTRACT_RATE);
            }
        } else {
            if (!isFluidSource(level, info.pos())) return;
            if (usedTicks >= FLUID_BLOCK_PICKUP_TICKS
                    && !PICKUP_TRIGGERED.contains(player.getUUID())) {
                if (tryPickupFluidBlock(level, info.pos(), player, stack)) {
                    PICKUP_TRIGGERED.add(player.getUUID());
                }
            }
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;
        if (level.isClientSide) return;

        PENDING_EXTRACT.remove(player.getUUID());
        EXTRACT_DAMAGED.remove(player.getUUID());
        PICKUP_TRIGGERED.remove(player.getUUID());

        PressInfo info = PRESSING.remove(player.getUUID());
        if (info == null) return;

        int usedTicks = getUseDuration(stack) - timeLeft;
        if (usedTicks >= LONG_PRESS_THRESHOLD) return;

        // ★ 目格守卫（与 1.21 一致）：点击位置是容器（有 IFluidHandler）时不放流体方块，
        //   避免洒到容器旁边；非容器（空气、石头、流体等）则不论潜行与否都可放。
        boolean isContainer = getFluidHandler(level, info.pos()) != null;
        boolean canPlaceFluid = !isContainer;

        if (player.isShiftKeyDown()) {
            // 潜行：放流体方块 → 注入 → 存容器
            if (canPlaceFluid && !isFluidSource(level, info.pos())
                    && tryPlaceFluidBlock(level, info.pos(), info.face(), player, stack)) return;
            if (tryInjectItems(level, info.pos(), player, stack, null)) return;
            tryStoreFluid(level, info.pos(), player, stack);
        } else {
            // 不潜行：注入 → 存容器 → 放流体方块
            if (tryInjectItems(level, info.pos(), player, stack, null)) return;
            if (tryStoreFluid(level, info.pos(), player, stack)) return;
            if (canPlaceFluid && !isFluidSource(level, info.pos())) {
                tryPlaceFluidBlock(level, info.pos(), info.face(), player, stack);
            }
        }
    }

    // ================= 水桶式 =================

    private static boolean tryPlaceFluidBlock(Level level, BlockPos pos, Direction face,
                                              Player player, ItemStack gun) {
        InfusionGunContents contents = getContents(gun);
        if (contents.isEmpty() || contents.fluid().getAmount() < FLUID_BLOCK_AMOUNT) return false;

        BlockPos target = pos.relative(face);
        BlockState targetState = level.getBlockState(target);
        if (!canReplaceWithSource(targetState)) return false;

        FluidStack fluid = contents.fluid();
        Fluid sourceFluid = fluid.getFluid();
        BlockState sourceState = sourceFluid.defaultFluidState().createLegacyBlock();
        if (sourceState.isAir()) return false;

        // ★ 保护校验：出生点保护 / 领地插件 / mayInteract 类拦截
        if (!player.mayInteract(level, target)) {
            CreateHandMade.debug("tryPlaceFluidBlock: mayInteract denied at {}", target);
            return false;
        }
        // PORT NOTE: Forge 的 ForgeEventFactory.fireFluidPlaceBlockEvent 在 Fabric 无等价物
        // （没有 FluidPlaceBlockEvent 事件总线）。这里退化为「直接用源方块状态放置」，
        // 保护逻辑仍由上面的 player.mayInteract 负责。见 PortingNote.md §2.6。
        BlockState hookedState = sourceState;

        level.setBlockAndUpdate(target, hookedState);
        setContents(gun, contents.withDrain(FLUID_BLOCK_AMOUNT));
        damageGun(gun, player);

        level.playSound(null, target, FluidHelper.getEmptySound(fluid),
                SoundSource.PLAYERS, 1.0f, 1.0f + level.random.nextFloat() * 0.2f);

        return true;
    }

    private static boolean tryPickupFluidBlock(Level level, BlockPos pos, Player player, ItemStack gun) {
        FluidStack source = getFluidFromSource(level, pos);
        if (source.isEmpty()) return false;

        InfusionGunContents contents = getContents(gun);
        if (contents.remaining() < FLUID_BLOCK_AMOUNT) return false;

        // ★ 保护校验：吸取等于"把别人的方块拆了"，同样要过 mayInteract
        if (!player.mayInteract(level, pos)) {
            CreateHandMade.debug("tryPickupFluidBlock: mayInteract denied at {}", pos);
            return false;
        }

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        setContents(gun, contents.withFill(source));
        damageGun(gun, player);

        level.playSound(null, pos, FluidHelper.getFillSound(source),
                SoundSource.PLAYERS, FILL_SOUND_VOLUME, 1.0f + level.random.nextFloat() * 0.2f);

        return true;
    }

    private static boolean isFluidSource(Level level, BlockPos pos) {
        FluidState state = level.getFluidState(pos);
        return state.isSource() && state.getType() != Fluids.EMPTY;
    }

    public static FluidStack getFluidFromSource(Level level, BlockPos pos) {
        FluidState state = level.getFluidState(pos);
        if (!state.isSource() || state.getType() == Fluids.EMPTY) return FluidStack.EMPTY;
        return new FluidStack(state.getType(), FLUID_BLOCK_AMOUNT);
    }

    private static boolean canReplaceWithSource(BlockState state) {
        if (state.isAir()) return true;
        if (state.canBeReplaced()) return true;
        return state.getBlock() == Blocks.WATER || state.getBlock() == Blocks.LAVA;
    }

    // ================= 过滤器辅助 =================

    private static boolean resultsPassFilter(Level level, List<ItemStack> results,
                                             @Nullable FilterItemStack filter) {
        if (filter == null) return true;
        for (ItemStack s : results) {
            if (!s.isEmpty() && filter.test(level, s)) return true;
        }
        return false;
    }

    // ================= 累计抽取 =================

    public static void tryExtractTick(Level level, BlockPos pos, LivingEntity entity, ItemStack gun, int rate) {
        Storage<FluidVariant> handler = getFluidHandler(level, pos);
        if (handler == null) return;

        InfusionGunContents contents = getContents(gun);
        if (contents.remaining() <= 0) return;

        // PORT NOTE: 公开签名的 int rate 仍按 Forge 基线的 mB 语义（第三方接入方按 mB 传），
        // 内部一律 droplet —— 这里是本方法唯一的换算点。
        long rateDroplets = (long) rate * InfusionGunContents.DROPLETS_PER_MB;
        long pending = Math.min(PENDING_EXTRACT.getOrDefault(entity.getUUID(), 0L) + rateDroplets,
                MAX_PENDING_EXTRACT_DROPLETS);

        // PORT NOTE: Forge 逐 tank 找「与枪内流体一致」的槽；Fabric 用 StorageUtil 的谓词版本做同一筛选。
        FluidVariant sourceVariant = StorageUtil.findStoredResource(handler, variant -> {
            if (variant.isBlank()) return false;
            if (contents.isEmpty()) return true;
            FluidStack held = contents.fluid();
            return variant.equals(FluidVariant.of(held.getFluid(), held.getTag()));
        });
        if (sourceVariant == null || sourceVariant.isBlank()) {
            PENDING_EXTRACT.remove(entity.getUUID());
            return;
        }

        long want = Math.min(pending, contents.remaining());
        if (want <= 0) return;

        long extracted;
        try (Transaction tx = Transaction.openOuter()) {
            extracted = handler.extract(sourceVariant, want, tx);
            if (extracted > 0) tx.commit();
        }
        if (extracted <= 0) {
            PENDING_EXTRACT.put(entity.getUUID(), pending);
            return;
        }

        FluidStack actual = new FluidStack(sourceVariant, extracted);
        PENDING_EXTRACT.put(entity.getUUID(), Math.max(0L, pending - extracted));
        setContents(gun, contents.withFill(actual));

        if (!EXTRACT_DAMAGED.getOrDefault(entity.getUUID(), false)) {
            damageGun(gun, entity);
            EXTRACT_DAMAGED.put(entity.getUUID(), true);
        }

        if (level.getGameTime() % 10 == 0) {
            level.playSound(null, pos, FluidHelper.getFillSound(actual),
                    SoundSource.PLAYERS, 0.4f, 1.0f + level.random.nextFloat() * 0.2f);
        }
    }

    // ================= 注入物品 =================

    // funnel：玩家手搓 / 第三方 API 两条路径都走这个入口，所以工具使用事件在这里发一次；
    // 预演（simulate）只判定不执行，不发。
    public static HandMadeResult tryInjectItems(Level level, BlockPos pos, LivingEntity entity,
                                                ItemStack gun, @Nullable FilterItemStack filter,
                                                boolean simulate) {
        HandMadeResult result = tryInjectItemsImpl(level, pos, entity, gun, filter, simulate);
        if (!simulate && result.isSuccess()) {
            ToolUseEvents.post(ToolType.INFUSION_GUN, level, pos, gun, null);
        }
        return result;
    }

    /**
     * ★ public static：供外部接入方调用。
     *   - @Nullable FilterItemStack filter：过滤**产物**，null 表示不过滤
     */
    /** 旧签名（boolean）。内部调用方继续用它。 */
    public static boolean tryInjectItems(Level level, BlockPos pos, LivingEntity entity,
                                         ItemStack gun, @Nullable FilterItemStack filter) {
        return tryInjectItems(level, pos, entity, gun, filter, false).isSuccess();
    }

    /**
     * 灌注枪对传送带物品注入。
     *
     * <p>★ 支持预演：{@code simulate} 为 true 时只扫描"有没有一件物品能被当前枪内流体加工、
     * 且产物不被过滤器挡住"，不耗流体、不改物品、不扣耐久、不播粒子。</p>
     */
    private static HandMadeResult tryInjectItemsImpl(Level level, BlockPos pos, LivingEntity entity,
                                                     ItemStack gun, @Nullable FilterItemStack filter,
                                                     boolean simulate) {
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;

        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return HandMadeResult.INVALID_TARGET;

        InfusionGunContents contents = getContents(gun);
        if (contents.isEmpty()) return HandMadeResult.NO_FLUID;

        boolean[] success = {false};
        // ★ 批量加工附魔：一次注入按等级连做 N 次（2/4/8），耐久仍只扣 1 点。
        //   每份都重新判定"还需要多少流体"——不够就停（部分完成、已灌的保留）。
        int batch = BatchCrafting.getBatchSize(gun);
        long[] fluidLeft = {contents.fluid().getAmount()};

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) return TransportedResult.doNothing();
            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();

            int done = 0;
            long fluidNow = fluidLeft[0];
            List<ItemStack> allResults = new ArrayList<>();

            while (done < batch && done < stack.getCount()) {
                FluidStack available =
                        new FluidStack(contents.fluid().getFluid(), fluidNow, contents.fluid().getTag());

                Recipe<?> recipe = findFillingRecipe(level, stack, available);
                if (recipe != null) {
                    FluidIngredient required = getRequiredFluidOf(recipe);
                    if (required == null) break;

                    List<FluidStack> matching = required.getMatchingFluidStacks();
                    // PORT NOTE: create-fabric 的 FluidStack#getAmount() 是 long
                    long requiredAmount = matching.isEmpty() ? 0L : matching.get(0).getAmount();
                    if (requiredAmount <= 0L || fluidNow < requiredAmount) break;

                    List<ItemStack> results;
                    if (recipe instanceof ProcessingRecipe<?> pr) {
                        results = pr.rollResults();
                    } else {
                        results = new ArrayList<>();
                        results.add(recipe.getResultItem(level.registryAccess()).copy());
                    }

                    // ★ 过滤产物
                    if (!resultsPassFilter(level, results, filter)) break;

                    allResults.addAll(results);
                    fluidNow -= requiredAmount;
                    done++;
                    continue;
                }

                if (GenericItemFilling.canItemBeFilled(level, stack)) {
                    long required = GenericItemFilling.getRequiredAmountForItem(level, stack, available);
                    if (required <= 0L || fluidNow < required) break;

                    ItemStack simulatedResult = GenericItemFilling.fillItem(
                            level, required, stack.copy(), available.copy());
                    if (simulatedResult.isEmpty()) break;

                    List<ItemStack> results = new ArrayList<>();
                    results.add(simulatedResult);

                    // ★ 过滤产物
                    if (!resultsPassFilter(level, results, filter)) break;

                    allResults.addAll(results);
                    fluidNow -= required;
                    done++;
                    continue;
                }

                break;
            }

            if (done == 0) return TransportedResult.doNothing();

            success[0] = true;
            if (simulate) return TransportedResult.doNothing();   // 预演：到此为止

            fluidLeft[0] = fluidNow;
            long consumed = contents.fluid().getAmount() - fluidNow;
            if (consumed > 0L) {
                setContents(gun, contents.withDrain((int) consumed));
                broadcastFluidParticles(level, pos, contents.fluid());
            }

            return finishInjectCount(item, stack, allResults, done);
        });

        if (simulate) {
            return success[0] ? HandMadeResult.SUCCESS : HandMadeResult.NO_RECIPE;
        }

        if (success[0]) {
            damageGun(gun, entity);
            level.playSound(null, pos, FluidHelper.getEmptySound(contents.fluid()),
                    SoundSource.PLAYERS, 0.8f, 1.0f + level.random.nextFloat() * 0.2f);
            return HandMadeResult.SUCCESS;
        }
        return HandMadeResult.NO_RECIPE;
    }
    private static TransportedResult finishInject(TransportedItemStack item, ItemStack stack,
                                                  List<ItemStack> results) {
        ItemStack left = stack.copy();
        left.shrink(1);

        List<TransportedItemStack> outputs = new ArrayList<>();
        for (ItemStack result : results) {
            if (result.isEmpty()) continue;
            TransportedItemStack copy = item.copy();
            copy.stack = result;
            outputs.add(copy);
        }

        if (outputs.isEmpty()) {
            if (left.isEmpty()) return TransportedResult.removeItem();
            TransportedItemStack leftStack = item.copy();
            leftStack.stack = left;
            return TransportedResult.convertTo(leftStack);
        }

        if (left.isEmpty()) {
            return TransportedResult.convertTo(outputs);
        } else {
            TransportedItemStack leftStack = item.copy();
            leftStack.stack = left;
            return TransportedResult.convertToAndLeaveHeld(outputs, leftStack);
        }
    }

    /** 与 {@link #finishInject} 相同，但一次扣掉 {@code done} 个原料（批量加工用）。 */
    private static TransportedResult finishInjectCount(TransportedItemStack item, ItemStack stack,
                                                      List<ItemStack> results, int done) {
        ItemStack left = stack.copy();
        left.setCount(stack.getCount() - done);

        List<TransportedItemStack> outputs = new ArrayList<>();
        for (ItemStack result : results) {
            if (result.isEmpty()) continue;
            TransportedItemStack copy = item.copy();
            copy.stack = result;
            outputs.add(copy);
        }

        if (outputs.isEmpty()) {
            if (left.isEmpty()) return TransportedResult.removeItem();
            TransportedItemStack leftStack = item.copy();
            leftStack.stack = left;
            return TransportedResult.convertTo(leftStack);
        }

        if (left.isEmpty()) {
            return TransportedResult.convertTo(outputs);
        } else {
            TransportedItemStack leftStack = item.copy();
            leftStack.stack = left;
            return TransportedResult.convertToAndLeaveHeld(outputs, leftStack);
        }
    }

    // funnel：玩家手搓 / 第三方 API 两条路径都走这个入口，所以工具使用事件在这里发一次；
    // 预演（simulate）只判定不执行，不发。
    public static HandMadeResult tryStoreFluid(Level level, BlockPos pos, LivingEntity entity,
                                               ItemStack gun, boolean simulate) {
        HandMadeResult result = tryStoreFluidImpl(level, pos, entity, gun, simulate);
        if (!simulate && result.isSuccess()) {
            ToolUseEvents.post(ToolType.INFUSION_GUN, level, pos, gun, null);
        }
        return result;
    }

    /** 旧签名（boolean）。内部调用方继续用它。 */
    public static boolean tryStoreFluid(Level level, BlockPos pos, LivingEntity entity, ItemStack gun) {
        return tryStoreFluid(level, pos, entity, gun, false).isSuccess();
    }

    /**
     * 把枪里的流体注入方块。
     *
     * <p>★ 支持预演：{@code simulate} 为 true 时开一个不 commit 的 Transaction 问一次
     * "这里能接受多少"（等价 Forge 的 FluidAction.SIMULATE），能接受就返回
     * {@link HandMadeResult#SUCCESS}——不倒流体、不扣耐久、不播音效。</p>
     */
    private static HandMadeResult tryStoreFluidImpl(Level level, BlockPos pos, LivingEntity entity,
                                                    ItemStack gun, boolean simulate) {
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;

        Storage<FluidVariant> handler = getFluidHandler(level, pos);
        if (handler == null) return HandMadeResult.NO_HANDLER;

        InfusionGunContents contents = getContents(gun);
        if (contents.isEmpty()) return HandMadeResult.NO_FLUID;

        FluidStack fluid = contents.fluid();
        FluidVariant variant = FluidVariant.of(fluid.getFluid(), fluid.getTag());
        long accepted;
        try (Transaction tx = Transaction.openOuter()) {
            accepted = handler.insert(variant, fluid.getAmount(), tx);
            if (!simulate) tx.commit();   // 预演不 commit，事务关闭即回滚
        }
        if (accepted <= 0) return HandMadeResult.NO_SPACE;

        if (simulate) return HandMadeResult.SUCCESS;

        setContents(gun, contents.withDrain((int) accepted));
        damageGun(gun, entity);

        level.playSound(null, pos, FluidHelper.getEmptySound(fluid),
                SoundSource.PLAYERS, 1f, 1.0f + level.random.nextFloat() * 0.2f);

        return HandMadeResult.SUCCESS;
    }

    // ================= 耐久 =================

    /**
     * 扣 1 点耐久。
     *
     * <p>0.7.1.1 起只做转发：实现搬到 {@link com.alben.createhandmade.api.ToolDamage#breakTool}，
     * 让「对外 API 的 damageTool」和「灌注枪自己的 6 处调用点」共用同一份逻辑。方法名保留，
     * 因为内部调用点多、且已有附属模组可能直接调用它。</p>
     */
    public static void damageGun(ItemStack gun, LivingEntity entity) {
        com.alben.createhandmade.api.ToolDamage.breakTool(gun, entity);
    }

    // ================= 判定 =================

    private static boolean canInjectItemsAt(Level level, BlockPos pos, InfusionGunContents contents) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return false;

        boolean[] found = {false};
        handler.handleProcessingOnAllItems(item -> {
            if (found[0]) return TransportedResult.doNothing();
            if (item.stack.isEmpty()) return TransportedResult.doNothing();

            if (findFillingRecipe(level, item.stack, contents.fluid()) != null) {
                found[0] = true;
                return TransportedResult.doNothing();
            }

            if (GenericItemFilling.canItemBeFilled(level, item.stack)) {
                long required = GenericItemFilling.getRequiredAmountForItem(level, item.stack, contents.fluid());
                if (required > 0 && contents.fluid().getAmount() >= required) {
                    found[0] = true;
                }
            }
            return TransportedResult.doNothing();
        });
        return found[0];
    }

        /**
     * 三层查询：L3 独立 type → L1 序列组装 → L1 FILLING。
     *
     * ★ 返回类型从 FillingRecipe 放宽到 Recipe<?>，
     *   因为 HandMadeRecipes.Filling 不是 FillingRecipe 的子类。
     */
    /** 单格输入的配方 wrapper；L3 查询按需创建用（绝大多数整合包没有 L3 配方，先建就是白分配）。 */
    private static RecipeWrapper wrapSingle(ItemStack input) {
        ItemStackHandler handler = new ItemStackHandler(1);
        handler.setStackInSlot(0, input.copyWithCount(1));
        return new RecipeWrapper(handler);
    }

    @Nullable
    private static Recipe<?> findFillingRecipe(Level level, ItemStack target, FluidStack fluid) {
        if (target.isEmpty()) return null;

        // ---- 手搓序列组装（create_hand_made:hand_sequenced_assembly） ----
        // ★ 只有本模组工具会查这个桶，Create 机器永远读不到（见 HandMadeSequencedAssemblyRecipe）。
        Optional<HandMadeRecipes.Filling> handSequenced =
                HandMadeSequencedAssemblyRecipe.getStepRecipe(level, target, HandMadeRecipes.Filling.class);
        if (handSequenced.isPresent() && handSequenced.get().getTool() == ToolType.INFUSION_GUN) {
            return handSequenced.get();
        }
        // ---- L3 独占配方作为序列组装的一步（type = tool_recipe，机器读不到） ----
        Optional<HandMadeRecipes.Filling> sequencedExclusive =
                HandMadeAssembly.findSequencedExclusive(level, target, HandMadeRecipes.Filling.class);
        if (sequencedExclusive.isPresent() && sequencedExclusive.get().getTool() == ToolType.INFUSION_GUN) {
            return sequencedExclusive.get();
        }

        // ★ 懒创建：没有 L3 配方时不必提前分配
        RecipeWrapper wrapper = null;

        // ---- 段 1：L3 独立 type ----
        // PORT NOTE: create-fabric 的 Filling extends FillingRecipe extends ProcessingRecipe<Container>，
        // 与 RecipeType<ProcessingRecipe<RecipeWrapper>> 不兼容（泛型不变），故按 Recipe<?> 遍历再 instanceof。
        for (Recipe<?> r : level.getRecipeManager()
                .getAllRecipesFor(HandMadeRecipeTypes.TOOL_RECIPE.get())) {
            if (!(r instanceof HandMadeRecipes.Filling hfr)) continue;
            if (hfr.getTool() != ToolType.INFUSION_GUN) continue;
            if (!HandMadeRecipePool.isAvailable(ToolType.INFUSION_GUN, level, r)) continue;
            if (wrapper == null) wrapper = wrapSingle(target);
            if (!hfr.matches(wrapper, level)) continue;
            if (!hfr.getRequiredFluid().test(fluid)) continue;
            return hfr;
        }

        // ---- 段 2：L1 序列组装 ----
        if (wrapper == null) wrapper = wrapSingle(target);   // 段 1 没建过时补上
        // ★ 下面的谓词是 lambda，捕获的局部变量必须是 effectively final；
        //   而 wrapper 上面被赋值过两次（懒创建 + 兜底），所以这里导出一个 final 别名。
        RecipeWrapper finalWrapper = wrapper;
        FillingRecipe result = null;

        Optional<FillingRecipe> sequenced = SequencedAssemblyRecipe.getRecipe(
                level, finalWrapper, AllRecipeTypes.FILLING.getType(), FillingRecipe.class,
                r -> r.matches(finalWrapper, level) && r.getRequiredFluid().test(fluid));
        if (sequenced.isPresent()) {
            result = sequenced.get();
        } else {
            for (Recipe<?> r : level.getRecipeManager().getAllRecipesFor(AllRecipeTypes.FILLING.getType())) {
                if (!(r instanceof FillingRecipe fr)) continue;
                if (!fr.matches(wrapper, level)) continue;
                if (!fr.getRequiredFluid().test(fluid)) continue;
                result = fr;
                break;
            }
        }

        if (result == null) return null;

        if (!HandMadeRecipePool.isAvailable(ToolType.INFUSION_GUN, level, result)) return null;
        return result;
    }
        /** 统一取 FillingRecipe / HandMadeRecipes.Filling 的流体要求。 */
    @Nullable
    private static FluidIngredient getRequiredFluidOf(Recipe<?> recipe) {
        if (recipe instanceof FillingRecipe fr) return fr.getRequiredFluid();
        if (recipe instanceof HandMadeRecipes.Filling hfr) return hfr.getRequiredFluid();
        return null;
    }

    // ================= 数据组件 =================

    public static InfusionGunContents getContents(ItemStack gun) {
        InfusionGunContents contents = InfusionGunContents.fromStack(gun);
        if (contents == null) {
            contents = new InfusionGunContents(FluidStack.EMPTY);
        }
        return contents;
    }

    public static void setContents(ItemStack gun, InfusionGunContents contents) {
        // null 与"空内容物"等价：公开 API（setInfusionGunContents）把 null 文档化成"清空"，
        // 这里必须挡一下，否则传 null 会 NPE —— 而研钵侧 setMortarContents 是接受 null 的。
        if (contents == null || contents.isEmpty()) {
            InfusionGunContents.clearFromStack(gun);
        } else {
            contents.writeToStack(gun);
        }
    }

    // ================= 玩家下线清理 =================

    public static void onPlayerLogout(Player player) {
        if (player == null) return;
        UUID uuid = player.getUUID();
        PRESSING.remove(uuid);
        PENDING_EXTRACT.remove(uuid);
        EXTRACT_DAMAGED.remove(uuid);
        PICKUP_TRIGGERED.remove(uuid);
    }

    // ================= Tooltip =================

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                List<Component> tooltip, TooltipFlag flag) {
        InfusionGunContents contents = getContents(stack);

        if (contents.isEmpty()) {
            tooltip.add(Component.translatable("item.create_hand_made.infusion_gun.empty")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            FluidStack fluid = contents.fluid();
            // PORT NOTE: 内部是 droplet，对外显示换算回 mB（否则会显示 81000 mB）
            tooltip.add(Component.translatable("item.create_hand_made.infusion_gun.contents",
                            fluid.getDisplayName(),
                            contents.amountMb(),
                            InfusionGunContents.capacityMb())
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    // PORT NOTE: Forge 的 initializeClient(SimpleCustomRenderer) 整段删除，
    // 渲染器改由 registry/ModItems 用 CreateRegistrate.customRenderedItem(...) 挂载。

    // ================= 广播流体粒子 =================

    private static void broadcastFluidParticles(Level level, BlockPos pos, FluidStack fluid) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (fluid.isEmpty()) return;

        FluidParticlesPacket packet = new FluidParticlesPacket(pos, fluid.copy());
        // PORT NOTE: 手工遍历 64 格内玩家 → SimpleNetworking.sendToClientsAround（同样的半径语义）
        ModNetwork.CHANNEL.sendToClientsAround(packet, serverLevel, Vec3.atCenterOf(pos), 64.0);
    }
}