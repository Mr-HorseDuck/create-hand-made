package com.alben.createhandmade.item;

import com.alben.createhandmade.registry.ModRegistries;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.network.ModNetwork;
import com.alben.createhandmade.network.HighlightBlockPacket;
import com.alben.createhandmade.network.PressParticlesPacket;
import com.alben.createhandmade.network.PressParticlesPacket.ParticleStyle;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.alben.createhandmade.recipe.ToolType;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.deployer.DeployerApplicationRecipe;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.recipe.RecipeApplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
// PORT NOTE: Forge 事件总线 / 能力 / PacketDistributor 换成 Fabric API + Porting Lib。
import io.github.fabricators_of_create.porting_lib.entity.events.player.AttackEntityEvent;
import io.github.fabricators_of_create.porting_lib.event.common.BlockEvents;
import io.github.fabricators_of_create.porting_lib.transfer.item.ItemStackHandler;
import io.github.fabricators_of_create.porting_lib.transfer.item.RecipeWrapper;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.InteractionHand;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// PORT NOTE: Forge 的 @Mod.EventBusSubscriber 自动注册改为显式 register()，
// 由主入口调用（本类 static 块也兜底调用一次，幂等）。
public class PointerItem extends Item {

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

    public PointerItem(Properties properties) {
        super(properties);
    }

    // PORT NOTE: Forge 的 IForgeItem#getEnchantmentValue(ItemStack) 在 Fabric/原版无对应重载，
    // 退回 vanilla 的 Item#getEnchantmentValue()（无参）。这里返回常量，丢掉 stack 参数无行为差异。
    @Override
    public int getEnchantmentValue() {
        return 22;
    }

    // ================= 事件注册（替代 Forge 的 @Mod.EventBusSubscriber） =================

    private static boolean REGISTERED;

    /** PORT NOTE: 幂等注册，主入口调用一次即可。 */
    public static void register() {
        if (REGISTERED) return;
        REGISTERED = true;

        AttackEntityEvent.ATTACK_ENTITY.register(PointerItem::onAttackEntity);
        BlockEvents.AFTER_PLACE.register(PointerItem::onPlaceBlock);
        UseBlockCallback.EVENT.register(PointerItem::onRightClickBlock);
    }

    static {
        register();
    }

