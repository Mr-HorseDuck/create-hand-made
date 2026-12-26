package com.alben.createhandmade.item;

import com.alben.createhandmade.registry.ModRegistries;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.config.SyncedServerConfig;
import com.alben.createhandmade.network.ModNetwork;
import com.alben.createhandmade.network.PressParticlesPacket;
import com.alben.createhandmade.network.PressParticlesPacket.ParticleStyle;
import com.alben.createhandmade.network.StirringStatePacket;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.foundation.item.CustomUseEffectsItem;
import com.simibubi.create.foundation.recipe.RecipeFinder;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.createmod.catnip.data.TriState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import io.github.fabricators_of_create.porting_lib.enchant.CustomEnchantingBehaviorItem;
import io.github.fabricators_of_create.porting_lib.entity.events.PlayerEvents;
import io.github.fabricators_of_create.porting_lib.entity.events.player.AttackEntityEvent;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionResult;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.UUID;

// PORT NOTE: Forge 的 @Mod.EventBusSubscriber 自动注册改为显式 register()，
// 由主入口调用（本类 static 块也兜底调用一次，幂等）。
// canApplyAtEnchantingTable 的原版/Forge 扩展点由 Porting Lib 的
// CustomEnchantingBehaviorItem 提供（默认实现即 Forge 的 category 判定）。
public class StirringStaffItem extends Item implements CustomUseEffectsItem, CustomEnchantingBehaviorItem {

