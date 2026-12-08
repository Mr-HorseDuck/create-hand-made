package com.alben.createhandmade.item;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.bellows.BellowsFanTypes;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.mixin.EntityAccessor;
import com.alben.createhandmade.network.BellowsBlastPacket;
import com.alben.createhandmade.recipe.HandMadeBellowsRecipe;
import com.zurrtum.create.AllDamageSources;
import com.zurrtum.create.AllSoundEvents;
import com.zurrtum.create.api.registry.CreateRegistries;
import com.zurrtum.create.api.behaviour.BlockEntityBehaviour;
import com.zurrtum.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.zurrtum.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.zurrtum.create.content.kinetics.belt.transport.TransportedItemStack;
import com.zurrtum.create.content.kinetics.fan.processing.FanProcessingType;
import com.zurrtum.create.content.logistics.depot.DepotBlockEntity;
import com.zurrtum.create.foundation.recipe.CreateSingleStackRollableRecipe;
import com.zurrtum.create.foundation.recipe.RecipeApplier;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class BellowsItem extends Item {

    // 蓄力门槛已移到 ServerConfig（tools.bellows.charge_ticks），运行时读 —— 见 releaseUsing()。

    /** 熔炼：着火时长（比烟熏长，参考鼓风 10 秒略缩短） */
    private static final int BLASTING_FIRE_TICKS = 120; // 6 秒
    /** 烟熏：着火时长（参考鼓风 2 秒） */
    private static final int SMOKING_FIRE_TICKS = 40;   // 2 秒
    /** 缠魂：失明 + 缓慢时长 */
    private static final int HAUNTING_EFFECT_TICKS = 60; // 3 秒

    /** 推力基础强度（会按距离衰减） */
    private static final double PUSH_BASE = 5;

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

        // 视线基础量
        double reach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        Vec3 eye = player.getEyePosition(1);
        Vec3 look = player.getViewVector(1);

        // 射线检测（从眼睛出发，用于判定命中方块）
        Vec3 clipEnd = eye.add(look.scale(reach));
        BlockHitResult hit = level.clip(new ClipContext(eye, clipEnd,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

        BlockPos pos = hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;

        // 粒子起点：风箱喷嘴（局部 → 世界）
        boolean rightArm = (player.getUsedItemHand() == InteractionHand.MAIN_HAND)
                == (player.getMainArm() == HumanoidArm.RIGHT);
        Vec3 origin = getItemMuzzlePos(player, rightArm, BELLOWS_MUZZLE_OFFSET);

        // ---- 路径 1：加工（原样使用 pos） ----
        List<ItemStack> particleItems = (pos != null)
                ? findTargetItems(level, pos)
                : List.of();

        // 真正被采用的那个类型由 applyToTarget 回填（L3 配方与 L1 加工可能选中不同候选）。
        FanProcessingType[] picked = {null};
        boolean processed = false;
        if (pos != null && !particleItems.isEmpty() && !candidates.isEmpty()) {
            processed = applyToTarget(level, pos, candidates, effective.preferred(), picked);
        }

        // 没有任何物品被加工时，效果类型退化为「优先级最高的候选」——决定喷什么粒子、播什么音。
        FanProcessingType effectType = picked[0] != null
                ? picked[0]
                : pickHighestPriority(candidates, effective.preferred());
        Identifier effectTypeId = getTypeId(effectType);

        // ---- 路径 2：射线（独立计算终点） ----
        boolean posDistanceAbnormal = pos != null
                && pos.distSqr(player.blockPosition()) > BELLOWS_RAY_MAX_DISTANCE_SQR;
        Vec3 rayTarget = (pos != null && !posDistanceAbnormal)
                ? Vec3.atCenterOf(pos).add(0, 0.5, 0)
                : eye.add(look.scale(reach));

        // 射线实体检测：沿 [origin, rayTarget]
        List<Entity> hitEntities = findEntitiesInRay(level, player, origin, rayTarget);
        for (Entity e : hitEntities) {
            pushEntity(e, origin, rayTarget);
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
        double pushStrength = PUSH_BASE / distance;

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
            // 熔炼：着火 6 秒 + 4 伤害
            if (!entity.fireImmune()) {
                entity.igniteForSeconds(BLASTING_FIRE_TICKS / 20f);
                entity.hurtServer(serverLevel, AllDamageSources.get(level).fan_lava, 4);
            }
        } else if (BellowsFanTypes.HAUNTING.equals(typeId)) {
            // 缠魂：失明 + 缓慢 3 秒
            if (entity instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(
                        MobEffects.BLINDNESS, HAUNTING_EFFECT_TICKS, 0, false, false));
                living.addEffect(new MobEffectInstance(
                        MobEffects.SLOWNESS, HAUNTING_EFFECT_TICKS, 1, false, false));
            }
        } else if (BellowsFanTypes.SMOKING.equals(typeId)) {
            // 烟熏：着火 2 秒 + 2 伤害
            if (!entity.fireImmune()) {
                entity.igniteForSeconds(SMOKING_FIRE_TICKS / 20f);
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
     * <p>判定顺序：① L3 独占配方命中；② 否则 Create 的 {@code canProcess}。
     * 两者都 false 的候选直接淘汰 —— 否则会出现「介质对了但物品没反应」还要扣耐久的怪事。
     * 剩下的人比优先级（配置里的 {@code preferred} 最高，其次是
     * {@code bellows_type_overrides} 的类型级 / 物品级覆盖，最后是类型自带
     * {@code getPriority()}）。</p>
     */
    @Nullable
    private static BestMediaType selectBestType(Level level, ItemStack single, List<Identifier> candidateIds,
                                                @Nullable Identifier preferred) {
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
     * 一次鼓风算一次加工，与改动前一致。</p>
     *
     * @param pickedOut 长度 1 的数组，回填真正采用的类型（供调用方决定粒子 / 音效 / 网络包）
     * @return 是否真的加工了物品
     */
    private static boolean applyToTarget(Level level, BlockPos pos, List<Identifier> candidateIds,
                                         @Nullable Identifier preferred, FanProcessingType[] pickedOut) {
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
            if (best == null) {
                logNoMediaThrottled(level, single, candidateIds, preferred);
                return TransportedResult.doNothing();
            }

            // L3 优先：独占配方只替换“物品加工”这一步；未命中时回落到 Create 的 L1 逻辑。
            List<ItemStack> results;
            if (best.l3Recipe() != null && best.l3Recipe().value() instanceof CreateSingleStackRollableRecipe rollable) {
                results = RecipeApplier.applyRecipeOn(level.getRandom(), 1,
                        new SingleRecipeInput(single), rollable);
            } else {
                if (!best.type().canProcess(single, level)) {
                    return TransportedResult.doNothing();
                }
                results = best.type().process(single, level);
                if (results == null) {
                    return TransportedResult.doNothing();
                }
                // 注意：上游在这里会调 dropContainerRemainder() 去掉「容器余量」被当成产物吐出来的那一份。
                // 26.x 把容器余量改成了数据驱动（RecipeManager 侧），ItemStack 上已没有
                // getCraftingRemainingItem() / getRecipeRemainder()，这里又不该为它去抓 RecipeManager，
                // 所以暂不处理 —— 影响仅是「桶类原料可能多吐一个空桶」。
            }

            success[0] = true;
            if (pickedOut.length > 0) {
                pickedOut[0] = best.type();
            }
            ItemStack left = stack.copy();
            left.shrink(1);

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (ItemStack r : results) {
                if (r.isEmpty()) {
                    continue;
                }
                TransportedItemStack copy = item.copy();
                copy.stack = r;
                outputs.add(copy);
            }

            best.type().spawnProcessingParticles(level, handler.getWorldPositionOf(item));

            if (outputs.isEmpty()) {
                if (left.isEmpty()) {
                    return TransportedResult.removeItem();
                }
                TransportedItemStack leftStack = item.copy();
                leftStack.stack = left;
                return TransportedResult.convertTo(leftStack);
            } else {
                if (left.isEmpty()) {
                    return TransportedResult.convertTo(outputs);
                }
                TransportedItemStack leftStack = item.copy();
                leftStack.stack = left;
                return TransportedResult.convertToAndLeaveHeld(outputs, leftStack);
            }
        });

        return success[0];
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
