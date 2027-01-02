package com.alben.createhandmade.item;

import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.item.contents.InfusionGunContents;
import com.alben.createhandmade.item.renderer.InfusionGunRenderer;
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
import com.simibubi.create.foundation.item.render.SimpleCustomRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.RecipeWrapper;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

@Mod.EventBusSubscriber
public class InfusionGunItem extends Item {

    private static final int LONG_PRESS_THRESHOLD = 4;
    private static final int EXTRACT_RATE = 50;
    private static final int SLOW_EXTRACT_RATE = 25;
    private static final int SLOW_EXTRACT_INTERVAL = 8;
    private static final int FLUID_BLOCK_PICKUP_TICKS = 40;
    private static final int FLUID_BLOCK_AMOUNT = 1000;
    private static final float FILL_SOUND_VOLUME = 0.7f;

    /**
     * 「一个流体方块」的当量（mB）：容量不足 1000 时按容量算。
     *
     * <p>以前放 / 吸源方块三处固定拿 1000 比较与扣量，{@code capacity} 配到 1000 以下
     * （配置范围 100..8000）时永远凑不够 → 两个功能静默永久失效（审计 P3 #46）。</p>
     */
    private static int fluidBlockAmount() {
        return Math.min(FLUID_BLOCK_AMOUNT, Math.max(0, InfusionGunContents.capacity()));
    }

    private static final Map<UUID, PressInfo> PRESSING = new HashMap<>();
    private static final Map<UUID, Integer> PENDING_EXTRACT = new HashMap<>();
    private static final Map<UUID, Boolean> EXTRACT_DAMAGED = new HashMap<>();
    private static final Set<UUID> PICKUP_TRIGGERED = new HashSet<>();

    /**
     * 抽液"需求额度"的硬上限（mB）。
     *
     * <p>为什么允许它超过 {@link InfusionGunContents#capacity()}：这个额度不是容量，
     * 而是"这一轮长按累计想抽多少"的记账。玩家把准心从 A 罐挪到装着不同流体的 B 罐时，
     * 会连续若干 tick 抽不到东西，额度先攒着；换回匹配的罐子后按
     * {@code min(额度, 罐内量, 枪内剩余)} 一次结清。所以这里只需要一个防溢出的天花板，
     * 真正的上限始终由 {@code contents.remaining()} 与源罐存量把住。
     */
    private static final int MAX_PENDING_EXTRACT = 10000;

    /**
     * 长按状态。{@code dimension} 是必需的：位置只在同一个维度里有意义，
     * 玩家跨维度/死亡重生后旧坐标会指向另一个世界里的"同一个 BlockPos"。
     */
    public record PressInfo(BlockPos pos, InteractionMode mode, Direction face,
                            ResourceKey<Level> dimension) {
        public enum InteractionMode { CONTAINER, FLUID_BLOCK }
    }

