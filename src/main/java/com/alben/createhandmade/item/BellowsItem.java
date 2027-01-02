package com.alben.createhandmade.item;

import com.alben.createhandmade.Config;
import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.api.HandMadeResult;
import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.config.SyncedServerConfig;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.item.renderer.BellowsItemRenderer;
import com.alben.createhandmade.network.BellowsBlastPacket;
import com.alben.createhandmade.network.ModNetwork;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.recipe.ToolType;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.AllTags;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.damageTypes.CreateDamageSources;
import com.simibubi.create.foundation.item.render.SimpleCustomRenderer;
import com.simibubi.create.foundation.recipe.RecipeApplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.ForgeMod;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

@Mod.EventBusSubscriber
public class BellowsItem extends Item {

    /** 兜底值；实际值由配置 {@code [tools.bellows]} 下的秒数项决定（秒 × 20 = tick）。 */
    private static final int DEFAULT_BLASTING_FIRE_SECONDS = 6;
    private static final int DEFAULT_SMOKING_FIRE_SECONDS = 2;
    private static final int DEFAULT_HAUNTING_SECONDS = 3;

    /** 兜底推力；实际值由配置 {@code [tools.bellows] push_strength} 决定。 */
    private static final double DEFAULT_PUSH_BASE = 5;

    private static final long BELLOWS_RAY_MAX_DISTANCE_SQR = 64L * 64L;

    private static final Vec3 BELLOWS_MUZZLE_OFFSET = new Vec3(0.55, -0.25, 0.7);

    /**
     * 同一 tick 内的"已经施加过这个风扇效果"表，键是 (实体 UUID, 效果 id)，值是施加时的 gameTime。
     * 只在内存里活着——不需要存盘，也不该存盘：一条记录的有效期只有一个 tick。
     *
     * <p>用 UUID 而不是 Entity 引用做键，是为了不把实体对象钉在静态表里（实体会卸载/换维度）。</p>
     */
    private static final Map<AppliedKey, Long> FAN_APPLIED = new ConcurrentHashMap<>();

    /** 表涨到这个规模就做一次清理（正常情况下每次清理后只剩本 tick 的条目）。 */
    private static final int FAN_APPLIED_PRUNE_THRESHOLD = 4096;

    private record AppliedKey(UUID entity, ResourceLocation type) {}

    /**
     * 选中的介质类型，存在吹风器自己的 NBT 上——和手锯的
     * {@code HandSawRecipeIndex / HandSawRecipeId} 是同一套做法：
     * <ul>
     *   <li>{@code BellowsTypeId} 是权威值（ResourceLocation 字符串），换了副手介质后
     *       只要新介质没有这个类型就自动退回原来的按优先级选；</li>
     *   <li>{@code BellowsTypeIndex} 只是列表顺序变化时的兜底。</li>
     * </ul>
     * 没选过（NBT 里没有 Id）时完全不干预，仍按旧逻辑自动挑。
     */
    public static final String NBT_TYPE_INDEX = "BellowsTypeIndex";
    public static final String NBT_TYPE_ID = "BellowsTypeId";

