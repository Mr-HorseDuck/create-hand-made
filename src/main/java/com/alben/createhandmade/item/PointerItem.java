package com.alben.createhandmade.item;

import com.alben.createhandmade.network.HighlightBlockPacket;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.network.PressParticlesPacket;
import com.alben.createhandmade.network.PressParticlesPacket.ParticleStyle;
import com.alben.createhandmade.recipe.HandMadeApplicationRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.deployer.DeployerApplicationRecipe;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.recipe.RecipeApplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.BlockItem;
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
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@EventBusSubscriber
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
            mainHand.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            return;
        }
        ItemStack offHand = player.getOffhandItem();
        if (offHand.getItem() instanceof PointerItem) {
            offHand.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
        }
    }

    // ================= 右键放置方块 =================

    @SubscribeEvent
    public static void onPlaceBlock(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide) return;

        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.getItem() instanceof PointerItem) {
            mainHand.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            return;
        }
        ItemStack offHand = player.getOffhandItem();
        if (offHand.getItem() instanceof PointerItem) {
            offHand.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
        }
    }

    // ★ 已删除 onBreakBlock —— 挖掘耐久由 TOOL 组件自动处理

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

        RecipeHolder<?> recipe = findRecipe(level, held, tool);
        if (recipe == null) return;
        // ★ 配方的「手持物品」必须就是副手这件 —— 否则会拿副手里随便什么东西去消耗。
        if (!acceptsHeldItem(recipe, tool)) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (!level.isClientSide) {
            executeDepotProcess(player, level, pos, tool, held, recipe, depot);
        }
    }

    // ================= 置物台加工 =================

    public static void executeDepotProcess(Player player, Level level, BlockPos pos,
                                            ItemStack tool, ItemStack held, RecipeHolder<?> recipe,
                                            DepotBlockEntity depot) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return;

        ItemStack particleItem = held.copy();
        boolean[] success = {false};

        // ★ 批量加工附魔：读**主手的指杆**（tool 参数是副手那个被施加的物品，不是指杆本身）。
        int batch = BatchCrafting.batchSize(level, player.getMainHandItem());

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) return TransportedResult.doNothing();
            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();

            // 份数受三方共同限制：附魔等级、置物台那一摞的数量、副手物品还能用几次。
            int times = Math.min(batch, Math.min(stack.getCount(), availableUses(tool, recipe)));
            if (times <= 0) return TransportedResult.doNothing();

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                List<ItemStack> results = RecipeApplier.applyRecipeOn(
                        level, stack.copyWithCount(1), recipe.value(), true);
                // 每一份都要单独消耗一次副手物品（交给 consumeTool 决定是扣耐久还是扣数量）
                consumeTool(player, tool, recipe);
                for (ItemStack result : results) {
                    if (result.isEmpty()) continue;
                    TransportedItemStack copy = item.copy();
                    copy.stack = result;
                    outputs.add(copy);
                }
            }

            success[0] = true;

            ItemStack left = stack.copy();
            left.setCount(stack.getCount() - times);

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
        });

        if (success[0]) {
            depot.notifyUpdate();
            depot.sendData();

            ItemStack pointer = player.getMainHandItem();
            if (pointer.getItem() instanceof PointerItem) {
                pointer.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }

            playProcessEffects(level, pos, particleItem);
            com.alben.createhandmade.api.ToolUseEvents.post(HandMadeTool.POINTER, level, pos,
                    pointer.getItem() instanceof PointerItem ? pointer : ItemStack.EMPTY, particleItem);
        }
    }

    /** 副手物品还能支撑几次施加：不消耗的配方为无限，工具按剩余耐久，普通物品按数量。 */
    private static int availableUses(ItemStack tool, RecipeHolder<?> recipe) {
        if (recipe.value() instanceof HandMadeApplicationRecipe handmade && handmade.shouldKeepHeldItem()) {
            return Integer.MAX_VALUE;
        }
        if (recipe.value() instanceof ItemApplicationRecipe ia && ia.shouldKeepHeldItem()) {
            return Integer.MAX_VALUE;
        }
        if (tool.getMaxDamage() > 0) {
            return Math.max(0, tool.getMaxDamage() - tool.getDamageValue());
        }
        return tool.getCount();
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
                PacketDistributor.sendToPlayersTrackingChunk(
                        serverLevel,
                        new ChunkPos(pos),
                        new HighlightBlockPacket(pos)
                );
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

        // ★ 副手的「方块物品」不允许被原版拿去放置。
        //   以前这里返回 PASS，原版就接着用副手那块方块去 useOn ——
        //   于是"涂蜡 / 施加"这类操作会顺带把副手那块方块放出来。
        //   只拦 BlockItem，箱子、按钮这些正常的方块交互不受影响。
        if (!player.isShiftKeyDown() && player.getOffhandItem().getItem() instanceof BlockItem) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return InteractionResult.PASS;
    }

    // ================= 传送带加工 =================

    public static boolean tryProcessBelt(Player player, Level level, BlockPos pos, ItemStack tool) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return false;

        ItemStack[] particleItem = {ItemStack.EMPTY};
        boolean[] success = {false};

        // ★ 批量加工附魔：读主手的指杆（tool 参数是副手那个被施加的物品）。
        int batch = BatchCrafting.batchSize(level, player.getMainHandItem());

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) return TransportedResult.doNothing();
            ItemStack held = item.stack;
            if (held.isEmpty()) return TransportedResult.doNothing();

            RecipeHolder<?> recipe = findRecipe(level, held, tool);
            if (recipe == null) return TransportedResult.doNothing();
            // ★ 同置物台：副手物品不是配方要求的那件时，直接跳过（不消耗、不产出）。
            if (!acceptsHeldItem(recipe, tool)) return TransportedResult.doNothing();

            // 份数受三方共同限制：附魔等级、传送带上那一摞的数量、副手物品还能用几次。
            int times = Math.min(batch, Math.min(held.getCount(), availableUses(tool, recipe)));
            if (times <= 0) return TransportedResult.doNothing();

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                List<ItemStack> results = RecipeApplier.applyRecipeOn(
                        level, held.copyWithCount(1), recipe.value(), true);
                consumeTool(player, tool, recipe);
                for (ItemStack result : results) {
                    if (result.isEmpty()) continue;
                    TransportedItemStack copy = item.copy();
                    copy.stack = result;
                    outputs.add(copy);
                }
            }

            success[0] = true;
            particleItem[0] = held.copy();

            ItemStack left = held.copy();
            left.setCount(held.getCount() - times);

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
        });

        if (success[0]) {
            com.alben.createhandmade.api.ToolUseEvents.post(HandMadeTool.POINTER, level, pos,
                    player.getMainHandItem(), particleItem[0]);
        }
        return success[0];
    }
    /**
     * 查一条指杆能执行的应用配方。
     *
     * <p>★ <b>有意不支持砂纸抛光</b>（{@code create:sandpaper_polishing}）：那类配方只有<b>一个</b>输入
     * （被抛光物），"砂纸"是 {@code SandPaperItem} 的硬编码判据、并不写在配方里；而下面的候选集
     * 建立在"两槽（目标 + 手持）"的应用配方模型上（{@link RecipeWrapper}），结构对不上。
     * 玩家仍可直接一手砂纸一手物品右键打磨，机械手那条路径照旧。</p>
     */
    public static RecipeHolder<?> findRecipe(Level level, ItemStack target, ItemStack tool) {
        // ★ 手搓序列组装先用目标物品直接查，命中就不必分配两槽容器 / wrapper。
        //   普通序列组装与应用配方仍需要「目标 + 手持」两槽 wrapper，后面按需创建。
        // Hand-only sequenced assembly (create_hand_made:hand_sequenced_assembly).
        Optional<RecipeHolder<HandMadeApplicationRecipe>> handSequenced =
                HandMadeSequencedAssemblyRecipe.getStepRecipe(level, target,
                        HandMadeApplicationRecipe.class);
        if (handSequenced.isPresent()
                && handSequenced.get().value().getTool() == HandMadeTool.POINTER) {
            return handSequenced.get();
        }

        ItemStackHandler tempInv = new ItemStackHandler(2);
        tempInv.setStackInSlot(0, target);
        tempInv.setStackInSlot(1, tool);
        RecipeWrapper wrapper = new RecipeWrapper(tempInv);

        // ★ 序列组装不走配方池：它需要按「输入 + 中间物品」的组装进度解析，
        //   不是一条普通的 DEPLOYING 配方，保持原样。
        Optional<RecipeHolder<DeployerApplicationRecipe>> sequenced =
                SequencedAssemblyRecipe.getRecipe(level, wrapper,
                        AllRecipeTypes.DEPLOYING.getType(), DeployerApplicationRecipe.class);
        if (sequenced.isPresent()) return sequenced.get();

        // L3 exclusive step: type = create_hand_made:tool_recipe, pointer only.
        Optional<RecipeHolder<HandMadeApplicationRecipe>> sequencedExclusive = SequencedAssemblyRecipe.getRecipe(
                level, wrapper, HandMadeAssembly.toolRecipeType(), HandMadeApplicationRecipe.class);
        if (sequencedExclusive.isPresent()
                && sequencedExclusive.get().value().getTool() == HandMadeTool.POINTER) {
            return sequencedExclusive.get();
        }

        // 候选集改由统一配方池提供。
        //
        // ★ 这里**不使用 mergeInGlobalOrder**：POINTER 的两个类别语义互斥，
        //   优先级是固定的「先 DEPLOYING、后 ITEM_APPLICATION」，
        //   而不是管理器混合顺序。配方池返回的列表已经保证
        //   「所有 DEPLOYING 在前、所有 ITEM_APPLICATION 在后，且每个类别内部按管理器顺序」，
        //   所以顺序遍历取第一个匹配即可，与原逻辑一致。
        //
        //   匹配与 automation 过滤留在本类。ItemApplicationRecipe 继承自
        //   ProcessingRecipe<RecipeWrapper, ...>，其 matches 参数正是 RecipeWrapper，无需转换。
        for (RecipeHolder<?> holder : HandMadeRecipePool.getBaseRecipes(HandMadeTool.POINTER, level)) {
            // L3 独占配方（应用家族）：只认归属指杆的那些。
            // 它与 Create 的 ItemApplicationRecipe 一样是 2 槽语义（槽 0 目标、槽 1 手持），
            // 但配方类不同，所以要单独判一次。
            if (holder.value() instanceof HandMadeApplicationRecipe exclusive) {
                if (exclusive.getTool() != HandMadeTool.POINTER) continue;
                if (!exclusive.matches(wrapper, level)) continue;
                if (!AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)) continue;
                return holder;
            }

            if (!(holder.value() instanceof ItemApplicationRecipe itemApplication)) continue;
            if (!itemApplication.matches(wrapper, level)) continue;
            // ★ automation 过滤保留在调用方：配方池与 JEI 都不过滤这些"仅手动"配方。
            if (!AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)) continue;
            return holder;
        }

        return null;
    }

    // ================= 辅助 =================

    /** 判断是否是应用家族的配方——同时接受 Create 的 ItemApplicationRecipe 和本模组的 L3 类。 */
    public static boolean isApplicationRecipe(@Nullable RecipeHolder<?> recipe) {
        if (recipe == null) return false;
        return recipe.value() instanceof ItemApplicationRecipe
                || recipe.value() instanceof HandMadeApplicationRecipe;
    }

    /**
     * 配方要求的「手持物品」是否就是副手这件。
     *
     * <p>没有工具字段的配方（别的模组 / KubeJS 生成的 Item Application）一律放行，保持旧行为。</p>
     */
    public static boolean acceptsHeldItem(RecipeHolder<?> recipe, ItemStack held) {
        try {
            // Create 的应用配方（含部署器、序列组装步骤）
            if (recipe.value() instanceof ItemApplicationRecipe ia) {
                return ia.getRequiredHeldItem().test(held);
            }
            // ★ 本模组 L3 的「应用家族」**不是** ItemApplicationRecipe 的子类
            //   （它继承 StandardProcessingRecipe），所以必须单独判：
            //   ingredients[0] = 被加工的物品，ingredients[1] = 手持物品。
            if (recipe.value() instanceof HandMadeApplicationRecipe ha) {
                List<Ingredient> ingredients = ha.getIngredients();
                if (ingredients.size() < 2) {
                    return true;   // 没写手持物品的配方：不拦，保持旧行为
                }
                return ingredients.get(1).test(held);
            }
        } catch (RuntimeException ignored) {
            // getRequiredHeldItem() 在没有工具时会抛异常 —— 那种配方不拦
        }
        return true;
    }
    /**
     * 消耗一次副手物品。
     *
     * <p>★ 容器残留要还：水桶 / 熔岩桶这类物品在动力机械手那边是靠合成残留机制返还的，
     * 指杆这条路径原来只 {@code shrink(1)}，桶就凭空消失了。这里对齐 {@code SawBlockEntity}
     * 与手锯的做法：<b>先把残留取出来再扣</b>（扣完再取会依赖"空栈还记得原物品"这种实现细节）。</p>
     */
    public static void consumeTool(Player player, ItemStack tool, RecipeHolder<?> recipe) {
        // L3 独占配方（应用家族）与 Create 的 ItemApplicationRecipe 都可能有"手持物品不消耗"
        if (recipe.value() instanceof HandMadeApplicationRecipe handmade && handmade.shouldKeepHeldItem()) {
            return;
        }
        if (recipe.value() instanceof ItemApplicationRecipe ia && ia.shouldKeepHeldItem()) {
            return;
        }
        if (tool.getMaxDamage() > 0) {
            tool.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
            return;
        }
        ItemStack remainder = tool.getCraftingRemainingItem();
        tool.shrink(1);
        if (!remainder.isEmpty()) {
            if (!player.getInventory().add(remainder.copy())) {
                player.drop(remainder.copy(), false);
            }
        }
    }

    public static void playProcessEffects(Level level, BlockPos pos, ItemStack particleItem) {
        level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0f, 1.0f);

        if (particleItem.isEmpty()) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        PressParticlesPacket packet = new PressParticlesPacket(
                pos, particleItem, ParticleStyle.DEPLOY);
        double rangeSq = 64.0 * 64.0;

        for (ServerPlayer p : serverLevel.players()) {
            if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= rangeSq) {
                PacketDistributor.sendToPlayer(p, packet);
            }
        }
    }
}
