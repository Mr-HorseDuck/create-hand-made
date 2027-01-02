package com.alben.createhandmade.item;

import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.api.HandMadeResult;
import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.network.ModNetwork;
import com.alben.createhandmade.network.PressParticlesPacket;
import com.alben.createhandmade.network.PressParticlesPacket.ParticleStyle;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.alben.createhandmade.recipe.HandMadeToolRecipeLike;
import com.alben.createhandmade.recipe.ToolType;
import com.alben.createhandmade.Config;
import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.config.SyncedServerConfig;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import com.simibubi.create.content.kinetics.press.PressingRecipe;
import com.simibubi.create.content.logistics.filter.FilterItemStack;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlock;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.item.ItemHelper;
import com.simibubi.create.foundation.recipe.RecipeApplier;
import com.simibubi.create.foundation.recipe.RecipeFinder;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.RecipeWrapper;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Mod.EventBusSubscriber
public class PressHammerItem extends Item {

    private static final Object COMPACTING_RECIPE_KEY = new Object();

    /** 粒子包的就近广播半径（与状态包一致，沿用原来的 64 格可见范围）。 */
    private static final double PARTICLE_RANGE = 64.0;

    /** 兜底倍率；实际值由配置 {@code [tools.press_hammer] crit_damage_percent} 决定（百分比）。 */
    private static final float DEFAULT_CHARGED_CRIT_MULTIPLIER = 1.5F;

    /**
     * 蓄力命中标记：目标 → (蓄力玩家, 蓄力时刻)。
     *
     * <p>只在 {@code player.attack()} 这次同步调用期间存在 —— 伤害/击退事件都在里面
     * 同步触发，调用返回即清除，所以"一次蓄力只加成这一击"。记录攻击者是为了防止
     * 同一窗口里别的来源（队友、宠物、岩浆）打在同一目标上蹭到加成。</p>
     */
    private static final Map<UUID, ChargeMark> CHARGE_TARGET = new java.util.concurrent.ConcurrentHashMap<>();

    private static final Map<UUID, Long> CHARGED_ATTACK = new java.util.concurrent.ConcurrentHashMap<>();

    private record ChargeMark(UUID attacker, long gameTime) {
    }