    public BellowsItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 15;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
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
            event.setUseBlock(Event.Result.DENY);
        }
    }

    // ================= 蓄力 =================

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (hand == InteractionHand.OFF_HAND) {
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        }

        ItemStack stack = player.getItemInHand(hand);

        // 潜行 + 右键：在副手介质的候选类型里循环，和手锯潜行右键换配方一致。
        // 必须挡在 startUsingItem 之前，否则会先进入蓄力、松手时又加工一遍。
        // 没什么可切的时候不接这一手 —— 把右键让给蓄力，否则潜行吹风会被快捷键挡住。
        if (player.isShiftKeyDown() && canCycle(stack, player)) {
            return cycleType(level, player, stack);
        }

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

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) return;
        int usedTicks = getUseDuration(stack) - remainingTicks;
        // ★ 两侧都跑：客户端必须用服务端同步下来的蓄力阈值，提示音才不会提前/滞后
        int chargeTicks = SyncedServerConfig.bellowsCharge();
        if (usedTicks == chargeTicks && level.isClientSide) {
            player.playSound(AllSoundEvents.CONFIRM.getMainEvent(), 1.0f, 1.0f);
        }
    }

    // ================= 松手 =================

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;
        if (player.getUsedItemHand() != InteractionHand.MAIN_HAND) return;

        // ★ isClientSide 判断必须在读配置**之前**：下面是服务端逻辑，
        //   而 Config 是 SERVER 类型，客户端读到的是默认值、
        //   开发环境配置未加载时 get() 还会抛 IllegalStateException。
        if (level.isClientSide) return;

        int usedTicks = getUseDuration(stack) - timeLeft;
        // ★ 走同步镜像，和 onUseTick 的提示音判定用同一个数
        if (usedTicks < SyncedServerConfig.bellowsCharge()) return;

        // ★ 1. 拿副手介质的候选类型
        ItemStack media = player.getOffhandItem();
        BellowsMediaRegistry.EffectiveTypes effective = media.isEmpty()
                ? new BellowsMediaRegistry.EffectiveTypes(List.of(), null)
                : BellowsMediaRegistry.resolveEffective(media);

        // 玩家用潜行右键显式选过的类型；没选过（或换了副手介质后已不适用）就是 null
        ResourceLocation chosen = chosenTypeId(stack, orderedTypes(media));

        double reach = player.getAttributeValue(ForgeMod.BLOCK_REACH.get());
        Vec3 eye = player.getEyePosition(1);
        Vec3 look = player.getViewVector(1);

        Vec3 clipEnd = eye.add(look.scale(reach));
        // 遮挡规则与 Create 空气流同口径（碰撞箱几何 + fan_transparent 放行）
        BlockHitResult hit = clipAir(level, player, eye, clipEnd);

        BlockPos pos = hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;

        boolean rightArm = (player.getUsedItemHand() == InteractionHand.MAIN_HAND)
                == (player.getMainArm() == HumanoidArm.RIGHT);
        Vec3 origin = getItemMuzzlePos(player, rightArm, BELLOWS_MUZZLE_OFFSET);

        List<ItemStack> particleItems = (pos != null)
                ? findTargetItems(level, pos)
                : List.of();

        // ★ 2. 从候选类型里选一个能加工目标的；没有方块目标时选优先级最高的（用于实体效果）
        FanProcessingType type = selectTypeForTargets(level, effective, particleItems, chosen);
        String typeId = getTypeId(type);

        // 批量：process_full_stack 开启时一口把整堆吹完（applyToTargetImpl 会按堆叠数钳制），
        // 否则由「批量加工」附魔决定一口几个（审计 P2 #20：以前这个配置只对掉落物生效）
        int batch = Config.INSTANCE.bellowsProcessFullStack.get()
                ? Integer.MAX_VALUE
                : BatchCrafting.getBatchSize(stack);
        boolean processed = false;
        if (pos != null && !particleItems.isEmpty() && type != null) {
            processed = applyToTarget(level, pos, type, false, batch).isSuccess();
        }

        // 诊断：副手介质到底解析出什么、选中了哪个类型、目标有几个、有没有加工成功。
        // 只在 debug 打开时打，正常情况下是热的，不额外开销。
        if (Config.INSTANCE.debugEnabled.get()) {
            CreateHandMade.LOGGER.info(
                    "[HandMade-Debug] bellows release: media={} resolved={} preferred={} chosen={} "
                            + "pos={} targets={} type={} processed={}",
                    media.getItem(), effective.ids(), effective.preferred(), chosen, pos,
                    particleItems.size(), getTypeId(type), processed);
        }

        // 射线终点直接用命中点：方向恒为视线方向，同时仍被方块截断
        Vec3 rayTarget = hit.getLocation();

        List<Entity> hitEntities = findEntitiesInRay(level, player, origin, rayTarget);
        List<FanProcessingType> entityTypes = selectTypesForEntities(effective, chosen);
        boolean processedItem = false;
        for (Entity e : hitEntities) {
            pushEntity(e, origin, rayTarget);

            // 掉落物：先判定"能不能加工"，加工不了才按原版那样烧掉
            if (e instanceof ItemEntity itemEntity) {
                BlowOutcome outcome = applyToItemEntity(level, itemEntity, effective, chosen, batch);
                if (outcome == BlowOutcome.PROCESSED) {
                    processedItem = true;
                    continue;
                }
                if (outcome == BlowOutcome.ALREADY_PROCESSED) {
                    continue;
                }
                if (type != null && !itemEntity.isRemoved()) {
                    applyFanEffect(itemEntity, level, type);
                }
                continue;
            }

            for (FanProcessingType t : entityTypes) {
                applyFanEffect(e, level, t);
            }
        }
        processed |= processedItem;

        if (processed) {
            level.playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP,
                    SoundSource.PLAYERS, 1.0f, 1.2f);
        } else if (type != null) {
            level.playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP,
                    SoundSource.PLAYERS, 0.8f, 1.0f);
        } else {
            level.playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP,
                    SoundSource.PLAYERS, 0.6f, 0.8f);
        }

        // ★ 只有真吹到东西（方块被加工 / 实体吃到介质效果）才磨损：
        //   对空吹、对着没反应的方块吹不该扣耐久
        if (processed || (!hitEntities.isEmpty() && !entityTypes.isEmpty())) {
            stack.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
        }

        broadcastBellows(level,
                processed ? pos : null,
                processed ? particleItems : List.of(),
                origin, rayTarget, typeId, processed);
    }

    // ================= 切换介质类型 =================

    /**
     * 副手介质的候选类型，按生效优先级从高到低排好。
     * 用于选择界面，也让 {@link #selectTypeForTargets} 的顺序可预期。
     */
    public static List<ResourceLocation> orderedTypes(ItemStack media) {
        if (media.isEmpty()) return List.of();
        List<ResourceLocation> ids = new ArrayList<>(BellowsMediaRegistry.resolveEffective(media).ids());
        ids.sort((a, b) -> Integer.compare(
                BellowsMediaRegistry.getEffectivePriority(b),
                BellowsMediaRegistry.getEffectivePriority(a)));
        return ids;
    }

    /**
     * 玩家显式选过的类型；没选过、或选过的类型已经不在候选里（换了副手介质）时返回 null。
     * 返回 null 表示「交给自动优先级」。
     */
    @Nullable
    public static ResourceLocation chosenTypeId(ItemStack bellows, List<ResourceLocation> candidates) {
        if (candidates.isEmpty()) return null;
        CompoundTag tag = bellows.getTag();
        if (tag == null) return null;

        if (tag.contains(NBT_TYPE_ID)) {
            ResourceLocation stored = ResourceLocation.tryParse(tag.getString(NBT_TYPE_ID));
            if (stored != null && candidates.contains(stored)) return stored;
        }
        if (tag.contains(NBT_TYPE_INDEX)) {
            int index = tag.getInt(NBT_TYPE_INDEX);
            if (index >= 0 && index < candidates.size()) return candidates.get(index);
        }
        return null;
    }

    /** 潜行右键：在候选类型里循环一圈，把结果写回 NBT 并提示玩家。 */
    /**
     * 潜行右键是否真的切得动 —— 切不动就不接这一手，让右键照常蓄力。
     * <p>副手空、物料的鼓风类型为 0，或者只有一种且本机从没存过选择时返回 {@code false}：
     * 这时切了也没有可见的变化，白吞一次右键反而挡住「潜行吹风」。
     * 只有一种但存过选择时返回 {@code true}，因为还要能换回「自动」。
     */
    private static boolean canCycle(ItemStack bellows, Player player) {
        List<ResourceLocation> candidates = orderedTypes(player.getOffhandItem());
        if (candidates.size() > 1) return true;
        return candidates.size() == 1 && chosenTypeId(bellows, candidates) != null;
    }

    private static InteractionResultHolder<ItemStack> cycleType(Level level, Player player, ItemStack bellows) {
        List<ResourceLocation> candidates = orderedTypes(player.getOffhandItem());
        if (candidates.isEmpty()) return InteractionResultHolder.pass(bellows);

        if (!level.isClientSide) {
            // 循环顺序：候选 1 → 候选 2 → …… → 自动 → 回到候选 1。
            // 末尾留一个「自动」位，玩家想交还给「看目标能不能加工」时不用改 NBT。
            ResourceLocation current = chosenTypeId(bellows, candidates);
            int position = current == null ? candidates.size() : candidates.indexOf(current);
            int next = (position + 1) % (candidates.size() + 1);

            CompoundTag tag = bellows.getOrCreateTag();
            boolean auto = next == candidates.size();
            if (auto) {
                tag.remove(NBT_TYPE_ID);
                tag.remove(NBT_TYPE_INDEX);
                if (tag.isEmpty()) bellows.setTag(null);
            } else {
                tag.putString(NBT_TYPE_ID, candidates.get(next).toString());
                if (next == 0) {
                    tag.remove(NBT_TYPE_INDEX);
                } else {
                    tag.putInt(NBT_TYPE_INDEX, next);
                }
            }

            // 立刻同步一次背包：不然客户端手里的 NBT 还是旧的，悬停提示看不到新类型
            if (player instanceof ServerPlayer sp) {
                sp.inventoryMenu.broadcastChanges();
            }

            MutableComponent message = auto
                    ? Component.translatable("item.create_hand_made.bellows.type_selected_auto")
                    : Component.translatable("item.create_hand_made.bellows.type_selected",
                            typeLabel(candidates.get(next)), next + 1, candidates.size());
            player.displayClientMessage(message.withStyle(ChatFormatting.GREEN), true);

            level.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.get(),
                    SoundSource.PLAYERS, 0.5f, 1.4f);
        }

        return InteractionResultHolder.success(bellows);
    }

    /** 类型的显示名：Create 自带的四种有翻译，第三方直接显示完整 id（和 JEI 页面一致）。 */
    public static Component typeLabel(@Nullable ResourceLocation id) {
        if (id == null) return Component.literal("?");
        if ("create".equals(id.getNamespace())) {
            String path = id.getPath();
            if (path.equals("blasting") || path.equals("smoking")
                    || path.equals("haunting") || path.equals("splashing")) {
                return Component.translatable("item.create_hand_made.bellows.type." + path);
            }
        }
        return Component.literal(id.toString());
    }

    /** 手上这件吹风器当前生效的类型（悬停提示用）；没选过返回 null。 */
    @Nullable
    private static ResourceLocation storedTypeId(ItemStack bellows) {
        CompoundTag tag = bellows.getTag();
        if (tag == null || !tag.contains(NBT_TYPE_ID)) return null;
        return ResourceLocation.tryParse(tag.getString(NBT_TYPE_ID));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                List<Component> tooltip, TooltipFlag flag) {
        ResourceLocation stored = storedTypeId(stack);
        if (stored != null) {
            tooltip.add(Component.translatable("item.create_hand_made.bellows.type_current",
                    typeLabel(stored)).withStyle(ChatFormatting.GRAY));
        }
        super.appendHoverText(stack, level, tooltip, flag);
    }

    // ================= 从候选里选类型 =================

    /**
     * 从副手介质的候选类型里选一个用于本次加工。
     *
     * <ul>
     *   <li>候选为空 → null</li>
     *   <li>玩家潜行右键选过，且选中的类型还在候选里、且能加工任意一个目标 → 就它
     *       （选中的类型加工不了眼前这个目标时**不**拦着，往下让给能干的类型）</li>
     *   <li>配置指定了 preferred，且 preferred 能加工任意一个目标 → preferred</li>
     *   <li>否则按生效优先级从高到低，选第一个能加工任意一个目标的</li>
     *   <li>没有方块目标（只对实体吹）时，返回优先级最高的类型</li>
     * </ul>
     */
    @Nullable
    private static FanProcessingType selectTypeForTargets(Level level,
            BellowsMediaRegistry.EffectiveTypes effective,
            List<ItemStack> targets,
            @Nullable ResourceLocation chosen) {
        if (effective.ids().isEmpty()) return null;

        // ★ ⓪ 手搓流水线的当前步骤**短路优先于一切**：目标里有一件物品是某条
        //   hand_sequenced_assembly 的过渡物品、它当前那一步是风箱步骤、且副手介质能解析出该步骤的
        //   fan_type ⇒ 直接用它，不参与后面的优先级比较。
        //   理由：流水线要的是「用对触媒把进度推进一格」，输给别的类型就是"物品被加工掉但不前进"，
        //   玩家眼里就是卡住。也不能只给个最高优先级 —— 配置的 bellows_type_overrides 同样拿最高分，
        //   平手时稳定排序会保配置优先，于是"步骤要 A、配置把同一件触媒首选给 B"就会永远卡住。
        for (ItemStack target : targets) {
            ResourceLocation stepType = stepFanTypeOf(level, target);
            if (stepType == null || !effective.ids().contains(stepType)) continue;
            FanProcessingType picked = BellowsMediaRegistry.getType(stepType);
            if (picked != null) return picked;
        }

        // 玩家自己选的优先于配置 preferred 与自动优先级
        if (chosen != null) {
            FanProcessingType picked = BellowsMediaRegistry.getType(chosen);
            if (picked != null && matchesAnyTarget(level, picked, targets)) {
                return picked;
            }
        }

        // preferred 优先
        if (effective.preferred() != null) {
            FanProcessingType preferred = BellowsMediaRegistry.getType(effective.preferred());
            if (preferred != null && matchesAnyTarget(level, preferred, targets)) {
                return preferred;
            }
        }

        // 按生效优先级从高到低
        List<ResourceLocation> sorted = new ArrayList<>(effective.ids());
        sorted.sort((a, b) -> Integer.compare(
                BellowsMediaRegistry.getEffectivePriority(b),
                BellowsMediaRegistry.getEffectivePriority(a)));

        for (ResourceLocation id : sorted) {
            FanProcessingType candidate = BellowsMediaRegistry.getType(id);
            if (candidate == null) continue;
            if (matchesAnyTarget(level, candidate, targets)) {
                return candidate;
            }
        }

        return null;
    }

    /**
    * 返回副手介质所有能对实体生效的类型，按生效优先级从高到低。
    * 用于"共用触媒"场景：沙子同时是 splashing 和 sanding，对羊吹时两个效果都该生效。
    *
    * <p>玩家潜行右键显式选过类型时只给选中的那一个——既然挑了，就别再叠加别的效果。</p>
    */
    private static List<FanProcessingType> selectTypesForEntities(
        BellowsMediaRegistry.EffectiveTypes effective,
        @Nullable ResourceLocation chosen) {
    if (effective.ids().isEmpty()) return List.of();

    if (chosen != null) {
        FanProcessingType picked = BellowsMediaRegistry.getType(chosen);
        if (picked != null) return List.of(picked);
    }

    List<ResourceLocation> sorted = new ArrayList<>(effective.ids());
    sorted.sort((a, b) -> Integer.compare(
            BellowsMediaRegistry.getEffectivePriority(b),
            BellowsMediaRegistry.getEffectivePriority(a)));

    List<FanProcessingType> result = new ArrayList<>();
    for (ResourceLocation id : sorted) {
        FanProcessingType t = BellowsMediaRegistry.getType(id);
        if (t != null) result.add(t);
    }
    return result;
    }

    /** targets 为空视为"匹配"（只对实体吹的场景）；否则任一物品能被 type 加工即匹配。 */
    private static boolean matchesAnyTarget(Level level, FanProcessingType type, List<ItemStack> targets) {
        if (targets.isEmpty()) return true;
        for (ItemStack t : targets) {
            if (canProcess(level, t, type)) return true;
        }
        return false;
    }

    // ================= 射线实体检测 =================

    public static List<Entity> findEntitiesInRay(Level level, Player player, Vec3 origin, Vec3 target) {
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

    private static boolean isValidBellowsTarget(Entity entity) {
        if (!entity.isAlive()) return false;
        if (entity.isSpectator()) return false;
        if (entity instanceof Player p) {
            if (p.isCreative() && p.getAbilities().flying) return false;
        }
        return true;
    }

    // ================= 推力 =================

    // ---- 配置读取（配置未加载时回落到默认值，避免客户端早期调用炸掉） ----

    private static double pushBase() {
        try {
            return Config.INSTANCE.bellowsPushStrength.get();
        } catch (Throwable t) {
            return DEFAULT_PUSH_BASE;
        }
    }

    private static int igniteSeconds(int fallbackSeconds, boolean blasting) {
        try {
            int seconds = blasting
                    ? Config.INSTANCE.bellowsBlastIgniteSeconds.get()
                    : Config.INSTANCE.bellowsSmokeIgniteSeconds.get();
            return Math.max(0, seconds);
        } catch (Throwable t) {
            return fallbackSeconds;
        }
    }

    private static int hauntingTicks() {
        try {
            return Math.max(0, Config.INSTANCE.bellowsHauntingSeconds.get()) * 20;
        } catch (Throwable t) {
            return DEFAULT_HAUNTING_SECONDS * 20;
        }
    }

    private static void pushEntity(Entity entity, Vec3 origin, Vec3 target) {
        Vec3 delta = target.subtract(origin);
        if (delta.lengthSqr() < 1e-6) return;
        Vec3 direction = delta.normalize();

        double distance = Math.max(1.0, entity.position().distanceTo(origin));
        double pushStrength = pushBase() / distance;

        if (entity.isShiftKeyDown()) {
            pushStrength *= 0.5;
        }

        Vec3 add = direction.scale(pushStrength);
        entity.setDeltaMovement(entity.getDeltaMovement().add(add));
        entity.fallDistance = 0;
        entity.hurtMarked = true;
    }

    
    /**
    * 从龙+ 染色类型的 path 提取 DyeColor。
    * 支持两种写法：{@code coloring_red} / {@code red}。
    * 不是染色类型或颜色名不认识时返回 null。
    */
    @Nullable
    private static DyeColor extractDyeColor(String path) {
    String colorName = path.startsWith("coloring_")
            ? path.substring("coloring_".length())
            : path;

    for (DyeColor color : DyeColor.values()) {
        if (color.getName().equals(colorName)) return color;
    }
    return null;
    }
    // ================= 效果施加 =================

    /**
     * 实体效果。当前只处理 Create 4 种内置类型。
     * 第三方类型的实体转化（DnD / 龙+ 等）暂不处理。
     */
    // 在 BellowsItem 类中，找到 applyFanEffect 方法，替换为以下版本：

    private static void applyFanEffect(Entity entity, Level level, FanProcessingType type) {
    if (level.isClientSide) return;

    ResourceLocation typeId = BellowsMediaRegistry.getTypeId(type);
    if (typeId == null) return;

    // ★ 同一 tick 内同一个 (实体, type) 只施加一次
    //   早先把这个标记写进 entity.getPersistentData()，那会跟着实体一起存盘：表只增不减，
    //   每对 (实体, 类型) 一条 NBT，长跑的存档里越攒越多，而它只对"当前 tick"有意义。
    //   改成内存表：值是该次施加时的 gameTime，判定仍然精确到 tick 级。
    long now = level.getGameTime();
    AppliedKey appliedKey = new AppliedKey(entity.getUUID(), typeId);
    Long appliedAt = FAN_APPLIED.get(appliedKey);
    if (appliedAt != null && appliedAt.longValue() == now) return;
    if (FAN_APPLIED.size() >= FAN_APPLIED_PRUNE_THRESHOLD) {
        // 只留本 tick 写进去的那些；跨 tick 的条目一律无用，顺手把表压回这个 tick 的规模。
        FAN_APPLIED.values().removeIf(at -> at.longValue() != now);
    }
    FAN_APPLIED.put(appliedKey, now);

    String ns = typeId.getNamespace();
    String path = typeId.getPath();

    // ========== Create 原版 4 种 ==========
    if (type == AllFanProcessingTypes.BLASTING) {
        if (!entity.fireImmune()) {
            entity.setSecondsOnFire(igniteSeconds(DEFAULT_BLASTING_FIRE_SECONDS, true));
            entity.hurt(CreateDamageSources.fanLava(level), 4);
        }
        return;
    }
    if (type == AllFanProcessingTypes.HAUNTING) {
        if (entity instanceof LivingEntity living) {
            int hauntTicks = hauntingTicks();
            living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, hauntTicks, 0, false, false));
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, hauntTicks, 1, false, false));
        }
        return;
    }
    if (type == AllFanProcessingTypes.SMOKING) {
        if (!entity.fireImmune()) {
            entity.setSecondsOnFire(igniteSeconds(DEFAULT_SMOKING_FIRE_SECONDS, false));
            entity.hurt(CreateDamageSources.fanFire(level), 2);
        }
        return;
    }
    if (type == AllFanProcessingTypes.SPLASHING) {
        if (entity instanceof EnderMan
                || entity.getType() == EntityType.SNOW_GOLEM
                || entity.getType() == EntityType.BLAZE) {
            entity.hurt(entity.damageSources().drown(), 2);
        }
        if (entity.isOnFire()) {
            entity.clearFire();
            level.playSound(null, entity.blockPosition(), SoundEvents.GENERIC_EXTINGUISH_FIRE,
                    SoundSource.NEUTRAL, 0.7F,
                    1.6F + (level.random.nextFloat() - level.random.nextFloat()) * 0.4F);
        }
        return;
    }

    // ========== CMC (Create: More Catalysts) ==========
    if (ns.equals("create_more_catalysts")) {
        switch (path) {
            case "withering" -> {
                if (entity instanceof LivingEntity living && entity.getType() != EntityType.WITHER) {
                    living.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 0));
                }
                if (entity.getType() == EntityType.SKELETON) {
                    transformEntity(entity, EntityType.WITHER_SKELETON, level);
                }
            }
            case "snow_flow" -> {
                if (entity instanceof LivingEntity living) {
                    living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 0));
                }
                if (entity.getType() == EntityType.SKELETON) {
                    transformEntity(entity, EntityType.STRAY, level);
                }
                if (entity.getType() == EntityType.VILLAGER) {
                    transformEntity(entity, EntityType.SNOW_GOLEM, level);
                }
            }
            case "purifying" -> {
                if (entity instanceof LivingEntity living && entity.getType() != EntityType.WITHER) {
                    living.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 0));
                }
                if (entity.getType() == EntityType.ZOMBIE_VILLAGER) {
                    transformEntity(entity, EntityType.VILLAGER, level);
                }
            }
            case "sculking" -> {
                if (entity instanceof LivingEntity living) {
                    living.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120, 0));
                    living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0));
                }
                if (entity.getType() == EntityType.IRON_GOLEM) {
                    transformEntity(entity, EntityType.WARDEN, level);
                }
            }
            case "sand_blow" -> {
                if (entity instanceof LivingEntity living) {
                    living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 0));
                }
                if (entity.getType() == EntityType.ZOMBIE) {
                    transformEntity(entity, EntityType.HUSK, level);
                }
            }
            case "exploding" -> {
                if (entity.getType() == EntityType.CREEPER) {
                    level.explode(null, entity.getX(), entity.getY(), entity.getZ(),
                            3.0F, Level.ExplosionInteraction.NONE);
                }
            }
            case "tidal" -> {
                if (entity instanceof LivingEntity living) {
                    living.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 120, 0));
                }
            }
            case "tear" -> {
                if (entity instanceof LivingEntity living) {
                    living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0));
                }
                if (entity.getType() == EntityType.PHANTOM) {
                    transformEntity(entity, EntityType.GHAST, level);
                }
            }
            default -> {
                // 其余 CMC 类型对实体无明确效果，留空
            }
        }
        return;
    }

    // ========== 龙+ 染色 ==========
    if (ns.equals("create_dragons_plus")) {
    DyeColor color = extractDyeColor(path);
    if (color != null) {
        applyDyeColor(entity, color, level);
    }
    return;
}

