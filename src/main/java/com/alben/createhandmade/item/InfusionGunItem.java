package com.alben.createhandmade.item;

import com.alben.createhandmade.ModDataComponents;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.network.FluidParticlesPacket;
import com.alben.createhandmade.recipe.HandMadeFillingRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.simibubi.create.AllParticleTypes;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.fluids.particle.FluidParticleData;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.fluids.transfer.GenericItemFilling;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.fluid.FluidHelper;
import com.simibubi.create.foundation.item.render.SimpleCustomRenderer;
import com.simibubi.create.foundation.recipe.RecipeApplier;
import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.network.PacketDistributor;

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

@EventBusSubscriber
public class InfusionGunItem extends Item {

    // ================== 交互参数（方便调优） ==================

    // 长按阈值 / 抽取间隔已移到 ServerConfig（tools.infusion_gun.long_press_threshold /
    // extract_interval_ticks），运行时读 —— 见 onUseTick() 与 releaseUsing()。
    // 不能进静态字段：SERVER 配置只在进入世界后加载，静态读取会抛 checkState。

    /** 容器抽取（潜行长按）：单次抽取量（mB）——「量」，不进 config */
    private static final int EXTRACT_RATE_MB = 25;

    /** 音效响度 */
    private static final float FILL_SOUND_VOLUME = 0.7f;

    /** 流体方块：一整桶的量（mB）——「量」，不进 config */
    private static final int FLUID_BLOCK_AMOUNT = 1000;

    // R2.5：原 FLUID_BLOCK_PICKUP_TICKS（潜行吸整格的等待时长，= 320）已删除 ——
    // 潜行与不潜行现在都是"到长按门槛即可吸走整格"，见 onUseTick()。

    // ================== 玩家状态 ==================

    private static final Map<UUID, PressInfo> PRESSING = new HashMap<>();
    private static final Map<UUID, Integer> PENDING_EXTRACT = new HashMap<>();
    private static final Map<UUID, Boolean> EXTRACT_DAMAGED = new HashMap<>();

    /**
     * 本次长按是否已经触发过"流体方块一次性吸取"。
     * 用于配合"到达长按门槛"的判定，保证一次长按只吸一格。
     */
    private static final Set<UUID> PICKUP_TRIGGERED = new HashSet<>();

    /**
     * 本次长按是否已经触发过"不潜行快速抽满容器"。
     * 与 {@link #PICKUP_TRIGGERED} 同理，保证一次长按只抽一次。
     */
    private static final Set<UUID> EXTRACT_TRIGGERED = new HashSet<>();

    /**
     * 玩家在 onRightClickBlock 时保存的交互上下文。
     *
     * @param pos   点击的方块位置
     * @param mode  长按要走的分支：容器 / 流体方块
     * @param face  点击的面（短按放流体方块时需要）
     */
    public record PressInfo(BlockPos pos, InteractionMode mode, Direction face) {
        public enum InteractionMode { CONTAINER, FLUID_BLOCK }
    }

