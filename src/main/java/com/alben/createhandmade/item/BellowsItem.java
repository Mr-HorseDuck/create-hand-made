package com.alben.createhandmade.item;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.bellows.BellowsFanTypes;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.mixin.EntityAccessor;
import com.alben.createhandmade.network.BellowsBlastPacket;
import com.alben.createhandmade.recipe.HandMadeBellowsRecipe;
import com.zurrtum.create.AllBlockTags;
import com.zurrtum.create.AllDamageSources;
import com.zurrtum.create.AllSoundEvents;
import com.zurrtum.create.AllSynchedDatas;
import com.zurrtum.create.api.registry.CreateRegistries;
import com.zurrtum.create.api.behaviour.BlockEntityBehaviour;
import com.zurrtum.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.zurrtum.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.zurrtum.create.content.kinetics.belt.transport.TransportedItemStack;
import com.zurrtum.create.content.kinetics.fan.processing.FanProcessingType;
import com.zurrtum.create.content.logistics.depot.DepotBlockEntity;
import com.zurrtum.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.zurrtum.create.foundation.recipe.CreateSingleStackRollableRecipe;
import com.zurrtum.create.foundation.recipe.RecipeApplier;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.component.UseRemainder;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class BellowsItem extends Item {

    // 蓄力门槛已移到 ServerConfig（tools.bellows.charge_ticks），运行时读 —— 见 releaseUsing()。

    /**
     * 推力基础强度的兜底值；实际值读 {@code tools.bellows.push_strength}。
     * 配置未加载时（早期调用）回落到它。
     */
    private static final double DEFAULT_PUSH_BASE = 5;

    private static double pushBase() {
        try {
            return ServerConfig.INSTANCE.bellowsPushStrength.get();
        } catch (Throwable t) {
            return DEFAULT_PUSH_BASE;
        }
    }

    /** 熔炼 / 烟熏的着火秒数（0 表示不点燃）；读配置，未加载时回落默认值。 */
    private static int igniteSeconds(boolean blasting, int fallbackSeconds) {
        try {
            int seconds = blasting
                    ? ServerConfig.INSTANCE.bellowsBlastIgniteSeconds.get()
                    : ServerConfig.INSTANCE.bellowsSmokeIgniteSeconds.get();
            return Math.max(0, seconds);
        } catch (Throwable t) {
            return fallbackSeconds;
        }
    }

    /** 缠魂（失明 + 缓慢）的时长（tick）；读配置秒数 × 20，未加载时兜底 3 秒。 */
    private static int hauntingTicks() {
        try {
            return Math.max(0, ServerConfig.INSTANCE.bellowsHauntingSeconds.get()) * 20;
        } catch (Throwable t) {
            return 3 * 20;
        }
    }

    /**
     * 射线相关的最大有效距离（格）。
     * 仅在计算“射线终点”和“射线实体检测”时使用；加工判定与爆发粒子不受此限制。
     */
    private static final long BELLOWS_RAY_MAX_DISTANCE_SQR = 64L * 64L;

    /**
     * 风箱喷嘴相对玩家胸口的局部坐标（右手臂视角）：
     *   X = 屏幕右为正 / Y = 上为正 / Z = 前为正
     */
    private static final Vec3 BELLOWS_MUZZLE_OFFSET = new Vec3(0.55, -0.25, 0.7);

    /** Create: More Catalysts 的「爆炸」类型 id —— 它的冷却表要手动清，见 clearExplodingCooldown()。 */
    private static final Identifier EXPLODING_TYPE =
            Identifier.fromNamespaceAndPath("create_more_catalysts", "exploding");

    /** Create: Dragons Plus 的命名空间（染色类巫术按 id 认）。 */
    private static final String DRAGONS_PLUS_NAMESPACE = "create_dragons_plus";

    /** Dragons Plus 染色类型的路径前缀：{@code coloring_<dye>}。 */
    private static final String COLORING_PREFIX = "coloring_";

    /**
     * 上一次打「没有类型能加工」日志的游戏刻。
     *
     * <p>初值取 {@link Long#MIN_VALUE} 的一半：够小，但 {@code now - 它} 不会溢出成负数，
     * 保证首条日志一定会打出来。</p>
     */
    private static long LAST_NO_MEDIA_LOG = Long.MIN_VALUE / 2;

    public BellowsItem(Properties properties) {
        super(properties);
    }

    // ================= 右键拦截 =================

    public static InteractionResult interceptRightClick(Player player, Level level, InteractionHand hand,
                                                        BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!(player.getMainHandItem().getItem() instanceof BellowsItem)) {
            return InteractionResult.PASS;
        }

        BlockPos pos = hit.getBlockPos();
        boolean shouldIntercept = false;

        if (level.getBlockEntity(pos) instanceof DepotBlockEntity depot) {
            TransportedItemStack held = depot.getHeldItem();
            shouldIntercept = held != null && !held.stack.isEmpty();
        } else if (BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE) != null) {
            shouldIntercept = true;
        }

        if (!shouldIntercept) {
            return InteractionResult.PASS;
        }

        player.startUsingItem(hand);
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS_SERVER;
    }

    // ================= 蓄力 =================

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        // 风箱仅限主手使用（副手放介质）
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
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

    // ================= 蓄力刚满：提示音 =================

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) {
            return;
        }
        int usedTicks = getUseDuration(stack, entity) - remainingTicks;
        int chargeTicks = ServerConfig.INSTANCE.bellowsChargeTicks.get();
        if (usedTicks == chargeTicks && level.isClientSide()) {
            player.playSound(AllSoundEvents.CONFIRM.getMainEvent(), 1.0f, 1.0f);
        }
    }

    // ================= 松手 =================

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            return false;
        }

        int usedTicks = getUseDuration(stack, entity) - timeLeft;
        if (usedTicks < ServerConfig.INSTANCE.bellowsChargeTicks.get()) {
            return false;
        }
        if (level.isClientSide()) {
            return false;
        }

        // 副手介质 → 这次鼓风可用的候选类型（v2：可能是多个，按优先级挑）
        ItemStack media = player.getOffhandItem();
        BellowsMediaRegistry.EffectiveTypes effective = media.isEmpty()
                ? new BellowsMediaRegistry.EffectiveTypes(List.of(), null)
                : BellowsMediaRegistry.resolveEffective(media);
        List<Identifier> candidates = effective.ids();

        // 没有任何物品被加工时，效果类型退化为「优先级最高的候选」——决定实体效果 / 音效。
        FanProcessingType type = pickHighestPriority(candidates, effective.preferred());

        // 视线基础量
        double reach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        Vec3 eye = player.getEyePosition(1);
        Vec3 look = player.getViewVector(1);

        // 射线检测（从眼睛出发；用 clipAir 而不是 level.clip(OUTLINE)：遮挡规则与 Create 的空气流同口径）
        Vec3 clipEnd = eye.add(look.scale(reach));
        BlockHitResult hit = clipAir(level, player, eye, clipEnd);

        BlockPos pos = hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;

        // 粒子起点：风箱喷嘴（局部 → 世界）
        boolean rightArm = (player.getUsedItemHand() == InteractionHand.MAIN_HAND)
                == (player.getMainArm() == HumanoidArm.RIGHT);
        Vec3 origin = getItemMuzzlePos(player, rightArm, BELLOWS_MUZZLE_OFFSET);

        // ---- 路径 1：加工（原样使用 pos） ----
        List<ItemStack> particleItems = (pos != null)
                ? findTargetItems(level, pos)
                : List.of();

        // 真正被采用的那个类型由 applyToTarget / applyToItemEntity 回填（L3 配方与 L1 加工可能选中不同候选）。
        FanProcessingType[] picked = {null};
        boolean processed = false;
        if (pos != null && !particleItems.isEmpty() && type != null) {
            processed = applyToTarget(level, pos, candidates, effective.preferred(), picked,
                    BatchCrafting.batchSize(level, stack));
        }

        // 有加工目标时，实体效果跟随「物品实际选中的类型」：
        // 否则会出现「物品没被加工、旁边的实体却中了另一类型的效果」（两条路径优先级算法不同）。
        FanProcessingType effectType = picked[0] != null ? picked[0] : type;
        Identifier effectTypeId = getTypeId(effectType);

        // ---- 路径 2：射线终点直接用 clipAir 的命中点（落在视线上，方向恒等于视线） ----
        Vec3 rayTarget = hit.getLocation();

        // 射线实体检测：沿 [origin, rayTarget]
        List<Entity> hitEntities = findEntitiesInRay(level, player, origin, rayTarget);
        boolean processedItem = false;
        for (Entity e : hitEntities) {
            pushEntity(e, origin, rayTarget);

            // 掉落物：先判定「能不能加工」，加工不了才按原版那样烧掉（详见 applyToItemEntity 的注释）。
            if (e instanceof ItemEntity itemEntity) {
                BlowOutcome outcome = applyToItemEntity(level, itemEntity, candidates,
                        effective.preferred(), picked,
                        BatchCrafting.batchSize(level, stack));
                if (outcome == BlowOutcome.PROCESSED) {
                    processedItem = true;
                    continue;   // 加工成功 ⇒ 不再施加任何实体效果
                }
                if (outcome == BlowOutcome.ALREADY_PROCESSED) {
                    // 已经是这种介质的产物：不再加工，也绝不烧它（Create 的「只加工一次」锁）
                    continue;
                }
                // NO_RECIPE ⇒ 学原版：让介质把它烧掉。只施加「介质首选类型」这一种效果，
                // 避免多触媒时熔炼 4 + 洗涤 2 叠加成一击必杀。
                if (type != null && !itemEntity.isRemoved()) {
                    Identifier typeId = getTypeId(type);
                    if (typeId != null) {
                        applyFanEffect(itemEntity, level, typeId);
                    }
                }
                continue;
            }

            // v2：每个候选类型都施加一次效果（介质叠了两个类型时两个都生效），
            // 任何一个把实体弄没了就停下（对应上游的 isRemoved 早退）。
            for (Identifier candidateId : candidates) {
                FanProcessingType candidateType = resolveType(candidateId);
                if (candidateType == null) {
                    continue;
                }
                clearExplodingCooldown(candidateId, e);
                applyFanEffect(e, level, candidateId);
                applyHardcodedEntityEffect(e, candidateId, level);
                if (e.isRemoved()) {
                    break;
                }
            }
        }
        processed |= processedItem;
        if (effectType != null) {
            effectType.spawnProcessingParticles(level, rayTarget);
        }

        // 音效
        if (processed) {
            level.playSound(null, player.blockPosition(), SoundEvents.BREEZE_IDLE_AIR,
                    SoundSource.PLAYERS, 1.0f, 1.2f);
        } else if (effectType != null) {
            level.playSound(null, player.blockPosition(), SoundEvents.BREEZE_IDLE_AIR,
                    SoundSource.PLAYERS, 0.8f, 1.0f);
        } else {
            level.playSound(null, player.blockPosition(), SoundEvents.BREEZE_IDLE_AIR,
                    SoundSource.PLAYERS, 0.6f, 0.8f);
        }

        // 蓄满并释放 → 无条件扣 1 耐久
        stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);

        broadcastBellows(
                level,
                processed ? pos : null,
                processed ? particleItems : List.of(),
                origin,
                rayTarget,
                effectTypeId == null ? "" : effectTypeId.toString(),
                processed
        );
        return true;
    }

    // ================= 射线实体检测 =================

    private static List<Entity> findEntitiesInRay(Level level, Player player, Vec3 origin, Vec3 target) {
        double lenSqr = origin.distanceToSqr(target);
        if (lenSqr < 1e-6 || lenSqr > BELLOWS_RAY_MAX_DISTANCE_SQR) {
            return List.of();
        }

        AABB searchBox = new AABB(origin, target).inflate(1.5);

        List<Entity> candidates = level.getEntities(player, searchBox,
                BellowsItem::isValidBellowsTarget);

        List<Entity> result = new ArrayList<>();
        for (Entity e : candidates) {
            Optional<Vec3> intersection = e.getBoundingBox().inflate(0.3).clip(origin, target);
            if (intersection.isPresent()) {
                result.add(e);
            }
        }
        return result;
    }

    /**
     * 与 Create 空气流同口径的射线遮挡判定。
     *
     * <p>{@code AirCurrent#getFlowLimit} 的规则：{@code create:fan_transparent} 标签里的方块永远放行；
     * 碰撞箱为空（或横截面上有洞）的方块也放行；整方块拦下。射线能复刻的是前两条的几何部分：
     * <b>用碰撞箱几何（COLLIDER）而不是准心形状（OUTLINE），并跳过 fan_transparent 标签</b>。
     * 于是树叶、栅栏、铁栏杆、铜格栅、营火、火把花草这些「气流能过」的东西不再挡住风箱；
     * 玻璃 / 石头这类整方块照旧拦截；半砖台阶由碰撞箱几何天然处理（射线掠过就过，撞到截面才停）。</p>
     *
     * <p>实现：先做一次普通 clip；若命中的方块在标签里，就把起点挪到该方块格子的出射面之外再 clip，
     * 直到命中实体方块或射线走完，循环上限 24 次（正常一次就结束）。标签是数据包内容，
     * 整合包 / 附属模组往里加方块后会自动生效。</p>
     */
    private static BlockHitResult clipAir(Level level, Player player, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        double total = delta.length();
        if (total < 1.0E-6) {
            return missAt(to, Direction.UP);
        }
        Vec3 dir = delta.scale(1.0 / total);

        Vec3 start = from;
        for (int guard = 0; guard < 24; guard++) {
            BlockHitResult hit = level.clip(new ClipContext(start, to,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.BLOCK) {
                return hit;
            }

            // 26.1 没有 TagKey#matches，改用 BlockState#is(TagKey)（BlockState 是 TypedInstance<Block>）
            if (!level.getBlockState(hit.getBlockPos()).is(AllBlockTags.FAN_TRANSPARENT)) {
                return hit;
            }

            // 这块要像空气一样穿过去：把起点挪到该方块格子的出射面之外
            BlockPos pos = hit.getBlockPos();
            AABB cell = new AABB(pos.getX() - 1.0E-3, pos.getY() - 1.0E-3, pos.getZ() - 1.0E-3,
                    pos.getX() + 1.0 + 1.0E-3, pos.getY() + 1.0 + 1.0E-3, pos.getZ() + 1.0 + 1.0E-3);
            Vec3 exit = cell.clip(to, start).orElse(hit.getLocation());
            Vec3 next = exit.add(dir.scale(0.01));
            if (next.distanceToSqr(from) <= start.distanceToSqr(from) + 1.0E-9) {
                return hit;   // 推不动（贴面 / 退化），当命中处理，避免死循环
            }
            start = next;
        }
        // 26.1 没有 Direction#getNearest(double,double,double)，改用 getApproximateNearest
        return missAt(to, Direction.getApproximateNearest(dir.x, dir.y, dir.z));
    }

    private static BlockHitResult missAt(Vec3 location, Direction direction) {
        return BlockHitResult.miss(location, direction, BlockPos.containing(location));
    }

    /** 参考鼓风的实体过滤逻辑 */
    private static boolean isValidBellowsTarget(Entity entity) {
        if (!entity.isAlive()) {
            return false;
        }
        if (entity.isSpectator()) {
            return false;
        }
        // 创造飞行玩家不受影响（和鼓风一致）
        if (entity instanceof Player p) {
            if (p.isCreative() && p.getAbilities().flying) {
                return false;
            }
        }
        return true;
    }

    // ================= 推力 =================

    private static void pushEntity(Entity entity, Vec3 origin, Vec3 target) {
        Vec3 delta = target.subtract(origin);
        if (delta.lengthSqr() < 1e-6) {
            return;
        }
        Vec3 direction = delta.normalize();

        // 距离衰减：越远推力越弱
        double distance = Math.max(1.0, entity.position().distanceTo(origin));
        double pushStrength = pushBase() / distance;

        // 蹲下减半（参考鼓风）
        if (entity.isShiftKeyDown()) {
            pushStrength *= 0.5;
        }

        Vec3 add = direction.scale(pushStrength);
        entity.setDeltaMovement(entity.getDeltaMovement().add(add));
        entity.fallDistance = 0;

        // 强制服务端把速度改变同步给客户端，否则玩家推不动
        // 26.3 起 Entity.hurtMarked 字段被删，只剩 protected 的 markHurt()（内部即置该标记），走 accessor。
        ((EntityAccessor) entity).createHandMade$markHurt();
    }

    // ================= 效果施加（参考 AllFanProcessingTypes） =================

    /**
     * 对实体施加「内置四种鼓风」的手工风箱版本效果。
     *
     * <p>v2 起参数换成类型 id：第三方类型（{@code create_dragons_plus:freezing} 之类）走
     * {@link #applyHardcodedEntityEffect} 里那几条特例，剩下的不额外加效果 ——
     * 它们的使用面主要是中物品（L3 配方）而不是实体。</p>
     */
    private static void applyFanEffect(Entity entity, Level level, Identifier typeId) {
        if (level.isClientSide()) {
            return;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (BellowsFanTypes.BLASTING.equals(typeId)) {
            // 熔炼：4 伤害（着火时长由 applyConfiguredStandardEffect 按配置覆盖）
            if (!entity.fireImmune()) {
                entity.hurtServer(serverLevel, AllDamageSources.get(level).fan_lava, 4);
            }
        } else if (BellowsFanTypes.HAUNTING.equals(typeId)) {
            // 缠魂：失明 + 缓慢由 applyConfiguredStandardEffect 按配置施加（0 秒时清除）
        } else if (BellowsFanTypes.SMOKING.equals(typeId)) {
            // 烟熏：2 伤害（着火时长由 applyConfiguredStandardEffect 按配置覆盖）
            if (!entity.fireImmune()) {
                entity.hurtServer(serverLevel, AllDamageSources.get(level).fan_fire, 2);
            }
        } else if (BellowsFanTypes.SPLASHING.equals(typeId)) {
            // 洗涤：怕水的生物受伤 + 灭火。
            // 用 isSensitiveToWater() 代替原版的「末影人 / 雪傀儡 / 烈焰人」三个写死判断：
            // 语义完全一致（这三个生物的该方法都返回 true），而且避开了两条线 EntityType 常量名
            // 与实体类所在子包不一致的坑。末影人额外显式判一次（它的该方法在某些版本被覆写成 false）。
            // 26.3 起类名从 EnderMan 改为 Enderman（大小写变了，包路径不变）。
            boolean waterSensitive = entity instanceof Enderman
                    || (entity instanceof LivingEntity living && living.isSensitiveToWater());
            if (waterSensitive) {
                entity.hurtServer(serverLevel, entity.damageSources().drown(), 2);
            }
            if (entity.isOnFire()) {
                entity.clearFire();
                level.playSound(null, entity.blockPosition(),
                        SoundEvents.GENERIC_EXTINGUISH_FIRE,
                        SoundSource.NEUTRAL, 0.7F,
                        1.6F + (level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.4F);
            }
        }

        // 覆盖 Create 原版三类的「燃烧秒数 / 缠魂秒数」为可配置值（对齐上游 0.8.1）
        applyConfiguredStandardEffect(resolveType(typeId), entity);
    }

    /**
     * 把 Create 原版三类的「燃烧秒数 / 缠魂秒数」改成可配置值。
     *
     * <p>本移植的 {@link #applyFanEffect} 是上游 {@code applyEntityEffectNow} 的等价物：
     * 先按类型施加伤害/效果，再调用这里只<b>覆盖时长</b>——伤害、转化、治疗等其它效果仍由
     * Create 决定。配置为 0 时清除对应效果（与 1.20.1 分支的硬编码替换语义一致）。</p>
     */
    private static void applyConfiguredStandardEffect(@Nullable FanProcessingType type, Entity entity) {
        if (type == null) {
            return;
        }
        Identifier id = getTypeId(type);
        if (id == null) {
            return;
        }
        if (BellowsFanTypes.BLASTING.equals(id)) {
            if (!entity.fireImmune()) {
                entity.setRemainingFireTicks(igniteSeconds(true, 6) * 20);
            }
        } else if (BellowsFanTypes.SMOKING.equals(id)) {
            if (!entity.fireImmune()) {
                entity.setRemainingFireTicks(igniteSeconds(false, 2) * 20);
            }
        } else if (BellowsFanTypes.HAUNTING.equals(id) && entity instanceof LivingEntity living) {
            int ticks = hauntingTicks();
            if (ticks <= 0) {
                living.removeEffect(MobEffects.BLINDNESS);
                living.removeEffect(MobEffects.SLOWNESS);
            } else {
                living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks, 0, false, false));
                living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 1, false, false));
            }
        }
    }

    // ================= 风箱喷嘴世界坐标 =================

    private static Vec3 getItemMuzzlePos(Player player, boolean rightArm, Vec3 offset) {
        double lx = offset.x * (rightArm ? 1 : -1);
        double ly = offset.y;
        double lz = offset.z;

        Vec3 look = player.getViewVector(1);

        Vec3 worldUp = new Vec3(0, 1, 0);
        Vec3 right = look.cross(worldUp);
        if (right.lengthSqr() < 1e-6) {
            right = new Vec3(0, 0, -1);
        } else {
            right = right.normalize();
        }

        Vec3 up = right.cross(look).normalize();

        Vec3 eye = player.getEyePosition(1);

        return eye
                .add(right.scale(lx))
                .add(up.scale(ly))
                .add(look.scale(lz));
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

    // ================= 加工 =================

    /**
     * 类型 id → Create 的 {@link FanProcessingType}；未注册的类型返回 {@code null}。
     *
     * <p>v2 起一切都以 id 为索引（数据包 / 配方 / 配置里写的都是 id），所以每次用之前
     * 都要过一遍注册表 —— 顺手把「引用了不存在类型的配方」变成「这条不生效」，
     * 而不是抛异常。</p>
     */
    @Nullable
    private static FanProcessingType resolveType(@Nullable Identifier id) {
        if (id == null) {
            return null;
        }
        return CreateRegistries.FAN_PROCESSING_TYPE.getValue(id);
    }

    /**
     * 查一条能加工 {@code item} 的 L3 独占配方（{@code create_hand_made:bellows_recipe}）。
     *
     * <p>刻意不走 {@code HandMadeRecipePool}：池的语义是"某个 HandMadeTool 的候选集"，
     * 而风箱不在 HandMadeTool 体系里（它没有 tool 字段，按 fan_type 归类）。</p>
     */
    @Nullable
    private static RecipeHolder<HandMadeBellowsRecipe> findL3BellowsRecipe(Level level, ItemStack item,
                                                                         Identifier fanTypeId) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        SingleRecipeInput input = new SingleRecipeInput(item);
        for (RecipeHolder<?> holder : serverLevel.recipeAccess().getRecipes()) {
            if (!(holder.value() instanceof HandMadeBellowsRecipe recipe)) {
                continue;
            }
            if (!fanTypeId.equals(recipe.fanType())) {
                continue;
            }
            if (!recipe.matches(input, level)) {
                continue;
            }
            return new RecipeHolder<>(holder.id(), recipe);
        }
        return null;
    }

    /**
     * 判断某个物品能否被指定鼓风类型加工。用来区分"原料"和"产物"。
     * L3 优先，L1 兜底，和 {@link #applyToTarget} 内部逻辑一致。
     */
    public static boolean canProcess(Level level, ItemStack item, FanProcessingType type) {
        if (level == null || item == null || item.isEmpty() || type == null) return false;
        ItemStack single = item.copyWithCount(1);
        // 类型 id：从注册表反查；查不到（例如第三方自造、未注册的 type）就没有 L3 可查，直接走 L1
        Identifier typeId = getTypeId(type);
        if (typeId != null && findL3BellowsRecipe(level, single, typeId) != null) return true;
        return type.canProcess(single, level);
    }

    /**
     * 一次鼓风最终采用的类型。
     *
     * @param type     类型实例（粒子 / 音效用）
     * @param id       类型 id（网络包 / 特例判定用）
     * @param l3Recipe 命中的 L3 独占配方；{@code null} 表示走 Create 的 L1 处理
     */
    private record BestMediaType(FanProcessingType type, Identifier id,
                                 @Nullable RecipeHolder<HandMadeBellowsRecipe> l3Recipe) {
    }

    /** 候选（一个介质可能同时提供多个类型，逐个算优先级后挑最高的）。 */
    private record Candidate(FanProcessingType type, Identifier id,
                             @Nullable RecipeHolder<HandMadeBellowsRecipe> l3Recipe, int priority) {
    }

    /**
     * 只按优先级挑类型（不看能不能加工）。
     *
     * <p>用途：没有任何物品被加工时，决定「喷谁的粒子、播多大声」。这时没有目标物品，
     * 无法判断 {@code canProcess}，所以只能是纯优先级。</p>
     */
    @Nullable
    private static FanProcessingType pickHighestPriority(List<Identifier> candidateIds, @Nullable Identifier preferred) {
        FanProcessingType best = null;
        int bestPriority = Integer.MIN_VALUE;
        // 顺序遍历 + 严格大于：优先级相同就取先出现的，让数据包里的书写顺序有意义。
        for (Identifier id : candidateIds) {
            FanProcessingType type = resolveType(id);
            if (type == null) {
                continue;
            }
            int priority = priorityOf(id, type, preferred);
            if (priority > bestPriority) {
                bestPriority = priority;
                best = type;
            }
        }
        return best;
    }

    /**
     * 从候选里挑出真正能加工 {@code single} 的那个类型。
     *
     * <p>判定顺序：① 手搓流水线（手搓序列组装）的当前步骤——短路优先于一切；
     * ② 否则 L3 独占配方命中；③ 否则 Create 的 {@code canProcess}。
     * 两者都 false 的候选直接淘汰 —— 否则会出现「介质对了但物品没反应」还要扣耐久的怪事。
     * 剩下的人比优先级（配置里的 {@code preferred} 最高，其次是
     * {@code bellows_type_overrides} 的类型级 / 物品级覆盖，最后是类型自带
     * {@code getPriority()}）。</p>
     */
    @Nullable
    private static BestMediaType selectBestType(Level level, ItemStack single, List<Identifier> candidateIds,
                                                @Nullable Identifier preferred) {
        // ① 先探一次「这件物品是不是某条手搓流水线的当前步骤」。
        //    命中且副手介质能解析出该步骤的 fan_type ⇒ 直接短路返回，不参与后面的优先级比较。
        //    必须短路而不是给个最大值：配置里的 bellows_type_overrides 也会拿 Integer.MAX_VALUE
        //    （而且是"注入到候选表最前"，见 resolveEffective），平手时稳定排序会保配置优先，
        //    于是"步骤要 sand_blow、但配置把沙子首选给 dndesires:sanding"这种情况就会卡住。
        RecipeHolder<HandMadeBellowsRecipe> assemblyStep = findAssemblyStepRecipe(level, single);
        if (assemblyStep != null) {
            Identifier stepType = assemblyStep.value().getFanTypeId();
            FanProcessingType stepFanType = stepType == null ? null : resolveType(stepType);
            if (stepFanType != null && candidateIds.contains(stepType)) {
                if (CreateHandMade.LOGGER.isDebugEnabled()) {
                    CreateHandMade.LOGGER.debug(
                            "bellows: {} is on a handcrafted pipeline step; its fan type {} wins over {}",
                            single.getItem(), stepType, candidateIds);
                }
                return new BestMediaType(stepFanType, stepType, assemblyStep);
            }
        }

        List<Candidate> usable = new ArrayList<>();
        for (Identifier id : candidateIds) {
            FanProcessingType type = resolveType(id);
            if (type == null) {
                continue;
            }
            RecipeHolder<HandMadeBellowsRecipe> l3 = findL3BellowsRecipe(level, single, id);
            if (l3 == null && !type.canProcess(single, level)) {
                continue;
            }
            usable.add(new Candidate(type, id, l3, priorityOf(id, type, preferred)));
        }
        if (usable.isEmpty()) {
            return null;
        }
        // 稳定排序：Java 的 sort 是稳定的，所以同优先级仍保持介质给出的顺序。
        usable.sort((a, b) -> Integer.compare(b.priority(), a.priority()));
        Candidate pick = usable.getFirst();
        return new BestMediaType(pick.type(), pick.id(), pick.l3Recipe());
    }

    /**
     * 这件物品是否是某条手搓流水线的「当前步骤」，且那一步是风箱步骤？
     *
     * <p>上游 1.21 用 {@code HandMadeSequencedAssemblyRecipe.getStepRecipe(level, item, HandMadeBellowsRecipe.class)}
     * 直接拿到步骤配方；我们的 26.1 移植没有这个静态方法 —— Create Fly 的
     * {@code SequencedAssemblyRecipe.MAP_CODEC} 会在解码阶段把序列步骤展开成普通配方，
     * 存进 {@code SequencedAssemblyRecipe.GENERATE_RECIPES}。所以这里等价地遍历配方表，
     * 找那条「持有 id 在 GENERATE_RECIPES 里、且存的是同一个配方实例」的
     * {@link HandMadeBellowsRecipe}（判定方式与 {@code HandMadeRecipePool#isSequencedStep} 一致）。</p>
     *
     * <p>注意它<b>不</b>过滤 {@code fan_type} —— 类型匹配由调用方按候选 id 比较
     * （副手介质可能同时解析出多个类型，只有与步骤 {@code fan_type} 相同的那个才算命中）。</p>
     */
    @Nullable
    private static RecipeHolder<HandMadeBellowsRecipe> findAssemblyStepRecipe(Level level, ItemStack item) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        SingleRecipeInput input = new SingleRecipeInput(item);
        for (RecipeHolder<?> holder : serverLevel.recipeAccess().getRecipes()) {
            if (!(holder.value() instanceof HandMadeBellowsRecipe recipe)) {
                continue;
            }
            // 26.3 删掉了 SequencedAssemblyRecipe.GENERATE_RECIPES（改为 RecipeLoader.addRecipe
            // 逐个入队），生成的步骤配方 id 形如 create:sequenced_assembly_<n>_<物品路径>_<序号>，
            // 判定方式与 HandMadeRecipePool#isSequencedStep 一致。
            Identifier recipeId = holder.id().identifier();
            if (!"create".equals(recipeId.getNamespace())
                    || !recipeId.getPath().startsWith("sequenced_assembly_")) {
                continue;
            }
            if (!recipe.matches(input, level)) {
                continue;
            }
            return new RecipeHolder<>(holder.id(), recipe);
        }
        return null;
    }

    /** 候选优先级：配置指定 &gt; 类型级覆盖 &gt; 物品级覆盖 &gt; 类型自带优先级。 */
    private static int priorityOf(Identifier id, FanProcessingType type, @Nullable Identifier preferred) {
        if (preferred != null && preferred.equals(id)) {
            return Integer.MAX_VALUE;
        }
        Integer typeOverride = BellowsMediaRegistry.typePriorityOverride(id);
        if (typeOverride != null) {
            return typeOverride;
        }
        Integer itemOverride = BellowsMediaRegistry.priorityOf(id);
        if (itemOverride != null) {
            return itemOverride;
        }
        return type.getPriority();
    }

    /**
     * 清掉 Create: More Catalysts 的「爆炸冷却」标记。
     *
     * <p>那个模组用一张静态 {@code Map<Entity, Integer>} 记冷却，被风箱炸过一次之后
     * 同一次鼓风内不该再炸。它是软依赖，所以用反射触碰，反射失败（模组没装 / 改了字段名）
     * 就静默跳过 —— 效果只是「可能多炸一下」，不该影响主流程。</p>
     */
    private static void clearExplodingCooldown(Identifier typeId, Entity entity) {
        if (!EXPLODING_TYPE.equals(typeId) || !FabricLoader.getInstance().isModLoaded("create_more_catalysts")) {
            return;
        }
        try {
            Class<?> type = Class.forName(
                    "com.chinaex123.create_more_catalysts.processing.fans.vanilla.exploding.ExplodingType");
            java.lang.reflect.Field field = type.getDeclaredField("EXPLOSION_COOLDOWN");
            field.setAccessible(true);
            if (field.get(null) instanceof java.util.Map<?, ?> cooldowns) {
                cooldowns.remove(entity);
            }
        } catch (Throwable ignored) {
            // 软依赖：拿不到就算了（见方法注释）。
        }
    }

    /**
     * 写死在代码里的第三方实体效果（上游 {@code applyHardcodedEntityEffect} 的移植）。
     *
     * <p>目前只有一条：Create: Dragons Plus 的 {@code coloring_*} 给羊染色。
     * 这类效果没法从 Create 的类型接口里读出来（对方是直接改实体数据的），只能按 id 认。</p>
     *
     * <p><b>猫 / 狼的项圈色没有移植</b>：26.x 里 {@code Cat#setCollarColor} / {@code Wolf#setCollarColor}
     * 是 private（上游那是靠 AccessTransformer 打开才调得动的），而项圈色对应的
     * {@code DATA_COLLAR_COLOR} 数据访问器同样是 private 静态字段 ——
     * 要改就得加 Mixin / AccessWidener。收益（彩色项圈）不值得为它开一个访问器，
     * 所以这里只保留羊；需要的话后续按 Mixin 补。</p>
     */
    private static void applyHardcodedEntityEffect(Entity entity, Identifier typeId, Level level) {
        if (!DRAGONS_PLUS_NAMESPACE.equals(typeId.getNamespace())
                || !typeId.getPath().startsWith(COLORING_PREFIX)) {
            return;
        }
        DyeColor color = DyeColor.byName(typeId.getPath().substring(COLORING_PREFIX.length()), null);
        if (color == null) {
            return;
        }
        if (entity instanceof Sheep sheep) {
            sheep.setColor(color);
        }
    }

    /**
     * 对置物台上的物品施加鼓风（v2：候选集 + 优先级 + L3 独占配方）。
     *
     * <p>同一时刻只处理一件物品（{@code success[0]} 一旦置真后面全部跳过）——
     * 一次鼓风算一次加工，与改动前一致；「批量加工」附魔通过 {@code batchLimit} 抬高单口份数。</p>
     *
     * @param pickedOut 长度 1 的数组，回填真正采用的类型（供调用方决定粒子 / 音效 / 网络包）
     * @return 是否真的加工了物品
     */
    public static boolean applyToTarget(Level level, BlockPos pos, List<Identifier> candidateIds,
                                        @Nullable Identifier preferred, FanProcessingType[] pickedOut) {
        return applyToTarget(level, pos, candidateIds, preferred, pickedOut, 1);
    }

    /**
     * 只读判定：传送带 / 置物台那一格上是否至少有一件能被候选类型加工的物品。
     *
     * <p>和 {@link #applyToTarget} 用同一套选型（{@link #selectBestType}）与
     * "已被同类型加工过就不再加工"的口径，但不调用 {@code process()}、不改物品、不播粒子。</p>
     */
    public static boolean canApply(Level level, BlockPos pos, List<Identifier> candidateIds,
                                   @Nullable Identifier preferred) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return false;

        boolean[] can = {false};
        handler.handleProcessingOnAllItems(item -> {
            if (can[0]) return TransportedResult.doNothing();
            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();

            ItemStack single = stack.copyWithCount(1);
            BestMediaType best = selectBestType(level, single, candidateIds, preferred);
            if (best == null || item.processedBy == best.type()) {
                return TransportedResult.doNothing();
            }
            can[0] = true;
            return TransportedResult.doNothing();
        });
        return can[0];
    }

    /**
     * @param batchLimit 这一口最多吃几个（「批量加工」附魔给的份数）；1 = 原来的"一口一个"。
     */
    public static boolean applyToTarget(Level level, BlockPos pos, List<Identifier> candidateIds,
                                        @Nullable Identifier preferred, FanProcessingType[] pickedOut,
                                        int batchLimit) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) {
            return false;
        }

        boolean[] success = {false};

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) {
                return TransportedResult.doNothing();
            }
            ItemStack stack = item.stack;
            if (stack.isEmpty()) {
                return TransportedResult.doNothing();
            }

            ItemStack single = stack.copyWithCount(1);

            // 逐个候选判定「能不能加工」，再按优先级取最高的那个。
            BestMediaType best = selectBestType(level, single, candidateIds, preferred);
            // 和 Create 一致：已经被同一鼓风类型加工过的物品不再加工
            // （否则沙子烧成的玻璃会被下一口当成"能烧"的东西烧掉）。
            if (best != null && item.processedBy == best.type()) {
                return TransportedResult.doNothing();
            }
            if (best == null) {
                logNoMediaThrottled(level, single, candidateIds, preferred);
                return TransportedResult.doNothing();
            }

            List<ItemStack> allResults = new ArrayList<>();
            // 批量加工附魔：这一摞按等级连做 N 次（上限 = 这一摞的数量，不跨堆叠）
            int times = Math.min(Math.max(1, batchLimit), stack.getCount());
            for (int n = 0; n < times; n++) {
                List<ItemStack> results = null;
                // L3 优先：独占配方只替换"物品加工"这一步；未命中时回落到 Create 的 L1 逻辑。
                if (best.l3Recipe() != null
                        && best.l3Recipe().value() instanceof CreateSingleStackRollableRecipe rollable) {
                    results = RecipeApplier.applyRecipeOn(level.getRandom(), 1,
                            new SingleRecipeInput(single), rollable);
                }
                if (results == null) {
                    // L1：真正的"能不能加工"已由 selectBestType 用 canProcess 判过。
                    if (!best.type().canProcess(single, level)) {
                        if (n == 0) {
                            return TransportedResult.doNothing();
                        }
                        break;
                    }
                    results = best.type().process(single, level);
                    if (results == null) {
                        if (n == 0) {
                            return TransportedResult.doNothing();
                        }
                        break;
                    }
                }
                // 去掉"输入容器的空壳"（例如龙+ 冷冻把水桶冻成细雪桶时附带的空桶）
                allResults.addAll(dropContainerRemainder(single, results));
            }
            // ★ 选中了类型、但**什么也没产出** ⇒ 当作"没加工"处理，直接 doNothing。
            //
            //   与 Create 原版对齐：`FanProcessing.canProcess` 为假的物品，空气流根本不碰它
            //   （不消耗、不销毁、不报成功）。
            //
            //   为什么会出现"选中了却空结果"：
            //     Create 的 `BlastingType.canProcess` 对任何**非抗火**物品都返回 true
            //     （它的语义是"能烧"），而 `process()` 对烧不出东西的物品返回的是
            //     `Collections.emptyList()` 而**不是** null —— 于是 selectBestType 会选中
            //     blasting，results 非 null 但为空。
            //
            //   改之前这里会 `success = true` 并按 times 扣数量 ⇒ 原料凭空消失、无产物。
            //   现在既不算成功，也不扣输入：物品原样留在台上。
            //   （"烧掉"只发生在**实体/掉落物**路径：那边走 type.affectEntity 给实体上
            //     remainingFireTicks —— 置物台上的物品不是实体，没有这个概念。）
            if (allResults.stream().allMatch(ItemStack::isEmpty)) {
                return TransportedResult.doNothing();
            }

            success[0] = true;
            if (pickedOut.length > 0) {
                pickedOut[0] = best.type();
            }
            ItemStack left = stack.copy();
            left.setCount(stack.getCount() - times);

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (ItemStack r : allResults) {
                if (r.isEmpty()) {
                    continue;
                }
                TransportedItemStack copy = item.copy();
                copy.stack = r;
                // 打上"已被该类型加工"的标记：否则同一种鼓风会把刚烧出来的玻璃再加工一次，
                // 而 blasting 对"烧不出东西"的物品返回空 ⇒ 玻璃被烧毁（表现为概率性消失）。
                copy.processedBy = best.type();
                outputs.add(copy);
            }

            best.type().spawnProcessingParticles(level, handler.getWorldPositionOf(item));

            // 走到这里 outputs 一定非空（上面"全空 ⇒ doNothing"已经拦掉），
            // 所以只剩"有产物"这一种情况；旧的 outputs.isEmpty() 分支已不可达，去掉。
            if (left.isEmpty()) {
                return TransportedResult.convertTo(outputs);
            }
            TransportedItemStack leftStack = item.copy();
            leftStack.stack = left;
            return TransportedResult.convertToAndLeaveHeld(outputs, leftStack);
        });

        return success[0];
    }

    // ================= 掉落物加工 =================

    /** 一次鼓风对掉落物的三种结果。 */
    private enum BlowOutcome {
        /** 加工成功：产物已就位，并打上了「已被该类型加工」的标记（复用 Create 的处理状态）。 */
        PROCESSED,
        /** 这件物品已经被<b>这种</b>介质加工过 —— 不再加工，也<b>不许烧</b>。 */
        ALREADY_PROCESSED,
        /** 所有候选类型都吃不下：可以按介质效果烧掉。 */
        NO_RECIPE
    }

    /**
     * 对一件<b>掉落物</b>施加一次鼓风加工。
     *
     * <p><b>为什么掉落物必须单独走一条路：</b>Create 的气流对 {@code ItemEntity} 是「加工」而不是
     * 「施加实体效果」——{@code AirCurrent#tickAffectedEntities} 里对 {@code ItemEntity} 走
     * {@code FanProcessing.canProcess / applyProcessing} 之后直接 {@code continue}，<b>从不</b>调
     * {@code affectEntity}。之前的实现在射线循环里对所有实体一律 {@code applyFanEffect}：
     * 鼓风熔炼会点燃 + 造成伤害，而 {@code ItemEntity} 只有 5 点 health —— 物品既没被加工、
     * 又被当成生物打，一两次就成了「风箱吞物品」。</p>
     *
     * <p><b>加工不了才燃烧</b>（学原版）：返回 {@link BlowOutcome#NO_RECIPE} 时调用方会对这件掉落物
     * 施加介质首选类型的实体效果，于是「热风烧掉没有配方的物品」照样成立 ——
     * 只是这次<b>先判定加工、再决定烧不烧</b>，而不是无条件打一顿。</p>
     *
     * <p><b>只加工一次</b>（与 Create 对齐）：加工成功后把「已加工类型 / 时间 = -1」写进
     * Create 的同步数据（{@link AllSynchedDatas#ITEM_TYPE} / {@link AllSynchedDatas#ITEM_TIME}）。
     * Create 的 {@code FanProcessing.canProcess} 见到同类型且时间 == -1 直接返回 false，
     * 且只有"换了类型"才会重新计时 —— 所以同一介质再吹不会二次加工、也不会把产物烧掉；
     * 换成另一种触媒（不同类型）仍然可以继续加工，这正是 Create 允许的"多级加工"。</p>
     *
     * <p><b>一次只吃一个</b>：默认从堆叠里扣 1 个原料、产出 1 份（其余原样留在堆里），
     * 与"一口手搓"的分量相称；{@code tools.bellows.process_full_stack = true} 时整组一起加工。</p>
     *
     * @param pickedOut 长度 ≥1 时把实际选中的类型回填到 {@code [0]}
     * @return {@link BlowOutcome}；只有 {@code NO_RECIPE} 才意味着"可以烧"
     */
    private static BlowOutcome applyToItemEntity(Level level, ItemEntity itemEntity,
                                                 List<Identifier> candidateIds,
                                                 @Nullable Identifier preferred,
                                                 FanProcessingType[] pickedOut) {
        return applyToItemEntity(level, itemEntity, candidateIds, preferred, pickedOut, 1);
    }

    /**
     * @param batchLimit 这一口最多吃几个（「批量加工」附魔给的份数）；1 = 原来的"一口一个"。
     *                   与 {@code process_full_stack} 不叠加：那条配置开启时仍然整组处理。
     */
    private static BlowOutcome applyToItemEntity(Level level, ItemEntity itemEntity,
                                                 List<Identifier> candidateIds,
                                                 @Nullable Identifier preferred,
                                                 FanProcessingType[] pickedOut,
                                                 int batchLimit) {
        if (level.isClientSide()) {
            return BlowOutcome.NO_RECIPE;
        }

        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty()) {
            return BlowOutcome.NO_RECIPE;
        }

        // 与 Create 对齐的"只加工一次"锁（见方法注释）：
        // 同一类型不再处理这件物品；把它从候选里摘掉，是为了让"全都不吃"走向 ALREADY_PROCESSED
        // 而不是 NO_RECIPE —— 否则产物会被当成"没配方"再烧一次。
        Identifier spentType = processedType(itemEntity);
        List<Identifier> candidates = candidateIds;
        boolean spentInCandidates = false;
        if (spentType != null) {
            List<Identifier> filtered = new ArrayList<>(candidateIds.size());
            for (Identifier id : candidateIds) {
                if (id.equals(spentType)) {
                    spentInCandidates = true;
                } else {
                    filtered.add(id);
                }
            }
            candidates = filtered;
        }
        if (spentInCandidates && candidates.isEmpty()) {
            return BlowOutcome.ALREADY_PROCESSED;
        }

        // 这次吃几个：默认 1 个（一口只吃一个），配置开启后整组；
        // 批量加工附魔在此基础上抬高单口上限（不跨堆叠，也不与整组配置叠加）。
        int consumed = ServerConfig.INSTANCE.bellowsProcessFullStack.get()
                ? stack.getCount()
                : Math.min(stack.getCount(), Math.max(1, batchLimit));
        ItemStack input = stack.copyWithCount(consumed);

        // 选型与置物台 / 传送带完全同一套：先筛"吃得下"，再按有效优先级取一个
        // （匹配只看物品种类、与数量无关，所以拿 count=1 探路）
        BestMediaType best = selectBestType(level, input.copyWithCount(1), candidates, preferred);

        FanProcessingType chosen = null;
        List<ItemStack> results = null;
        if (best != null) {
            results = processWith(level, input, best.type(), best.l3Recipe());
            if (results != null && !results.isEmpty()) {
                chosen = best.type();
            }
        }

        // 首选类型吃不下时，按有效优先级继续试其余候选。
        // 前提：一个触媒物品可以同时对应多个鼓风类型（不是"双手各持一个"）—— 例如
        // `#minecraft:sand` 同时在 dndesires:sanding 与 create_more_catalysts:sand_blow 里，
        // `create:blaze_burner` 同时在 create:blasting / create:smoking / dndesires:seething 里。
        // 而 Create 的 BlastingType.canProcess 对任何非抗火物品都返回 true（它的语义是"能烧"），
        // 属于"说能吃、process 却返回空"的类型；只要有这种类型占住了首选位，
        // 后面的真能加工的类型就会被跳过、物品最终被烧掉。
        if (chosen == null && !candidates.isEmpty()) {
            List<Map.Entry<Identifier, FanProcessingType>> rest = new ArrayList<>();
            for (Identifier id : candidates) {
                if (best != null && id.equals(best.id())) {
                    continue;
                }
                FanProcessingType candidate = resolveType(id);
                if (candidate != null) {
                    rest.add(Map.entry(id, candidate));
                }
            }
            rest.sort((x, y) -> Integer.compare(
                    priorityOf(y.getKey(), y.getValue(), preferred),
                    priorityOf(x.getKey(), x.getValue(), preferred)));

            for (Map.Entry<Identifier, FanProcessingType> entry : rest) {
                RecipeHolder<HandMadeBellowsRecipe> l3 =
                        findL3BellowsRecipe(level, input.copyWithCount(1), entry.getKey());
                List<ItemStack> r = processWith(level, input, entry.getValue(), l3);
                if (r == null || r.isEmpty()) {
                    continue;
                }
                chosen = entry.getValue();
                results = r;
                break;
            }
        }

        // 所有候选都吃不下 = 这件介质处理不了它（典型：熔炼类对没有熔炼配方的物品返回空列表）
        if (chosen == null || results == null || results.isEmpty()) {
            return spentInCandidates ? BlowOutcome.ALREADY_PROCESSED : BlowOutcome.NO_RECIPE;
        }

        // 去掉"输入容器的空壳"（与 applyToTarget 同口径）
        results = dropContainerRemainder(input.copyWithCount(1), results);

        List<ItemStack> cleaned = new ArrayList<>(results.size());
        for (ItemStack result : results) {
            if (!result.isEmpty()) {
                cleaned.add(result);
            }
        }
        if (cleaned.isEmpty()) {
            return spentInCandidates ? BlowOutcome.ALREADY_PROCESSED : BlowOutcome.NO_RECIPE;
        }

        if (pickedOut != null && pickedOut.length > 0) {
            pickedOut[0] = chosen;
        }
        chosen.spawnProcessingParticles(level, itemEntity.position());

        Identifier chosenId = getTypeId(chosen);

        // 扣掉这一次的原料：
        //   扣完正好空 → 复用这个实体装第一份产出（省一次实体增删，tickCount / age /
        //   pickupDelay 都留着，原版 40 tick 的合并照常生效），实体打上"已加工"标记；
        //   还有剩 → 剩余的料留在实体里（生料，必须清掉标记），产出另外生成。
        ItemStack remaining = stack.copy();
        remaining.shrink(consumed);
        if (remaining.isEmpty()) {
            itemEntity.setItem(cleaned.remove(0));
            markProcessed(itemEntity, chosenId);
        } else {
            itemEntity.setItem(remaining);
            clearProcessed(itemEntity);
        }

        for (ItemStack additional : cleaned) {
            markProcessed(spawnItem(level, itemEntity, additional), chosenId);
        }
        return BlowOutcome.PROCESSED;
    }

    /**
     * 读「这件掉落物被哪个类型加工过」。
     *
     * <p>26.1 的 Create Fly 没有 1.21 的 persistentData NBT，改用 Create 自己的同步数据：
     * {@link AllSynchedDatas#ITEM_TYPE}（类型 id 字符串）+ {@link AllSynchedDatas#ITEM_TIME}
     * （时间）。{@code Time > 0} 表示还在计时（没完成），才是"已用完"。</p>
     */
    @Nullable
    private static Identifier processedType(ItemEntity entity) {
        String typeString = AllSynchedDatas.ITEM_TYPE.get(entity);
        if (typeString == null || typeString.isEmpty()) {
            return null;
        }
        if (AllSynchedDatas.ITEM_TIME.get(entity) > 0) {
            return null;
        }
        return Identifier.tryParse(typeString);
    }

    /**
     * 打上「已被该类型加工」的标记（写的是 Create 自己的同步数据）。
     *
     * <p>{@code Time = -1} 是刻意值：Create 的 {@code FanProcessing.canProcess} 见到同类型且
     * {@code Time == -1} 直接返回 false，所以这件产物<b>扔进真正的鼓风机气流里也不会再被加工或销毁</b>；
     * 换成别的类型才会重新计时。</p>
     */
    private static void markProcessed(ItemEntity entity, @Nullable Identifier typeId) {
        if (typeId == null) {
            return;
        }
        AllSynchedDatas.ITEM_TYPE.set(entity, typeId.toString());
        AllSynchedDatas.ITEM_TIME.set(entity, -1);
    }

    /** 清掉「已加工」标记：实体里重新装回生料时用（否则这堆料会被当成产物跳过）。 */
    private static void clearProcessed(ItemEntity entity) {
        AllSynchedDatas.ITEM_TYPE.set(entity, "");
        AllSynchedDatas.ITEM_TIME.set(entity, 0);
    }

    /** 在掉落物原位、同速度生成一件产出（交给原版的 ItemEntity 合并逻辑收拢）。 */
    private static ItemEntity spawnItem(Level level, ItemEntity at, ItemStack stack) {
        ItemEntity extra = new ItemEntity(level, at.getX(), at.getY(), at.getZ(), stack);
        extra.setDeltaMovement(at.getDeltaMovement());
        level.addFreshEntity(extra);
        return extra;
    }

    /** 用给定类型跑一次加工：有 L3 命中就走 L3 配方，否则走 L1 的 {@code type.process}。 */
    @Nullable
    private static List<ItemStack> processWith(Level level, ItemStack input, FanProcessingType type,
                                               @Nullable RecipeHolder<HandMadeBellowsRecipe> l3Recipe) {
        if (l3Recipe != null) {
            // L3 走我们的 26.1 RecipeApplier（rollable 口径）；非 rollable 的 L3 不存在，返回 null 让调用方回退。
            if (l3Recipe.value() instanceof CreateSingleStackRollableRecipe rollable) {
                return RecipeApplier.applyRecipeOn(level.getRandom(), 1,
                        new SingleRecipeInput(input), rollable);
            }
            return null;
        }
        return type.process(input, level);
    }

    /**
     * 过滤掉「输入容器的空壳」：第三方鼓风类型常常把被倒空的容器（空桶）也算进产物
     * （龙+ 冷冻：水桶 → 细雪桶 + 空桶）。风箱是一次性加工，玩家看来就是凭空多出个空桶。
     *
     * <p>26.1 里容器余量是 {@link DataComponents#USE_REMAINDER} 组件（{@link UseRemainder}），
     * 不再有 {@code getCraftingRemainingItem()}。只在<b>产物里还有别的东西</b>时才丢，
     * 避免把"桶本身变成空桶"这种正常配方也吃掉。</p>
     */
    private static List<ItemStack> dropContainerRemainder(ItemStack input, List<ItemStack> results) {
        if (results == null || results.size() < 2) {
            return results;
        }

        UseRemainder remainder = input.get(DataComponents.USE_REMAINDER);
        if (remainder == null) {
            return results;
        }
        ItemStack rem = remainder.convertInto().create();
        if (rem.isEmpty()) {
            return results;
        }

        List<ItemStack> filtered = new ArrayList<>(results.size());
        boolean dropped = false;
        for (ItemStack stack : results) {
            // ★ 比组件（不只比物品）：一个"同物品但组件不同"的合法产物
            //   不能被当成容器空壳丢掉。
            if (!dropped && !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, rem)) {
                dropped = true;
                continue;
            }
            filtered.add(stack);
        }
        if (dropped && !filtered.isEmpty()) {
            if (CreateHandMade.LOGGER.isDebugEnabled()) {
                CreateHandMade.LOGGER.debug("bellows: dropped container remainder {} from results of {}",
                        rem.getItem(), input.getItem());
            }
            return filtered;
        }
        return results;
    }

    /**
     * 「介质在，但没有任何候选能加工这件物品」的调试日志。
     *
     * <p>节流到 5 秒一次（按游戏刻）：玩家经常对着一个不匹配的置物台连喷，
     * 不节流会把日志刷爆。级别用 debug —— 这是正常的「没反应」，不是错误。</p>
     */
    private static void logNoMediaThrottled(Level level, ItemStack single, List<Identifier> candidateIds,
                                            @Nullable Identifier preferred) {
        long now = level.getGameTime();
        if (now - LAST_NO_MEDIA_LOG < 100) {
            return;
        }
        LAST_NO_MEDIA_LOG = now;
        CreateHandMade.LOGGER.debug("bellows: no fan type could process {} (media={}, preferred={})",
                single.getItem(), candidateIds, preferred);
    }

    // ================= 广播 =================

    private static void broadcastBellows(Level level,
                                         @Nullable BlockPos blastPos,
                                         List<ItemStack> stacks,
                                         Vec3 origin, Vec3 target,
                                         String typeId,
                                         boolean spawnBlast) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        BellowsBlastPacket packet = new BellowsBlastPacket(
                blastPos,
                origin.x, origin.y, origin.z,
                target.x, target.y, target.z,
                stacks,
                typeId,
                spawnBlast
        );

        double rangeSq = 64.0 * 64.0;
        for (ServerPlayer p : serverLevel.players()) {
            if (p.distanceToSqr(origin.x, origin.y, origin.z) <= rangeSq) {
                ServerPlayNetworking.send(p, packet);
            }
        }
    }

    /**
     * 把 {@link FanProcessingType} 反查成类型 id（供客户端还原类型用）。
     *
     * <p>返回 {@code null} 表示「没有类型」或「类型没注册」——两者对客户端是一回事：
     * 不放爆发粒子。注册表里查不到 key 的情况理论上不会出现（实例都来自注册表），
     * 但类型可能来自第三方模组在注册完成后被移除，稳妥起见仍判空。</p>
     */
    @Nullable
    private static Identifier getTypeId(@Nullable FanProcessingType type) {
        if (type == null) {
            return null;
        }
        return CreateRegistries.FAN_PROCESSING_TYPE.getKey(type);
    }
}