// 其他第三方类型不处理实体效果
}

/**
 * 把实体替换为目标类型，保留位置、朝向、血量，以及装备、自定义名、持久数据。
 *
 * <p>后三项是这次补上的：早先只搬位置/朝向/血量，于是铁砧改过名的怪、穿着甲的僵尸、
 * 第三方模组在 persistentData 上挂了状态的实体，被吹纹一次就全丢了。</p>
 */
private static void transformEntity(Entity entity, EntityType<?> targetType, Level level) {
    if (level.isClientSide) return;
    if (entity.getType() == targetType) return;

    Entity newEntity = targetType.create(level);
    if (newEntity == null) return;

    newEntity.moveTo(entity.getX(), entity.getY(), entity.getZ(),
            entity.getYRot(), entity.getXRot());
    if (entity instanceof LivingEntity living && newEntity instanceof LivingEntity newLiving) {
        newLiving.setHealth(Math.min(living.getHealth(), newLiving.getMaxHealth()));
        // ★ 装备：逐槽搬，空槽不写（写空栈会把新实体的默认装备清掉）
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack equipped = living.getItemBySlot(slot);
            if (!equipped.isEmpty()) {
                newLiving.setItemSlot(slot, equipped.copy());
            }
        }
    }

    // ★ 自定义名（命名牌 / 铁砧）：不搬的话新实体一律叫默认名
    if (entity.hasCustomName()) {
        newEntity.setCustomName(entity.getCustomName());
    }

    // ★ 持久数据：第三方模组常把状态挂在这里，转换时必须跟着走（copy 以免共用一个 tag 树）
    CompoundTag persistent = entity.getPersistentData();
    if (!persistent.isEmpty()) {
        newEntity.getPersistentData().merge(persistent.copy());
    }

    entity.discard();
    level.addFreshEntity(newEntity);
}

    /**
 * 龙+ 染色对生物：羊改羊毛，猫/狼改项圈。
 * 其他实体不变。
 */