    public InfusionGunItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 15;
    }

    // ================= 拦截右键 =================

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!(player.getMainHandItem().getItem() instanceof InfusionGunItem)) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        Direction face = event.getFace();
        ItemStack gun = player.getMainHandItem();

        if (face == null) return;
        if (!canInteractAt(level, pos, face, gun)) return;

        event.setUseBlock(Event.Result.DENY);
    }

    private static boolean canInteractAt(Level level, BlockPos pos, Direction face, ItemStack gun) {
        if (isFluidSource(level, pos)) return true;

        IFluidHandler fluidHandler = getFluidHandler(level, pos);
        if (fluidHandler != null) {
            InfusionGunContents contents = getContents(gun);
            if (!contents.isEmpty()) return true;
            for (int i = 0; i < fluidHandler.getTanks(); i++) {
                if (!fluidHandler.getFluidInTank(i).isEmpty()) return true;
            }
        }

        InfusionGunContents contents = getContents(gun);
        if (!contents.isEmpty() && canInjectItemsAt(level, pos, contents)) {
            return true;
        }

        if (!contents.isEmpty() && contents.amount() >= fluidBlockAmount()) {
            if (canReplaceWithSource(level.getBlockState(pos.relative(face)))) return true;
        }

        return false;
    }

    @Nullable
    public static IFluidHandler getFluidHandler(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return null;
        LazyOptional<IFluidHandler> opt = be.getCapability(ForgeCapabilities.FLUID_HANDLER, null);
        return opt.orElse(null);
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

            PRESSING.put(player.getUUID(), new PressInfo(pos, mode, face, level.dimension()));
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
        int amount = contents.amount();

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
        if (!info.dimension().equals(level.dimension())) {
            // 维度对不上 = 这条记录来自另一个世界（跨维度残留、重生后残留），
            // 那个 BlockPos 在新维度里指向完全无关的方块，直接作废。
            PRESSING.remove(player.getUUID());
            return;
        }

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
                    // 枪若在这一下里被用坏，damageGun 已清空全部长按状态（P3 #45）：别再写回去
                    if (!stack.isEmpty()) {
                        PICKUP_TRIGGERED.add(player.getUUID());
                    }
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

        // 与 onUseTick 同一判断：跨维度残留的记录在这里同样作废（坐标已在别的世界）
        if (!info.dimension().equals(level.dimension())) return;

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
        if (contents.isEmpty() || contents.fluid().getAmount() < fluidBlockAmount()) return false;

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
        // ★ 走 Forge 的流体放置事件，让保护类 mod 有机会改状态或拒绝
        BlockState hookedState = ForgeEventFactory.fireFluidPlaceBlockEvent(
                level, target, target, sourceState);
        if (hookedState.isAir()) {
            CreateHandMade.debug("tryPlaceFluidBlock: FluidPlaceBlockEvent denied at {}", target);
            return false;
        }

        level.setBlockAndUpdate(target, hookedState);
        setContents(gun, contents.withDrain(fluidBlockAmount()));
        damageGun(gun, player);

        level.playSound(null, target, FluidHelper.getEmptySound(fluid),
                SoundSource.PLAYERS, 1.0f, 1.0f + level.random.nextFloat() * 0.2f);

        return true;
    }

    private static boolean tryPickupFluidBlock(Level level, BlockPos pos, Player player, ItemStack gun) {
        FluidStack source = getFluidFromSource(level, pos);
        if (source.isEmpty()) return false;

        InfusionGunContents contents = getContents(gun);
        if (contents.remaining() < fluidBlockAmount()) return false;

        // ★ 枪里已有异种流体时 withFill 会原样返回（不混装，连同 NBT tag 不同也算异种）：
        //   必须先判「装得进去」再拆方块，否则方块被置空、流体一滴没进枪，等于凭空删水（审计 P2 #25）
        if (!contents.fluid().isEmpty() && !FluidStack.areFluidStackTagsEqual(contents.fluid(), source)) {
            return false;
        }
        InfusionGunContents filled = contents.withFill(source);
        if (filled.amount() <= contents.amount()) return false;

        // ★ 保护校验：吸取等于"把别人的方块拆了"，同样要过 mayInteract
        if (!player.mayInteract(level, pos)) {
            CreateHandMade.debug("tryPickupFluidBlock: mayInteract denied at {}", pos);
            return false;
        }

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        setContents(gun, filled);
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
        IFluidHandler handler = getFluidHandler(level, pos);
        if (handler == null) return;

        InfusionGunContents contents = getContents(gun);
        if (contents.remaining() <= 0) return;

        int pending = Math.min(PENDING_EXTRACT.getOrDefault(entity.getUUID(), 0) + rate, MAX_PENDING_EXTRACT);

        FluidStack source = FluidStack.EMPTY;
        for (int i = 0; i < handler.getTanks(); i++) {
            FluidStack inTank = handler.getFluidInTank(i);
            if (inTank.isEmpty()) continue;
            if (!contents.isEmpty() && !FluidStack.areFluidStackTagsEqual(contents.fluid(), inTank)) {
                continue;
            }
            source = inTank;
            break;
        }

        if (source.isEmpty()) {
            // 这一 tick 抽不到东西（罐里空 / 罐里是另一种流体）。原来在这里把额度整笔丢掉，
            // 于是"累计抽取"只在每 tick 都能命中匹配罐子时才成立 —— 准心在两种流体之间挪一下
            // 额度就清零。改成保留：额度是这次长按的记账，等匹配的罐子出现再一次性结清。
            // 结清量仍被 contents.remaining() 与源罐存量双重夹住，不会超装。
            PENDING_EXTRACT.put(entity.getUUID(), pending);
            return;
        }

        int want = Math.min(Math.min(pending, contents.remaining()), source.getAmount());
        if (want <= 0) return;

        FluidStack toDrain = new FluidStack(source.getFluid(), want, source.getTag());
        FluidStack actual = handler.drain(toDrain, IFluidHandler.FluidAction.EXECUTE);
        if (actual.isEmpty()) {
            PENDING_EXTRACT.put(entity.getUUID(), pending);
            return;
        }

        PENDING_EXTRACT.put(entity.getUUID(), Math.max(0, pending - actual.getAmount()));
        setContents(gun, contents.withFill(actual));

        if (!EXTRACT_DAMAGED.getOrDefault(entity.getUUID(), false)) {
            // ★ 先记标记再扣耐久：damageGun 若把枪打坏会 clearPlayerState()（P3 #45），
            //   顺序反了会把 EXTRACT_DAMAGED=true 又写回表里，残留到下一次
            EXTRACT_DAMAGED.put(entity.getUUID(), true);
            damageGun(gun, entity);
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
        int[] fluidLeft = {contents.fluid().getAmount()};

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) return TransportedResult.doNothing();
            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();

            int done = 0;
            int fluidNow = fluidLeft[0];
            List<ItemStack> allResults = new ArrayList<>();

            while (done < batch && done < stack.getCount()) {
                FluidStack available = new FluidStack(contents.fluid().getFluid(), fluidNow, contents.fluid().getTag());

                Recipe<?> recipe = findFillingRecipe(level, stack, available);
                if (recipe != null) {
                    FluidIngredient required = getRequiredFluidOf(recipe);
                    if (required == null) break;

                    List<FluidStack> matching = required.getMatchingFluidStacks();
                    int requiredAmount = matching.isEmpty() ? 0 : matching.get(0).getAmount();
                    if (requiredAmount <= 0 || fluidNow < requiredAmount) break;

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
                    int required = GenericItemFilling.getRequiredAmountForItem(level, stack, available);
                    if (required <= 0 || fluidNow < required) break;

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
            int consumed = contents.fluid().getAmount() - fluidNow;
            if (consumed > 0) {
                setContents(gun, contents.withDrain(consumed));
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
     * <p>★ 支持预演：{@code simulate} 为 true 时用 {@code FluidAction.SIMULATE} 问一次
     * "这里能接受多少"，能接受就返回 {@link HandMadeResult#SUCCESS}——不倒流体、不扣耐久、不播音效。</p>
     */
    private static HandMadeResult tryStoreFluidImpl(Level level, BlockPos pos, LivingEntity entity,
                                                    ItemStack gun, boolean simulate) {
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;

        IFluidHandler handler = getFluidHandler(level, pos);
        if (handler == null) return HandMadeResult.NO_HANDLER;

        InfusionGunContents contents = getContents(gun);
        if (contents.isEmpty()) return HandMadeResult.NO_FLUID;

        FluidStack fluid = contents.fluid();
        int actual = handler.fill(fluid.copy(), simulate
                ? IFluidHandler.FluidAction.SIMULATE
                : IFluidHandler.FluidAction.EXECUTE);
        if (actual <= 0) return HandMadeResult.NO_SPACE;

        if (simulate) return HandMadeResult.SUCCESS;

        setContents(gun, contents.withDrain(actual));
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
        // ★ 枪在长按途中被用坏（耐久归零）时，原版不会再调 releaseUsing（useItem 已空）→
        //   PRESSING / PENDING_EXTRACT / EXTRACT_DAMAGED / PICKUP_TRIGGERED 会残留到下一次按放
        //   （新枪首次抽取免耐久、残留额度跨次结清、吸取白等一次；审计 P3 #45）。耐久归零就顺手清掉。
        if (gun.isEmpty() && entity != null) {
            clearPlayerState(entity.getUUID());
        }
    }

    // ================= 判定 =================

    private static boolean canInjectItemsAt(Level level, BlockPos pos, InfusionGunContents contents) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return false;

        if (level.isClientSide) {
            // ★ 客户端不做配方扫描（审计 P2 #26）：canInteractAt 在客户端每次右键都会被调，完整走一遍
            //   findFillingRecipe 会把各个配方桶全表拷一遍再逐条匹配（onRightClickBlock 与 use 各一次）。
            //   客户端只需要一个与服务端基本一致的「能不能交互」预测：目标带装物品行为且枪里有液即可；
            //   真正的配方判定由服务端 use() 再做一次。
            return !contents.isEmpty();
        }

        boolean[] found = {false};
        handler.handleProcessingOnAllItems(item -> {
            if (found[0]) return TransportedResult.doNothing();
            if (item.stack.isEmpty()) return TransportedResult.doNothing();

            if (findFillingRecipe(level, item.stack, contents.fluid()) != null) {
                found[0] = true;
                return TransportedResult.doNothing();
            }

            if (GenericItemFilling.canItemBeFilled(level, item.stack)) {
                int required = GenericItemFilling.getRequiredAmountForItem(level, item.stack, contents.fluid());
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
        for (ProcessingRecipe<RecipeWrapper> r : level.getRecipeManager()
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

    // ================= 玩家状态清理 =================

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearPlayerState(event.getEntity().getUUID());
    }

    /**
     * 死亡重生：Clone 里实体是新对象但 UUID 不变，而上一条命按住的方块/抽液额度
     * 都不该跟着重生 —— 尤其长按状态表里存的是坐标。
     */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        clearPlayerState(event.getOriginal().getUUID());
    }

    /** 跨维度：PRESSING 里的坐标换了坐标系，抽液额度也一并丢弃（不跨维度累计）。 */
    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        clearPlayerState(event.getEntity().getUUID());
    }

    private static void clearPlayerState(UUID uuid) {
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
            tooltip.add(Component.translatable("item.create_hand_made.infusion_gun.contents",
                            fluid.getDisplayName(),
                            fluid.getAmount(),
                            InfusionGunContents.capacity())
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(SimpleCustomRenderer.create(this, new InfusionGunRenderer()));
    }

    // ================= 广播流体粒子 =================

    private static void broadcastFluidParticles(Level level, BlockPos pos, FluidStack fluid) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (fluid.isEmpty()) return;

        FluidParticlesPacket packet = new FluidParticlesPacket(pos, fluid.copy());

        // 就近广播（同 T6 口径）：一次 send 交给服务端按 TargetPoint 分发，
        // 不再"一份流体内容 × 玩家数"逐个序列化。
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        64.0, serverLevel.dimension())),
                packet);
    }
}
