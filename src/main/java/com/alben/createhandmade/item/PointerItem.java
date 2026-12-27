package com.alben.createhandmade.item;

import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.network.HighlightBlockPacket;
import com.alben.createhandmade.network.PressParticlesPacket;
import com.alben.createhandmade.network.PressParticlesPacket.ParticleStyle;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.recipe.HandMadeApplicationRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.zurrtum.create.AllRecipeTypes;
import com.zurrtum.create.api.behaviour.BlockEntityBehaviour;
import com.zurrtum.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.zurrtum.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.zurrtum.create.content.kinetics.belt.transport.TransportedItemStack;
import com.zurrtum.create.content.kinetics.deployer.ItemApplicationInput;
import com.zurrtum.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.zurrtum.create.content.logistics.depot.DepotBlockEntity;
import com.zurrtum.create.foundation.recipe.CreateRollableRecipe;
import com.zurrtum.create.foundation.recipe.RecipeApplier;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.UseRemainder;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class PointerItem extends Item {

    public PointerItem(Properties properties) {
        super(properties);
    }

    // ================= 置物台拦截 =================
    //
    // 原 NeoForge 版在 PlayerInteractEvent.RightClickBlock(HIGHEST) 里取消事件。
    // Fabric 用 UseBlockCallback：命中时返回 SUCCESS 抑制置物台自身的 use，
    // 服务端在回调内直接执行加工。

    public static InteractionResult interceptRightClick(Player player, Level level, InteractionHand hand,
                                                        BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!(player.getMainHandItem().getItem() instanceof PointerItem)) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }

        ItemStack tool = player.getOffhandItem();
        if (tool.isEmpty()) {
            return InteractionResult.PASS;
        }

        BlockPos pos = hit.getBlockPos();
        if (!(level.getBlockEntity(pos) instanceof DepotBlockEntity depot)) {
            return InteractionResult.PASS;
        }
        TransportedItemStack held = depot.getHeldItem();
        if (held == null || held.stack.isEmpty()) {
            return InteractionResult.PASS;
        }

        if (level.isClientSide()) {
            // 26.1 客户端拿不到配方表，这里只负责抑制方块交互；真正的判定在服务端。
            return InteractionResult.SUCCESS;
        }

        RecipeHolder<?> recipe = findRecipe(level, held.stack, tool);
        if (recipe == null) {
            return InteractionResult.PASS;
        }
        // ★ 配方的「手持物品」必须就是副手这件 —— 否则会拿副手里随便什么东西去消耗。
        if (!acceptsHeldItem(recipe, tool)) {
            return InteractionResult.PASS;
        }

        executeDepotProcess(player, level, pos, tool, held.stack, recipe, depot);
        return InteractionResult.SUCCESS_SERVER;
    }

    // ================= 置物台加工 =================

    public static void executeDepotProcess(Player player, Level level, BlockPos pos,
                                           ItemStack tool, ItemStack held, RecipeHolder<?> recipe,
                                           DepotBlockEntity depot) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) {
            return;
        }

        ItemStack particleItem = held.copy();
        boolean[] success = {false};

        // ★ 批量加工附魔：读**主手的指杆**（tool 参数是副手那个被施加的物品，不是指杆本身）。
        int batch = BatchCrafting.batchSize(level, player.getMainHandItem());

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) {
                return TransportedResult.doNothing();
            }
            ItemStack stack = item.stack;
            if (stack.isEmpty()) {
                return TransportedResult.doNothing();
            }

            // 份数受三方共同限制：附魔等级、置物台那一摞的数量、副手物品还能用几次。
            int times = Math.min(batch, Math.min(stack.getCount(), availableUses(tool, recipe)));
            if (times <= 0) {
                return TransportedResult.doNothing();
            }

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                List<ItemStack> results = applyRecipe(level, stack, tool, recipe);
                // 每一份都要单独消耗一次副手物品（交给 consumeTool 决定是扣耐久还是扣数量）
                consumeTool(player, tool, recipe);
                for (ItemStack result : results) {
                    if (result.isEmpty()) {
                        continue;
                    }
                    TransportedItemStack copy = item.copy();
                    copy.stack = result;
                    outputs.add(copy);
                }
            }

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

        if (success[0]) {
            depot.notifyUpdate();
            depot.sendData();

            ItemStack pointer = player.getMainHandItem();
            if (pointer.getItem() instanceof PointerItem) {
                pointer.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }

            playProcessEffects(level, pos, particleItem);
            ToolUseEvents.post(HandMadeTool.POINTER, level, pos,
                    pointer.getItem() instanceof PointerItem ? pointer : ItemStack.EMPTY, particleItem);
        }
    }

    // ================= useOn =================

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        if (player == null) {
            return InteractionResult.PASS;
        }

        if (player.isShiftKeyDown()) {
            if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
                HighlightBlockPacket packet = new HighlightBlockPacket(pos);
                for (ServerPlayer p : serverLevel.getChunkSource().chunkMap
                        .getPlayers(ChunkPos.containing(pos), false)) {
                    ServerPlayNetworking.send(p, packet);
                }
                level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP,
                        SoundSource.PLAYERS, 1.0F, 1.0F);
                return InteractionResult.SUCCESS_SERVER;
            }
            return InteractionResult.SUCCESS;
        }

        if (!level.isClientSide()) {
            ItemStack tool = player.getOffhandItem();
            if (tool.isEmpty()) {
                return InteractionResult.PASS;
            }

            if (tryProcessBelt(player, level, pos, tool)) {
                return InteractionResult.SUCCESS_SERVER;
            }
        }

        // ★ 副手的「方块物品」不允许被原版拿去放置。
        //   以前这里返回 PASS，原版就接着用副手那块方块去 useOn ——
        //   于是"涂蜡 / 施加"这类操作会顺带把副手那块方块放出来。
        //   只拦 BlockItem，箱子、按钮这些正常的方块交互不受影响。
        if (!player.isShiftKeyDown() && player.getOffhandItem().getItem() instanceof BlockItem) {
            return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS_SERVER;
        }

        return InteractionResult.PASS;
    }

    // ================= 传送带加工 =================

    private static boolean tryProcessBelt(Player player, Level level, BlockPos pos, ItemStack tool) {
        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) {
            return false;
        }

        ItemStack[] particleItem = {ItemStack.EMPTY};
        boolean[] success = {false};

        // ★ 批量加工附魔：读主手的指杆（tool 参数是副手那个被施加的物品）。
        int batch = BatchCrafting.batchSize(level, player.getMainHandItem());

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) {
                return TransportedResult.doNothing();
            }
            ItemStack held = item.stack;
            if (held.isEmpty()) {
                return TransportedResult.doNothing();
            }

            RecipeHolder<?> recipe = findRecipe(level, held, tool);
            if (recipe == null) {
                return TransportedResult.doNothing();
            }

            // ★ 同置物台：副手物品不是配方要求的那件时，直接跳过（不消耗、不产出）。
            if (!acceptsHeldItem(recipe, tool)) {
                return TransportedResult.doNothing();
            }

            // 份数受三方共同限制：附魔等级、传送带上那一摞的数量、副手物品还能用几次。
            int times = Math.min(batch, Math.min(held.getCount(), availableUses(tool, recipe)));
            if (times <= 0) {
                return TransportedResult.doNothing();
            }

            List<TransportedItemStack> outputs = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                List<ItemStack> results = applyRecipe(level, held, tool, recipe);
                consumeTool(player, tool, recipe);
                for (ItemStack result : results) {
                    if (result.isEmpty()) {
                        continue;
                    }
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

        if (success[0]) {
            ToolUseEvents.post(HandMadeTool.POINTER, level, pos,
                    player.getMainHandItem(), particleItem[0]);
        }
        return success[0];
    }

    // ================= 配方查找 =================

    @Nullable
    public static RecipeHolder<?> findRecipe(Level level, ItemStack target, ItemStack tool) {
        ItemApplicationInput input = new ItemApplicationInput(target, tool);

        // 候选集由统一配方池提供。
        //
        // 这里**不使用 mergeInGlobalOrder**：POINTER 的两个类别语义互斥，
        // 优先级是固定的「先 DEPLOYING、后 ITEM_APPLICATION」，而不是管理器混合顺序。
        for (RecipeHolder<?> holder : HandMadeRecipePool.getBaseRecipes(HandMadeTool.POINTER, level)) {
            // L3 独占配方（应用家族）：只认归属指杆的那些。
            if (holder.value() instanceof HandMadeApplicationRecipe exclusive) {
                if (exclusive.getTool() != HandMadeTool.POINTER) {
                    continue;
                }
                if (!exclusive.matches(input, level)) {
                    continue;
                }
                if (!AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)) {
                    continue;
                }
                return holder;
            }

            if (!(holder.value() instanceof ItemApplicationRecipe itemApplication)) {
                continue;
            }
            if (!itemApplication.matches(input, level)) {
                continue;
            }
            // automation 过滤保留在调用方：配方池与 JEI 都不过滤这些“仅手动”配方。
            if (!AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)) {
                continue;
            }
            return holder;
        }

        return null;
    }

    /** 用 Create 的滚动式配方应用器产出结果。 */
    @SuppressWarnings("unchecked")
    private static List<ItemStack> applyRecipe(Level level, ItemStack target, ItemStack tool,
                                               RecipeHolder<?> recipe) {
        if (!(recipe.value() instanceof CreateRollableRecipe<?> rollable)) {
            return List.of();
        }
        ItemApplicationInput input = new ItemApplicationInput(target.copyWithCount(1), tool);
        return RecipeApplier.applyRecipeOn(level.getRandom(), 1, input,
                (CreateRollableRecipe<ItemApplicationInput>) rollable);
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
            if (recipe.value() instanceof ItemApplicationRecipe ia) {
                Ingredient required = ia.ingredient();
                if (required != null) {
                    return required.test(held);
                }
            }
            // ★ 本模组的「应用家族」也可能不走 ItemApplicationRecipe 的默认实现，
            //   ingredients 的第二个槽就是手持物品（不足两个时不拦，保持旧行为）。
            if (recipe.value() instanceof HandMadeApplicationRecipe ha) {
                Ingredient required = ha.ingredient();
                if (required != null) {
                    return required.test(held);
                }
            }
        } catch (RuntimeException ignored) {
            // 配方没有可用的工具槽 —— 那种配方不拦
        }
        return true;
    }

    /** 副手物品还能支撑几次施加：不消耗的配方为无限，工具按剩余耐久，普通物品按数量。 */
    private static int availableUses(ItemStack tool, RecipeHolder<?> recipe) {
        if (recipe.value() instanceof HandMadeApplicationRecipe handmade && handmade.keepHeldItem()) {
            return Integer.MAX_VALUE;
        }
        if (recipe.value() instanceof ItemApplicationRecipe ia && ia.keepHeldItem()) {
            return Integer.MAX_VALUE;
        }
        if (tool.getMaxDamage() > 0) {
            return Math.max(0, tool.getMaxDamage() - tool.getDamageValue());
        }
        return tool.getCount();
    }

    private static void consumeTool(Player player, ItemStack tool, RecipeHolder<?> recipe) {
        // L3 独占配方（应用家族）与 Create 的 ItemApplicationRecipe 都可能有“手持物品不消耗”
        if (recipe.value() instanceof HandMadeApplicationRecipe handmade && handmade.keepHeldItem()) {
            return;
        }
        if (recipe.value() instanceof ItemApplicationRecipe ia && ia.keepHeldItem()) {
            return;
        }
        if (tool.getMaxDamage() > 0) {
            tool.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
            return;
        }
        // 26.1 的容器残留放在 USE_REMAINDER 数据组件里，必须在 shrink 之前取。
        UseRemainder remainder = tool.get(DataComponents.USE_REMAINDER);
        ItemStack leftover = remainder != null ? remainder.convertInto().create() : ItemStack.EMPTY;
        tool.shrink(1);
        if (!leftover.isEmpty()) {
            // add() 只装进去一部分时，余量会写回传入的栈 —— 判据是它是否空了，不是返回值。
            // 26.3 起 Player#drop(ItemStack, boolean) 被删，掉包走三参形态 + SERVER_ONLY 预测。
            player.getInventory().add(leftover);
            if (!leftover.isEmpty()) {
                player.drop(leftover, false, Prediction.SERVER_ONLY);
            }
        }
    }

    private static void playProcessEffects(Level level, BlockPos pos, ItemStack particleItem) {
        level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0f, 1.0f);

        if (particleItem.isEmpty()) {
            return;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        PressParticlesPacket packet = new PressParticlesPacket(
                pos, particleItem, ParticleStyle.DEPLOY);
        double rangeSq = 64.0 * 64.0;

        for (ServerPlayer p : serverLevel.players()) {
            if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= rangeSq) {
                ServerPlayNetworking.send(p, packet);
            }
        }
    }
}