    public InfusionGunItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 15;
    }

    // ================== 拦截右键：只做拦截，不记录状态 ==================

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!(player.getMainHandItem().getItem() instanceof InfusionGunItem)) return;

        Level level = event.getLevel();
        ItemStack gun = player.getMainHandItem();

        // ★ 主动做一次 SOURCE_ONLY 射线：如果玩家真正瞄的是流体源，就用它的位置。
        //   原版传给本事件的 event.getPos() 来自 Fluid.NONE 射线，会"穿透"水面
        //   命中水后面的方块。
        BlockPos pos;
        BlockHitResult fluidHit = Item.getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (fluidHit.getType() == HitResult.Type.BLOCK && isFluidSource(level, fluidHit.getBlockPos())) {
            pos = fluidHit.getBlockPos();
        } else {
            pos = event.getPos();
        }

        if (!canInteractAt(level, pos, gun)) return;

        event.setUseBlock(TriState.FALSE);
        // ★ 这里不再记录 PRESSING —— 交给 use()。
        //   原因：本事件依赖原版 Fluid.NONE 射线，当流体源背后是空气时射线不命中任何方块，
        //   事件根本不会触发；而 use() 自己用 SOURCE_ONLY 射线能命中空中的流体源。
    }

    // ================== use：进入长按（并记录交互上下文） ==================

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack gun = player.getItemInHand(hand);

        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);

        // ★ 对着空气潜行右键：把枪里的液体倒掉（配置 clear_on_sneak 可关）。
        //   只判定「准心没指到方块」，所以绝不会抢掉对着方块的潜行操作（放流体 / 慢速抽取）。
        if (hit.getType() != HitResult.Type.BLOCK
                && player.isShiftKeyDown()
                && ServerConfig.INSTANCE.infusionGunClearOnSneak.get()) {
            if (level.isClientSide) {
                return InteractionResultHolder.sidedSuccess(gun, true);
            }
            return tryDumpFluid(level, player, gun);
        }

        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.pass(gun);
        }
        if (!canInteractAt(level, hit.getBlockPos(), gun)) {
            return InteractionResultHolder.pass(gun);
        }

        if (!level.isClientSide) {
            // ★ 长按分支判定：潜行时优先流体方块；不潜行时优先容器
            PressInfo.InteractionMode mode;
            if (player.isShiftKeyDown()) {
                mode = isFluidSource(level, hit.getBlockPos())
                        ? PressInfo.InteractionMode.FLUID_BLOCK
                        : PressInfo.InteractionMode.CONTAINER;
            } else {
                IFluidHandler handler = level.getCapability(
                        Capabilities.FluidHandler.BLOCK, hit.getBlockPos(), null);
                if (handler != null) {
                    mode = PressInfo.InteractionMode.CONTAINER;
                } else if (isFluidSource(level, hit.getBlockPos())) {
                    mode = PressInfo.InteractionMode.FLUID_BLOCK;
                } else {
                    mode = PressInfo.InteractionMode.CONTAINER;   // 兜底
                }
            }

            PRESSING.put(player.getUUID(), new PressInfo(
                    hit.getBlockPos(), mode, hit.getDirection()));
        }

        player.startUsingItem(hand);
        return InteractionResultHolder.consume(gun);
    }

    /**
     * 倒掉枪里的全部液体（对着空气潜行右键）。
     *
     * <p>枪里没液体时<b>不吞这一手</b>，直接 pass —— 与「对着方块潜行」的其他行为互不干扰。</p>
     *
     * @return 服务端恒为 {@code sidedSuccess}（真的倒掉了）；空了则 {@code pass}
     */
    private static InteractionResultHolder<ItemStack> tryDumpFluid(Level level, Player player, ItemStack gun) {
        InfusionGunContents contents = getContents(gun);
        FluidStack fluid = contents.fluid();
        if (fluid.isEmpty() || fluid.getAmount() <= 0) {
            return InteractionResultHolder.pass(gun);
        }

        FluidStack dumped = fluid.copy();
        setContents(gun, contents.withDrain(dumped.getAmount()));

        // 销毁反馈：工具损坏音 + 流体粒子，玩家一眼就知道"没了"（不给文字提示）
        level.playSound(null, player.blockPosition(), SoundEvents.ITEM_BREAK,
                SoundSource.PLAYERS, 0.8f, 0.6f);
        broadcastFluidParticles(level, player.blockPosition(), dumped);

        return InteractionResultHolder.sidedSuccess(gun, false);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    // ================== onUseTick：长按期间的处理 ==================

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) return;
        if (level.isClientSide) return;

        PressInfo info = PRESSING.get(player.getUUID());
        if (info == null) return;

        int usedTicks = getUseDuration(stack, entity) - remainingTicks;
        if (usedTicks < 3) return;

        // 长按阈值 / 抽取节奏：SERVER 配置，运行时读（每 tick 调用；get() 是 O(1) 缓存读）
        // ★ 都 clamp 到 ≥1：阈值配 0 时 (usedTicks - 0) % interval 会从第 0 tick 就判成"达标"，
        //   与 extractInterval 原有的下限保持一致。
        int longPressThreshold = Math.max(1, ServerConfig.INSTANCE.infusionGunLongPressThreshold.get());
        int extractInterval = Math.max(1, ServerConfig.INSTANCE.infusionGunExtractIntervalTicks.get());

        boolean sneaking = player.isShiftKeyDown();

        if (info.mode() == PressInfo.InteractionMode.CONTAINER) {
            if (sneaking) {
                // 潜行：每 extractInterval tick 抽 25mB（慢速精确抽）
                if (usedTicks % extractInterval != 0) return;
                tryExtractTick(level, info.pos(), player, stack);
            } else {
                // 不潜行：达到 longPressThreshold 后每 extractInterval tick 尝试一次抽满；
                // 成功才置 flag 停止，失败则下个周期继续重试（例如枪内剩余空间不足时）
                if (usedTicks >= longPressThreshold
                        && (usedTicks - longPressThreshold) % extractInterval == 0
                        && !EXTRACT_TRIGGERED.contains(player.getUUID())) {
                    if (tryExtractMax(level, info.pos(), player, stack)) {
                        EXTRACT_TRIGGERED.add(player.getUUID());
                    }
                }
            }
        } else {  // FLUID_BLOCK
            FluidStack source = getFluidFromSource(level, info.pos());

            if (sneaking) {
                // 潜行：音效 + 粒子按抽取节奏播
                if (!source.isEmpty() && usedTicks % extractInterval == 0) {
                    level.playSound(null, player.blockPosition(),
                            FluidHelper.getFillSound(source),
                            SoundSource.PLAYERS, FILL_SOUND_VOLUME, 1.0f);
                }
                if (!source.isEmpty()) {
                    spawnPickupProgressParticles(level, player, info.pos(), source);
                }
                // R2.5：潜行也改成"到长按门槛即可吸走整格"（不再等 320 tick），
                // 与不潜行分支同构：从门槛起每 extractInterval 重试一次，成功才置 flag。
                if (usedTicks >= longPressThreshold
                        && (usedTicks - longPressThreshold) % extractInterval == 0
                        && !source.isEmpty()
                        && !PICKUP_TRIGGERED.contains(player.getUUID())) {
                    if (tryPickupFluidBlock(level, info.pos(), player, stack)) {
                        PICKUP_TRIGGERED.add(player.getUUID());
                    }
                }
            } else {
                // 不潜行：达到 longPressThreshold 后每 extractInterval tick 尝试一次立即吸；
                // 成功才置 flag + 播音效/粒子，失败则下个周期继续重试
                if (usedTicks >= longPressThreshold
                        && (usedTicks - longPressThreshold) % extractInterval == 0
                        && !source.isEmpty()
                        && !PICKUP_TRIGGERED.contains(player.getUUID())) {
                    if (tryPickupFluidBlock(level, info.pos(), player, stack)) {
                        PICKUP_TRIGGERED.add(player.getUUID());
                        level.playSound(null, player.blockPosition(),
                                FluidHelper.getFillSound(source),
                                SoundSource.PLAYERS, FILL_SOUND_VOLUME, 1.0f);
                        // 一批粒子（spawnPickupProgressParticles 每次 3 个，调 3 次 = 9 个）
                        for (int i = 0; i < 3; i++) {
                            spawnPickupProgressParticles(level, player, info.pos(), source);
                        }
                    }
                }
            }
        }
    }

    // ================== releaseUsing：松手 ==================

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;
        if (level.isClientSide) return;

        PENDING_EXTRACT.remove(player.getUUID());
        EXTRACT_DAMAGED.remove(player.getUUID());
        PICKUP_TRIGGERED.remove(player.getUUID());
        EXTRACT_TRIGGERED.remove(player.getUUID());

        PressInfo info = PRESSING.remove(player.getUUID());
        if (info == null) return;

        int usedTicks = getUseDuration(stack, entity) - timeLeft;
        // 长按门槛读 SERVER 配置（运行时读）
        if (usedTicks >= ServerConfig.INSTANCE.infusionGunLongPressThreshold.get()) return;   // 长按已由 onUseTick 处理

        // ★ 目标守卫：这里只保留「点击的不是容器」。
        //   - 目标是容器（有 IFluidHandler）→ 不放（否则可能洒到容器旁边）
        //   - 其余（空气、石头、流体等）→ 潜行与不潜行都放，但优先级低于注入 / 存容器
        //
        //   ★ bug 修复：「点击位置不能是流体源」这条旧判据已删除。
        //     它作用在**点击位置** info.pos() 上，而真正的放置目标是
        //     clickedPos.relative(face)，两者相差一格。结果是只要准星落在流体源上，
        //     canPlaceFluid 就恒为 false —— 玩家对着已有的流体方块右键永远放不出流体。
        //     水桶式的「目标能不能被顶掉」判断改在真正的目标位置上做（canReplaceWithSource）。
        boolean isContainer = level.getCapability(
                Capabilities.FluidHandler.BLOCK, info.pos(), null) != null;
        boolean canPlaceFluid = !isContainer;

        // ★ 短按：按优先级尝试。注入物品 + 存容器是一组，注入优先。
        if (player.isShiftKeyDown()) {
            // 潜行：放流体方块 → 注入 → 存容器
            if (canPlaceFluid && tryPlaceFluidBlock(level, info.pos(), info.face(), player, stack)) return;
            if (tryInjectItems(level, info.pos(), player, stack)) return;
            tryStoreFluid(level, info.pos(), player, stack);
        } else {
            // 不潜行：注入 → 存容器 → 放流体方块
            if (tryInjectItems(level, info.pos(), player, stack)) return;
            if (tryStoreFluid(level, info.pos(), player, stack)) return;
            if (canPlaceFluid) tryPlaceFluidBlock(level, info.pos(), info.face(), player, stack);
        }
    }

    // ================== 抽取容器（累计判定，兼容整桶容器） ==================

    /** 与 1.20.1 API 对齐：对外入口带 rate；内部手搓路径仍用固定 25 mB 的 {@link #tryExtractTick}。 */
    public static void tryExtractTick(Level level, BlockPos pos, LivingEntity entity, ItemStack gun, int rate) {
        tryExtractTickImpl(level, pos, entity, gun, rate);
    }

    private static void tryExtractTick(Level level, BlockPos pos, Player player, ItemStack gun) {
        tryExtractTickImpl(level, pos, player, gun, EXTRACT_RATE_MB);
    }

    private static void tryExtractTickImpl(Level level, BlockPos pos, LivingEntity entity, ItemStack gun, int rate) {
        if (entity == null) return;
        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        if (handler == null) return;

        InfusionGunContents contents = getContents(gun);
        if (contents.remaining() <= 0) return;

        int pending = Math.min(PENDING_EXTRACT.getOrDefault(entity.getUUID(), 0) + rate, 10000);

        FluidStack source = FluidStack.EMPTY;
        for (int i = 0; i < handler.getTanks(); i++) {
            FluidStack inTank = handler.getFluidInTank(i);
            if (inTank.isEmpty()) continue;
            if (!contents.isEmpty() && !FluidStack.isSameFluidSameComponents(contents.fluid(), inTank)) {
                continue;
            }
            source = inTank;
            break;
        }

        if (source.isEmpty()) {
            PENDING_EXTRACT.remove(entity.getUUID());
            return;
        }

        int want = Math.min(Math.min(pending, contents.remaining()), source.getAmount());
        if (want <= 0) return;

        // ★ 音效放在 drain 之前 —— 只要源里有流体，就按周期给出"正在抽"的反馈。
        //   炼药锅这类按整桶出入的容器，drain(25mB) 会返回空；若把音效放在 drain 之后，
        //   就会被下面 actual.isEmpty() 的提前 return 吃掉，玩家长按听不到任何声音，
        //   会误以为工具坏了。
        // ★ 调用节奏已由 onUseTick 控制（潜行时每 extractInterval tick 才调一次），
        //   所以这里只要有流体就播，音效与抽取同步 —— 第一次抽取（usedTicks=4）就有声音。
        if (!source.isEmpty()) {
            level.playSound(null, pos, FluidHelper.getFillSound(source),
                    SoundSource.PLAYERS, FILL_SOUND_VOLUME, 1.0f + level.random.nextFloat() * 0.2f);
        }

        FluidStack actual = handler.drain(source.copyWithAmount(want), IFluidHandler.FluidAction.EXECUTE);
        if (actual.isEmpty()) {
            // 容器抽不出（如整桶出入的容器），保留 pending 等下次
            PENDING_EXTRACT.put(entity.getUUID(), pending);
            return;
        }

        PENDING_EXTRACT.put(entity.getUUID(), Math.max(0, pending - actual.getAmount()));
        setContents(gun, contents.withFill(actual));

        if (!EXTRACT_DAMAGED.getOrDefault(entity.getUUID(), false)) {
            if (entity instanceof Player player) {
                damageGun(gun, player);
            } else {
                com.alben.createhandmade.api.ToolDamage.breakTool(gun, entity);
            }
            EXTRACT_DAMAGED.put(entity.getUUID(), true);
        }
    }

    /**
     * 一次性抽满容器（不潜行长按用）。
     *
     * <p>与 {@link #tryExtractTick} 的区别：不做"每 tick 25mB"的累计，
     * 直接按 {@code min(枪内剩余容量, 源剩余量)} 一次抽完，所以是瞬间完成。</p>
     *
     * <p>不维护 {@code PENDING_EXTRACT} / {@code EXTRACT_DAMAGED}：
     * 抽一次就结束，扣一次耐久即可。</p>
     *
     * @return 真的抽到流体并写入枪内时为 true；任何前置检查失败或 drain 落空时为 false
     *         （调用方据此决定是否置位 {@code EXTRACT_TRIGGERED}，失败则下个周期重试）
     */
    public static boolean tryExtractMax(Level level, BlockPos pos, Player player, ItemStack gun) {
        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        if (handler == null) return false;

        InfusionGunContents contents = getContents(gun);
        if (contents.remaining() <= 0) return false;

        FluidStack source = FluidStack.EMPTY;
        for (int i = 0; i < handler.getTanks(); i++) {
            FluidStack inTank = handler.getFluidInTank(i);
            if (inTank.isEmpty()) continue;
            if (!contents.isEmpty()
                    && !FluidStack.isSameFluidSameComponents(contents.fluid(), inTank)) {
                continue;
            }
            source = inTank;
            break;
        }
        if (source.isEmpty()) return false;

        int want = Math.min(contents.remaining(), source.getAmount());
        if (want <= 0) return false;

        FluidStack actual = handler.drain(source.copyWithAmount(want), IFluidHandler.FluidAction.EXECUTE);
        if (actual.isEmpty()) return false;

        setContents(gun, contents.withFill(actual));
        damageGun(gun, player);
        com.alben.createhandmade.api.ToolUseEvents.post(HandMadeTool.INFUSION_GUN, level, pos,
                gun, ItemStack.EMPTY);

        level.playSound(null, pos, FluidHelper.getFillSound(actual),
                SoundSource.PLAYERS, FILL_SOUND_VOLUME, 1.0f + level.random.nextFloat() * 0.2f);

        return true;
    }

    // ================== 吸取流体方块 ==================

    /**
     * 从流体源方块吸取 1000mB 到枪内。
     * 严格判定：枪内空或同种、剩余空间 ≥1000mB、目标必须是源方块。
     */
    private static boolean tryPickupFluidBlock(Level level, BlockPos pos, Player player, ItemStack gun) {
        FluidStack source = getFluidFromSource(level, pos);
        if (source.isEmpty()) return false;

        InfusionGunContents contents = getContents(gun);

        // 严格判定：枪内非空且与源不同 → 拒绝
        if (!contents.isEmpty() && !FluidStack.isSameFluidSameComponents(contents.fluid(), source)) {
            return false;
        }
        if (contents.remaining() < FLUID_BLOCK_AMOUNT) return false;

        // 源方块消失
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 11);
        level.playSound(null, pos, FluidHelper.getFillSound(source),
                SoundSource.PLAYERS, 1.0f, 1.0f);

        setContents(gun, contents.withFill(source));
        damageGun(gun, player);
        com.alben.createhandmade.api.ToolUseEvents.post(HandMadeTool.INFUSION_GUN, level, pos,
                gun, ItemStack.EMPTY);
        return true;
    }

    /**
     * 从方块位置读出一个"源流体"（1000mB）。
     * 只处理源方块 + 有桶形式的流体；否则返回空。
     */
    public static FluidStack getFluidFromSource(Level level, BlockPos pos) {
        FluidState state = level.getFluidState(pos);
        if (state.isEmpty()) return FluidStack.EMPTY;
        if (!state.isSource()) return FluidStack.EMPTY;

        Fluid fluid = state.getType();
        if (fluid == Fluids.EMPTY) return FluidStack.EMPTY;

        // ★ 用「有无方块形式」判断，而不是 fluid.getBucket()。
        //   Create 的蜂蜜/巧克力虽然有各自的桶物品，fluid.getBucket() 却返回原版 AIR，
        //   用桶判断会把它们误排除掉。这里的判据与 tryPlaceFluidBlock 保持一致。
        BlockState fluidBlockState = fluid.defaultFluidState().createLegacyBlock();
        if (fluidBlockState.isAir()) return FluidStack.EMPTY;

        return new FluidStack(fluid, FLUID_BLOCK_AMOUNT);
    }

    public static boolean isFluidSource(Level level, BlockPos pos) {
        return !getFluidFromSource(level, pos).isEmpty();
    }

    // ================== 放置流体方块 ==================

    /**
     * 本次"放流体源"落在哪一格。
     *
     * <ul>
     *   <li>点击位置<b>本身就是流体</b>（不论同种 / 异种）→ <b>原地覆盖它</b>，
     *       而不是放到它上面/旁边那一格。</li>
     *   <li>其余（空气、石头等）→ 点击面的相邻格，即水桶的 {@code blockpos1}
     *       （{@code BucketItem.java:55,78}）。</li>
     * </ul>
     *
     * <p>射线是 {@code ClipContext.Fluid.SOURCE_ONLY}（见 {@link #use}），所以
     * "点击位置本身就是流体"实际上必然是流体<b>源</b>，不会是流动流体。</p>
     *
     * <p>同种流体源被"原地覆盖"时写进去的还是同一个 {@link BlockState}，世界不会有任何
     * 变化 —— 这与原版水桶把水倒进水里一样属于"白放"：仍算放成功、照扣流体、照播音效
     * （判定见 {@link #tryPlaceFluidBlock}）。</p>
     */
    private static BlockPos placementTarget(Level level, BlockPos clickedPos, Direction face) {
        if (!level.getFluidState(clickedPos).isEmpty()) return clickedPos;
        return clickedPos.relative(face);
    }

    /**
     * 把枪内 1000mB 流体放到目标格（目标格的选取见 {@link #placementTarget}）。
     * 严格判定：枪内 ≥1000mB、目标格可被顶掉（见 {@link #canReplaceWithSource}）、流体有方块形式；
     * "算不算放成功"完全照抄原版水桶（见方法内注释）。
     */
    private static boolean tryPlaceFluidBlock(Level level, BlockPos clickedPos, Direction face,
                                              Player player, ItemStack gun) {
        InfusionGunContents contents = getContents(gun);
        if (contents.isEmpty()) return false;
        if (contents.amount() < FLUID_BLOCK_AMOUNT) return false;

        BlockPos targetPos = placementTarget(level, clickedPos, face);
        BlockState targetState = level.getBlockState(targetPos);
        if (!canReplaceWithSource(targetState)) return false;

        Fluid fluid = contents.fluid().getFluid();
        if (fluid == Fluids.EMPTY) return false;

        // 检查流体是否有方块形式
        BlockState fluidBlockState = fluid.defaultFluidState().createLegacyBlock();
        if (fluidBlockState.isAir()) return false;

        // ★ "算不算放成功"与原版水桶逐字对齐（{@code BucketItem.java:172-177}）：
        //      if (!level.setBlock(pos, ...) && !blockstate.getFluidState().isSource()) return false;
        //   - setBlock 真的改了世界（空气→水、流动→源、异种源被顶掉）→ 成功，扣流体；
        //   - 没改世界、但原来那格本就是流体源（同种源上"白放"）→ 仍算成功，照扣流体 + 音效；
        //   - 没改世界且原来不是源（例如超出建筑高度）→ 不算成功，不扣流体。
        boolean changed = level.setBlock(targetPos, fluidBlockState, 11);
        if (!changed && !targetState.getFluidState().isSource()) return false;

        level.playSound(null, targetPos, FluidHelper.getEmptySound(contents.fluid()),
                SoundSource.PLAYERS, 1.0f, 1.0f + level.random.nextFloat() * 0.2f);

        setContents(gun, contents.withDrain(FLUID_BLOCK_AMOUNT));
        damageGun(gun, player);
        return true;
    }

    /**
     * 水桶式的「这个格子能不能被本枪的流体顶掉」判据 —— 有意收拢成这一处定义，
     * {@link #tryPlaceFluidBlock} 与 {@link #canInteractAt} 共用。
     *
     * <p>对照 1.21.1 的 {@code BucketItem.emptyContents}：那边只要求
     * {@code blockstate.isAir() || blockstate.canBeReplaced(fluid)}
     * （{@code BucketItem.java:119-134}），<b>不排除流体源</b>。这里用无参
     * {@link BlockState#canBeReplaced()} 表达同一件事：</p>
     *
     * <ul>
     *   <li>空气、花草等可替换方块 → 可放（保持"对着空气能放"的现有行为）；</li>
     *   <li>流体 —— <b>流动的和源都算</b> → 可顶。水/岩浆方块注册了 {@code replaceable}
     *       （{@code Blocks.java:345}、{@code Blocks.java:360}），所以
     *       {@code canBeReplaced()} 对流体方块恒为 true；顶掉异种源后由 NeoForge
     *       的流体交互决定产物（岩浆源 + 水 = 黑曜石、流动岩浆 + 水 = 圆石，
     *       {@code FluidInteractionRegistry.java:72-76}）；</li>
     *   <li>石头、台阶、火把等不可替换方块 → 拒绝。</li>
     * </ul>
     *
     * <p>这里不做任何"同种流体源就拒绝"的预判：目标格是同种流体的源时放置仍算成功
     * （原版水桶的"白放"），只是世界不会变化 —— 判定见 {@link #tryPlaceFluidBlock}。</p>
     */
    private static boolean canReplaceWithSource(BlockState state) {
        return state.canBeReplaced();
    }

    /**
     * 在流体源方块上方生成"滴落"粒子。
     * 表现：从方块顶部冒出 2-3 个粒子，缓慢向下落——视觉上像水流被搅动/被吸走。
     */
    private static void spawnPickupProgressParticles(Level level, Player player,
                                                     BlockPos sourcePos, FluidStack fluid) {
        if (fluid.isEmpty()) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        // ★ 用流体实际高度精确定位：基准必须是方块底面中心，
        //   用 atCenterOf 会再叠 0.5，粒子会飘到方块顶上 0.5 格
        double fluidHeight = level.getFluidState(sourcePos).getOwnHeight();
        Vec3 center = Vec3.atBottomCenterOf(sourcePos).add(0, fluidHeight + 0.1, 0);

        // FluidFX also references client-only classes, so construct the common particle data directly.
        ParticleOptions particle = new FluidParticleData(AllParticleTypes.FLUID_PARTICLE.get(), fluid);
        RandomSource random = level.getRandom();

        for (int i = 0; i < 3; i++) {
            double ox = (random.nextDouble() - 0.5) * 0.7;
            double oz = (random.nextDouble() - 0.5) * 0.7;
            Vec3 spawnPos = center.add(ox, 0, oz);

            double vx = (random.nextDouble() - 0.5) * 0.04;
            double vy = -0.08 - random.nextDouble() * 0.06;
            double vz = (random.nextDouble() - 0.5) * 0.04;

            serverLevel.sendParticles(particle,
                    spawnPos.x, spawnPos.y, spawnPos.z,
                    1,
                    vx, vy, vz,
                    0.0);
        }
    }

    // ================== 注入物品（保留原逻辑） ==================

    public static boolean tryInjectItems(Level level, BlockPos pos, Player player, ItemStack gun) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return false;

        InfusionGunContents contents = getContents(gun);
        if (contents.isEmpty()) return false;

        boolean[] success = {false};

        // ★ 批量加工附魔：一次注入按等级连做 N 次（2/4/8），耐久仍只扣 1 点。
        //   每份都重新判定「还需要多少流体」，不够就停 —— 部分完成、已灌的保留。
        int batch = BatchCrafting.batchSize(level, gun);
        int[] fluidLeft = {contents.fluid().getAmount()};

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) return TransportedResult.doNothing();
            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();

            int done = 0;
            List<ItemStack> allResults = new ArrayList<>();
            while (done < batch && done < stack.getCount()) {
                // 逐份判定：用「剩余流体」当快照，避免把已经花掉的量再算一遍
                FluidStack available = contents.fluid().copyWithAmount(fluidLeft[0]);

                // 1. FillingRecipe（Create 的 + L3 独占的，见 findFillingRecipe）
                RecipeHolder<? extends StandardProcessingRecipe<?>> recipe =
                        findFillingRecipe(level, stack, available);
                if (recipe != null) {
                    int required = requiredFluidOf(recipe.value()).amount();
                    if (fluidLeft[0] < required) break;
                    // ★ 走 RecipeApplier 而不是裸 rollResults：它会返还容器残留（空桶等）。
                    //   这里每次只处理 1 份（下面 done++ 逐份走），所以是 copyWithCount(1)。
                    allResults.addAll(RecipeApplier.applyRecipeOn(level, stack.copyWithCount(1),
                            recipe.value(), true));
                    fluidLeft[0] -= required;
                    done++;
                    continue;
                }

                // 2. GenericItemFilling
                if (GenericItemFilling.canItemBeFilled(level, stack)) {
                    int required = GenericItemFilling.getRequiredAmountForItem(level, stack, available);
                    if (required <= 0 || fluidLeft[0] < required) break;
                    ItemStack simulatedResult = GenericItemFilling.fillItem(
                            level, required, stack.copy(), available.copy());
                    if (simulatedResult.isEmpty()) break;
                    allResults.add(simulatedResult);
                    fluidLeft[0] -= required;
                    done++;
                    continue;
                }

                break;
            }

            if (done == 0) return TransportedResult.doNothing();

            success[0] = true;
            int consumed = contents.fluid().getAmount() - fluidLeft[0];
            if (consumed > 0) {
                setContents(gun, contents.withDrain(consumed));
            }
            broadcastFluidParticles(level, pos, contents.fluid());

            return finishInjectCount(item, stack, allResults, done);
        });

        if (success[0]) {
            damageGun(gun, player);
            com.alben.createhandmade.api.ToolUseEvents.post(HandMadeTool.INFUSION_GUN, level, pos,
                    gun, ItemStack.EMPTY);

            level.playSound(null, pos, FluidHelper.getEmptySound(contents.fluid()),
                    SoundSource.PLAYERS, 0.8f, 1.0f + level.random.nextFloat() * 0.2f);
        }
        return success[0];
    }

    public static TransportedResult finishInject(TransportedItemStack item, ItemStack stack,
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
    public static TransportedResult finishInjectCount(TransportedItemStack item, ItemStack stack,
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
        }
        TransportedItemStack leftStack = item.copy();
        leftStack.stack = left;
        return TransportedResult.convertToAndLeaveHeld(outputs, leftStack);
    }

    // ================== 存入流体容器（保留原逻辑） ==================

    public static boolean tryStoreFluid(Level level, BlockPos pos, Player player, ItemStack gun) {
        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        if (handler == null) return false;

        InfusionGunContents contents = getContents(gun);
        if (contents.isEmpty()) return false;

        FluidStack fluid = contents.fluid();
        int actual = handler.fill(fluid.copy(), IFluidHandler.FluidAction.EXECUTE);
        if (actual <= 0) return false;

        setContents(gun, contents.withDrain(actual));
        damageGun(gun, player);
        com.alben.createhandmade.api.ToolUseEvents.post(HandMadeTool.INFUSION_GUN, level, pos,
                gun, ItemStack.EMPTY);

        level.playSound(null, pos, FluidHelper.getEmptySound(fluid),
                SoundSource.PLAYERS, 1f, 1.0f + level.random.nextFloat() * 0.2f);
        return true;
    }

    /** 只读判定：该位置的流体容器能否（SIMULATE）接收枪内的流体。 */
    public static boolean canStoreFluidAt(Level level, BlockPos pos, ItemStack gun) {
        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        if (handler == null) return false;
        InfusionGunContents contents = getContents(gun);
        if (contents.isEmpty()) return false;
        return handler.fill(contents.fluid().copy(), IFluidHandler.FluidAction.SIMULATE) > 0;
    }

    // ================== 耐久 ==================

    public static void damageGun(ItemStack gun, Player player) {
        gun.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
    }

    // ================== 判定：能否交互 ==================

    public static boolean canInteractAt(Level level, BlockPos pos, ItemStack gun) {
        InfusionGunContents contents = getContents(gun);

        // 流体源方块：总是"可交互"（吸/放都由后续分支处理）
        if (isFluidSource(level, pos)) return true;

        // 容器：有液体可吸 或 枪有液体可存
        IFluidHandler fluidHandler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        if (fluidHandler != null) {
            if (!contents.isEmpty()) return true;
            for (int i = 0; i < fluidHandler.getTanks(); i++) {
                if (!fluidHandler.getFluidInTank(i).isEmpty()) return true;
            }
        }

        // 注入物品
        if (!contents.isEmpty() && canInjectItemsAt(level, pos, contents)) {
            return true;
        }

        // 放流体方块：枪内 ≥1000mB 且目标格可被顶掉
        // （判据与 tryPlaceFluidBlock 共用 canReplaceWithSource；真正的目标格选取在
        //   placementTarget 里做。这里不必单独判"点击位置本身是流体"那种情形 ——
        //   流体源在函数开头就已 return true，而射线是 SOURCE_ONLY，点到的流体只可能是源）
        if (!contents.isEmpty() && contents.amount() >= FLUID_BLOCK_AMOUNT) {
            for (Direction dir : Direction.values()) {
                BlockPos target = pos.relative(dir);
                if (canReplaceWithSource(level.getBlockState(target))) {
                    return true;
                }
            }
        }

        return false;
    }

    public static boolean canInjectItemsAt(Level level, BlockPos pos, InfusionGunContents contents) {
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
                int required = GenericItemFilling.getRequiredAmountForItem(level, item.stack, contents.fluid());
                if (required > 0 && contents.fluid().getAmount() >= required) {
                    found[0] = true;
                }
            }
            return TransportedResult.doNothing();
        });
        return found[0];
    }

    // ================== 配方查找 ==================

    @Nullable
    public static RecipeHolder<? extends StandardProcessingRecipe<?>> findFillingRecipe(
            Level level, ItemStack target, FluidStack fluid) {
        SingleRecipeInput input = new SingleRecipeInput(target);

        // ★ 序列组装不走配方池：它需要按「输入 + 中间物品」的组装进度解析，
        //   不是一条普通的 FILLING 配方，保持原样（含它自带的 matches + 流体判定谓词）。
        // Hand-only sequenced assembly (create_hand_made:hand_sequenced_assembly).
        Optional<RecipeHolder<HandMadeFillingRecipe>> handSequenced =
                HandMadeSequencedAssemblyRecipe.getStepRecipe(level, target, HandMadeFillingRecipe.class);
        if (handSequenced.isPresent()
                && handSequenced.get().value().getTool() == HandMadeTool.INFUSION_GUN
                && handSequenced.get().value().getRequiredFluid().test(fluid)) {
            return handSequenced.get();
        }

        Optional<RecipeHolder<FillingRecipe>> sequenced = SequencedAssemblyRecipe.getRecipe(
                level, input, AllRecipeTypes.FILLING.getType(), FillingRecipe.class,
                r -> r.value().matches(input, level) && r.value().getRequiredFluid().test(fluid));
        if (sequenced.isPresent()) return sequenced.get();

        // L3 exclusive step: type = create_hand_made:tool_recipe, infusion gun only.
        Optional<RecipeHolder<HandMadeFillingRecipe>> sequencedExclusive = SequencedAssemblyRecipe.getRecipe(
                level, input, HandMadeAssembly.toolRecipeType(), HandMadeFillingRecipe.class,
                r -> r.value().getRequiredFluid().test(fluid));
        if (sequencedExclusive.isPresent()
                && sequencedExclusive.get().value().getTool() == HandMadeTool.INFUSION_GUN) {
            return sequencedExclusive.get();
        }

        // 候选集改由统一配方池提供；匹配与流体判定留在本类。
        // 这里没有 CAN_BE_AUTOMATED 过滤 —— 改造前就没有，不新增。
        for (RecipeHolder<?> holder : HandMadeRecipePool.getBaseRecipes(HandMadeTool.INFUSION_GUN, level)) {
            // L3 独占配方（注液家族）：只认归属灌注枪的那些。
            // 流体判定与 Create 分支一样留在工具侧（matches 只管物品）。
            if (holder.value() instanceof HandMadeFillingRecipe exclusive) {
                if (exclusive.getTool() != HandMadeTool.INFUSION_GUN) continue;
                if (!exclusive.matches(input, level)) continue;
                if (!exclusive.getRequiredFluid().test(fluid)) continue;
                return new RecipeHolder<>(holder.id(), exclusive);
            }

            if (!(holder.value() instanceof FillingRecipe fr)) continue;
            if (!fr.matches(input, level)) continue;
            if (!fr.getRequiredFluid().test(fluid)) continue;
            return new RecipeHolder<>(holder.id(), fr);
        }

        return null;
    }

    /**
     * 取「注液类」配方要求的流体。
     *
     * <p>Create 的 {@link FillingRecipe} 与本模组的 {@link HandMadeFillingRecipe} 都继承
     * {@code StandardProcessingRecipe}，但那个公共父类型上<b>没有</b> {@code getRequiredFluid()}
     * （Create 只把它放在 FillingRecipe 上），所以这里把两边的取法收拢到一处，
     * 调用点就不必各写一次 instanceof。</p>
     *
     * @throws IllegalStateException 传入的不是注液类配方（正常流程到不了这里）
     */
    public static SizedFluidIngredient requiredFluidOf(StandardProcessingRecipe<?> recipe) {
        if (recipe instanceof FillingRecipe filling) {
            return filling.getRequiredFluid();
        }
        if (recipe instanceof HandMadeFillingRecipe exclusive) {
            return exclusive.getRequiredFluid();
        }
        throw new IllegalStateException("Not a filling recipe: " + recipe);
    }

    // ================== 数据组件 ==================

    public static InfusionGunContents getContents(ItemStack gun) {
        InfusionGunContents contents = gun.get(ModDataComponents.INFUSION_GUN_CONTENTS.get());
        if (contents == null) {
            contents = new InfusionGunContents(FluidStack.EMPTY);
        }
        return contents;
    }

    public static void setContents(ItemStack gun, InfusionGunContents contents) {
        if (contents.isEmpty()) {
            gun.remove(ModDataComponents.INFUSION_GUN_CONTENTS.get());
        } else {
            gun.set(ModDataComponents.INFUSION_GUN_CONTENTS.get(), contents);
        }
    }

    // ================== 玩家下线清理 ==================

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID uuid = event.getEntity().getUUID();
        PRESSING.remove(uuid);
        PENDING_EXTRACT.remove(uuid);
        EXTRACT_DAMAGED.remove(uuid);
        PICKUP_TRIGGERED.remove(uuid);
        EXTRACT_TRIGGERED.remove(uuid);
    }

    /**
     * 死亡重生后 UUID 不变、这些表却还在：旧的 {@code PressInfo} 会让玩家重生后
     * 空手（或换手持枪）长按任意物品时，继续按旧的位置/模式抽放流体。
     * 重生和下线一样清掉，行为对齐。
     */
    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        UUID uuid = event.getEntity().getUUID();
        PRESSING.remove(uuid);
        PENDING_EXTRACT.remove(uuid);
        EXTRACT_DAMAGED.remove(uuid);
        PICKUP_TRIGGERED.remove(uuid);
        EXTRACT_TRIGGERED.remove(uuid);
    }

    // ================== Tooltip ==================

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        InfusionGunContents contents = getContents(stack);

        if (contents.isEmpty()) {
            tooltip.add(Component.translatable("item.create_hand_made.infusion_gun.empty")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            FluidStack fluid = contents.fluid();
            tooltip.add(Component.translatable("item.create_hand_made.infusion_gun.contents",
                            fluid.getHoverName(),
                            fluid.getAmount(),
                            InfusionGunContents.capacity())
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    @SuppressWarnings("removal")
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(SimpleCustomRenderer.create(this, new InfusionGunRenderer()));
    }

    // ================== 广播流体粒子 ==================

    public static void broadcastFluidParticles(Level level, BlockPos pos, FluidStack fluid) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (fluid.isEmpty()) return;

        FluidParticlesPacket packet = new FluidParticlesPacket(pos, fluid.copy());
        double rangeSq = 64.0 * 64.0;

        for (ServerPlayer p : serverLevel.players()) {
            if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= rangeSq) {
                PacketDistributor.sendToPlayer(p, packet);
            }
        }
    }
}
