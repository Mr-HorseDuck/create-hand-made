package com.alben.createhandmade.item;

import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.api.HandMadeResult;
import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.network.PressParticlesPacket;
import com.alben.createhandmade.network.PressParticlesPacket.ParticleStyle;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.zurrtum.create.AllSoundEvents;
import com.zurrtum.create.content.kinetics.belt.transport.TransportedItemStack;
import com.zurrtum.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import com.zurrtum.create.content.logistics.depot.DepotBlockEntity;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 合成手套：手搓版「动力合成器」（Create 的 Mechanical Crafter）。
 *
 * <p><b>玩法：</b>把原料按配方的样子摆在<b>水平相连的置物台</b>上（空置物台也算连通，
 * 只是不贡献物品），然后对着其中任意一个置物台蓄力（按住右键，与冲压锤同款蓄力），
 * 松手即按这块连通区域拼出的网格查配方：命中就合成、把产物给玩家、从置物台上扣掉原料，
 * 并像冲压锤一样砸出一圈物品粒子。</p>
 *
 * <p><b>检测方式</b>：</p>
 * <ol>
 *   <li>从被点中的置物台出发，在同一水平面（同 Y）上按四向相邻 BFS 出<b>整个连通块</b>；
 *       空置物台照样能穿过；</li>
 *   <li>用<b>玩家朝向</b>把世界坐标映射成网格坐标：玩家右手方向是网格的 +X，
 *       玩家面朝方向是网格的 -Y（即"离玩家越远越靠上"）；</li>
 *   <li>只拿有物品的格子定边界（裁剪到最小包围盒），中间的空格照样保留成空位；</li>
 *   <li>逐格填 {@link CraftingInput}，按「原版 {@code crafting} → {@code create:mechanical_crafting}
 *       → 本模组 L3 独占 {@code crafting_glove_recipe}」的顺序找第一条匹配的配方。</li>
 * </ol>
 *
 * <p><b>为什么不 mixin 置物台：</b>置物台是 Create 的方块，不改它 —— 这里只读
 * {@link DepotBlockEntity#getHeldItem()} 与 {@link DepotBlockEntity#setHeldItem(TransportedItemStack)}，
 * 以及 {@code instanceof DepotBlockEntity} 判断方块是不是置物台。</p>
 *
 * <p><b>批量加工：</b>和冲压锤一样读「批量加工」附魔（1 / 2 / 3 级 = 2 / 4 / 8 轮），每轮都会重新匹配。</p>
 *
 * <p><b>音效：</b>成功 = 「盔甲穿戴」（皮革手套的捏合感，pitch 1.3）+ Create 的 {@code CRAFTER_CRAFT}
 * （pitch 1.15）；失败 = 只有一声压低的皮手套闷响（pitch 0.7、音量 0.7）。失败不扣耐久，
 * 只有成功才 {@code hurtAndBreak(1, ...)}。</p>
 *
 * <p><b>26.1 / Fabric 移植要点：</b>附魔值 15 通过 {@link ModItems} 里的
 * {@code Item.Properties#enchantable(15)} 声明（26.1 的 Item 已无 getEnchantmentValue 覆写点）；
 * {@code releaseUsing} 在 26.1 返回 boolean（成功完成一次蓄力释放返回 true）；
 * Create Fly 的 {@code DepotBlockEntity#getHeldItem()} 返回可空的 {@link TransportedItemStack}
 * （物品在 {@code .stack} 字段），改动后需补 {@code SyncedBlockEntity#notifyUpdate()} 同步客户端
 * （{@code setHeldItem} 只写字段，不发同步包）。</p>
 */
public class CraftingGloveItem extends Item {

    /** 网格边长上限（防御用，硬编码；不是配置项 max_depots）。 */
    private static final int MAX_GRID = 64;

    public CraftingGloveItem(Properties properties) {
        super(properties);
    }

    // ================= 拦截右键 =================

    /**
     * 右键点到置物台时的拦截（由 CreateHandMade.registerEvents() 里的 UseBlockCallback 链调用）：
     * 只有置物台上有物品时才拦；空的置物台仍然允许右键放物品。
     */
    public static InteractionResult interceptRightClick(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(player.getMainHandItem().getItem() instanceof CraftingGloveItem)) return InteractionResult.PASS;

        BlockPos pos = hit.getBlockPos();
        if (level.getBlockEntity(pos) instanceof DepotBlockEntity depot) {
            TransportedItemStack held = depot.getHeldItem();
            if (held != null && !held.stack.isEmpty()) {
                player.startUsingItem(hand);
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    // ================= 蓄力 =================

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) return;

        int usedTicks = getUseDuration(stack, entity) - remainingTicks;
        int chargeTicks = ServerConfig.INSTANCE.craftingGloveChargeTicks.get();
        if (usedTicks == chargeTicks && level.isClientSide()) {
            // 蓄力完成的一刻给一声轻提示（本地播）
            player.playSound(AllSoundEvents.CONFIRM.getMainEvent(), 1f, 1.0f);
        }
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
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

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return false;

        int usedTicks = getUseDuration(stack, entity) - timeLeft;
        if (usedTicks < ServerConfig.INSTANCE.craftingGloveChargeTicks.get()) return false;
        if (level.isClientSide()) return false;

        InteractionHand swingHand = player.getUsedItemHand();
        SwingAnimation swingAnimation = player.getItemInHand(swingHand).getInteractAnimation();
        player.swing(swingHand, swingAnimation, true);

        // 目标：玩家视线所指的方块（与冲压锤一致）
        double blockReach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        Vec3 eye = player.getEyePosition(1);
        Vec3 look = player.getViewVector(1);
        Vec3 end = eye.add(look.scale(blockReach));
        BlockHitResult hit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

        BlockPos pos = null;
        if (hit.getType() == HitResult.Type.BLOCK) {
            pos = hit.getBlockPos();
        }

        HandMadeResult result = tryCraft(level, player, pos, stack);

        BlockPos soundPos = pos != null ? pos : player.blockPosition();
        boolean success = result.isSuccess();
        if (success) {
            level.playSound(null, soundPos, SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                    SoundSource.PLAYERS, 1.0f, 1.3f);
            AllSoundEvents.CRAFTER_CRAFT.playOnServer(level, soundPos, 1f, 1.15f);
        } else {
            level.playSound(null, soundPos, SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                    SoundSource.PLAYERS, 0.7f, 0.7f);
        }

        // 耐久：只在成功时扣 1 点
        if (success) {
            stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
        return true;
    }

    // ================= 核心：网格合成 =================

    /** 对着一块置物台触发一次网格合成（朝向取玩家面朝方向）。 */
    public static HandMadeResult tryCraft(Level level, Player player, @Nullable BlockPos targetPos, ItemStack tool) {
        if (level == null || player == null) return HandMadeResult.INVALID_TARGET;
        return tryCraft(level, player, targetPos, tool, player.getDirection());
    }

    /** 同上，但显式指定「网格朝上方向」（玩家面朝方向）。 */
    public static HandMadeResult tryCraft(Level level, Player player, @Nullable BlockPos targetPos,
                                          ItemStack tool, Direction facing) {
        if (level == null || player == null || targetPos == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide()) return HandMadeResult.CLIENT_SIDE;
        if (!(level.getBlockEntity(targetPos) instanceof DepotBlockEntity)) {
            return HandMadeResult.INVALID_TARGET;
        }

        // 连通块（含空置物台）：超过 max_depots 时只取已连到的那一片（软截断）
        boolean[] capped = {false};
        Map<BlockPos, ItemStack> grid = collectGrid(level, targetPos, facing, capped);
        if (grid.isEmpty()) return HandMadeResult.INVALID_TARGET;

        boolean hasItem = false;
        for (ItemStack s : grid.values()) {
            if (!s.isEmpty()) {
                hasItem = true;
                break;
            }
        }
        if (!hasItem) return HandMadeResult.NO_INPUT;

        int batch = BatchCrafting.batchSize(level, tool);
        boolean any = false;
        for (int round = 0; round < batch; round++) {
            // 每轮重新收集 / 匹配：上一轮扣过料，网格里的物品可能已经变了
            Map<BlockPos, ItemStack> current = round == 0 ? grid
                    : collectGrid(level, targetPos, facing, null);
            HandMadeResult r = craftOnce(level, player, current, facing);
            if (!r.isSuccess()) {
                if (round == 0) {
                    maybeWarnCapped(player, r, capped[0]);
                    return r;
                }
                break;
            }
            any = true;
        }

        if (any) {
            ToolUseEvents.post(HandMadeTool.CRAFTING_GLOVE, level, targetPos, tool, ItemStack.EMPTY);
            return HandMadeResult.SUCCESS;
        }
        return HandMadeResult.NO_RECIPE;
    }

    /** 连通数量撞了 max_depots 上限、且这一轮没找到配方时，给玩家一句提示（动作栏）。 */
    private static void maybeWarnCapped(Player player, HandMadeResult result, boolean capped) {
        if (!capped || result != HandMadeResult.NO_RECIPE) return;
        int limit = Math.max(1, ServerConfig.INSTANCE.craftingGloveMaxDepots.get());
        player.sendOverlayMessage(Component
                .translatable("message.create_hand_made.crafting_glove.depot_limit", limit)
                .withStyle(ChatFormatting.YELLOW));
    }

    /** 一轮：收集网格 → 裁剪成 CraftingInput → 找配方 → 执行。 */
    private static HandMadeResult craftOnce(Level level, Player player, Map<BlockPos, ItemStack> grid,
                                            Direction facing) {
        // 只拿有物品的格子定边界
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (Map.Entry<BlockPos, ItemStack> e : grid.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            GridPos gp = toGridPos(e.getKey(), facing);
            minX = Math.min(minX, gp.x);
            maxX = Math.max(maxX, gp.x);
            minY = Math.min(minY, gp.y);
            maxY = Math.max(maxY, gp.y);
        }
        if (minX > maxX || minY > maxY) return HandMadeResult.NO_INPUT;

        int width = maxX - minX + 1;
        int height = maxY - minY + 1;
        if (width > MAX_GRID || height > MAX_GRID) return HandMadeResult.FAILED;

        List<ItemStack> items = new ArrayList<>(width * height);
        BlockPos[] cellOrigins = new BlockPos[width * height];
        Map<GridPos, BlockPos> lookup = new HashMap<>();
        for (Map.Entry<BlockPos, ItemStack> e : grid.entrySet()) {
            lookup.put(toGridPos(e.getKey(), facing), e.getKey());
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                BlockPos origin = lookup.get(new GridPos(x + minX, y + minY));
                cellOrigins[y * width + x] = origin;
                ItemStack stack = origin == null ? ItemStack.EMPTY
                        : grid.getOrDefault(origin, ItemStack.EMPTY);
                items.add(stack);
            }
        }

        CraftingInput input = CraftingInput.of(width, height, items);
        if (input.isEmpty()) return HandMadeResult.NO_INPUT;

        RecipeHolder<?> matched = findRecipe(level, input);
        if (matched == null) return HandMadeResult.NO_RECIPE;

        ItemStack result = assemble(matched, input);
        if (result.isEmpty()) return HandMadeResult.NO_RECIPE;

        // 扣料：每个非空输入格各扣 1 个；扣完必须 notifyUpdate() 同步客户端
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).isEmpty()) continue;
            BlockPos origin = cellOrigins[i];
            if (origin == null) continue;
            if (!(level.getBlockEntity(origin) instanceof DepotBlockEntity depot)) continue;
            TransportedItemStack held = depot.getHeldItem();
            if (held == null || held.stack.isEmpty()) continue;
            held.stack.shrink(1);
            if (held.stack.isEmpty()) {
                depot.removeHeldItem();
            } else {
                depot.setHeldItem(held);
            }
            depot.notifyUpdate();
        }

        // 给玩家：背包，塞不下就掉在脚下
        if (!player.getInventory().add(result)) {
            player.drop(result, false, Prediction.SERVER_ONLY);
        } else {
            // 吸收音效（物品直接进背包，这里补一个拾取音）
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.2f,
                    1.0f + level.getRandom().nextFloat() * 0.4f);
        }

        broadcastParticles(level, cellOrigins, items);
        return HandMadeResult.SUCCESS;
    }

    @SuppressWarnings("unchecked")
    private static ItemStack assemble(RecipeHolder<?> holder, CraftingInput input) {
        Recipe<CraftingInput> recipe = (Recipe<CraftingInput>) holder.value();
        return recipe.assemble(input);
    }

    /** 「最大配方优先」：候选按 宽×高 降序排一遍再试，第一条命中的就用。 */
    @Nullable
    private static RecipeHolder<?> findRecipe(Level level, CraftingInput input) {
        try {
            List<RecipeHolder<?>> candidates =
                    new ArrayList<>(HandMadeRecipePool.getBaseRecipes(HandMadeTool.CRAFTING_GLOVE, level));
            candidates.sort((a, b) -> Integer.compare(area(b.value()), area(a.value())));
            for (RecipeHolder<?> holder : candidates) {
                if (matchesGrid(holder.value(), input, level)) return holder;
            }
        } catch (Exception ignored) {
            // 畸形配方不应中断整次合成
        }
        return null;
    }

    /** 配方的网格面积（宽×高），排序用的；不是 shaped 的按 0 算（排最后）。 */
    private static int area(Object recipe) {
        if (recipe instanceof ShapedRecipe shaped) {
            return shaped.getWidth() * shaped.getHeight();
        }
        return 0;
    }

    /** 网格匹配：按配方类分派。 */
    private static boolean matchesGrid(Object recipe, CraftingInput input, Level level) {
        if (recipe instanceof MechanicalCraftingRecipe mechanical) {
            return mechanical.matches(input, level);
        }
        if (recipe instanceof CraftingRecipe crafting) {
            return crafting.matches(input, level);
        }
        return false;
    }

    // ================= 连通块 / 坐标映射 =================

    /** 网格上的整数坐标（玩家视角：+x 向右，-y 远离玩家）。 */
    private record GridPos(int x, int y) {
    }

    /** 把世界坐标映射成玩家视角的网格坐标（right = facing.getClockWise()）。 */
    private static GridPos toGridPos(BlockPos pos, Direction facing) {
        Direction right = facing.getClockWise();
        int gx = right.getStepX() * pos.getX() + right.getStepZ() * pos.getZ();
        int gy = -(facing.getStepX() * pos.getX() + facing.getStepZ() * pos.getZ());
        return new GridPos(gx, gy);
    }

    /** 收集连通块（同 Y 水平面、四向相邻的置物台）；空置物台也是连通块的一部分。 */
    private static Map<BlockPos, ItemStack> collectGrid(Level level, BlockPos start, Direction facing,
                                                        boolean[] cappedOut) {
        Map<BlockPos, ItemStack> result = new LinkedHashMap<>();
        List<BlockPos> frontier = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        frontier.add(start);
        visited.add(start);

        int y = start.getY();
        int limit = Math.max(1, ServerConfig.INSTANCE.craftingGloveMaxDepots.get());

        for (int i = 0; i < frontier.size(); i++) {
            BlockPos pos = frontier.get(i);
            if (!(level.getBlockEntity(pos) instanceof DepotBlockEntity depot)) continue;
            if (result.size() >= limit) {
                // 撞上限：软截断 —— 只把已经收集到的这一片交出去查配方
                if (cappedOut != null) cappedOut[0] = true;
                break;
            }
            TransportedItemStack held = depot.getHeldItem();
            ItemStack stack = held == null ? ItemStack.EMPTY : held.stack;
            result.put(pos, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));

            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(dir);
                if (next.getY() != y) continue;
                if (visited.contains(next)) continue;
                if (!(level.getBlockEntity(next) instanceof DepotBlockEntity)) continue;
                visited.add(next);
                frontier.add(next);
            }
        }
        return result;
    }

    // ================= 粒子 =================

    /** 复刻冲压锤的粒子广播：对每个有物品的格子各播一次，只发给 64 格内的玩家。 */
    private static void broadcastParticles(Level level, BlockPos[] cellOrigins, List<ItemStack> items) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        double rangeSq = 64.0 * 64.0;
        for (int i = 0; i < items.size(); i++) {
            ItemStack s = items.get(i);
            BlockPos pos = cellOrigins[i];
            if (s.isEmpty() || pos == null) continue;

            PressParticlesPacket packet = new PressParticlesPacket(pos, s, ParticleStyle.PRESS);
            for (ServerPlayer p : serverLevel.players()) {
                if (p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= rangeSq) {
                    ServerPlayNetworking.send(p, packet);
                }
            }
        }
    }
}