    public PressHammerItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 15;
    }

    // ================= 拦截右键 =================

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!(player.getMainHandItem().getItem() instanceof PressHammerItem)) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();

        boolean shouldIntercept = false;

        if (level.getBlockEntity(pos) instanceof DepotBlockEntity depot) {
            shouldIntercept = !depot.getHeldItem().isEmpty();
        } else if (BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE) != null) {
            shouldIntercept = true;
        } else if (level.getBlockState(pos).getBlock() instanceof BasinBlock
                && level.getBlockEntity(pos) instanceof BasinBlockEntity basin) {
            shouldIntercept = !basin.isEmpty();
        }

        if (shouldIntercept) {
            event.setUseBlock(Event.Result.DENY);
        }
    }

    // ================= 蓄力 =================

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    // ================= 蓄力刚满：提示音 =================

    /**
     * 蓄力刚满那一刻（usedTicks == chargeTicks）播一声提示音。
     *
     * <p>与风箱同一套做法、同一个音效 {@link AllSoundEvents#CONFIRM}（Create 自带的
     * "确认叮"，语义是"就绪"）。只在客户端播：这是给操作者本人的即时反馈，
     * 服务端 {@code playSound(null, …)} 会广播给附近所有人，蓄力提示音不该如此。</p>
     *
     * <p>用 {@code usedTicks == chargeTicks} 精确触发一次 —— 若写
     * {@code usedTicks % chargeTicks} 会每 chargeTicks tick 重复响。</p>
     */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) return;
        int usedTicks = getUseDuration(stack) - remainingTicks;
        // ★ 这里跑在两侧：客户端读的是服务端同步下来的值，才能和 releaseUsing 的判定对齐
        int chargeTicks = SyncedServerConfig.pressHammerCharge();
        if (usedTicks == chargeTicks && level.isClientSide) {
            player.playSound(AllSoundEvents.CONFIRM.getMainEvent(), 1.0f, 1.0f);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;
        if (level.isClientSide) return;

        int usedTicks = getUseDuration(stack) - timeLeft;
        // ★ 冲压锤的蓄力阈值是 pressHammerChargeTicks（默认 15），不是风箱的 10。
        //   之前误读 bellowsChargeTicks，导致 10~14 tick 松手时服务端照砸、
        //   但客户端提示音（按 15 判定）没响，玩家以为没蓄够。
        //   取值统一走 SyncedServerConfig：两侧拿到同一份服务端权威参数。
        if (usedTicks < SyncedServerConfig.pressHammerCharge()) return;

        long gameTime = level.getGameTime();
        player.swing(player.getUsedItemHand(), true);
        // ★ 副手使用冲压锤时扣耐久/广播破损也必须报到副手槽，不能写死主手（审计 P2 #24）
        EquipmentSlot usedSlot = player.getUsedItemHand() == InteractionHand.MAIN_HAND
                ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;

        double entityReach = player.getAttributeValue(ForgeMod.ENTITY_REACH.get());
        Vec3 eye = player.getEyePosition(1);
        Vec3 look = player.getViewVector(1);

        EntityHitResult entityHit = findEntityHit(player, eye, look, entityReach);
        if (entityHit != null && entityHit.getEntity() instanceof LivingEntity target) {
            CHARGE_TARGET.put(target.getUUID(), new ChargeMark(player.getUUID(), gameTime));
            AllSoundEvents.MECHANICAL_PRESS_ACTIVATION.playOnServer(
                    level, target.blockPosition(), 1f, 0.8f);
            CHARGED_ATTACK.put(player.getUUID(), gameTime);
            try {
                player.attack(target);
            } finally {
                // ★ 一次蓄力只作用于这一击：LivingHurtEvent / LivingKnockBackEvent
                //   都在 attack() 里同步触发，返回后立刻撤标记，后续落在同一目标上的
                //   伤害（含同 tick 内别的来源）就吃不到加成了。
                CHARGE_TARGET.remove(target.getUUID());
            }
            stack.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(usedSlot));
            return;
        }

        double blockReach = player.getAttributeValue(ForgeMod.BLOCK_REACH.get());
        Vec3 end = eye.add(look.scale(blockReach));
        BlockHitResult hit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            List<ItemStack> particleItems = findTargetItems(level, pos);

            // ★ 批量：读附魔等级（工作盆与置物台/传送带都吃「批量加工」；审计 P3 #43）
            int batchSize = BatchCrafting.getBatchSize(stack);

            boolean basinPressed = tryPressBasin(level, pos, null, false, batchSize).isSuccess();
            boolean beltPressed = tryPressTransported(level, pos, null, batchSize);

            if (!particleItems.isEmpty()) {
                broadcastParticles(level, pos, particleItems);
            }
            AllSoundEvents.MECHANICAL_PRESS_ACTIVATION.playOnServer(level, pos, 1f, 0.8f);

            // ★ 只有真压到东西才磨损：对着普通方块 / 空容器砸不该扣耐久
            if (basinPressed || beltPressed) {
                stack.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(usedSlot));
            }
        } else {
            // ★ 对空挥只有动静，不扣耐久
            Vec3 soundPos = eye.add(look.scale(1.0));
            level.playSound(null, BlockPos.containing(soundPos),
                    SoundEvents.PLAYER_ATTACK_STRONG,
                    SoundSource.PLAYERS, 0.6f, 0.9f);
        }
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        if (enchantment == Enchantments.SHARPNESS) return true;
        return super.canApplyAtEnchantingTable(stack, enchantment);
    }

    @Nullable
    public static EntityHitResult findEntityHit(Player player, Vec3 eye, Vec3 look, double reach) {
        Vec3 end = eye.add(look.scale(reach));
        AABB box = player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.0);
        return ProjectileUtil.getEntityHitResult(
                player, eye, end, box,
                e -> !e.isSpectator() && e.isPickable() && e instanceof LivingEntity,
                reach * reach);
    }

    // ================= 普通攻击扣耐久 =================

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;

        // ★ 先无条件消费「已蓄力待结算」标记：蓄力攻击可能来自副手（getUsedItemHand()==OFF_HAND），
        //   以前主手不是冲压锤就直接 return，副手蓄力留下的标记会一直滞留（审计 P2 #24）。
        //   2 tick 内的这一击就是蓄力攻击本身（releaseUsing 已扣过耐久），不再重复扣。
        Long t = CHARGED_ATTACK.remove(player.getUUID());
        if (t != null && player.level().getGameTime() - t <= 2) return;

        if (!(player.getMainHandItem().getItem() instanceof PressHammerItem)) return;
        player.getMainHandItem().hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
    }

    /**
     * 退服时清掉该玩家的「已蓄力待结算」标记。
     *
     * <p>{@link #CHARGED_ATTACK} 正常只在下次攻击时 {@code remove}，玩家退服不会经过那条路径；
     * 不清的话条目按玩家数累积，且重新进服后同名 UUID 会带着旧标记进来。</p>
     */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            UUID id = event.getEntity().getUUID();
            CHARGED_ATTACK.remove(id);
        }
    }

    /**
     * 客户端退出世界时清空（{@code PlayerLoggedOutEvent} 只在服务端触发，
     * 客户端那侧的静态表得靠 {@code ClientPlayerNetworkEvent.LoggingOut} 收尾，审计 T3）。
     */
    public static void clearClientState() {
        CHARGE_TARGET.clear();
        CHARGED_ATTACK.clear();
    }

    // ================= 蓄力暴击 =================

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) return;

        ChargeMark mark = CHARGE_TARGET.get(target.getUUID());
        if (mark == null) return;

        long elapsed = target.level().getGameTime() - mark.gameTime();
        if (elapsed > Config.INSTANCE.pressHammerChargeWindowTicks.get()) {
            CHARGE_TARGET.remove(target.getUUID());
            return;
        }

        // ★ 只认蓄力玩家本人打出的这一击。之前只要目标有标记，窗口内任何来源
        //   （队友 / 宠物 / 岩浆 / 摔落 / 玩家自己的第二下）都吃 1.5 倍。
        if (!(event.getSource().getEntity() instanceof Player attacker)
                || !attacker.getUUID().equals(mark.attacker())) {
            return;
        }

        if (isVanillaCritCondition(attacker)) {
            return;
        }

        float originalDamage = event.getAmount();
        event.setAmount(originalDamage * chargedCritMultiplier());
    }

    /** 蓄力暴击倍率：配置里是百分比（150 = 1.5 倍）。 */
    private static float chargedCritMultiplier() {
        try {
            return Config.INSTANCE.pressHammerCritDamagePercent.get() / 100.0F;
        } catch (Throwable t) {
            return DEFAULT_CHARGED_CRIT_MULTIPLIER;
        }
    }

    private static boolean isVanillaCritCondition(Player player) {
        return player.fallDistance > 0.0F
                && !player.onGround()
                && !player.isInWater()
                && !player.isPassenger()
                && !player.hasEffect(MobEffects.BLINDNESS)
                && !player.isFallFlying();
    }

    // ================= 蓄力额外击退 =================

    @SubscribeEvent
    public static void onKnockback(LivingKnockBackEvent event) {
        LivingEntity target = event.getEntity();
        // 只认服务端那一次：事件在两侧都会触发，客户端跑一遍纯属重复加成 + 白碰静态表（审计 T5）
        if (target.level().isClientSide) return;
        ChargeMark mark = CHARGE_TARGET.get(target.getUUID());
        if (mark == null) return;

        long elapsed = target.level().getGameTime() - mark.gameTime();
        if (elapsed > Config.INSTANCE.pressHammerChargeWindowTicks.get()) {
            CHARGE_TARGET.remove(target.getUUID());
            return;
        }

        // 击退事件不带攻击者（LivingKnockBackEvent 没有 getAttacker），来源校验交给
        // "标记只存活于 player.attack() 这次同步调用期间"这条约束来保证。
        event.setStrength(event.getStrength() + 2.0F);
        CHARGE_TARGET.remove(target.getUUID());
    }

    // ================= 探测目标物品 =================

    public static List<ItemStack> findTargetItems(Level level, BlockPos pos) {
        List<ItemStack> result = new ArrayList<>();

        if (level.getBlockEntity(pos) instanceof DepotBlockEntity depot) {
            ItemStack s = depot.getHeldItem();
            if (!s.isEmpty()) result.add(s.copy());
            return result;
        }

        if (level.getBlockEntity(pos) instanceof BasinBlockEntity basin) {
            for (int i = 0; i < basin.inputInventory.getSlots(); i++) {
                ItemStack s = basin.inputInventory.getItem(i);
                if (!s.isEmpty()) result.add(s.copy());
            }
            return result;
        }

        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler != null) {
            handler.handleProcessingOnAllItems(item -> {
                if (!item.stack.isEmpty()) result.add(item.stack.copy());
                return TransportedResult.doNothing();
            });
        }

        return result;
    }

    // ================= 广播粒子 =================

    public static void broadcastParticles(Level level, BlockPos pos, List<ItemStack> stacks) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (stacks.isEmpty()) return;

        PressParticlesPacket packet = new PressParticlesPacket(pos, stacks, ParticleStyle.PRESS);

        // 就近广播：原来自己遍历 players 逐个 PLAYER 包，等于"一份内容 × 玩家数"次序列化。
        // 改用 NEAR 由服务端按 TargetPoint 分发（与 StirringStaffItem 的状态包同一口径），
        // 一次 send 覆盖 64 格内所有观察者。
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        PARTICLE_RANGE, serverLevel.dimension())),
                packet);
    }

    // ================= 工作盆（basin 家族） =================

    /**
     * 工作盆冲压（真正的实现）。
     *
     * @param simulate true = 只判定不执行：走到"该 apply 了"就返回 {@link HandMadeResult#SUCCESS}，
     *                 不改工作盆内容、不播特效
     */
    private static HandMadeResult tryPressBasinImpl(Level level, BlockPos pos,
                                                    @Nullable FilterItemStack filter, boolean simulate,
                                                    int batchLimit) {
        if (!(level.getBlockEntity(pos) instanceof BasinBlockEntity basin)) {
            return HandMadeResult.INVALID_TARGET;
        }
        if (basin.isEmpty()) return HandMadeResult.NO_INPUT;

        boolean sawFilteredOut = false;
        // 这一下最多压几份（「批量加工」附魔给的份数；API / 旧签名路径传 1）。每份都重新 match + apply，
        // 盆里料不够或产物放不下时 apply 失败即停（审计 P3 #43：以前工作盆路径完全忽略批量附魔）。
        int times = Math.max(1, batchLimit);

        // L3：独立 type + tool=press_hammer_basin
        for (Recipe<?> r : ToolRecipeCache.all(level)) {
            if (!(r instanceof HandMadeRecipes.Tool htr)) continue;
            if (htr.getTool() != ToolType.PRESS_HAMMER_BASIN) continue;
            if (!HandMadeRecipePool.isAvailable(ToolType.PRESS_HAMMER_BASIN, level, htr)) continue;
            if (!BasinRecipe.match(basin, htr)) continue;

            if (!resultsPassFilter(level, htr, filter)) {
                sawFilteredOut = true;
                continue;
            }
            if (simulate) return HandMadeResult.SUCCESS;

            int done = 0;
            while (done < times && BasinRecipe.match(basin, htr) && BasinRecipe.apply(basin, htr)) {
                done++;
            }
            if (done > 0) {
                basin.notifyChangeOfContents();
                return HandMadeResult.SUCCESS;
            }
        }

        // L1：RecipeFinder
        try {
            for (Recipe<?> recipe : RecipeFinder.get(COMPACTING_RECIPE_KEY, level,
                    PressHammerItem::matchStaticFilters)) {
                if (!BasinRecipe.match(basin, recipe)) continue;

                if (HandMadeRecipePool.isRecipeDisabled(ToolType.PRESS_HAMMER_BASIN,
                        HandMadeRecipePool.recipeIdOf(level, recipe))) {
                    sawFilteredOut = true;
                    continue;
                }

                if (!resultsPassFilter(level, recipe, filter)) {
                    sawFilteredOut = true;
                    continue;
                }
                if (simulate) return HandMadeResult.SUCCESS;

                int done = 0;
                while (done < times && BasinRecipe.match(basin, recipe) && BasinRecipe.apply(basin, recipe)) {
                    done++;
                }
                if (done > 0) {
                    basin.notifyChangeOfContents();
                    return HandMadeResult.SUCCESS;
                }
            }
        } catch (Exception ex) {
            // 配方数据有问题（缺流体、原料表畸形等）时 Create 会抛，按压应当只是失败而不是崩游戏；
            // 但不能像以前那样直接吞掉——排查"按压没反应"时这是唯一的线索。
            CreateHandMade.LOGGER.debug("[HandMade] Press-hammer basin apply failed, recipe skipped", ex);
            return HandMadeResult.FAILED;
        }

        return sawFilteredOut ? HandMadeResult.FILTERED_OUT : HandMadeResult.NO_RECIPE;
    }

    // funnel：玩家手搓 / 第三方 API 两条路径都走这个入口，所以工具使用事件在这里发一次；
    // 预演（simulate）只判定不执行，不发。
    public static HandMadeResult tryPressBasin(Level level, BlockPos pos,
                                              @Nullable FilterItemStack filter, boolean simulate) {
        return tryPressBasin(level, pos, filter, simulate, 1);
    }

    /** 带批量上限的重载：这一下最多压 batchSize 份（「批量加工」附魔给的份数，审计 P3 #43）。 */
    public static HandMadeResult tryPressBasin(Level level, BlockPos pos,
                                              @Nullable FilterItemStack filter, boolean simulate,
                                              int batchSize) {
        HandMadeResult result = tryPressBasinImpl(level, pos, filter, simulate, batchSize);
        if (!simulate && result.isSuccess()) {
            ToolUseEvents.post(ToolType.PRESS_HAMMER_BASIN, level, pos, null, null);
        }
        return result;
    }

    /** 旧签名（boolean）。内部调用方继续用它。 */
    public static boolean tryPressBasin(Level level, BlockPos pos, @Nullable FilterItemStack filter) {
        return tryPressBasin(level, pos, filter, false).isSuccess();
    }

    private static boolean matchStaticFilters(Recipe<?> recipe) {
        boolean isCompressibleCrafting = recipe instanceof CraftingRecipe
                && !(recipe instanceof MechanicalCraftingRecipe)
                && canCompress(recipe)
                && !AllRecipeTypes.shouldIgnoreInAutomation(recipe);
        boolean isCompactingRecipe = recipe.getType() == AllRecipeTypes.COMPACTING.getType();
        return isCompressibleCrafting || isCompactingRecipe;
    }

    private static boolean canCompress(Recipe<?> recipe) {
        if (!(recipe instanceof CraftingRecipe)
                || !AllConfigs.server().recipes.allowShapedSquareInPress.get())
            return false;
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        return (ingredients.size() == 4 || ingredients.size() == 9)
                && ItemHelper.matchAllIngredients(ingredients);
    }

    // ================= 置物台 / 传送带（depot 家族） =================

    /** 单格输入的配方 wrapper；L3 查询按需创建用（绝大多数整合包没有 L3 配方，先建就是白分配）。 */
    private static RecipeWrapper wrapSingle(ItemStack input) {
        ItemStackHandler handler = new ItemStackHandler(1);
        handler.setStackInSlot(0, input.copyWithCount(1));
        return new RecipeWrapper(handler);
    }

    @Nullable
    public static Recipe<?> findPressingRecipe(Level level, ItemStack stack) {
        if (stack.isEmpty()) return null;

        // ---- 手搓序列组装（create_hand_made:hand_sequenced_assembly） ----
        // ★ 只有本模组工具会查这个桶，Create 机器永远读不到（见 HandMadeSequencedAssemblyRecipe）。
        Optional<HandMadeRecipes.Pressing> handSequenced =
                HandMadeSequencedAssemblyRecipe.getStepRecipe(level, stack, HandMadeRecipes.Pressing.class);
        if (handSequenced.isPresent() && handSequenced.get().getTool() == ToolType.PRESS_HAMMER_DEPOT) {
            return handSequenced.get();
        }
        // ---- L3 独占配方作为序列组装的一步（type = tool_recipe，机器读不到） ----
        Optional<HandMadeRecipes.Pressing> sequencedExclusive =
                HandMadeAssembly.findSequencedExclusive(level, stack, HandMadeRecipes.Pressing.class);
        if (sequencedExclusive.isPresent() && sequencedExclusive.get().getTool() == ToolType.PRESS_HAMMER_DEPOT) {
            return sequencedExclusive.get();
        }

        // ---- 段 1：L3 独立 type ----
        // ★ 懒创建：只有真的遇到 tool=press_hammer_depot 的 L3 配方才需要 wrapper
        RecipeWrapper l3Wrapper = null;

        for (ProcessingRecipe<RecipeWrapper> r : ToolRecipeCache.all(level)) {
            if (!(r instanceof HandMadeToolRecipeLike like)) continue;
            if (like.getTool() != ToolType.PRESS_HAMMER_DEPOT) continue;
            if (!HandMadeRecipePool.isAvailable(ToolType.PRESS_HAMMER_DEPOT, level, r)) continue;
            if (l3Wrapper == null) l3Wrapper = wrapSingle(stack);
            if (!r.matches(l3Wrapper, level)) continue;
            return r;
        }

        // ---- 段 2 + 3：L1 序列组装 / PRESSING ----
        Recipe<?> result = null;

        Optional<PressingRecipe> sequenced =
                SequencedAssemblyRecipe.getRecipe(level, stack,
                        AllRecipeTypes.PRESSING.getType(), PressingRecipe.class);
        if (sequenced.isPresent()) {
            result = sequenced.get();
        } else {
            ItemStackHandler handler = new ItemStackHandler(1);
            handler.setStackInSlot(0, stack.copyWithCount(1));
            RecipeWrapper wrapper = new RecipeWrapper(handler);

            result = AllRecipeTypes.PRESSING.find(wrapper, level)
                    .filter(AllRecipeTypes.CAN_BE_AUTOMATED)
                    .map(r -> (PressingRecipe) r)
                    .orElse(null);
        }

        if (result == null) return null;

        if (!HandMadeRecipePool.isAvailable(ToolType.PRESS_HAMMER_DEPOT, level, result)) return null;
        return result;
    }

    /** 旧签名（兼容调用方用），batchSize = 1。 */
    public static boolean tryPressTransported(Level level, BlockPos pos, @Nullable FilterItemStack filter) {
        return tryPressTransported(level, pos, filter, 1);
    }

    /**
     * 批量加工版本。
     *
     * @param batchSize 本次最多处理多少份。由调用方从工具栈上的 Batch Crafting 附魔读出。
     *                  处理 N 份 = 从物品堆叠里拆 N 个，逐个应用配方，产物累加。
     */
    private static HandMadeResult tryPressTransportedImpl(Level level, BlockPos pos,
                                                          @Nullable FilterItemStack filter,
                                                          int batchSize, boolean simulate) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return HandMadeResult.INVALID_TARGET;

        if (batchSize < 1) batchSize = 1;

        int[] processed = {0};        // 已处理的份数（跨所有 item 累计）
        boolean[] sawItem = {false};  // 目标上是否有非空物品（用于区分 NO_INPUT / NO_RECIPE）
        boolean[] simulatedOk = {false};
        final int maxBatch = batchSize;

        handler.handleProcessingOnAllItems(item -> {
            if (processed[0] >= maxBatch) return TransportedResult.doNothing();

            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();
            sawItem[0] = true;

            Recipe<?> recipe = findPressingRecipe(level, stack);
            if (recipe == null) return TransportedResult.doNothing();

            // ★ 本次从这个堆叠里拆出多少份（受剩余批量和堆叠数量双重限制）
            int toProcess = Math.min(maxBatch - processed[0], stack.getCount());
            if (toProcess <= 0) return TransportedResult.doNothing();

            // ★ 预演：判定"配方存在 + 过滤器放行"即可，不摇结果、不改物品
            if (simulate) {
                simulatedOk[0] = true;
                processed[0] += toProcess;
                return TransportedResult.doNothing();
            }

            // ★ 循环 toProcess 次，每次处理 1 个，累加产物。
            //   概率配方可能这一次什么都没摇出来 —— 那时这一份算"白磨"（料照扣，和研钵一致），
            //   但整批一份都没命中就不动料：之前不看单次结果、直接按份数扣料，
            //   整批都没命中时会变成"料没了、产物为零"。
            List<ItemStack> allResults = new ArrayList<>();
            int produced = 0;
            for (int i = 0; i < toProcess; i++) {
                List<ItemStack> one = RecipeApplier.applyRecipeOn(
                        level, stack.copyWithCount(1), recipe, true);
                boolean anyNonEmpty = false;
                for (ItemStack result : one) {
                    if (result.isEmpty()) continue;
                    anyNonEmpty = true;
                    allResults.add(result);
                }
                if (anyNonEmpty) produced++;
            }

            if (produced == 0) {
                CreateHandMade.debug("tryPressTransported: batch of {} rolled nothing, keep item at {}",
                        toProcess, pos);
                return TransportedResult.doNothing();
            }
            if (!resultsPassFilter(level, allResults, filter)) {
                return TransportedResult.doNothing();
            }

            processed[0] += toProcess;

            // 堆叠剩余：摇空的份也照扣（白磨）
            ItemStack left = stack.copy();
            left.shrink(toProcess);

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (ItemStack result : allResults) {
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
        });

        if (simulate) {
            if (simulatedOk[0]) return HandMadeResult.SUCCESS;
            return sawItem[0] ? HandMadeResult.NO_RECIPE : HandMadeResult.NO_INPUT;
        }
        return processed[0] > 0 ? HandMadeResult.SUCCESS : HandMadeResult.NO_RECIPE;
    }

    // funnel：玩家 / 第三方 API 都从这里进来（只有带 simulate 的这个重载真的干活），
    // 所以工具使用事件在这里发一次；预演（simulate）不发。
    public static HandMadeResult tryPressTransported(Level level, BlockPos pos,
                                                     @Nullable FilterItemStack filter,
                                                     int batchSize, boolean simulate) {
        HandMadeResult result = tryPressTransportedImpl(level, pos, filter, batchSize, simulate);
        if (!simulate && result.isSuccess()) {
            ToolUseEvents.post(ToolType.PRESS_HAMMER_DEPOT, level, pos, null, null);
        }
        return result;
    }

    /** 旧签名（boolean）。内部调用方继续用它。 */
    public static boolean tryPressTransported(Level level, BlockPos pos,
                                              @Nullable FilterItemStack filter, int batchSize) {
        return tryPressTransported(level, pos, filter, batchSize, false).isSuccess();
    }

    // ================= 过滤器辅助 =================

    private static boolean resultsPassFilter(Level level, Recipe<?> recipe,
                                             @Nullable FilterItemStack filter) {
        if (filter == null) return true;

        if (recipe instanceof BasinRecipe br) {
            try {
                List<ItemStack> results = br.rollResults();
                for (ItemStack s : results) {
                    if (!s.isEmpty() && filter.test(level, s)) return true;
                }
                return false;
            } catch (Exception ex) {
                // 摇不出结果（概率表为空等）时按"不过滤"处理，交给上层继续判
                CreateHandMade.LOGGER.debug(
                        "[HandMade] rollResults failed while filtering, treating as pass", ex);
            }
        }

        ItemStack result = recipe.getResultItem(level.registryAccess());
        return !result.isEmpty() && filter.test(level, result);
    }

    private static boolean resultsPassFilter(Level level, List<ItemStack> results,
                                             @Nullable FilterItemStack filter) {
        if (filter == null) return true;
        for (ItemStack s : results) {
            if (!s.isEmpty() && filter.test(level, s)) return true;
        }
        return false;
    }
}