private static void applyDyeColor(Entity entity, DyeColor color, Level level) {
    if (entity instanceof Sheep sheep) {
        if (sheep.getColor() != color) {
            sheep.setColor(color);
        }
        return;
    }
    if (entity instanceof Cat cat) {
        if (cat.getCollarColor() != color) {
            cat.setCollarColor(color);
        }
        return;
    }
    if (entity instanceof Wolf wolf) {
        if (wolf.getCollarColor() != color) {
            wolf.setCollarColor(color);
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

        return eye.add(right.scale(lx)).add(up.scale(ly)).add(look.scale(lz));
    }

    // ================= 探测目标物品 =================

    private static List<ItemStack> findTargetItems(Level level, BlockPos pos) {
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

    // ================= FanProcessingType ↔ HandMadeRecipes.FanType =================

    @Nullable
    private static HandMadeRecipes.FanType toFanType(FanProcessingType createType) {
        if (createType == AllFanProcessingTypes.BLASTING) return HandMadeRecipes.FanType.BLASTING;
        if (createType == AllFanProcessingTypes.SMOKING) return HandMadeRecipes.FanType.SMOKING;
        if (createType == AllFanProcessingTypes.HAUNTING) return HandMadeRecipes.FanType.HAUNTING;
        if (createType == AllFanProcessingTypes.SPLASHING) return HandMadeRecipes.FanType.SPLASHING;
        return null;
    }

    // ================= L3 配方查询 =================

    /**
     * 查 L3 风箱配方并应用，返回产物列表；没有匹配返回 null（调用方回落到 L1）。
     */
    @Nullable
    private static List<ItemStack> findL3Results(Level level, ItemStack single, FanProcessingType type) {
        // 禁用三层配方系统：L3 风箱配方一律不参与（调用方回落到 L1）
        if (HandMadeRecipePool.isL3RecipesDisabled()) return null;

        ResourceLocation typeId = BellowsMediaRegistry.getTypeId(type);
        if (typeId == null) return null;

        // ★ ① 先看「这件物品是不是某条手搓流水线的当前步骤」：命中且步骤的 fan_type 与本次类型一致
        //    → 用 RecipeApplier 走那一步。getStepRecipe 已经给那一步挂了「强制下一产物」
        //    （enforceNextResult → advance），所以这一下就能把过渡物品推进一格。
        Optional<HandMadeRecipes.Bellows> step =
                HandMadeSequencedAssemblyRecipe.getStepRecipe(level, single, HandMadeRecipes.Bellows.class);
        if (step.isPresent() && typeId.equals(step.get().getFanType())) {
            return RecipeApplier.applyRecipeOn(level, single, step.get(), true);
        }

        ItemStackHandler handler = new ItemStackHandler(1);
        handler.setStackInSlot(0, single);
        RecipeWrapper wrapper = new RecipeWrapper(handler);

        for (Recipe<?> r : level.getRecipeManager()
                .getAllRecipesFor(HandMadeRecipeTypes.BELLOWS_RECIPE.get())) {
            if (!(r instanceof HandMadeRecipes.Bellows recipe)) continue;
            if (!typeId.equals(recipe.getFanType())) continue;
            if (!recipe.matches(wrapper, level)) continue;
            return RecipeApplier.applyRecipeOn(level, single, recipe, true);
        }
        return null;
        }

    /**
     * 这件物品当前若是某条手搓流水线的<b>风箱步骤</b>，返回该步骤的 {@code fan_type}；否则 {@code null}。
     *
     * <p>先用 {@code isHandMadeAssemblyItem} 挡一道（只看有没有流水线 NBT），
     * 避免为置物台/传送带上的每件普通物品都去遍历一遍 {@code hand_sequenced_assembly} 桶。</p>
     */
    @Nullable
    private static ResourceLocation stepFanTypeOf(Level level, ItemStack item) {
        if (item.isEmpty() || !HandMadeSequencedAssemblyRecipe.isHandMadeAssemblyItem(level, item)) {
            return null;
        }
        Optional<HandMadeRecipes.Bellows> step =
                HandMadeSequencedAssemblyRecipe.getStepRecipe(level, item, HandMadeRecipes.Bellows.class);
        if (step.isEmpty()) return null;
        // 这里只读 fan_type，不会去 roll 这一步 —— 但 getStepRecipe 顺手挂上的
        // 「强制下一产物」必须立刻撤掉，否则会残留在共享配方实例上。
        step.get().enforceNextResult(null);
        return step.get().getFanType();
    }

    /**
     * 判断某个物品能否被指定鼓风类型加工。用来区分"原料"和"产物"。
     * L3 优先，L1 兜底，和 {@link #applyToTarget} 内部逻辑一致。
     */
    public static boolean canProcess(Level level, ItemStack item, FanProcessingType type) {
        if (item.isEmpty()) return false;
        ItemStack single = item.copyWithCount(1);
        if (findL3Results(level, single, type) != null) return true;
        return type.canProcess(single, level);
    }

    /**
 * 容器物品 → 对应的空壳物品。水桶类→空桶，药水类→玻璃瓶。
 * 用于过滤加工结果里的"多出来的空容器"。
 */
@Nullable
private static Item emptyShellOf(Item item) {
    if (item == Items.WATER_BUCKET
            || item == Items.LAVA_BUCKET
            || item == Items.MILK_BUCKET
            || item == Items.POWDER_SNOW_BUCKET
            || item == Items.PUFFERFISH_BUCKET
            || item == Items.SALMON_BUCKET
            || item == Items.COD_BUCKET
            || item == Items.TROPICAL_FISH_BUCKET
            || item == Items.AXOLOTL_BUCKET
            || item == Items.TADPOLE_BUCKET) {
        return Items.BUCKET;
    }
    if (item == Items.POTION
            || item == Items.SPLASH_POTION
            || item == Items.LINGERING_POTION
            || item == Items.HONEY_BOTTLE) {
        return Items.GLASS_BOTTLE;
    }
    return null;
}

/**
 * 过滤掉结果中"输入对应的空容器"。
 * 例如输入水桶，结果里如果有空桶，删掉；其他结果保留。
 */
private static List<ItemStack> filterContainerShells(ItemStack input, List<ItemStack> results) {
    if (results == null || results.isEmpty()) return results;

    Item shell = emptyShellOf(input.getItem());
    if (shell == null) return results;

    List<ItemStack> filtered = new ArrayList<>(results.size());
    for (ItemStack r : results) {
        if (r.isEmpty()) continue;
        if (r.getItem() == shell) continue;
        filtered.add(r);
    }
    return filtered;
}
    
    // ================= 加工 =================

    // funnel：玩家手搓 / 第三方 API 两条路径都走这个入口，所以工具使用事件在这里发一次；
    // 预演（simulate）只判定不执行，不发。FanProcessingType 没有对应的事件字段，不塞进来。
    public static HandMadeResult applyToTarget(Level level, BlockPos pos, FanProcessingType type,
                                               boolean simulate) {
        HandMadeResult result = applyToTargetImpl(level, pos, type, simulate);
        if (!simulate && result.isSuccess()) {
            ToolUseEvents.post(ToolType.BELLOWS, level, pos, null, null);
        }
        return result;
    }

    /** 旧签名（boolean）。内部调用方继续用它。 */
    public static boolean applyToTarget(Level level, BlockPos pos, FanProcessingType type) {
        return applyToTarget(level, pos, type, false).isSuccess();
    }

    /** 带批量上限的重载：这一口最多吃 batchLimit 份（「批量加工」附魔给的份数）。 */
    public static HandMadeResult applyToTarget(Level level, BlockPos pos, FanProcessingType type,
                                               boolean simulate, int batchLimit) {
        HandMadeResult result = applyToTargetImpl(level, pos, type, simulate, batchLimit);
        if (!simulate && result.isSuccess()) {
            ToolUseEvents.post(ToolType.BELLOWS, level, pos, null, null);
        }
        return result;
    }

    /**
     * 风箱对目标应用鼓风效果。
     *
     * <p>★ 支持预演：{@code simulate} 为 true 时只扫描"有没有一件物品能被该类型处理且产物非空"，
     * 不改物品、不播粒子。</p>
     */
    private static HandMadeResult applyToTargetImpl(Level level, BlockPos pos, FanProcessingType type,
                                                    boolean simulate) {
        return applyToTargetImpl(level, pos, type, simulate, 1);
    }

    private static HandMadeResult applyToTargetImpl(Level level, BlockPos pos, FanProcessingType type,
                                                    boolean simulate, int batchLimit) {
        if (level == null || pos == null || type == null) return HandMadeResult.INVALID_TARGET;

        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return HandMadeResult.INVALID_TARGET;

        boolean[] success = {false};

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) return TransportedResult.doNothing();
            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();

            // 已被同一种鼓风加工过 → 不再加工（否则刚烧出来的玻璃会被下一口二次加工烧毁）
            if (item.processedBy == type) return TransportedResult.doNothing();

            ItemStack single = stack.copyWithCount(1);

            // 批量：这一摞连做 N 次（上限 = 这一摞的数量）
            int times = Math.min(Math.max(1, batchLimit), stack.getCount());
            List<ItemStack> results = new ArrayList<>();
            int done = 0;
            for (int n = 0; n < times; n++) {
                // L3 优先
                List<ItemStack> one = findL3Results(level, single, type);
                // L1 兜底
                if (one == null) {
                    if (!type.canProcess(single, level)) break;
                    one = type.process(single, level);
                    if (one == null) break;
                }
                // ★ 过滤容器空壳
                for (ItemStack r : filterContainerShells(single, one)) {
                    if (!r.isEmpty()) results.add(r);
                }
                done++;
            }

            // 过滤后可能全空（比如只有空桶产出）→ 视为"没加工"，不消耗输入
            if (done == 0 || results.isEmpty()) return TransportedResult.doNothing();

            success[0] = true;
            if (simulate) return TransportedResult.doNothing();   // 预演：到此为止

            ItemStack left = stack.copy();
            left.setCount(stack.getCount() - done);

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (ItemStack r : results) {
                TransportedItemStack copy = item.copy();
                copy.stack = r;
                // 打上"已被该类型加工"的标记（复用 Create 自己的字段）
                copy.processedBy = type;
                outputs.add(copy);
            }

            type.spawnProcessingParticles(level, handler.getWorldPositionOf(item));

            if (outputs.isEmpty()) {
                if (left.isEmpty()) return TransportedResult.removeItem();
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

        if (simulate) {
            return success[0] ? HandMadeResult.SUCCESS : HandMadeResult.NO_RECIPE;
        }
        return success[0] ? HandMadeResult.SUCCESS : HandMadeResult.NO_RECIPE;
    }

    // ================= 掉落物加工 =================

    /** 一次鼓风对掉落物的三种结果。 */
    public enum BlowOutcome { PROCESSED, ALREADY_PROCESSED, NO_RECIPE }

    /**
     * 对一件掉落物施加一次鼓风加工。
     *
     * <p>Create 的气流对 ItemEntity 是「加工」而非「施加实体效果」；旧实现对掉落物也走
     * applyFanEffect，导致鼓风熔炼把物品当生物烧死。这里先判定加工、加工不了才烧。</p>
     */
    public static BlowOutcome applyToItemEntity(Level level, ItemEntity itemEntity,
                                                BellowsMediaRegistry.EffectiveTypes effective,
                                                @Nullable ResourceLocation chosen, int batchLimit) {
        if (level.isClientSide) return BlowOutcome.NO_RECIPE;
        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty()) return BlowOutcome.NO_RECIPE;

        // "只加工一次"锁：同一类型不再处理这件物品
        ResourceLocation spentType = processedType(itemEntity);
        List<ResourceLocation> candidates = effective.ids();
        boolean spentInCandidates = false;
        if (spentType != null) {
            List<ResourceLocation> filtered = new ArrayList<>(candidates.size());
            for (ResourceLocation id : candidates) {
                if (id.equals(spentType)) spentInCandidates = true;
                else filtered.add(id);
            }
            candidates = filtered;
        }
        if (spentInCandidates && candidates.isEmpty()) return BlowOutcome.ALREADY_PROCESSED;

        // 这一口吃几个：默认 1 个，配置开启后整组
        int consumed = Config.INSTANCE.bellowsProcessFullStack.get()
                ? stack.getCount()
                : Math.min(stack.getCount(), Math.max(1, batchLimit));
        ItemStack single = stack.copyWithCount(1);

        // ★ 已加工过的类型不能靠 chosen / preferred 重新生效（审计 P3 #41）：候选集删了 spentType，
        //   但 chosen 与 preferred 没删 → selectTypeForTargets 的 chosen / preferred 分支还能选中它，
        //   "同一类型只加工一次"的锁被旁路。这里一并剔掉。
        ResourceLocation safeChosen = spentType != null && spentType.equals(chosen) ? null : chosen;
        ResourceLocation safePreferred = spentType != null && spentType.equals(effective.preferred())
                ? null : effective.preferred();
        BellowsMediaRegistry.EffectiveTypes eff =
                new BellowsMediaRegistry.EffectiveTypes(candidates, safePreferred);
        FanProcessingType type = selectTypeForTargets(level, eff, List.of(single), safeChosen);
        if (type == null) {
            return spentInCandidates ? BlowOutcome.ALREADY_PROCESSED : BlowOutcome.NO_RECIPE;
        }

        List<ItemStack> results = new ArrayList<>();
        int done = 0;
        for (int n = 0; n < consumed; n++) {
            List<ItemStack> one = findL3Results(level, single, type);
            if (one == null) {
                if (!type.canProcess(single, level)) break;
                one = type.process(single, level);
                if (one == null) break;
            }
            for (ItemStack r : filterContainerShells(single, one)) {
                if (!r.isEmpty()) results.add(r);
            }
            done++;
        }
        if (done == 0 || results.isEmpty()) {
            return spentInCandidates ? BlowOutcome.ALREADY_PROCESSED : BlowOutcome.NO_RECIPE;
        }

        type.spawnProcessingParticles(level, itemEntity.position());
        ResourceLocation chosenId = BellowsMediaRegistry.getTypeId(type);

        ItemStack remaining = stack.copy();
        remaining.setCount(stack.getCount() - done);
        if (remaining.isEmpty()) {
            itemEntity.setItem(results.remove(0));
            markProcessed(itemEntity, chosenId);
        } else {
            itemEntity.setItem(remaining);
            clearProcessed(itemEntity);
        }
        for (ItemStack additional : results) {
            markProcessed(spawnItem(level, itemEntity, additional), chosenId);
        }
        return BlowOutcome.PROCESSED;
    }

    /** 读"这件掉落物被哪个类型加工过"（复用 Create 自己的 CreateData.Processing NBT）。 */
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

    /** 打上"已被该类型加工"的标记（Time = -1）。 */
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

    /** 清掉"已加工"标记：实体里重新装回生料时用。 */
    private static void clearProcessed(ItemEntity entity) {
        CompoundTag nbt = entity.getPersistentData();
        if (!nbt.contains("CreateData")) return;
        CompoundTag createData = nbt.getCompound("CreateData");
        createData.remove("Processing");
        if (createData.isEmpty()) nbt.remove("CreateData");
    }

    /** 在掉落物原位、同速度生成一件产出。 */
    private static ItemEntity spawnItem(Level level, ItemEntity at, ItemStack stack) {
        ItemEntity extra = new ItemEntity(level, at.getX(), at.getY(), at.getZ(), stack);
        extra.setDeltaMovement(at.getDeltaMovement());
        level.addFreshEntity(extra);
        return extra;
    }

    // ================= 射线遮挡（与 Create 空气流同口径） =================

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

            BlockPos pos = hit.getBlockPos();
            AABB cell = new AABB(pos.getX() - 1.0E-3, pos.getY() - 1.0E-3, pos.getZ() - 1.0E-3,
                    pos.getX() + 1.0 + 1.0E-3, pos.getY() + 1.0 + 1.0E-3, pos.getZ() + 1.0 + 1.0E-3);
            Vec3 exit = cell.clip(to, start).orElse(hit.getLocation());
            Vec3 next = exit.add(dir.scale(0.01));
            if (next.distanceToSqr(from) <= start.distanceToSqr(from) + 1.0E-9) {
                return hit;
            }
            start = next;
        }
        return missAt(to, Direction.getNearest(dir.x, dir.y, dir.z));
    }

    private static BlockHitResult missAt(Vec3 location, Direction direction) {
        return BlockHitResult.miss(location, direction, BlockPos.containing(location));
    }

    // ================= 广播 =================

    private static void broadcastBellows(Level level,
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
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), packet);
            }
        }
    }

    /** 反查类型 id。第三方类型也走 BellowsMediaRegistry，不再硬编码 4 种。 */
    private static String getTypeId(@Nullable FanProcessingType type) {
        if (type == null) return "";
        ResourceLocation id = BellowsMediaRegistry.getTypeId(type);
        return id == null ? "" : id.toString();
    }
}