    // PORT NOTE: Forge 的 ItemAttributeModifierEvent 在 Fabric 侧由 ModRegistries.ItemAttributes.modifiersFor
    // 预先算好；这里把结果「并入」vanilla 默认值（原 Forge 是追加语义，不是替换）。
    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> base = super.getDefaultAttributeModifiers(slot);
        Multimap<Attribute, AttributeModifier> extra =
                ModRegistries.ItemAttributes.modifiersFor(new ItemStack(this), slot);
        if (extra.isEmpty()) return base;
        return ImmutableMultimap.<Attribute, AttributeModifier>builder().putAll(base).putAll(extra).build();
    }

    private static final Object MIXING_RECIPE_KEY = new Object();

    // 起手/加工时长不写死、也不做构造期快照：每次从同步镜像里取（服务端权威，
    // 客户端拿到的是服务端下发的值），这样 StirringStaffRenderer 的动画周期
    // 和实际搅拌节奏永远是同一个数。

    /**
     * 玩家 → 搅拌目标 Basin 位置。use 时缓存，onUseTick / finishUsingItem 复用。
     *
     * <p>★ 客户端与服务端**各存一份**：{@code use()} 与 {@code onUseTick()} 两侧都会跑，
     * 早期共用一个静态 HashMap 时，集成服务器的两个线程会同时 put/remove 同一个表
     * （HashMap 扩容期可能死循环，或者一侧 remove 掉另一侧正在用的条目，
     * 表现为客户端音效/粒子提前断掉）。分表后每侧只碰自己那份。</p>
     */
    private static final Map<UUID, BlockPos> STIRRING_TARGET_CLIENT = new ConcurrentHashMap<>();
    private static final Map<UUID, BlockPos> STIRRING_TARGET_SERVER = new ConcurrentHashMap<>();

    private static Map<UUID, BlockPos> stirringTargets(Level level) {
        return level.isClientSide ? STIRRING_TARGET_CLIENT : STIRRING_TARGET_SERVER;
    }

    public StirringStaffItem(Properties properties) {
        super(properties);
    }

    // PORT NOTE: Forge 的 IForgeItem#getEnchantmentValue(ItemStack) 在 Fabric/原版无对应重载，
    // 退回 vanilla 的 Item#getEnchantmentValue()（无参）。这里返回常量，丢掉 stack 参数无行为差异。
    @Override
    public int getEnchantmentValue() {
        return 15;
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) {
        if (enchantment == Enchantments.SHARPNESS) return true;
        return CustomEnchantingBehaviorItem.super.canApplyAtEnchantingTable(stack, enchantment);
    }

    // ================= 事件注册（替代 Forge 的 @Mod.EventBusSubscriber） =================

    private static boolean REGISTERED;

    /** PORT NOTE: 幂等注册，主入口调用一次即可。 */
    public static void register() {
        if (REGISTERED) return;
        REGISTERED = true;

        AttackEntityEvent.ATTACK_ENTITY.register(StirringStaffItem::onAttackEntity);
        UseBlockCallback.EVENT.register(StirringStaffItem::onRightClickBlock);
        PlayerEvents.LOGGED_OUT.register(StirringStaffItem::onPlayerLogout);
    }

    static {
        register();
    }

    // ================= 攻击扣耐久 =================

    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;

        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.getItem() instanceof StirringStaffItem) {
            mainHand.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
            return;
        }
        ItemStack offHand = player.getOffhandItem();
        if (offHand.getItem() instanceof StirringStaffItem) {
            offHand.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.OFFHAND));
        }
    }

    // ================= 右键拦截 =================

    /**
     * PORT NOTE: Forge 的 {@code PlayerInteractEvent.RightClickBlock} + {@code setUseBlock(DENY)}
     * → Fabric {@link UseBlockCallback}。返回非 PASS 会短路整个 useItemOn，
     * 所以命中拦截时手动补调 {@code use(...)}。
     * 原事件主/副手都会触发，这里只在主手处理（副手的使用由 use() 里的
     * shift 判定覆盖）。
     */
    public static InteractionResult onRightClickBlock(Player player, Level level, InteractionHand hand,
                                                      BlockHitResult hitResult) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(player.getMainHandItem().getItem() instanceof StirringStaffItem)) return InteractionResult.PASS;

        BlockPos pos = hitResult.getBlockPos();
        if (!(level.getBlockEntity(pos) instanceof BasinBlockEntity basin)) return InteractionResult.PASS;
        if (basin.isEmpty()) return InteractionResult.PASS;

        InteractionResultHolder<ItemStack> result = player.getMainHandItem().use(level, player, hand);
        return result.getResult();
    }

    // ================= 右键 =================

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (hand == InteractionHand.OFF_HAND && !player.isShiftKeyDown()) {
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        }

        ItemStack stack = player.getItemInHand(hand);

        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.fail(stack);
        }

        BlockPos pos = hit.getBlockPos();
        if (!(level.getBlockEntity(pos) instanceof BasinBlockEntity basin)) {
            return InteractionResultHolder.fail(stack);
        }
        if (basin.isEmpty()) {
            return InteractionResultHolder.fail(stack);
        }

        if (findMatchingRecipe(level, basin) == null) {
            return InteractionResultHolder.fail(stack);
        }

        stirringTargets(level).put(player.getUUID(), pos.immutable());

        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    // ★ 按住不松手，连续搅拌
    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    // ================= 每 tick：连续搅拌 + 音效 + 粒子 =================

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) return;

        int usedTicks = getUseDuration(stack) - remainingTicks;
        int windupTicks = Math.max(0, SyncedServerConfig.stirringStaffWindup());
        int stirDurationTicks = Math.max(1, SyncedServerConfig.stirringStaffProcessing());
        if (usedTicks < windupTicks) return;

        BlockPos pos = stirringTargets(level).get(player.getUUID());
        if (pos == null) {
            if (!level.isClientSide) player.stopUsingItem();
            return;
        }

        if (!(level.getBlockEntity(pos) instanceof BasinBlockEntity basin)) {
            if (!level.isClientSide) player.stopUsingItem();
            return;
        }

        if (basin.isEmpty()) {
            if (!level.isClientSide) player.stopUsingItem();
            return;
        }

        // ---- 服务端：按周期应用配方 ----
        if (!level.isClientSide
                && usedTicks >= windupTicks + stirDurationTicks
                && (usedTicks - windupTicks) % stirDurationTicks == 0) {

            Recipe<?> recipe = findMatchingRecipe(level, basin);
            if (recipe == null) {
                player.stopUsingItem();
                return;
            }

            // ★ 批量加工附魔：一次搅拌周期按等级连搅 N 次（2/4/8）。
            //   每轮都重新找配方 —— 盆内容在每轮 apply 后都会变，不能复用上一轮的匹配结果。
            //   耐久仍只扣 1 点。
            int batch = BatchCrafting.getBatchSize(stack);
            boolean any = false;
            for (int round = 0; round < batch; round++) {
                Recipe<?> matched = round == 0 ? recipe : findMatchingRecipe(level, basin);
                if (matched == null || !BasinRecipe.apply(basin, matched)) break;
                basin.notifyChangeOfContents();
                any = true;
            }
            if (!any) {
                player.stopUsingItem();
                return;
            }

            // funnel：搅拌真的成了（配方已应用、盆内容已变）——玩家手搓 / 第三方 API 都走这里，
            // 工具使用事件在成功这一步发一次。pos 就是工作盆坐标。
            ToolUseEvents.post(ToolType.STIRRING_STAFF, level, pos, stack, null);
            EquipmentSlot slot = entity.getUsedItemHand() == InteractionHand.MAIN_HAND
                    ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
            stack.hurtAndBreak(1, entity, e -> e.broadcastBreakEvent(slot));
        }

        // ---- 服务端：过程音效 + 粒子 ----
        if (!level.isClientSide && usedTicks % 4 == 0) {
            if (level instanceof ServerLevel serverLevel) {
                StirringStatePacket packet = new StirringStatePacket(pos);
                // PORT NOTE: Forge 的 PacketDistributor.NEAR 广播 → SimpleNetworking.sendToClientsAround
                // （服务端自己算距离，同一 tick 只发一条包）。
                ModNetwork.CHANNEL.sendToClientsAround(packet, serverLevel, Vec3.atCenterOf(pos), 64.0);

                AllSoundEvents.MIXING.playOnServer(level, pos, 3.0f, 2f);
                broadcastStirParticles(level, pos, basin);
            }
        }
    }

    public static void broadcastStirParticles(Level level, BlockPos pos, BasinBlockEntity basin) {
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < basin.inputInventory.getSlotCount(); i++) {
            ItemStack s = basin.inputInventory.getStackInSlot(i);
            if (!s.isEmpty()) stacks.add(s.copy());
        }
        if (stacks.isEmpty()) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        PressParticlesPacket packet = new PressParticlesPacket(
                pos, stacks, ParticleStyle.STIR);
        // PORT NOTE: 手工遍历 64 格内玩家 → SimpleNetworking.sendToClientsAround（同样的半径语义）
        ModNetwork.CHANNEL.sendToClientsAround(packet, serverLevel, Vec3.atCenterOf(pos), 64.0);
    }

    // ================= 松手：清理缓存 =================

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!(entity instanceof Player player)) return stack;
        stirringTargets(level).remove(player.getUUID());
        return stack;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;
        stirringTargets(level).remove(player.getUUID());
    }

    // ================= 玩家下线清理 =================

    public static void onPlayerLogout(Player player) {
        if (player != null) {
            STIRRING_TARGET_SERVER.remove(player.getUUID());
        }
    }

    // ================= 三层配方查询 =================

    @Nullable
    public static Recipe<?> findMatchingRecipe(Level level, BasinBlockEntity basin) {
        if (basin.isEmpty()) return null;

        for (Recipe<?> r : level.getRecipeManager()
                .getAllRecipesFor(HandMadeRecipeTypes.TOOL_RECIPE.get())) {
            if (!(r instanceof HandMadeRecipes.Tool htr)) continue;
            if (htr.getTool() != ToolType.STIRRING_STAFF) continue;
            if (!HandMadeRecipePool.isAvailable(ToolType.STIRRING_STAFF, level, r)) continue;
            if (BasinRecipe.match(basin, htr)) {
                return htr;
            }
        }

        try {
            for (Recipe<?> recipe : RecipeFinder.get(MIXING_RECIPE_KEY, level,
                    StirringStaffItem::matchStaticFilters)) {
                if (!BasinRecipe.match(basin, recipe)) continue;

                if (!HandMadeRecipePool.isAvailable(ToolType.STIRRING_STAFF, level, recipe)) continue;

                return recipe;
            }
        } catch (Exception ex) {
            // Create 的配方匹配对畸形配方会抛；这里退化为"没有匹配"，
            // 但留一条 debug 线索，免得"搅拌找不到配方"完全无从查起。
            CreateHandMade.LOGGER.debug(
                    "[HandMade] Stirring-staff recipe match failed, treating as no match", ex);
        }

        return null;
    }

    private static boolean matchStaticFilters(Recipe<?> r) {
        boolean shapelessCrafting = r instanceof CraftingRecipe
                && !(r instanceof ShapedRecipe)
                && AllConfigs.server().recipes.allowShapelessInMixer.get()
                && r.getIngredients().size() > 1
                && !MechanicalPressBlockEntity.canCompress(r)
                && !AllRecipeTypes.shouldIgnoreInAutomation(r);
        boolean mixingRecipe = r.getType() == AllRecipeTypes.MIXING.getType();
        return shapelessCrafting || mixingRecipe;
    }

    // ================= 动画 / 音效屏蔽 =================

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public SoundEvent getEatingSound() {
        return SoundEvents.EMPTY;
    }

    @Override
    public TriState shouldTriggerUseEffects(ItemStack stack, LivingEntity entity) {
        return TriState.TRUE;
    }

    @Override
    public boolean triggerUseEffects(ItemStack stack, LivingEntity entity, int count, RandomSource random) {
        return true;
    }
}