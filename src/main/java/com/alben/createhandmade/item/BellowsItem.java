package com.alben.createhandmade.item;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.network.BellowsBlastPacket;
import com.alben.createhandmade.recipe.HandMadeBellowsRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.AllTags;
import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.item.render.SimpleCustomRenderer;
import com.simibubi.create.foundation.recipe.RecipeApplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

@EventBusSubscriber
public class BellowsItem extends Item {

    // 蓄力门槛已移到 ServerConfig（tools.bellows.charge_ticks），运行时读 —— 见 releaseUsing()。
    // 不能进静态字段：SERVER 配置只在进入世界后加载，静态读取会抛 checkState。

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

    private static int hauntingTicks() {
        try {
            return Math.max(0, ServerConfig.INSTANCE.bellowsHauntingSeconds.get()) * 20;
        } catch (Throwable t) {
            return 3 * 20;
        }
    }

    /**
     * 射线实体检测的距离上限（平方，格）。只是防御性上限：射线本身由
     * 「视线方向 × 交互距离」算出，正常远不会接近它；命中方块的位置不再参与射线计算。
     */
    private static final long BELLOWS_RAY_MAX_DISTANCE_SQR = 64L * 64L;

    /**
     * 风箱喷嘴相对玩家胸口的局部坐标（右手臂视角）：
     *   X = 屏幕右为正
     *   Y = 上为正
     *   Z = 前为正
     * ★ 由"这条手臂在玩家的哪一侧"决定是否镜像 X（见 getItemMuzzlePos），
     *   不是由"主手/副手槽位"决定 —— 左手模式下二者结论相反。
     */
    private static final Vec3 BELLOWS_MUZZLE_OFFSET = new Vec3(0.55, -0.25, 0.7);

