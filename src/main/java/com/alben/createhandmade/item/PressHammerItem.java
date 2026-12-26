package com.alben.createhandmade.item;

import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.api.HandMadeResult;
import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.network.PressParticlesPacket;
import com.alben.createhandmade.network.PressParticlesPacket.ParticleStyle;
import com.alben.createhandmade.recipe.BasinRecipeCompat;
import com.alben.createhandmade.recipe.HandMadePressingRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.zurrtum.create.AllRecipeTypes;
import com.zurrtum.create.AllSoundEvents;
import com.zurrtum.create.api.behaviour.BlockEntityBehaviour;
import com.zurrtum.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.zurrtum.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.zurrtum.create.content.kinetics.belt.transport.TransportedItemStack;
import com.zurrtum.create.content.kinetics.press.PressingRecipe;
import com.zurrtum.create.content.logistics.depot.DepotBlockEntity;
import com.zurrtum.create.content.processing.basin.BasinBlock;
import com.zurrtum.create.content.processing.basin.BasinBlockEntity;
import com.zurrtum.create.content.processing.basin.BasinInput;
import com.zurrtum.create.foundation.recipe.CreateSingleStackRollableRecipe;
import com.zurrtum.create.foundation.recipe.RecipeApplier;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class PressHammerItem extends Item {

    // 蓄力门槛 / 蓄力命中窗口已移到 ServerConfig（tools.press_hammer.*），运行时读 ——
    // 见 releaseUsing() 与电荷窗口判定。不能进静态字段：SERVER 配置只在进入世界后加载。

    public PressHammerItem(Properties properties) {
        super(properties);
    }

    // ================= 拦截右键 =================
    //
    // Fabric 用 UseBlockCallback 取代 NeoForge 的 PlayerInteractEvent.RightClickBlock。
    // 回调只能返回「消费 / 不消费」而不能单独禁止方块交互，因此命中时两端手动
    // player.startUsingItem(hand)，再返回 SUCCESS 把整个交互吃掉。

    public static InteractionResult interceptRightClick(Player player, Level level, InteractionHand hand,
                                                        BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!(player.getMainHandItem().getItem() instanceof PressHammerItem)) {
            return InteractionResult.PASS;
        }

        BlockPos pos = hit.getBlockPos();
        boolean shouldIntercept = false;

        if (level.getBlockEntity(pos) instanceof DepotBlockEntity depot) {
            TransportedItemStack held = depot.getHeldItem();
            shouldIntercept = held != null && !held.stack.isEmpty();
        } else if (BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE) != null) {
            shouldIntercept = true;
        } else if (level.getBlockState(pos).getBlock() instanceof BasinBlock
                && level.getBlockEntity(pos) instanceof BasinBlockEntity basin) {
            shouldIntercept = !basin.isEmpty();
        }

        if (!shouldIntercept) {
            return InteractionResult.PASS;
        }

        player.startUsingItem(hand);
        return InteractionResult.SUCCESS;
    }

    // ================= 蓄力 =================

    /**
     * 蓄力期间的反馈：<b>蓄力完成的那一刻</b>播一声轻提示（本地播，个人反馈，不广播）。
     */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) {
            return;
        }

        int usedTicks = getUseDuration(stack, entity) - remainingTicks;
        int chargeTicks = ServerConfig.INSTANCE.pressHammerChargeTicks.get();
        if (usedTicks == chargeTicks && level.isClientSide()) {
            player.playSound(AllSoundEvents.CONFIRM.getMainEvent(), 1f, 1.0f);
        }
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            return false;
        }

        int usedTicks = getUseDuration(stack, entity) - timeLeft;
        // 蓄力门槛读 SERVER 配置（运行时读）
        if (usedTicks < ServerConfig.INSTANCE.pressHammerChargeTicks.get()) {
            return false;
        }
        if (level.isClientSide()) {
            return false;
        }

        // 26.3 起 LivingEntity#swing 只剩 (InteractionHand, SwingAnimation, boolean) 形态，
        // 原来由物品自带的那种「挥动动画」被拆成了 attack / interact 两份动画数据；
        // 这里走的是 use()，语义上是「使用物品的挥动」，取物品的 interact 动画。
        InteractionHand swingHand = player.getUsedItemHand();
        SwingAnimation swingAnimation = player.getItemInHand(swingHand).getInteractAnimation();
        player.swing(swingHand, swingAnimation, true);

        // 生物
        double entityReach = player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        Vec3 eye = player.getEyePosition(1);
        Vec3 look = player.getViewVector(1);

        EntityHitResult entityHit = findEntityHit(player, eye, look, entityReach);
        if (entityHit != null && entityHit.getEntity() instanceof LivingEntity target) {
            AllSoundEvents.MECHANICAL_PRESS_ACTIVATION.playOnServer(
                    level, target.blockPosition(), 1f, 0.8f);

            player.attack(target);
            // 蓄力暴击 + 额外击退：26.1 无 CriticalHitEvent / LivingKnockBackEvent，
            // 直接在命中分支里补伤害与击退。
            applyChargeBonus(player, target, level);
            return true;
        }

        // 方块
        double blockReach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        Vec3 end = eye.add(look.scale(blockReach));
        BlockHitResult hit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            List<ItemStack> particleItems = findTargetItems(level, pos);

            // 先压工作盆，未命中再压置物台/传送带（保持原来的短路顺序）
            if (!tryPressBasin(level, pos, stack)) {
                tryPressTransported(level, pos, stack);
            }

            if (!particleItems.isEmpty()) {
                broadcastParticles(level, pos, particleItems);
            }
            AllSoundEvents.MECHANICAL_PRESS_ACTIVATION.playOnServer(level, pos, 1f, 0.8f);

            // 蓄力挥击本身消耗耐久，无论是否真的压到东西
            stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        } else {
            // 空挥：用原版重击挥空音效，而不是机械压床启动音
            Vec3 soundPos = eye.add(look.scale(1.0));
            level.playSound(null, BlockPos.containing(soundPos),
                    SoundEvents.PLAYER_ATTACK_STRONG,
                    SoundSource.PLAYERS, 0.6f, 0.9f);
            stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
        return true;
    }

    /** 蓄力命中：按配置的暴击倍率补伤害（默认 1.5× → 额外 0.5 倍）+ 额外击退。 */
    private static void applyChargeBonus(Player player, LivingEntity target, Level level) {
        if (level instanceof ServerLevel serverLevel) {
            float extra = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE)
                    * (chargedCritMultiplier() - 1.0f);
            if (extra > 0) {
                // 同一 tick 内第二次 hurt 会被无敌帧吃掉，这里临时清零
                // 26.3 起 invulnerableTime 字段变 private，改用 get/set。
                int prevInvulnerable = target.getInvulnerableTime();
                target.setInvulnerableTime(0);
                target.hurtServer(serverLevel, player.damageSources().playerAttack(player), extra);
                target.setInvulnerableTime(prevInvulnerable);
            }
        }

        // ★ 击退方向：LivingEntity#knockback 内部算的是「delta - dir」，也就是传进去的
        //   (x, z) 会被**减去**。原版 Player#causeExtraKnockback 传的正是
        //   (sin(yaw), -cos(yaw)) —— 朝向的反向量。
        //   所以要把目标推离玩家，这里必须传「目标 → 玩家」的方向；之前传的是
        //   「玩家 → 目标」，减完之后反而把目标往玩家身上拽。
        //
        // 26.2 线：knockback 多了 (DamageSource, float damage) 两个参数
        // （26.1 线是 3 参数版本 —— 这是两条线唯一需要分叉的调用）。
        Vec3 away = player.position().subtract(target.position());
        target.knockback(2.4, away.x, away.z, player.damageSources().playerAttack(player), 0f);
    }

    /** 蓄力暴击倍率：配置里是百分比（150 = 1.5 倍）；配置尚未加载时兜底 1.5。 */
    private static float chargedCritMultiplier() {
        try {
            return ServerConfig.INSTANCE.pressHammerCritDamagePercent.get() / 100.0F;
        } catch (Throwable t) {
            return 1.5F;
        }
    }

    /**
     * 退服时清理该玩家的静态状态。
     *
     * <p>本移植版蓄力暴击在命中分支即时结算，没有「已蓄力待结算」表，这里保留为公开入口，
     * 供 CreateHandMade 的 DISCONNECT 钩子与 HandSawItem.clearPlayer 对齐调用。</p>
     */
    public static void clearPlayer(UUID uuid) {
    }

    @Nullable
    private static EntityHitResult findEntityHit(Player player, Vec3 eye, Vec3 look, double reach) {
        Vec3 end = eye.add(look.scale(reach));
        AABB box = player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.0);
        return ProjectileUtil.getEntityHitResult(
                player, eye, end, box,
                e -> !e.isSpectator() && e.isPickable() && e instanceof LivingEntity,
                reach * reach);
    }

    // ================= 探测目标物品 =================

    private static List<ItemStack> findTargetItems(Level level, BlockPos pos) {
        List<ItemStack> result = new ArrayList<>();

        if (level.getBlockEntity(pos) instanceof DepotBlockEntity depot) {
            TransportedItemStack held = depot.getHeldItem();
            if (held != null && !held.stack.isEmpty()) {
                result.add(held.stack.copy());
            }
            return result;
        }

        if (level.getBlockEntity(pos) instanceof BasinBlockEntity basin) {
            for (int i = 0; i < basin.itemCapability.getContainerSize(); i++) {
                ItemStack s = basin.itemCapability.getItem(i);
                if (!s.isEmpty()) {
                    result.add(s.copy());
                }
            }
            return result;
        }

        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler != null) {
            handler.handleProcessingOnAllItems(item -> {
                if (!item.stack.isEmpty()) {
                    result.add(item.stack.copy());
                }
                return TransportedResult.doNothing();
            });
        }

        return result;
    }

    // ================= 广播粒子 =================

    private static void broadcastParticles(Level level, BlockPos pos, List<ItemStack> stacks) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (stacks.isEmpty()) {
            return;
        }

        PressParticlesPacket packet = new PressParticlesPacket(pos, stacks, ParticleStyle.PRESS);
        double rangeSq = 64.0 * 64.0;

        for (ServerPlayer p : serverLevel.players()) {
            if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= rangeSq) {
                ServerPlayNetworking.send(p, packet);
            }
        }
    }

    // ================= 工作盆 =================

    public static boolean tryPressBasin(Level level, BlockPos pos) {
        return tryPressBasin(level, pos, ItemStack.EMPTY, false).isSuccess();
    }

    /** 配方加成功后发事件；旧写法保留。 */
    public static boolean tryPressBasin(Level level, BlockPos pos, ItemStack tool) {
        return tryPressBasin(level, pos, tool, false).isSuccess();
    }

    /**
     * 冲压工作盆。
     *
     * @param tool     冲压锤本身（用于读「批量加工」附魔与配置）；{@link ItemStack#EMPTY} 表示不批量。
     * @param simulate true = 只判定、不改工作盆，不播特效
     */
    public static HandMadeResult tryPressBasin(Level level, BlockPos pos, ItemStack tool, boolean simulate) {
        if (level == null || pos == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide()) return HandMadeResult.CLIENT_SIDE;
        if (!(level.getBlockEntity(pos) instanceof BasinBlockEntity basin)) return HandMadeResult.INVALID_TARGET;
        if (basin.isEmpty()) return HandMadeResult.NO_INPUT;

        // ★ 批量加工附魔：一次挥击按等级连压 N 次（2/4/8），耐久仍只扣 1 点。
        //   配置 tools.press_hammer.process_full_stack 打开时整组处理（对应 Create 的 bulkPressing）。
        int maxBatch = fullStackBatch(level, tool, basin);
        if (simulate) maxBatch = 1;
        final int batch = maxBatch;

        // 候选集 = COMPACTING ∪ 可压缩工作台配方，由配方池提供并按配方管理器的
        // 全局顺序合并 —— 与改造前 RecipeFinder.get(level, predicate) 的遍历顺序一致。
        //
        // try/catch 刻意保留：收集与匹配都会遍历全量配方并调用配方自身的
        // getIngredients() / matches，任何一条畸形配方抛异常都不应该中断冲压。
        try {
            List<RecipeHolder<?>> merged = HandMadeRecipePool.mergeInGlobalOrder(level,
                    HandMadeRecipePool.getBaseRecipes(HandMadeTool.PRESS_HAMMER_BASIN, level),
                    HandMadeRecipePool.getBaseRecipes(HandMadeTool.PRESS_HAMMER_AUTO_SQUARE, level));
            BasinInput input = new BasinInput(basin);
            if (simulate) {
                for (RecipeHolder<?> holder : merged) {
                    if (BasinRecipeCompat.matches(input, holder.value(), level)) {
                        return HandMadeResult.SUCCESS;
                    }
                }
                return HandMadeResult.NO_RECIPE;
            }
            boolean any = false;
            for (int round = 0; round < batch; round++) {
                boolean applied = false;
                for (RecipeHolder<?> holder : merged) {
                    if (BasinRecipeCompat.matches(input, holder.value(), level)
                            && BasinRecipeCompat.apply(input, holder.value(), level)) {
                        basin.notifyChangeOfContents();
                        any = true;
                        applied = true;
                        break;
                    }
                }
                if (!applied) break;   // 盆里已经匹配不上了，提前收手
            }
            if (any) {
                ToolUseEvents.post(HandMadeTool.PRESS_HAMMER_BASIN, level, pos, tool, ItemStack.EMPTY);
            }
            return any ? HandMadeResult.SUCCESS : HandMadeResult.NO_RECIPE;
        } catch (Exception ignored) {
            // 防御畸形配方导致整个冲压中断
            return HandMadeResult.FAILED;
        }
    }

    /**
     * 一次冲压最多做几轮：默认看「批量加工附魔」（1 / 2 / 4 / 8）。
     *
     * <p>配置 {@code tools.press_hammer.process_full_stack} 打开时整组：
     * 工作盆里最多那一摞有几件就压几轮（对应 Create 的 {@code recipes.bulkPressing}）。
     * 配方匹配不上时会提前退出循环，所以不会空转。</p>
     */
    private static int fullStackBatch(Level level, ItemStack tool, BasinBlockEntity basin) {
        if (!ServerConfig.INSTANCE.pressHammerProcessFullStack.get()) {
            return BatchCrafting.batchSize(level, tool);
        }
        int max = 1;
        for (int i = 0; i < basin.itemCapability.getContainerSize(); i++) {
            ItemStack stack = basin.itemCapability.getItem(i);
            if (!stack.isEmpty()) {
                max = Math.max(max, stack.getCount());
            }
        }
        return max;
    }

    // ================= 置物台 / 传送带 =================

    @Nullable
    public static RecipeHolder<?> findPressingRecipe(Level level, ItemStack stack) {
        // 候选集改由统一配方池提供；matches 与 automation 过滤留在本类。
        // Create Fly 在加载期已把序列组装展开成普通 PRESSING 配方，因此这里天然覆盖。
        SingleRecipeInput recipeInput = new SingleRecipeInput(stack);
        for (RecipeHolder<?> holder : HandMadeRecipePool.getBaseRecipes(HandMadeTool.PRESS_HAMMER_DEPOT, level)) {
            // automation 过滤保留在调用方：配方池与 JEI 都不过滤这些“仅手动”配方。
            if (!AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)) {
                continue;
            }

            // L3 独占配方（冲压家族）：只认归属置物台的那些
            if (holder.value() instanceof HandMadePressingRecipe exclusive) {
                if (exclusive.getTool() != HandMadeTool.PRESS_HAMMER_DEPOT) {
                    continue;
                }
                if (!exclusive.matches(recipeInput, level)) {
                    continue;
                }
                return holder;
            }

            if (!(holder.value() instanceof PressingRecipe pressing)) {
                continue;
            }
            if (!pressing.matches(recipeInput, level)) {
                continue;
            }
            return holder;
        }
        return null;
    }

    public static boolean tryPressTransported(Level level, BlockPos pos) {
        return tryPressTransported(level, pos, ItemStack.EMPTY, false).isSuccess();
    }

    /**
     * @param tool 冲压锤本身（用于读「批量加工」附魔）；{@link ItemStack#EMPTY} 表示不批量。
     */
    public static boolean tryPressTransported(Level level, BlockPos pos, ItemStack tool) {
        return tryPressTransported(level, pos, tool, false).isSuccess();
    }

    /**
     * 冲压置物台 / 传送带。
     *
     * @param simulate true = 只判定、不改物品
     */
    public static HandMadeResult tryPressTransported(Level level, BlockPos pos, ItemStack tool, boolean simulate) {
        if (level == null || pos == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide()) return HandMadeResult.CLIENT_SIDE;
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return HandMadeResult.INVALID_TARGET;

        boolean[] success = {false};
        // ★ 批量加工附魔：一次挥击按等级连压 N 次（2/4/8），耐久仍只扣 1 点。
        //   配置 tools.press_hammer.process_full_stack 打开时整组处理（对应 Create 的 bulkPressing）。
        final int enchantedBatch = BatchCrafting.batchSize(level, tool);

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) {
                return TransportedResult.doNothing();
            }
            ItemStack stack = item.stack;
            if (stack.isEmpty()) {
                return TransportedResult.doNothing();
            }

            int batch = ServerConfig.INSTANCE.pressHammerProcessFullStack.get()
                    ? Math.max(1, stack.getCount())
                    : enchantedBatch;
            if (simulate) batch = 1;

            RecipeHolder<?> recipe = findPressingRecipe(level, stack);
            if (recipe == null) {
                return TransportedResult.doNothing();
            }

            // 只在这一摞的数量范围内连压，绝不跨堆叠。
            int times = Math.min(batch, stack.getCount());
            if (simulate) {
                success[0] = true;
                return TransportedResult.doNothing();
            }
            List<TransportedItemStack> outputs = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                List<ItemStack> results;
                SingleRecipeInput input = new SingleRecipeInput(stack.copyWithCount(1));
                if (recipe.value() instanceof CreateSingleStackRollableRecipe rollable) {
                    results = RecipeApplier.applyRecipeOn(level.getRandom(), 1, input, rollable);
                } else {
                    results = List.of();
                }
                for (ItemStack result : results) {
                    if (result.isEmpty()) {
                        continue;
                    }
                    TransportedItemStack copy = item.copy();
                    copy.stack = result;
                    outputs.add(copy);
                }
            }

            // ★ 配方已匹配 → 消耗 times 个原料（无论产出是否为空）
            success[0] = true;

            ItemStack left = stack.copy();
            left.setCount(stack.getCount() - times);

            if (outputs.isEmpty()) {
                if (left.isEmpty()) {
                    return TransportedResult.removeItem();
                }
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
        });

        if (simulate) return success[0] ? HandMadeResult.SUCCESS : HandMadeResult.NO_RECIPE;
        if (success[0]) {
            ToolUseEvents.post(HandMadeTool.PRESS_HAMMER_DEPOT, level, pos, tool, ItemStack.EMPTY);
            return HandMadeResult.SUCCESS;
        }
        return HandMadeResult.NO_RECIPE;
    }
}
