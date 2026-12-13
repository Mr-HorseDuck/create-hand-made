package com.alben.createhandmade.item;

import com.alben.createhandmade.enchantment.BatchCrafting;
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
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.RecipeWrapper;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Mod.EventBusSubscriber
public class PointerItem extends Item {

    public PointerItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 22;
    }

    // ================= 左键攻击 =================

    @SubscribeEvent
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

    @SubscribeEvent
    public static void onPlaceBlock(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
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

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();

        if (!(player.getMainHandItem().getItem() instanceof PointerItem)) return;
        if (player.isShiftKeyDown()) return;

        ItemStack tool = player.getOffhandItem();
        if (tool.isEmpty()) return;

        if (!(level.getBlockEntity(pos) instanceof DepotBlockEntity depot)) return;
        ItemStack held = depot.getHeldItem();
        if (held.isEmpty()) return;

        Recipe<?> found = findRecipe(level, held, tool);
        if (!isApplicationRecipe(found)) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (!level.isClientSide) {
            executeDepotProcess(player, level, pos, tool, held, found, depot);
        }
    }

    // ================= 置物台加工 =================

    public static void executeDepotProcess(Player player, Level level, BlockPos pos,
                                            ItemStack tool, ItemStack held, Recipe<?> recipe,
                                            DepotBlockEntity depot) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return;

        ItemStack particleItem = held.copy();

        // ★ 批量：读指杆上的 Batch Crafting 等级；消耗型手持物再按副手数量封顶
        int maxBatch = batchSizeFor(player.getMainHandItem(), tool, recipe);
        int[] processed = {0};

        handler.handleProcessingOnAllItems(item -> {
            if (processed[0] >= maxBatch) return TransportedResult.doNothing();
            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();

            int toProcess = Math.min(maxBatch - processed[0], stack.getCount());
            if (toProcess <= 0) return TransportedResult.doNothing();

            // ★ 逐份结算：每份独立摇一次产物（不再"摇一次 × N"）；
            //   整堆一份都没摇出来（概率配方全空）就不动料。
            List<ItemStack> allResults = new ArrayList<>();
            int produced = 0;
            for (int i = 0; i < toProcess; i++) {
                boolean any = false;
                for (ItemStack result : RecipeApplier.applyRecipeOn(
                        level, stack.copyWithCount(1), recipe, true)) {
                    if (result.isEmpty()) continue;
                    any = true;
                    allResults.add(result);
                }
                if (any) produced++;
            }
            if (produced == 0) return TransportedResult.doNothing();

            processed[0] += toProcess;

            ItemStack left = stack.copy();
            left.shrink(toProcess);

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (ItemStack result : allResults) {
                TransportedItemStack copy = item.copy();
                copy.stack = result;
                outputs.add(copy);
            }

            if (left.isEmpty()) {
                return TransportedResult.convertTo(outputs);
            }
            TransportedItemStack leftStack = item.copy();
            leftStack.stack = left;
            return TransportedResult.convertToAndLeaveHeld(outputs, leftStack);
        });

        if (processed[0] > 0) {
            // funnel：置物台加工真的成了（配方已应用），工具使用事件在这里发一次。
            // toolStack 是指杆本体；target 是置物台上被加工的那件（消耗前的 copy）。
            ToolUseEvents.post(ToolType.POINTER, level, pos, player.getMainHandItem(),
                    particleItem.copyWithCount(1));

            depot.notifyUpdate();
            depot.sendData();
            consumeTool(player, tool, recipe, processed[0]);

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
                ModNetwork.CHANNEL.send(
                        PacketDistributor.TRACKING_CHUNK.with(() -> serverLevel.getChunkAt(pos)),
                        packet);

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

        ItemStack pointerStack = player.getMainHandItem();
        // ★ 批量：附魔等级决定"一次点击最多处理几份"，上限还要逐个物品按手持物数量封顶
        int maxBatch = Math.max(1, BatchCrafting.getBatchSize(pointerStack));

        ItemStack[] particleItem = {ItemStack.EMPTY};
        int[] processed = {0};

        handler.handleProcessingOnAllItems(item -> {
            if (processed[0] >= maxBatch) return TransportedResult.doNothing();
            ItemStack held = item.stack;
            if (held.isEmpty()) return TransportedResult.doNothing();

            Recipe<?> found = findRecipe(level, held, tool);
            if (!isApplicationRecipe(found)) {
                return TransportedResult.doNothing();
            }

            // 本格最多吃几份：剩余批量 → 堆叠数量 → 消耗型手持物剩余数量
            int cap = maxBatch - processed[0];
            if (!keepsHeldItem(found)) cap = Math.min(cap, tool.getCount());
            int toProcess = Math.min(cap, held.getCount());
            if (toProcess <= 0) return TransportedResult.doNothing();

            // ★ 逐份结算：每份独立摇一次产物；整堆一份都没摇出来就不动料
            List<ItemStack> allResults = new ArrayList<>();
            int produced = 0;
            for (int i = 0; i < toProcess; i++) {
                boolean any = false;
                for (ItemStack result : RecipeApplier.applyRecipeOn(
                        level, held.copyWithCount(1), found, true)) {
                    if (result.isEmpty()) continue;
                    any = true;
                    allResults.add(result);
                }
                if (any) produced++;
            }
            if (produced == 0) return TransportedResult.doNothing();

            processed[0] += toProcess;
            if (particleItem[0].isEmpty()) particleItem[0] = held.copy();

            consumeTool(player, tool, found, toProcess);

            ItemStack left = held.copy();
            left.shrink(toProcess);

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (ItemStack result : allResults) {
                TransportedItemStack copy = item.copy();
                copy.stack = result;
                outputs.add(copy);
            }

            if (left.isEmpty()) {
                return TransportedResult.convertTo(outputs);
            }
            TransportedItemStack leftStack = item.copy();
            leftStack.stack = left;
            return TransportedResult.convertToAndLeaveHeld(outputs, leftStack);
        });

        if (processed[0] > 0) {
            // funnel：传送带加工真的成了（配方已应用、副手工具已消耗），工具使用事件在这里发一次。
            // toolStack 是指杆本体；target 是传送带上被加工的那件（lambda 里消费前已 copy）。
            ToolUseEvents.post(ToolType.POINTER, level, pos, pointerStack, particleItem[0].copyWithCount(1));

            playProcessEffects(level, pos, particleItem[0]);

            if (pointerStack.getItem() instanceof PointerItem) {
                pointerStack.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
            }
        }
        return processed[0] > 0;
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

        for (ProcessingRecipe<RecipeWrapper> r : level.getRecipeManager()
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
            var deploying = AllRecipeTypes.DEPLOYING.find(wrapper, level)
                    .filter(AllRecipeTypes.CAN_BE_AUTOMATED)
                    .map(r -> (ItemApplicationRecipe) r);
            if (deploying.isPresent()) {
                result = deploying.get();
            } else {
                var itemApp = AllRecipeTypes.ITEM_APPLICATION.find(wrapper, level)
                        .filter(AllRecipeTypes.CAN_BE_AUTOMATED)
                        .map(r -> (ItemApplicationRecipe) r);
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

    private static void consumeTool(Player player, ItemStack tool, Recipe<?> recipe, int times) {
        if (keepsHeldItem(recipe)) return;
        for (int i = 0; i < times && !tool.isEmpty(); i++) {
            if (tool.getMaxDamage() > 0) {
                tool.hurtAndBreak(1, player, e -> e.broadcastBreakEvent(EquipmentSlot.OFFHAND));
            } else {
                tool.shrink(1);
            }
        }
    }

    /** 手持物是不是"应用一次但不消耗"（模具 / 催化剂之类）。 */
    private static boolean keepsHeldItem(Recipe<?> recipe) {
        if (recipe instanceof ItemApplicationRecipe iar) return iar.shouldKeepHeldItem();
        if (recipe instanceof HandMadeRecipes.Application har) return har.shouldKeepHeldItem();
        return false;
    }

    /**
     * 本次点击最多能处理几份：附魔等级 → 受消耗型手持物数量封顶。
     *
     * <p>保留型手持物（{@code shouldKeepHeldItem()}）不看数量，一份模具能连压整批；
     * 消耗型必须"手上有几份就只能用几份"，否则一次点击会凭空多耗原料。</p>
     */
    private static int batchSizeFor(ItemStack pointer, ItemStack tool, Recipe<?> recipe) {
        int batch = BatchCrafting.getBatchSize(pointer);
        if (batch < 1) batch = 1;
        if (keepsHeldItem(recipe)) return batch;
        return Math.min(batch, Math.max(1, tool.getCount()));
    }

    private static void playProcessEffects(Level level, BlockPos pos, ItemStack particleItem) {
        level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0f, 1.0f);

        if (particleItem.isEmpty()) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        PressParticlesPacket packet = new PressParticlesPacket(
                pos, particleItem, ParticleStyle.DEPLOY);
        double rangeSq = 64.0 * 64.0;

        for (ServerPlayer p : serverLevel.players()) {
            if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= rangeSq) {
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), packet);
            }
        }
    }
}