    public BellowsItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 15;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    @SuppressWarnings("removal")
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(SimpleCustomRenderer.create(this, new BellowsItemRenderer()));
    }

    // ================= 右键拦截 =================

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!(player.getMainHandItem().getItem() instanceof BellowsItem)) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();

        boolean shouldIntercept = false;

        if (level.getBlockEntity(pos) instanceof DepotBlockEntity depot) {
            shouldIntercept = !depot.getHeldItem().isEmpty();
        } else if (BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE) != null) {
            shouldIntercept = true;
        }

        if (shouldIntercept) {
            event.setUseBlock(TriState.FALSE);
        }
    }

    // ================= 蓄力 =================

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // 风箱仅限主手使用（副手放介质）
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        }
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    // ================= 蓄力期间每 tick：提示音 + 持续吹风 =================

    /**
     * 蓄力期间每 tick 的回调。
     *
     * <p><b>这里做两件事：</b></p>
     * <ol>
     *   <li>蓄力刚满那一刻（{@code usedTicks == tools.bellows.charge_ticks}）在客户端播一声提示音，
     *       与冲压锤 {@code PressHammerItem#onUseTick} 同一套做法、同一个音效
     *       （{@link AllSoundEvents#CONFIRM}）。只在客户端播：这是给操作者本人的即时反馈，
     *       而服务端的 {@code playSound(null, …)} 是广播，会让附近所有人都听到。</li>
     *   <li><b>T11 B4：蓄满之后每 tick 对射线上的实体调一次 {@code type.affectEntity}</b> ——
     *       "持续吹风"语义。见 {@link #applySustainedEntityEffect}。</li>
     * </ol>
     */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) return;
        int usedTicks = getUseDuration(stack, entity) - remainingTicks;
        int chargeTicks = ServerConfig.INSTANCE.bellowsChargeTicks.get();

        if (usedTicks == chargeTicks && level.isClientSide) {
            player.playSound(AllSoundEvents.CONFIRM.getMainEvent(), 1.0f, 1.0f);
        }

        // ★ 蓄满才开始"吹风"；服务端独占（第三方类型的 affectEntity 基本都有 isClientSide 早退，
        //   但世界变换类副作用也只该在服务端跑一次）
        if (level.isClientSide || usedTicks < chargeTicks) return;
        // 蓄力期间不施加任何实体效果（全部改为松手击中的瞬间结算）
    }

    // ================= 松手 =================

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;

        int usedTicks = getUseDuration(stack, entity) - timeLeft;
        // 蓄力门槛读 SERVER 配置（运行时读 —— SERVER 配置只在进入世界后加载）
        if (usedTicks < ServerConfig.INSTANCE.bellowsChargeTicks.get()) return;
        if (level.isClientSide) return;

        // 副手介质：解析出「候选类型 id 列表」（T11 B2：可能不止一个 —— 装了多个鼓风扩展时，
        // 同一介质会同时关联到 dndesires:sanding / create_processing:sanding 等）。
        // 真正选哪个由 applyToTarget 按"能不能加工这一件 + 有效优先级"决定
        // （有效优先级 = 数据包 priority 覆盖值，没配才用 getPriority()，见 priorityOf；
        //   T11 B8 起配置里的 "item=type" 是"优先"而不是"独占"）；
        // 这里的 type 只服务于两件不需要具体物品的事：实体效果、广播里的类型名。
        ItemStack media = player.getOffhandItem();
        BellowsMediaRegistry.EffectiveTypes effective = media.isEmpty()
                ? new BellowsMediaRegistry.EffectiveTypes(List.of(), null)
                : BellowsMediaRegistry.resolveEffective(media);
        List<ResourceLocation> candidateIds = effective.ids();
        FanProcessingType type = pickHighestPriority(candidateIds, effective.preferred());
        String typeId = getTypeId(type);

        // 视线基础量
        double reach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        Vec3 eye = player.getEyePosition(1);
        Vec3 look = player.getViewVector(1);

        // 射线检测（从眼睛出发，用于判定命中的方块）
        // ★ 用 clipAir 而不是 level.clip(OUTLINE)：遮挡规则与 Create 的空气流同口径
        //   （碰撞箱几何 + create:fan_transparent 标签放行），见 clipAir 的注释。
        Vec3 clipEnd = eye.add(look.scale(reach));
        BlockHitResult hit = clipAir(level, player, eye, clipEnd);

        BlockPos pos = hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;

        // 粒子起点：风箱喷嘴（局部 → 世界）
        // ★ 左右判据必须是"这条手臂在玩家的哪一侧"，而不是"在哪个槽位"：
        //   左手模式（mainArm = LEFT）下主手出现在屏幕左侧，只看槽位会把喷嘴放到反侧。
        boolean rightArm = (player.getUsedItemHand() == InteractionHand.MAIN_HAND)
                == (player.getMainArm() == HumanoidArm.RIGHT);
        Vec3 origin = getItemMuzzlePos(player, rightArm, BELLOWS_MUZZLE_OFFSET);

        // =========================================================
        // ★ 两条独立路径：
        //   1) 加工 / 爆发粒子 → 用原始 pos（物理结构坐标也可），由方块射线决定
        //   2) 射线粒子 / 射线实体检测 → 方向恒定为视线方向，长度止于第一个方块
        //      （命中点取 level.clip 的 getLocation，不再用方块中心）
        // =========================================================

        // ---- 路径 1：加工（原样使用 pos） ----
        List<ItemStack> particleItems = (pos != null)
                ? findTargetItems(level, pos)
                : List.of();

        boolean processed = false;
        FanProcessingType[] pickedType = {null};
        if (pos != null && !particleItems.isEmpty() && type != null) {
            processed = applyToTarget(level, pos, candidateIds, effective.preferred(), pickedType,
                    BatchCrafting.batchSize(level, stack));
            // 风箱没有对应的 HandMadeTool 枚举（工具使用事件按工具类型区分），因此不发布事件；
            // 事件 API 的 v3 承诺只覆盖枚举内的手搓工具。
        }
        // ★ 有加工目标时，实体效果跟随"物品实际选中的类型"：
        //   否则会出现"物品没被加工、旁边的实体却中了另一类型的效果"（两条路径优先级算法不同）。
        FanProcessingType effectType = pickedType[0] != null ? pickedType[0] : type;
        typeId = getTypeId(effectType);

        // ---- 路径 2：射线（方向恒定，止于第一个方块） ----
        // ★ 以前终点取「命中方块的中心 +0.5 格」，于是射线会跟着准心命中的东西变形：
        //   对着地面吹 → 终点掉到地面高度（贴地、明显向下弯）；对着墙吹 → 射线缩短并偏向墙心。
        //   现在终点直接用 level.clip 的【命中点】：它本身就落在视线上，所以方向永远等于视线方向；
        //   没有命中方块时 clip 返回的就是 eye + look * reach，长度固定。
        //   于是：方向不再变形，同时仍然被方块截断 —— 不会穿墙吹到后面的东西。
        Vec3 rayTarget = hit.getLocation();

        // 射线实体检测：沿 [origin, rayTarget]
        List<Entity> hitEntities = findEntitiesInRay(level, player, origin, rayTarget);
        boolean processedItem = false;
        for (Entity e : hitEntities) {
            pushEntity(e, origin, rayTarget);

            // ★ 掉落物：先判定"能不能加工"，加工不了才按原版那样烧掉。
            //   旧实现是无条件 applyEntityEffectNow —— 鼓风熔炼的 igniteForSeconds(10) + hurt(4)
            //   直接打在只有 5 点 health 的 ItemEntity 上，物品既没被加工、又很快被打死。
            if (e instanceof ItemEntity itemEntity) {
                BlowOutcome outcome = applyToItemEntity(level, itemEntity, candidateIds,
                        effective.preferred(), pickedType,
                        BatchCrafting.batchSize(level, stack));
                if (outcome == BlowOutcome.PROCESSED) {
                    processedItem = true;
                    continue;   // 加工成功 ⇒ 不再施加任何实体效果
                }
                if (outcome == BlowOutcome.ALREADY_PROCESSED) {
                    // 已经是这种介质的产物：不再加工，也**绝不**烧它（Create 的"只加工一次"锁）
                    continue;
                }
                // NO_RECIPE ⇒ 学原版：让介质把它烧掉。
                // 只施加"介质首选类型"这一种效果，避免多触媒时熔炼 4 + 洗涤 2 叠加成一击必杀。
                if (type != null && !itemEntity.isRemoved()) {
                    applyEntityEffectNow(type, itemEntity, level);
                }
                continue;
            }

            // ★ 实体效果：先给"物品选中/最高优先级"的类型，再补一次"最高优先级类型"。
            //   介质同时被 CMC 和龙+ 认领时（沙子、龙首等），物品加工只能走其中一方；
            //   如果实体效果也只听物品选型，CMC 的生物转化就永远不触发 —— 所以补齐第二次。
            //   没有可做的事的类型是空操作，不会重复施加（见 applyEntityEffectNow 的 NBT 判据）。
            // 遍历全部候选类型：共用触媒时，物品加工只能走一方，另一方（CIE/CMC）的实体效果也要有机会生效
            for (ResourceLocation candidateId : candidateIds) {
                FanProcessingType candidateType = CreateBuiltInRegistries.FAN_PROCESSING_TYPE.get(candidateId);
                if (candidateType == null) continue;
                clearExplodingCooldown(candidateId, e);
                applyEntityEffectNow(candidateType, e, level);
                applyHardcodedEntityEffect(e, candidateId, level);
                if (e.isRemoved()) break;
            }
            // ★ 让"粒子型"鼓风（龙+ 的染色/喷砂就是这一类：效果挂在粒子/气流接触上，
            //   自己没有 affectEntity）也能作用到生物身上 —— 在实体位置补一次处理粒子。
            if (effectType != null) {
                effectType.spawnProcessingParticles(level, e.position());
            }
            if (!e.isRemoved() && type != null && type != effectType) {
                // （已由上面的候选遍历覆盖）
            }
        }
        processed |= processedItem;

        // 音效
        if (processed) {
            level.playSound(null, player.blockPosition(), SoundEvents.BREEZE_IDLE_AIR,
                    SoundSource.PLAYERS, 1.0f, 1.2f);
        } else if (type != null) {
            level.playSound(null, player.blockPosition(), SoundEvents.BREEZE_IDLE_AIR,
                    SoundSource.PLAYERS, 0.8f, 1.0f);
        } else {
            level.playSound(null, player.blockPosition(), SoundEvents.BREEZE_IDLE_AIR,
                    SoundSource.PLAYERS, 0.6f, 0.8f);
        }

        // 蓄满并释放 → 无条件扣 1 耐久
        stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);

        // 广播：
        //   blastPos / stacks → 加工爆发用（原始 pos，没有命中方块就不放爆发）
        //   origin / rayTarget → 射线粒子渲染用（方向 = 视线，长度止于第一个方块）
        //   spawnBlast → 只有加工成功才触发末端爆发
        broadcastBellows(
                level,
                processed ? pos : null,
                processed ? particleItems : List.of(),
                origin,
                rayTarget,
                typeId,
                processed
        );
    }

    // ================= 射线实体检测 =================

    /**
     * 找到射线路径上所有有效生物。
     * 有效判定参考鼓风：存活、非旁观、非创造飞行。
     */
    public static List<Entity> findEntitiesInRay(Level level, Player player, Vec3 origin, Vec3 target) {
        // 防御：射线路径异常时直接返回（正常射线长度不会超过交互距离）
        double lenSqr = origin.distanceToSqr(target);
        if (lenSqr < 1e-6 || lenSqr > BELLOWS_RAY_MAX_DISTANCE_SQR) {
            return List.of();
        }

        // 射线路径的膨胀包围盒
        AABB searchBox = new AABB(origin, target).inflate(1.5);

        List<Entity> candidates = level.getEntities(player, searchBox,
                BellowsItem::isValidBellowsTarget);

        List<Entity> result = new ArrayList<>();
        for (Entity e : candidates) {
            // 精确检测：射线是否与实体包围盒相交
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
     * 于是树叶、栅栏、铁栏杆、铜格栅、营火、火把花草这些"气流能过"的东西不再挡住风箱；
     * 玻璃 / 石头这类整方块照旧拦截；半砖台阶由碰撞箱几何天然处理（射线掠过就过，撞到截面才停）。</p>
     *
     * <p>实现：先做一次普通 clip；若命中的方块在标签里，就把起点挪到该方块格子的出射面之外再 clip，
     * 直到命中实体方块或射线走完，循环上限 24 次（正常一次就结束）。标签是数据包内容，
     * 整合包 / 附属模组往里加方块后会自动生效。</p>
     */
    private static BlockHitResult clipAir(Level level, Player player, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        double total = delta.length();
        if (total < 1.0E-6) return missAt(to, Direction.UP);
        Vec3 dir = delta.scale(1.0 / total);

        Vec3 start = from;
        for (int guard = 0; guard < 24; guard++) {
            BlockHitResult hit = level.clip(new ClipContext(start, to,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.BLOCK) return hit;

            BlockState state = level.getBlockState(hit.getBlockPos());
            if (!AllTags.AllBlockTags.FAN_TRANSPARENT.matches(state)) return hit;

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
        return missAt(to, Direction.getNearest(dir.x, dir.y, dir.z));
    }

    private static BlockHitResult missAt(Vec3 location, Direction direction) {
        return BlockHitResult.miss(location, direction, BlockPos.containing(location));
    }

    /** 参考鼓风的实体过滤逻辑 */
    public static boolean isValidBellowsTarget(Entity entity) {
        if (!entity.isAlive()) return false;
        if (entity.isSpectator()) return false;
        // 创造飞行玩家不受影响（和鼓风一致）
        if (entity instanceof Player p) {
            if (p.isCreative() && p.getAbilities().flying) return false;
        }
        return true;
    }

    // ================= 推力 =================

    /**
     * 沿射线方向推实体。
     * 参考鼓风：距离越远推力越小；玩家蹲下时推力减半。
     */
    public static void pushEntity(Entity entity, Vec3 origin, Vec3 target) {
        Vec3 delta = target.subtract(origin);
        if (delta.lengthSqr() < 1e-6) return;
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

        // ★ 关键：强制服务端把速度改变同步给客户端，否则玩家推不动
        entity.hurtMarked = true;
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

    public static List<ItemStack> findTargetItems(Level level, BlockPos pos) {
        List<ItemStack> result = new ArrayList<>();

        if (level.getBlockEntity(pos) instanceof DepotBlockEntity depot) {
            ItemStack s = depot.getHeldItem();
            if (!s.isEmpty()) result.add(s.copy());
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

    // ================= 加工 =================

    /**
     * 查一条能加工 {@code item} 的 L3 独占配方（{@code create_hand_made:bellows_recipe}）。
     *
     * <p><b>刻意不走 {@link com.alben.createhandmade.recipe.HandMadeRecipePool}：</b>
     * 池的语义是"某个 {@code HandMadeTool} 的候选集"，而风箱不在 {@code HandMadeTool} 体系里
     * （它没有 tool 字段，按 {@code fan_type} 归类）。这里直接查 RecipeManager，
     * 只做两件判定：{@code fan_type} 相同、{@code matches} 通过。</p>
     *
     * <p>遍历用 {@code RecipeHolder<?>} + {@code instanceof} 模式匹配（与手锯 / 灌注枪的查法一致）：
     * {@code HandMadeRecipeTypes.getType()} 的泛型参数无法从上下文推断，
     * 直接强转 {@code RecipeType<HandMadeBellowsRecipe>} 会被编译器判为不兼容类型。</p>
     *
     * <p>顺序取第一条命中的 —— 与 L1 路径"取第一个能加工的"语义一致。</p>
     */
    @Nullable
    public static RecipeHolder<HandMadeBellowsRecipe> findL3BellowsRecipe(Level level, ItemStack item,
                                                                          ResourceLocation fanTypeId) {
        SingleRecipeInput input = new SingleRecipeInput(item);
        for (RecipeHolder<?> holder : level.getRecipeManager()
                .getAllRecipesFor(HandMadeRecipeTypes.BELLOWS_RECIPE.getType())) {
            if (!(holder.value() instanceof HandMadeBellowsRecipe recipe)) continue;
            // 两边都是类型 id（create:blasting 等）；配方侧 null 视为不匹配
            if (!fanTypeId.equals(recipe.getFanTypeId())) continue;
            if (!recipe.matches(input, level)) continue;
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
        ResourceLocation typeId = CreateBuiltInRegistries.FAN_PROCESSING_TYPE.getKey(type);
        if (typeId != null && findL3BellowsRecipe(level, single, typeId) != null) return true;
        return type.canProcess(single, level);
    }

    /**
     * 冲突触媒的<b>依次遍历</b>选型（T11 B9）：把所有候选按"有效优先级从高到低"排好，
     * 逐个尝试，<b>第一个能给出加工的类型胜出</b>。
     *
     * <p>每个候选的"能用"判定（三者任一即算能用）：</p>
     * <ul>
     *   <li><b>手搓流水线的当前步骤</b>（过渡物品 + 步骤是风箱步骤 + {@code fan_type} 相同）——
     *       <b>短路</b>直接选中，见下文；</li>
     *   <li><b>L3 独占配方命中</b>（{@code create_hand_made:bellows_recipe}，走本模组的配方）；</li>
     *   <li><b>L1 {@code canProcess} 为真</b>（第三方类型自己的配方表认得这件物品）。</li>
     * </ul>
     *
     * <p><b>为什么必须"先筛能用、再排优先级"</b>：排在前面的类型若吃不下这一件，
     * 就应该让位给后面的 —— 否则一个优先级虚高（CMC 动辄 2000）却毫无配方的类型会永久霸占
     * 龙首、细雪这类多模组共用的触媒，把龙+ / DnD 全部饿死。</p>
     *
     * <p><b>不需要"加工失败后回退"</b>：{@code process()} 是一次性把输入变成输出，
     * 只要它能吃下就必然产出；选型阶段已经用 L3/canProcess 把"吃不下的"排除干净了。</p>
     *
     * <p>排序用 {@link Integer#compare} 降序 + 稳定排序（{@link List#sort} 是稳定的），
     * 所以同优先级时保持候选原始顺序（数据包在前、自动发现补后），结果可复现。</p>
     *
     * <p><b>手搓流水线的步骤（T12）短路优先于一切</b>：如果这件物品是某条
     * {@code create_hand_made:hand_sequenced_assembly} 的过渡物品、它当前那一步是风箱步骤、
     * 并且副手介质能解析出该步骤的 {@code fan_type}，那么直接返回这个类型，<b>不参与</b>
     * 后面的优先级比较。理由有两个：</p>
     * <ul>
     *   <li>流水线要的是「用对触媒把进度推进一格」，输给别的类型就意味着"物品被加工掉但不前进"，
     *       玩家眼里就是卡住；</li>
     *   <li>光给 {@code Integer.MAX_VALUE} 不够 —— 配置的 {@code bellows_type_overrides} 也是最大值，
     *       而且它会把优先类型<b>注入到候选表最前</b>（{@code resolveEffective}），平手时稳定排序会保配置优先。
     *       例：沙子默认首选 {@code dndesires:sanding}，若某一步要的是 {@code create_more_catalysts:sand_blow}，
     *       只比优先级就会永远卡住。</li>
     * </ul>
     * <p>探测本身一个物品只做一次（{@code getStepRecipe} 要遍历整个 type 桶，不能放进候选循环）。</p>
     *
     * @param preferred 配置里指定的优先类型 id（{@code null} = 没配）；它直接拿 {@code Integer.MAX_VALUE}
     * @return 选中的 {@code (类型对象, 类型 id, 命中的 L3 / 步骤配方)}；候选都吃不下则 null
     */
    @Nullable
    private static BestMediaType selectBestType(Level level, ItemStack single,
                                                List<ResourceLocation> candidateIds,
                                                @Nullable ResourceLocation preferred) {
        // ① 先探一次「这件物品是不是某条手搓流水线的当前步骤」。
        //    命中且副手介质能解析出该步骤的 fan_type ⇒ **直接短路返回**，不参与后面的优先级比较。
        //    必须短路而不是给个最大值：配置里的 bellows_type_overrides 也会拿 Integer.MAX_VALUE
        //    （而且是"注入到候选表最前"，见 resolveEffective），平手时稳定排序会保配置优先，
        //    于是"步骤要 sand_blow、但配置把沙子首选给 dndesires:sanding"这种情况就会卡住。
        RecipeHolder<HandMadeBellowsRecipe> assemblyStep = findAssemblyStepRecipe(level, single);
        if (assemblyStep != null) {
            ResourceLocation stepType = assemblyStep.value().getFanTypeId();
            FanProcessingType stepFanType = stepType == null ? null : CreateBuiltInRegistries.FAN_PROCESSING_TYPE.get(stepType);

            if (stepFanType != null && candidateIds.contains(stepType)) {
                if (CreateHandMade.LOGGER.isDebugEnabled()) {
                    CreateHandMade.LOGGER.debug(
                            "bellows: {} is on a handcrafted pipeline step; its fan type {} wins over {}",
                            single.getItem(), stepType, candidateIds);
                }
                return new BestMediaType(stepFanType, stepType, assemblyStep);
            }
            // 这一步不会被采用：getStepRecipe 已经给共享步骤配方挂了「强制下一产物」，
            // 这里只读了 fan_type、不会 roll，必须立刻撤掉，否则残值会污染后续查询。
            assemblyStep.value().enforceNextResult(null);
        }

        // ② 算出每个候选的"能用"与优先级，排成一张表（用记录而不是两个平行 list，少一处错位风险）
        List<Candidate> usable = new ArrayList<>();
        for (ResourceLocation id : candidateIds) {
            FanProcessingType candidate = CreateBuiltInRegistries.FAN_PROCESSING_TYPE.get(id);
            if (candidate == null) continue;

            RecipeHolder<HandMadeBellowsRecipe> l3 = findL3BellowsRecipe(level, single, id);
            boolean canProcess = l3 == null && candidate.canProcess(single, level);
            if (l3 == null && !canProcess) continue;   // 吃不下 ⇒ 让位给后面的候选

            int priority = priorityOf(id, candidate, preferred);
            Hit hit = l3 != null ? Hit.L3 : Hit.L1;
            usable.add(new Candidate(candidate, id, l3, priority, hit));
        }
        if (usable.isEmpty()) return null;

        // ③ 有效优先级从高到低（稳定排序：同优先级保持候选顺序）
        usable.sort((a, b) -> Integer.compare(b.priority(), a.priority()));

        if (CreateHandMade.LOGGER.isDebugEnabled()) {
            List<String> order = new ArrayList<>(usable.size());
            for (Candidate c : usable) {
                order.add(c.id() + "(" + c.hit() + "):" + c.priority());
            }
            CreateHandMade.LOGGER.debug("bellows: candidates for {} -> {} (pick first)", single.getItem(), order);
        }

        // ④ 依次遍历：第一个能用的就是答案（L3 优先的语义已经体现在"能用"判定里）
        Candidate pick = usable.get(0);
        return new BestMediaType(pick.type(), pick.id(), pick.l3Recipe());
    }

    /**
     * 这件物品是否是某条手搓流水线的<b>当前步骤</b>，且那一步是风箱步骤？
     *
     * <p>命中时 {@link HandMadeSequencedAssemblyRecipe#getStepRecipe} 已经把「强制下一产物」
     * 挂到那一步的配方对象上（{@code enforceNextResult} → 推进后的过渡物品），
     * 所以调用方照常走 {@code RecipeApplier.applyRecipeOn(...)} 就能推进一格。</p>
     *
     * <p>注意它<b>不</b>过滤 {@code fan_type} —— 类型匹配由调用方按候选 id 比较
     * （副手介质可能同时解析出多个类型，只有与步骤 {@code fan_type} 相同的那个才算命中）。</p>
     */
    @Nullable
    private static RecipeHolder<HandMadeBellowsRecipe> findAssemblyStepRecipe(Level level, ItemStack item) {
        return HandMadeSequencedAssemblyRecipe.getStepRecipe(level, item, HandMadeBellowsRecipe.class)
                .orElse(null);
    }

    /** 常规候选命中的两种方式：普通 L3 独占 / L1 鼓风类型自身（仅用于日志）。 */
    private enum Hit {
        L3,
        L1
    }

    /** {@link #selectBestType} 的中间表：候选能用的理由 + 有效优先级。 */
    private record Candidate(FanProcessingType type, ResourceLocation id,
                             @Nullable RecipeHolder<HandMadeBellowsRecipe> l3Recipe,
                             int priority, Hit hit) {}

    /** {@link #selectBestType} 的结果：类型对象 + 类型 id + 命中的 L3 配方（可能为 null）。 */
    private record BestMediaType(FanProcessingType type, ResourceLocation id,
                                 @Nullable RecipeHolder<HandMadeBellowsRecipe> l3Recipe) {}

    /**
     * 取一个类型的<b>有效</b>优先级（T11 B4，T11 B8 加了"配置优先"）。
     *
     * <p>三级取值，先命中先用：</p>
     * <ol>
     *   <li><b>配置优先</b>（{@code bellows_type_overrides} 里的 {@code item=type}）：
     *       直接给 {@link Integer#MAX_VALUE}，于是它在所有候选里必然胜出 ——
     *       但注意它仍要<b>先通过"能不能加工这一件"</b>的筛选，所以吃不下时会自然回落到别的类型；</li>
     *   <li><b>数据包 priority</b>：配了就完全无视 {@code getPriority()}（不叠加、不比较）；</li>
     *   <li>否则用类型自己的 {@code getPriority()}。</li>
     * </ol>
     *
     * <p>多模组共存时 {@code getPriority()} 的尺度完全不统一（CMC 的凋零写死 2000，
     * DnD 的冷冻 1100 / 超级冶炼 1200，Create 自带的是 200~400 量级），没有这层覆盖就只能永远
     * 触发数值最大的那个。</p>
     */
    private static int priorityOf(ResourceLocation id, FanProcessingType type,
                                  @Nullable ResourceLocation preferred) {
        if (preferred != null && preferred.equals(id)) return Integer.MAX_VALUE;
        Integer typeOverride = BellowsMediaRegistry.typePriorityOverride(id);
        if (typeOverride != null) return typeOverride;
        Integer override = BellowsMediaRegistry.priorityOverride(id);
        return override != null ? override : type.getPriority();
    }

    /**
     * 只需要"一个类型"、没有具体物品可判定的场合（实体效果 / 广播的类型名）用：
     * 直接取候选里优先级最高的可解析类型。实体没有"配方能不能吃"这一说，所以不筛 canProcess。
     */
    @Nullable
    private static FanProcessingType pickHighestPriority(List<ResourceLocation> candidateIds,
                                                        @Nullable ResourceLocation preferred) {
        FanProcessingType best = null;
        int bestPriority = Integer.MIN_VALUE;
        for (ResourceLocation id : candidateIds) {
            FanProcessingType candidate = CreateBuiltInRegistries.FAN_PROCESSING_TYPE.get(id);
            if (candidate == null) continue;
            int priority = priorityOf(id, candidate, preferred);
            if (best == null || priority > bestPriority) {
                best = candidate;
                bestPriority = priority;
            }
        }
        return best;
    }

    public static boolean applyToTarget(Level level, BlockPos pos, List<ResourceLocation> candidateIds,
                                         @Nullable ResourceLocation preferred,
                                         FanProcessingType[] pickedOut) {
        return applyToTarget(level, pos, candidateIds, preferred, pickedOut, 1);
    }

    /**
     * 只读判定：传送带 / 置物台那一格上是否至少有一件能被候选类型加工的物品。
     *
     * <p>和 {@link #applyToTarget} 用同一套选型（{@link #selectBestType}）与
     * "已被同类型加工过就不再加工"的口径，但不调用 {@code process()}、不改物品、不播粒子。</p>
     */
    public static boolean canApply(Level level, BlockPos pos, List<ResourceLocation> candidateIds,
                                   @Nullable ResourceLocation preferred) {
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
    public static boolean applyToTarget(Level level, BlockPos pos, List<ResourceLocation> candidateIds,
                                         @Nullable ResourceLocation preferred,
                                         FanProcessingType[] pickedOut, int batchLimit) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return false;

        boolean[] success = {false};
        // 诊断日志节流用（数组元素可变，"没匹配上"的日志最多 5 秒一条）
        long[] lastNoMatchLogTick = {Long.MIN_VALUE / 2};

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) return TransportedResult.doNothing();
            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();

            ItemStack single = stack.copyWithCount(1);

            // ★ T11 B2：这一件物品可能同时被多个类型"认领"（沙子：dndesires:sanding /
            //   create_processing:sanding / create_more_catalysts:sand_blow …）。
            //   先筛"能不能加工这一件"，再取优先级最高的那个 —— 同一时间只触发一个类型。
            //
            //   选定后仍是 L3 优先：独占配方（create_hand_made:bellows_recipe）只替换"物品加工"这一步；
            //   L3 不存在时回落到 L1 的 type.process()。
            //   介质不消耗：与 L1 一致，本方法从不减少副手物品；
            //   加工成功只扣风箱自身 1 点耐久（见 releaseUsing 末尾）。
            BestMediaType best = selectBestType(level, single, candidateIds, preferred);
            // ★ 和 Create 一致：已经被同一鼓风类型加工过的物品不再加工
            //   （否则沙子烧成的玻璃会被下一口当成"能烧"的东西烧掉）。
            if (best != null && item.processedBy == best.type()) {
                return TransportedResult.doNothing();
            }
            if (best == null) {
                // ★ T11 B8 诊断：介质认得出、但没有任何类型吃下这一件时，给一条可排查的日志。
                //   节流到 5 秒一次，避免玩家连点时刷屏。
                long now = level.getGameTime();
                if (now - lastNoMatchLogTick[0] >= 100) {
                    lastNoMatchLogTick[0] = now;
                    CreateHandMade.LOGGER.info(
                            "bellows: no fan type could process {} (media={}, preferred={})",
                            single.getItem(), candidateIds, preferred);
                }
                return TransportedResult.doNothing();
            }

            List<ItemStack> allResults = new ArrayList<>();
            // ★ 批量加工附魔：这一摞按等级连做 N 次（上限 = 这一摞的数量，不跨堆叠）
            int times = Math.min(Math.max(1, batchLimit), stack.getCount());
            for (int n = 0; n < times; n++) {
                List<ItemStack> results = null;
                if (best.l3Recipe() != null) {            // 与 L1 的 haunting / splashing 一样带 returnProcessingRemainder=true
                    // （Create 的 blasting / smoking 传 false，那两族的 L1 配方是 vanilla cooking recipe，
                    //  本模组的 L3 一律是 ProcessingRecipe，按后者口径统一）。
                    results = RecipeApplier.applyRecipeOn(level, single, best.l3Recipe().value(), true);
                }

                // L1：真正的"能不能加工"已由 selectBestType 用 canProcess 判过
                if (results == null) {
                    results = best.type().process(single, level);
                    if (results == null) {
                        if (n == 0) return TransportedResult.doNothing();
                        break;
                    }
                }
                // ★ 去掉"输入容器的空壳"（例如龙+ 冷冻把水桶冻成细雪桶时附带的空桶）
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

            // 记录"实际选中的类型"，供松手时的实体效果复用（保证两条路径选型一致）
            pickedOut[0] = best.type();

            success[0] = true;
            ItemStack left = stack.copy();
            left.setCount(stack.getCount() - times);

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (ItemStack r : allResults) {
                if (r.isEmpty()) continue;
                TransportedItemStack copy = item.copy();
                copy.stack = r;
                // ★ 打上"已被该类型加工"的标记：否则同一种鼓风会把刚烧出来的玻璃再加工一次，
                //   而 blasting 对"烧不出东西"的物品返回空 ⇒ 玻璃被烧毁（表现为概率性消失）。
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
    public enum BlowOutcome {
        /** 加工成功：产物已就位，并打上了"已被该类型加工"的标记（复用 Create 的 NBT）。 */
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
     * {@code affectEntity}。之前的实现在射线循环里对所有实体一律 {@code applyEntityEffectNow}：
     * 鼓风熔炼会 {@code igniteForSeconds(10)} 再 {@code hurt(fanLava, 4)}，而 {@code ItemEntity}
     * 只有 5 点 health —— 物品既没被加工、又被当成生物打，一两次就成了"风箱吞物品"。</p>
     *
     * <p><b>加工不了才燃烧</b>（学原版）：返回 {@link BlowOutcome#NO_RECIPE} 时调用方会对这件掉落物
     * 施加介质首选类型的 {@code affectEntity}，于是"热风烧掉没有配方的物品"照样成立 ——
     * 只是这次<b>先判定加工、再决定烧不烧</b>，而不是无条件打一顿。</p>
     *
     * <p><b>只加工一次</b>（与 Create 对齐）：加工成功后把 {@code CreateData.Processing = {Type, Time:-1}}
     * 写进实体。Create 的 {@code FanProcessing.canProcess} 见到 {@code Time == -1} 直接返回 false，
     * 且只有"换了类型"才会重新计时 —— 所以同一介质再吹不会二次加工、也不会把产物烧掉；
     * 换成另一种触媒（不同类型）仍然可以继续加工，这正是 Create 允许的"多级加工"。</p>
     *
     * <p><b>一次只吃一个</b>：默认从堆叠里扣 1 个原料、产出 1 份（其余原样留在堆里），
     * 与"一口手搓"的分量相称；{@code tools.bellows.process_full_stack = true} 时整组一起加工。</p>
     *
     * @param pickedOut 长度 ≥1 时把实际选中的类型回填到 {@code [0]}
     * @return {@link BlowOutcome}；只有 {@code NO_RECIPE} 才意味着"可以烧"
     */
    public static BlowOutcome applyToItemEntity(Level level, ItemEntity itemEntity,
                                                List<ResourceLocation> candidateIds,
                                                @Nullable ResourceLocation preferred,
                                                FanProcessingType[] pickedOut) {
        return applyToItemEntity(level, itemEntity, candidateIds, preferred, pickedOut, 1);
    }

    /**
     * @param batchLimit 这一口最多吃几个（「批量加工」附魔给的份数）；1 = 原来的"一口一个"。
     *                   与 {@code process_full_stack} 不叠加：那条配置开启时仍然整组处理。
     */
    public static BlowOutcome applyToItemEntity(Level level, ItemEntity itemEntity,
                                                List<ResourceLocation> candidateIds,
                                                @Nullable ResourceLocation preferred,
                                                FanProcessingType[] pickedOut,
                                                int batchLimit) {
        if (level.isClientSide) return BlowOutcome.NO_RECIPE;

        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty()) return BlowOutcome.NO_RECIPE;

        // ★ 与 Create 对齐的"只加工一次"锁（见方法注释）：
        //   同一类型不再处理这件物品；把它从候选里摘掉，是为了让"全都不吃"走向 ALREADY_PROCESSED
        //   而不是 NO_RECIPE —— 否则产物会被当成"没配方"再烧一次。
        ResourceLocation spentType = processedType(itemEntity);
        List<ResourceLocation> candidates = candidateIds;
        boolean spentInCandidates = false;
        if (spentType != null) {
            List<ResourceLocation> filtered = new ArrayList<>(candidateIds.size());
            for (ResourceLocation id : candidateIds) {
                if (id.equals(spentType)) spentInCandidates = true;
                else filtered.add(id);
            }
            candidates = filtered;
        }
        if (spentInCandidates && candidates.isEmpty()) return BlowOutcome.ALREADY_PROCESSED;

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
            if (results != null && !results.isEmpty()) chosen = best.type();
        }

        // ★ 首选类型吃不下时，按有效优先级继续试其余候选。
        //   前提：一个触媒物品可以同时对应多个鼓风类型（不是"双手各持一个"）—— 例如
        //   `#minecraft:sand` 同时在 dndesires:sanding 与 create_more_catalysts:sand_blow 里，
        //   `create:blaze_burner` 同时在 create:blasting / create:smoking / dndesires:seething 里。
        //   而 Create 的 BlastingType.canProcess 对任何非抗火物品都返回 true（它的语义是"能烧"），
        //   属于"说能吃、process 却返回空"的类型；只要有这种类型占住了首选位，
        //   后面的真能加工的类型就会被跳过、物品最终被烧掉。
        //   现有组合里这种情况很少（CMC 的 canProcess 是查自己配方表，DnD seething 优先级 1200
        //   本来就压过 blasting 的 100），所以这段主要是防御：配置强制某类型优先、或将来出现
        //   不准的 canProcess 时才真正生效。
        if (chosen == null && !candidates.isEmpty()) {
            List<Map.Entry<ResourceLocation, FanProcessingType>> rest = new ArrayList<>();
            for (ResourceLocation id : candidates) {
                if (best != null && id.equals(best.id())) continue;
                FanProcessingType candidate = CreateBuiltInRegistries.FAN_PROCESSING_TYPE.get(id);
                if (candidate != null) rest.add(Map.entry(id, candidate));
            }
            rest.sort((x, y) -> Integer.compare(
                    priorityOf(y.getKey(), y.getValue(), preferred),
                    priorityOf(x.getKey(), x.getValue(), preferred)));

            for (Map.Entry<ResourceLocation, FanProcessingType> entry : rest) {
                RecipeHolder<HandMadeBellowsRecipe> l3 =
                        findL3BellowsRecipe(level, input.copyWithCount(1), entry.getKey());
                List<ItemStack> r = processWith(level, input, entry.getValue(), l3);
                if (r == null || r.isEmpty()) continue;
                chosen = entry.getValue();
                results = r;
                break;
            }
        }

        // 所有候选都吃不下 = 这件介质处理不了它（典型：熔炼类对没有熔炼配方的物品返回空列表）
        if (chosen == null || results == null || results.isEmpty())
            return spentInCandidates ? BlowOutcome.ALREADY_PROCESSED : BlowOutcome.NO_RECIPE;

        // 去掉"输入容器的空壳"（与 applyToTarget 同口径）
        results = dropContainerRemainder(input.copyWithCount(1), results);

        List<ItemStack> cleaned = new ArrayList<>(results.size());
        for (ItemStack result : results) {
            if (!result.isEmpty()) cleaned.add(result);
        }
        if (cleaned.isEmpty())
            return spentInCandidates ? BlowOutcome.ALREADY_PROCESSED : BlowOutcome.NO_RECIPE;

        if (pickedOut != null && pickedOut.length > 0) pickedOut[0] = chosen;
        chosen.spawnProcessingParticles(level, itemEntity.position());

        ResourceLocation chosenId = CreateBuiltInRegistries.FAN_PROCESSING_TYPE.getKey(chosen);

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
     * 读"这件掉落物被哪个类型加工过"。
     *
     * <p>直接复用 Create 自己的结构 {@code CreateData.Processing.{Type, Time}}：
     * {@code Time > 0} 表示还在计时（没完成），{@code Time <= 0} 才是"已用完"
     * （Create 在自己加工完成的那一 tick 会把 Time 停在 0，下一 tick 才变 -1；这里把 0 也算作已用完）。</p>
     */
    @Nullable
    private static ResourceLocation processedType(ItemEntity entity) {
        CompoundTag nbt = entity.getPersistentData();
        if (!nbt.contains("CreateData")) return null;
        CompoundTag createData = nbt.getCompound("CreateData");
        if (!createData.contains("Processing")) return null;
        CompoundTag processing = createData.getCompound("Processing");
        if (processing.getInt("Time") > 0) return null;
        return ResourceLocation.tryParse(processing.getString("Type"));
    }

    /**
     * 打上"已被该类型加工"的标记，写的是 Create 自己的 NBT 结构。
     *
     * <p>{@code Time = -1} 是刻意值：Create 的 {@code FanProcessing.canProcess} 见到它直接返回 false，
     * 所以这件产物<b>扔进真正的鼓风机气流里也不会再被加工或销毁</b>；换成别的类型才会重新计时。</p>
     */
    private static void markProcessed(ItemEntity entity, @Nullable ResourceLocation typeId) {
        if (typeId == null) return;
        CompoundTag nbt = entity.getPersistentData();
        if (!nbt.contains("CreateData")) nbt.put("CreateData", new CompoundTag());
        CompoundTag createData = nbt.getCompound("CreateData");
        if (!createData.contains("Processing")) createData.put("Processing", new CompoundTag());
        CompoundTag processing = createData.getCompound("Processing");
        processing.putString("Type", typeId.toString());
        processing.putInt("Time", -1);
    }

    /** 清掉"已加工"标记：实体里重新装回生料时用（否则这堆料会被当成产物跳过）。 */
    private static void clearProcessed(ItemEntity entity) {
        CompoundTag nbt = entity.getPersistentData();
        if (!nbt.contains("CreateData")) return;
        CompoundTag createData = nbt.getCompound("CreateData");
        createData.remove("Processing");
        if (createData.isEmpty()) nbt.remove("CreateData");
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
        return l3Recipe != null
                ? RecipeApplier.applyRecipeOn(level, input, l3Recipe.value(), true)
                : type.process(input, level);
    }

    /**
     * 过滤掉"输入容器的空壳"：第三方鼓风类型常常把被倒空的容器（空桶）也算进产物
     * （龙+ 冷冻：水桶 → 细雪桶 + 空桶）。风箱是一次性加工，玩家看来就是凭空多出个空桶。
     *
     * <p>只在<b>产物里还有别的东西</b>时才丢，避免把"桶本身变成空桶"这种正常配方也吃掉。</p>
     */
    public static List<ItemStack> dropContainerRemainder(ItemStack input, List<ItemStack> results) {
        if (results == null || results.size() < 2) return results;

        ItemStack remainder = input.getCraftingRemainingItem();
        if (remainder.isEmpty()) return results;

        List<ItemStack> filtered = new ArrayList<>(results.size());
        boolean dropped = false;
        for (ItemStack stack : results) {
            // ★ 比组件（不只比物品）：一个"同物品但组件不同"的合法产物
            //   不能被当成容器空壳丢掉。
            if (!dropped && !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, remainder)) {
                dropped = true;
                continue;
            }
            filtered.add(stack);
        }
        if (dropped && !filtered.isEmpty()) {
            if (CreateHandMade.LOGGER.isDebugEnabled()) {
                CreateHandMade.LOGGER.debug("bellows: dropped container remainder {} from results of {}",
                        remainder.getItem(), input.getItem());
            }
            return filtered;
        }
        return results;
    }

    /**
     * 击中瞬间结算实体效果（用户要求：转化在击中那一刻完成，而不是持续吹）。
     *
     * <p>CMC 这类模组的转化是"每次调用 +1、累计 50 次才换生物"（进度存在实体 persistentData 里）。
     * 这里用<b>快进</b>模拟"一次吹够"：反复调用 {@code affectEntity}，
     * 每轮比较实体 persistentData 是否变化 ——</p>
     * <ul>
     *   <li><b>变了</b>（转化进度在推进）⇒ 继续调用，最多 64 轮；</li>
     *   <li><b>没变</b>（治疗 / 药水 / 空实现）⇒ 说明这次调用已生效且不再有"进度"可推，
     *       立刻停止，避免把治疗效果刷 50 次；</li>
     *   <li>实体被移除/死亡（转化完成，旧实体被 discard）⇒ 停止。</li>
     * </ul>
     * <p>进度键是对方私有的，所以只看"NBT 有没有变"这种与实现无关的判据。</p>
     */
    public static void applyEntityEffectNow(@Nullable FanProcessingType type, Entity entity, Level level) {
        if (type == null) return;
        for (int i = 0; i < 64; i++) {
            CompoundTag before = entity.getPersistentData().copy();
            type.affectEntity(entity, level);
            applyConfiguredStandardEffect(type, entity);

            if (!entity.isAlive() || entity.isRemoved()) return;        // 转化完成
            if (before.equals(entity.getPersistentData())) return;      // 没有进度可推，只算一次
        }
    }

    /**
     * 把 Create 原版三类的「燃烧秒数 / 缠魂秒数」改成可配置值。
     *
     * <p>主分支沿用 Create 的 {@code FanProcessingType.affectEntity}（不重写它），
     * 所以这里在调用之后只**覆盖时长**：伤害、转化、治疗等其它效果仍由 Create 决定。
     * 配置为 0 时清除对应效果（与 1.20.1 分支的硬编码替换语义一致）。</p>
     */
    private static void applyConfiguredStandardEffect(FanProcessingType type, Entity entity) {
        String id = getTypeId(type);
        if (id.equals("create:blasting")) {
            if (!entity.fireImmune()) {
                entity.setRemainingFireTicks(igniteSeconds(true, 6) * 20);
            }
        } else if (id.equals("create:smoking")) {
            if (!entity.fireImmune()) {
                entity.setRemainingFireTicks(igniteSeconds(false, 2) * 20);
            }
        } else if (id.equals("create:haunting") && entity instanceof LivingEntity living) {
            int ticks = hauntingTicks();
            if (ticks <= 0) {
                living.removeEffect(MobEffects.BLINDNESS);
                living.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            } else {
                living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks, 0, false, false));
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 1, false, false));
            }
        }
    }

    /**
     * 写死的实体效果补充（T11 收尾）：龙+ 的染色/喷砂对生物不生效，因为它们的染色
     * 走的是 Create 的 AirCurrent 气流 Mixin（{@code AirCurrentMixin}
     * {@code #tickAffectedEntities$spawnProcessingParticlesWithParticleData}），
     * 而风箱并不产生气流。这里按"染料变体名"直接给可染色实体上色，等价复刻其可见结果。
     */
    /** 反射清掉 CMC「批量爆炸」的每实体冷却（它靠气流每 tick 递减，风箱没有气流会把冷却永久卡住）。 */
    private static void clearExplodingCooldown(ResourceLocation typeId, Entity entity) {
        if (!typeId.getNamespace().equals("create_more_catalysts") || !typeId.getPath().equals("exploding")) return;
        try {
            Class<?> c = Class.forName("com.chinaex123.create_more_catalysts.processing.fans.vanilla.exploding.ExplodingType");
            java.lang.reflect.Field f = c.getDeclaredField("EXPLOSION_COOLDOWN");
            f.setAccessible(true);
            Object map = f.get(null);
            if (map instanceof java.util.Map<?, ?> m) {
                ((java.util.Map<Object, Object>) m).remove(entity);
            }
        } catch (Throwable ignored) {
            // 没装 CMC / 字段改名：静默跳过
        }
    }

    private static void applyHardcodedEntityEffect(Entity entity, ResourceLocation typeId, Level level) {
        if (!typeId.getNamespace().equals("create_dragons_plus")) return;
        String path = typeId.getPath();
        if (!path.startsWith("coloring_")) return;

        DyeColor color = DyeColor.byName(path.substring("coloring_".length()), null);
        if (color == null) return;
        // 原版可染色实体一共三类：羊（羊毛）+ 猫/狼（项圈）
        if (entity instanceof Sheep sheep) {
            sheep.setColor(color);
        } else {
            // 猫 / 狼的项圈色：1.21.1 里 setCollarColor 是 private，只能反射调用
            setCollarColorReflectively(entity, color);
        }
    }

    /** 反射设置猫/狼的项圈颜色（1.21.1 的 setCollarColor 是 private）。 */
    private static void setCollarColorReflectively(Entity entity, DyeColor color) {
        if (!(entity instanceof Cat) && !(entity instanceof Wolf)) return;
        for (Class<?> c = entity.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                var m = c.getDeclaredMethod("setCollarColor", DyeColor.class);
                m.setAccessible(true);
                m.invoke(entity, color);
                return;
            } catch (NoSuchMethodException ignored) {
                // 继续往上找
            } catch (Throwable ignored) {
                return;
            }
        }
    }
    // ================= 广播 =================

    public static void broadcastBellows(Level level,
                                         @Nullable BlockPos blastPos,
                                         List<ItemStack> stacks,
                                         Vec3 origin, Vec3 target,
                                         String typeId,
                                         boolean spawnBlast) {
        if (!(level instanceof ServerLevel serverLevel)) return;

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
                PacketDistributor.sendToPlayer(p, packet);
            }
        }
    }

    /**
     * 把 FanProcessingType 反查成 ID 字符串（供客户端还原类型用）。
     *
     * <p>直接查 Create 的 {@code FAN_PROCESSING_TYPE} 注册表（写法与 Create 自己的
     * {@code FanProcessing.java:98} 一致）—— 这样将来注册新类型时客户端同步自动可用，
     * 不需要再维护一张硬编码表。既有 4 种类型查到的是同一批 id
     * （{@code create:blasting} / {@code create:smoking} / {@code create:haunting} /
     * {@code create:splashing}），所以现有粒子与音效行为不变。</p>
     */
    private static String getTypeId(@Nullable FanProcessingType type) {
        if (type == null) return "";
        ResourceLocation key = CreateBuiltInRegistries.FAN_PROCESSING_TYPE.getKey(type);
        return key != null ? key.toString() : "";
    }
}