    // ================= 左键攻击 =================

    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;

        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.getItem() instanceof PointerItem) {
            mainHand.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
            return;
        }
        ItemStack offHand = player.getOffhandItem();
        if (offHand.getItem() instanceof PointerItem) {
            offHand.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.OFFHAND));
        }
    }

    // ================= 右键放置方块 =================

    /**
     * PORT NOTE: Forge 的 {@code BlockEvent.EntityPlaceEvent} → Porting Lib 的
     * {@link BlockEvents#AFTER_PLACE}（回调参数是 {@link BlockPlaceContext}，其 {@code getPlayer()}
     * 对应 Forge 事件的 {@code getEntity()}；非玩家放置时为 null，正好对位原实现的 instanceof 判断）。
     */
    public static void onPlaceBlock(BlockPlaceContext context) {
        Player player = context.getPlayer();
        if (player == null) return;
        if (player.level().isClientSide) return;

        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.getItem() instanceof PointerItem) {
            mainHand.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
            return;
        }
        ItemStack offHand = player.getOffhandItem();
        if (offHand.getItem() instanceof PointerItem) {
            offHand.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.OFFHAND));
        }
    }

    // ================= 置物台拦截 =================

    /**
     * PORT NOTE: Forge 的 {@code PlayerInteractEvent.RightClickBlock} + {@code setCanceled(true)}
     * + {@code setCancellationResult(SUCCESS)} → Fabric {@link UseBlockCallback}。
     * 返回值非 PASS 即短路整个 useItemOn，与 Forge「取消方块交互并给 SUCCESS」等价；
     * 这里拦截的是置物台加工（不让置物台自己响应右键），加工逻辑仍只在服务端执行。
     * 原事件主/副手都会触发，这里只在主手处理。
     */
    public static InteractionResult onRightClickBlock(Player player, Level level, InteractionHand hand,
                                                      BlockHitResult hitResult) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;

        BlockPos pos = hitResult.getBlockPos();

        if (!(player.getMainHandItem().getItem() instanceof PointerItem)) return InteractionResult.PASS;
        if (player.isShiftKeyDown()) return InteractionResult.PASS;

        ItemStack tool = player.getOffhandItem();
        if (tool.isEmpty()) return InteractionResult.PASS;

        if (!(level.getBlockEntity(pos) instanceof DepotBlockEntity depot)) return InteractionResult.PASS;
        ItemStack held = depot.getHeldItem();
        if (held.isEmpty()) return InteractionResult.PASS;

        Recipe<?> found = findRecipe(level, held, tool);
        if (!isApplicationRecipe(found)) return InteractionResult.PASS;

        if (!level.isClientSide) {
            executeDepotProcess(player, level, pos, tool, held, found, depot);
        }
        return InteractionResult.SUCCESS;
    }

    // ================= 置物台加工 =================

    public static void executeDepotProcess(Player player, Level level, BlockPos pos,
                                            ItemStack tool, ItemStack held, Recipe<?> recipe,
                                            DepotBlockEntity depot) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return;

        ItemStack particleItem = held.copy();
        boolean[] success = {false};

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) return TransportedResult.doNothing();
            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();

            List<ItemStack> results = RecipeApplier.applyRecipeOn(
                    level, stack.copyWithCount(1), recipe, true);

            success[0] = true;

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
        });

        if (success[0]) {
            // funnel：置物台加工真的成了（配方已应用），工具使用事件在这里发一次。
            // toolStack 是指杆本体；target 是置物台上被加工的那件（消耗前的 copy）。
            ToolUseEvents.post(ToolType.POINTER, level, pos, player.getMainHandItem(),
                    particleItem.copyWithCount(1));

            depot.notifyUpdate();
            depot.sendData();
            consumeTool(player, tool, recipe);

            ItemStack pointer = player.getMainHandItem();
            if (pointer.getItem() instanceof PointerItem) {
                pointer.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
            }

            playProcessEffects(level, pos, particleItem);
        }
    }

    // ================= useOn =================

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        if (player == null) return InteractionResult.PASS;

        if (player.isShiftKeyDown()) {
            if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                HighlightBlockPacket packet = new HighlightBlockPacket(pos);
                // PORT NOTE: PacketDistributor.TRACKING_CHUNK → SimpleNetworking.sendToClientsTracking
                ModNetwork.CHANNEL.sendToClientsTracking(packet, serverLevel, pos);

                level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP,
                        SoundSource.PLAYERS, 1.0F, 1.0F);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (!level.isClientSide) {
            ItemStack tool = player.getOffhandItem();
            if (tool.isEmpty()) return InteractionResult.PASS;

            if (tryProcessBelt(player, level, pos, tool)) return InteractionResult.SUCCESS;
        }

        return InteractionResult.PASS;
    }

    // ================= 传送带加工 =================

    private static boolean tryProcessBelt(Player player, Level level, BlockPos pos, ItemStack tool) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return false;

        ItemStack[] particleItem = {ItemStack.EMPTY};
        boolean[] success = {false};

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) return TransportedResult.doNothing();
            ItemStack held = item.stack;
            if (held.isEmpty()) return TransportedResult.doNothing();

            Recipe<?> found = findRecipe(level, held, tool);
            if (!isApplicationRecipe(found)) {
                return TransportedResult.doNothing();
            }

            List<ItemStack> results = RecipeApplier.applyRecipeOn(
                    level, held.copyWithCount(1), found, true);

            success[0] = true;
            particleItem[0] = held.copy();

            consumeTool(player, tool, found);

            ItemStack left = held.copy();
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
        });

        if (success[0]) {
            // funnel：传送带加工真的成了（配方已应用、副手工具已消耗），工具使用事件在这里发一次。
            // toolStack 是指杆本体；target 是传送带上被加工的那件（lambda 里消费前已 copy）。
            ItemStack pointer = player.getMainHandItem();
            ToolUseEvents.post(ToolType.POINTER, level, pos, pointer, particleItem[0].copyWithCount(1));

            playProcessEffects(level, pos, particleItem[0]);

            if (pointer.getItem() instanceof PointerItem) {
                pointer.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
            }
        }
        return success[0];
    }

    // ================= 三层配方查询 =================

    /**
     * 三层查询：L3 独立 type → L1 序列组装 → L1 DEPLOYING / ITEM_APPLICATION。
     *
     * 返回类型是 Recipe<?>，因为 HandMadeRecipes.Application 不是
     * ItemApplicationRecipe 的子类。
     */
    @Nullable
    public static Recipe<?> findRecipe(Level level, ItemStack target, ItemStack tool) {
        if (target.isEmpty()) return null;

        // ---- 手搓序列组装（create_hand_made:hand_sequenced_assembly） ----
        // ★ 只有本模组工具会查这个桶，Create 机器永远读不到（见 HandMadeSequencedAssemblyRecipe）。
        Optional<HandMadeRecipes.Application> handSequenced =
                HandMadeSequencedAssemblyRecipe.getStepRecipe(level, target, HandMadeRecipes.Application.class);
        if (handSequenced.isPresent() && handSequenced.get().getTool() == ToolType.POINTER) {
            return handSequenced.get();
        }
        // ---- L3 独占配方作为序列组装的一步（type = tool_recipe，机器读不到） ----
        Optional<HandMadeRecipes.Application> sequencedExclusive = SequencedAssemblyRecipe.getRecipe(
                level, target, HandMadeAssembly.toolRecipeType(), HandMadeRecipes.Application.class);
        if (sequencedExclusive.isPresent() && sequencedExclusive.get().getTool() == ToolType.POINTER) {
            return sequencedExclusive.get();
        }

        // ---- 段 1：L3 独立 type ----
        // ★ 懒创建：只有真的遇到 tool=pointer 的 L3 配方才需要 ItemStackHandler/RecipeWrapper。
        //   多数整合包没有 L3 配方，先建就是白分配（第三方行为每个冷却窗口都会走到这里）。
        RecipeWrapper l3Wrapper = null;

        // PORT NOTE: create-fabric 的 Application/Deploying 系配方是 ProcessingRecipe<Container>，
        // 与 RecipeType<ProcessingRecipe<RecipeWrapper>> 泛型不兼容，故按 Recipe<?> 遍历再 instanceof。
        for (Recipe<?> r : level.getRecipeManager()
                .getAllRecipesFor(HandMadeRecipeTypes.TOOL_RECIPE.get())) {
            if (!(r instanceof HandMadeRecipes.Application har)) continue;
            if (har.getTool() != ToolType.POINTER) continue;
            if (!HandMadeRecipePool.isAvailable(ToolType.POINTER, level, r)) continue;
            if (l3Wrapper == null) l3Wrapper = wrapApplication(target, tool);
            if (!har.matches(l3Wrapper, level)) continue;
            return har;
        }

        // ---- 段 2 + 3：L1 ----
        ItemStackHandler tempInv = new ItemStackHandler(2);
        tempInv.setStackInSlot(0, target);
        tempInv.setStackInSlot(1, tool);
        RecipeWrapper wrapper = new RecipeWrapper(tempInv);

        Recipe<?> result = null;

        Optional<DeployerApplicationRecipe> sequenced =
                SequencedAssemblyRecipe.getRecipe(level, wrapper,
                        AllRecipeTypes.DEPLOYING.getType(), DeployerApplicationRecipe.class);
        if (sequenced.isPresent()) {
            result = sequenced.get();
        } else {
            // PORT NOTE: 显式给 find 的泛型参数（C=Container, T=DeployerApplicationRecipe）
            Optional<ItemApplicationRecipe> deploying = AllRecipeTypes.DEPLOYING
                    .<Container, DeployerApplicationRecipe>find(wrapper, level)
                    .filter(AllRecipeTypes.CAN_BE_AUTOMATED)
                    .map(r -> (ItemApplicationRecipe) r);
            if (deploying.isPresent()) {
                result = deploying.get();
            } else {
                Optional<ItemApplicationRecipe> itemApp = AllRecipeTypes.ITEM_APPLICATION
                        .<Container, ItemApplicationRecipe>find(wrapper, level)
                        .filter(AllRecipeTypes.CAN_BE_AUTOMATED);
                if (itemApp.isPresent()) result = itemApp.get();
            }
        }

        if (result == null) return null;

        if (!HandMadeRecipePool.isAvailable(ToolType.POINTER, level, result)) return null;
        return result;
    }

    // ================= 辅助 =================

    /** 两格输入（被加工物 + 手持工具）的配方 wrapper；L3 查询按需创建用。 */
    private static RecipeWrapper wrapApplication(ItemStack target, ItemStack tool) {
        ItemStackHandler handler = new ItemStackHandler(2);
        handler.setStackInSlot(0, target.copyWithCount(1));
        handler.setStackInSlot(1, tool.copyWithCount(1));
        return new RecipeWrapper(handler);
    }

    /** 判断是否是应用家族的配方——同时接受 Create 的 ItemApplicationRecipe 和本模组的 L3 类。 */
    public static boolean isApplicationRecipe(@Nullable Recipe<?> recipe) {
        return recipe instanceof ItemApplicationRecipe
                || recipe instanceof HandMadeRecipes.Application;
    }

    private static void consumeTool(Player player, ItemStack tool, Recipe<?> recipe) {
        boolean keep = false;
        if (recipe instanceof ItemApplicationRecipe iar) {
            keep = iar.shouldKeepHeldItem();
        } else if (recipe instanceof HandMadeRecipes.Application har) {
            keep = har.shouldKeepHeldItem();
        }
        if (keep) return;

        if (tool.getMaxDamage() > 0) {
            tool.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.OFFHAND));
        } else {
            tool.shrink(1);
        }
    }

    private static void playProcessEffects(Level level, BlockPos pos, ItemStack particleItem) {
        level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0f, 1.0f);

        if (particleItem.isEmpty()) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        PressParticlesPacket packet = new PressParticlesPacket(
                pos, particleItem, ParticleStyle.DEPLOY);
        // PORT NOTE: 手工遍历 64 格内玩家 → SimpleNetworking.sendToClientsAround（同样的半径语义）
        ModNetwork.CHANNEL.sendToClientsAround(packet, serverLevel,
                Vec3.atCenterOf(pos), 64.0);
    }
}