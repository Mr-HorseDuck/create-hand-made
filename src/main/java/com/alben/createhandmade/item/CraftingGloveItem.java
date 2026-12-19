package com.alben.createhandmade.item;

import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.api.HandMadeResult;
import com.alben.createhandmade.api.ToolUseEvents;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.network.PressParticlesPacket;
import com.alben.createhandmade.network.PressParticlesPacket.ParticleStyle;
import com.alben.createhandmade.recipe.HandMadeCraftingGloveRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 合成手套：手搓版「动力合成器」（Create 的 Mechanical Crafter）。
 *
 * <p><b>玩法：</b>把原料按配方的样子摆在<b>水平相连的置物台</b>上（空置物台也算连通，
 * 只是不贡献物品），然后对着其中任意一个置物台蓄力（按住右键，与冲压锤同款蓄力），
 * 松手即按这块连通区域拼出的网格查配方：命中就合成、把产物给玩家、从置物台上扣掉原料，
 * 并像冲压锤一样砸出一圈物品粒子。</p>
 *
 * <p><b>检测方式</b>（对着 Create 的 {@code RecipeGridHandler} 写，但网格朝向取的是<b>玩家朝向</b>，
 * 而不是 Create 动力合成器的 {@code HORIZONTAL_FACING}）：</p>
 * <ol>
 *   <li>从被点中的置物台出发，在同一水平面（同 Y）上按四向相邻 BFS 出<b>整个连通块</b>；
 *       空置物台照样能穿过（用户要求"空置物台也参与联通"）；</li>
 *   <li>用<b>玩家朝向</b>把世界坐标映射成网格坐标：玩家右手方向是网格的 +X，
 *       玩家面朝方向是网格的 -Y（即"离玩家越远越靠上"）。所以玩家站在哪、朝哪边看，
 *       摆出来的样子就是他在工作台里看到的样子；</li>
 *   <li>只拿有物品的格子定边界（裁剪到最小包围盒），中间的空格照样保留成空位 ——
 *       这与 Create 的 {@code MechanicalCraftingInput#of} 的裁剪方式一致；</li>
 *   <li>逐格填 {@link CraftingInput}，按「原版 {@code crafting} → {@code create:mechanical_crafting}
 *       → 本模组 L3 独占 {@code crafting_glove_recipe}」的顺序找第一条匹配的配方。</li>
 * </ol>
 *
 * <p><b>为什么不 mixin 置物台：</b>置物台是 Create 的方块，不改它 —— 这里只读
 * {@link DepotBlockEntity#getHeldItem()} 与 {@link DepotBlockEntity#setHeldItem(ItemStack)}，
 * 以及 `instanceof DepotBlockEntity` 判断方块是不是置物台。Create 的其它机器
 * （包括动力合成器本身）完全不受影响。</p>
 *
 * <p><b>批量加工：</b>和冲压锤一样读「批量加工」附魔（1 / 2 / 3 级 = 2 / 4 / 8 轮），每轮都会重新匹配 ——
 * 因为上一轮扣过料之后，网格可能已经不再匹配了。</p>
 *
 * <p><b>音效：</b>成功 = 「盔甲穿戴」（{@link SoundEvents#ARMOR_EQUIP_LEATHER}，皮革手套的捏合感，
 * pitch 1.3）+ Create 的 {@code CRAFTER_CRAFT}（动力合成器合成的那声"咔"，pitch 1.15）叠在一起；
 * 失败 = 只有一声压低的皮手套闷响（pitch 0.7、音量 0.7）。听上去就能分清成败。
 * 失败不扣耐久，只有成功才 {@code hurtAndBreak(1, ...)}。</p>
 */
@EventBusSubscriber
public class CraftingGloveItem extends Item {

    // 蓄力门槛读 SERVER 配置，运行时读（同冲压锤的注释：不能进静态字段）。

    public CraftingGloveItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 15;
    }

    // ================= 拦截右键 =================

    /**
     * 右键点到置物台时的拦截，与冲压锤同样的理由：
     * 不拦的话会用掉“方块交互”（比如把手里物品放进置物台），蓄力就用不起来了。
     *
     * <p>只有置物台上<b>有物品</b>时才拦；空的置物台仍然允许右键放物品（正常玩法）。</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!(player.getMainHandItem().getItem() instanceof CraftingGloveItem)) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (level.getBlockEntity(pos) instanceof DepotBlockEntity depot && !depot.getHeldItem().isEmpty()) {
            event.setUseBlock(TriState.FALSE);
        }
    }

    // ================= 蓄力 =================

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) return;

        int usedTicks = getUseDuration(stack, entity) - remainingTicks;
        int chargeTicks = ServerConfig.INSTANCE.craftingGloveChargeTicks.get();
        if (usedTicks == chargeTicks && level.isClientSide) {
            // 蓄力完成的一刻给一声轻提示（本地播）
            player.playSound(com.simibubi.create.AllSoundEvents.CONFIRM.getMainEvent(), 1f, 1.0f);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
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

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;

        int usedTicks = getUseDuration(stack, entity) - timeLeft;
        if (usedTicks < ServerConfig.INSTANCE.craftingGloveChargeTicks.get()) return;
        if (level.isClientSide) return;

        player.swing(player.getUsedItemHand(), true);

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

        // 音效：成功与失败要"一听就分得出来"，同时保住皮革手套的手感。
        //
        //   成功 → Create 的 CRAFTER_CRAFT（动力合成器合成成功的音：一件"咔"的合成声）
        //          + 皮革手感的 ARMOR_EQUIP_LEATHER（像手套捏合）叠在一起，pitch 偏高（1.3）；
        //   失败 → 只来一声皮革的"闷"声（ARMOR_EQUIP_LEATHER，pitch 压到 0.7、音量 0.7），
        //          没有合成声，也没有奖励感。
        //
        // 两句都不在玩家身上播（在交互的方块处），这样远近的其它玩家也能听到、
        // 且跟冲压锤的落点音效保持同一套空间感。
        //
        // 用户原话："现在加工成功和失败的音效差不多，想办法有差异性，并且保持皮手套的感觉"。
        BlockPos soundPos = pos != null ? pos : player.blockPosition();
        boolean success = result.isSuccess();
        if (success) {
            level.playSound(null, soundPos, SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                    SoundSource.PLAYERS, 1.0f, 1.3f);
            com.simibubi.create.AllSoundEvents.CRAFTER_CRAFT.playOnServer(level, soundPos, 1f, 1.15f);
        } else {
            level.playSound(null, soundPos, SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                    SoundSource.PLAYERS, 0.7f, 0.7f);
        }

        // 耐久：只在**成功**时扣 1 点（用户："每次蓄力释放扣 1（只在成功时触发，失败不触发）"）
        if (success) {
            stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
    }

    // ================= 核心：网格合成 =================

    /**
     * 对着一块置物台触发一次网格合成（朝向取玩家面朝方向）。
     *
     * @param targetPos 视线击中的方块；不是置物台时返回 {@link HandMadeResult#INVALID_TARGET}（并仍会播放失败音）
     */
    public static HandMadeResult tryCraft(Level level, Player player, @Nullable BlockPos targetPos, ItemStack tool) {
        if (level == null || player == null) return HandMadeResult.INVALID_TARGET;
        return tryCraft(level, player, targetPos, tool, player.getDirection());
    }

    /**
     * 同上，但显式指定「网格朝上方向」（玩家面朝方向）。
     *
     * <p>拆出这个重载是为了让「带朝向的检测」这件事有一个明确的入口：玩家视角只是
     * {@code player.getDirection()} 的默认值，而朝向直接决定网格的 +x / -y 怎么落到世界坐标上。</p>
     */
    public static HandMadeResult tryCraft(Level level, Player player, @Nullable BlockPos targetPos,
                                          ItemStack tool, Direction facing) {
        if (level == null || player == null || targetPos == null) return HandMadeResult.INVALID_TARGET;
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;
        if (!(level.getBlockEntity(targetPos) instanceof DepotBlockEntity)) {
            return HandMadeResult.INVALID_TARGET;
        }

        // 连通块（含空置物台）：超过 max_depots 时只取已连到的那一片（见 collectGrid 的说明）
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
                // 第一轮就失败 → 如实返回失败原因；后续轮失败 → 提前收手（已经合成了几份）
                if (round == 0) {
                    maybeWarnCapped(level, player, r, capped[0]);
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

    /**
     * 连通数量撞了 {@code max_depots} 上限、且这一轮**没找到配方**时，给玩家一句提示。
     *
     * <p>为什么要提示：{@link #collectGrid} 在撞上限时是"取前 N 个"的<b>软截断</b>
     * （不判失败），所以「摆了一大片但配不上」有两种可能 —— 摆法本身不对，或者
     * 只是超出上限被截掉了。后者玩家看不见、也想不到去调配置，只会觉得"明明摆好了却没反应"。</p>
     *
     * <p>只在 {@link HandMadeResult#NO_RECIPE} 时发：其它失败原因（没物品、目标不对）
     * 与上限无关，多说一句只会变成噪音（用户："问题提示就不用了，保持整洁"）。</p>
     */
    private static void maybeWarnCapped(Level level, Player player, HandMadeResult result, boolean capped) {
        if (!capped || result != HandMadeResult.NO_RECIPE) return;
        int limit = Math.max(1, ServerConfig.INSTANCE.craftingGloveMaxDepots.get());
        player.displayClientMessage(Component
                .translatable("message.create_hand_made.crafting_glove.depot_limit", limit)
                .withStyle(ChatFormatting.YELLOW), true);
    }

    /**
     * 一轮：收集网格 → 裁剪成 {@link CraftingInput} → 找配方 → 执行。
     *
     * <p>返回 {@link HandMadeResult#SUCCESS} 表示这一轮真的合成了。</p>
     */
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
        // 防御：网格太大（罕见，但录了"键盘呼吸"的长条）直接拒绝
        if (width > MAX_GRID || height > MAX_GRID) return HandMadeResult.FAILED;

        List<ItemStack> items = new ArrayList<>(width * height);
        BlockPos[] cellOrigins = new BlockPos[width * height];
        Map<GridPos, BlockPos> lookup = new LinkedHashMap<>();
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

        // 注意：CraftingInput.of 会自己再裁剪一次空白边界 —— 我们的边界本来就已经是按有物品的格子定的，
        // 所以不会变；如果中间有空行/空列，它仍然会保留在内部（这正是我们想要的空位）。
        CraftingInput input = CraftingInput.of(width, height, items);
        if (input.isEmpty()) return HandMadeResult.NO_INPUT;

        RecipeHolder<?> matched = findRecipe(level, input);
        if (matched == null) return HandMadeResult.NO_RECIPE;

        // 产物
        ItemStack result = assemble(matched, input, level);
        if (result.isEmpty()) return HandMadeResult.NO_RECIPE;

        // 扣料：每个非空输入格各扣 1 个（原版 matches 保证非空位置与配方槽位一一对应，
        // 所以 shaped / shapeless / 机械合成三类都一样）。
        //
        // ★ 扣完必须 notifyUpdate()：DepotBlockEntity#setHeldItem 只写 depotBehaviour.heldItem，
        // 不发同步包（Create 自己改它时，都是在调用点补 notifyUpdate()，见
        // SharedDepotBlockMethods#onUse 的末尾）。少了这一步服务端数据变了、客户端还显示旧物品
        // —— 就是"幽灵物品"。
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).isEmpty()) continue;
            BlockPos origin = cellOrigins[i];
            if (origin == null) continue;
            if (!(level.getBlockEntity(origin) instanceof DepotBlockEntity depot)) continue;
            ItemStack held = depot.getHeldItem();
            if (held.isEmpty()) continue;
            held.shrink(1);
            depot.setHeldItem(held.isEmpty() ? ItemStack.EMPTY : held);
            depot.notifyUpdate();
        }

        // 给玩家：背包，塞不下就掉在脚下
        if (!player.getInventory().add(result)) {
            player.drop(result, false);
        } else {
            // 吸收音效（用户："加吸收音效，但是问题提示就不用了，保持整洁"）——
            // 物品是直接进背包的，这里只是补一个拾取音，不发任何提示文字 / 飘字。
            // 音效在玩家身上、用 PLAYERS 声道，跟原版捡起物品的手感一致。
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.2f,
                    1.0f + level.getRandom().nextFloat() * 0.4f);
        }

        // 粒子（复用冲压锤的 PRESS 样式）
        broadcastParticles(level, cellOrigins, items);
        return HandMadeResult.SUCCESS;
    }

    /**
     * 调 {@code Recipe#assemble}。
     *
     * <p>{@code RecipeHolder<?>} 的泛型参数是通配符，调用 {@code assemble(input, ...)} 时
     * 编译器无法确认 {@link CraftingInput} 就是那条配方接受的输入类型（静态类型只会擦成
     * {@code RecipeInput}），所以这里按原始类型调一次 —— 与 {@code HandMadeRecipePool}
     * 里 {@code recipesOfType} 的取舍相同：候选集本来就只可能是 CraftingRecipe。</p>
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static ItemStack assemble(RecipeHolder<?> holder, CraftingInput input, Level level) {
        net.minecraft.world.item.crafting.Recipe recipe = holder.value();
        return recipe.assemble(input, level.registryAccess());
    }

    /**
     * 在候选集里找匹配的配方。
     *
     * <p><b>「最大配方优先」</b>（用户要求）：候选按 <b>宽×高 降序</b>排一遍再试，
     * 第一条命中的就用。这样做的后果是"不会退化到小配方"——输入网格的尺寸是由
     * <b>有物品的格子的包围盒</b>决定的（{@link CraftingInput} 的宽高），而 shaped /
     * mechanical 的 {@code matches} 又要求 pattern 宽高与输入宽高完全一致，所以同一尺寸下
     * 本来也只会命中尺寸相符的那条；加上降序之后，即使有条目按宽度更大但高度更小，
     * 也不会出现"大的摆法被小配方吃掉"。</p>
     *
     * <p>同尺寸内的相对顺序仍是候选集原序（原版 crafting → {@code create:mechanical_crafting}
     * → L3 {@code crafting_glove_recipe}），也就是 L1 优先于 L3。</p>
     */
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
            // 畸形配方不应中断整次合成（与冲压锤一致）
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

    /**
     * 网格匹配：按配方类分派。
     *
     * <ul>
     *   <li>{@link MechanicalCraftingRecipe}（Create 机械合成）：它盖掉了
     *       {@code matches} 并加了 {@code instanceof MechanicalCraftingInput} 检查，
     *       而本模组只构造普通 {@link CraftingInput}，所以这里自己实现同样的比对；</li>
     *   <li>{@link HandMadeCraftingGloveRecipe}（L3 独占）：它自己也实现了同样的网格匹配；</li>
     *   <li>其余 {@link CraftingRecipe}（原版有序 / 无序）：直接用原版 {@code matches}。</li>
     * </ul>
     */
    private static boolean matchesGrid(Object recipe, CraftingInput input, Level level) {
        if (recipe instanceof MechanicalCraftingRecipe mechanical) {
            return matchesMechanical(mechanical, input);
        }
        if (recipe instanceof CraftingRecipe crafting) {
            return crafting.matches(input, level);
        }
        return false;
    }

    /**
     * Create 机械合成配方的网格匹配（{@link MechanicalCraftingRecipe#matches} 的等价实现）。
     *
     * <p>{@code accept_mirrored = true} 时用原版对称匹配（{@code pattern.matches}）；
     * 否则与 Create 一样只认原样摆放（滑窗逐格比对）。</p>
     */
    private static boolean matchesMechanical(MechanicalCraftingRecipe recipe, CraftingInput input) {
        if (recipe.acceptsMirrored()) {
            return recipe.pattern.matches(input);
        }
        if (!recipe.canCraftInDimensions(input.width(), input.height())) {
            return false;
        }
        int width = recipe.getWidth();
        int height = recipe.getHeight();
        for (int offsetX = 0; offsetX <= input.width() - width; offsetX++) {
            for (int offsetY = 0; offsetY <= input.height() - height; offsetY++) {
                if (matchesMechanicalAt(recipe, input, offsetX, offsetY)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesMechanicalAt(MechanicalCraftingRecipe recipe, CraftingInput input,
                                               int offsetX, int offsetY) {
        int width = recipe.getWidth();
        int height = recipe.getHeight();
        var ingredients = recipe.getIngredients();
        for (int i = 0; i < input.width(); i++) {
            for (int j = 0; j < input.height(); j++) {
                int k = i - offsetX;
                int l = j - offsetY;
                Ingredient ingredient = Ingredient.EMPTY;
                if (k >= 0 && l >= 0 && k < width && l < height) {
                    ingredient = ingredients.get(k + l * width);
                }
                if (!ingredient.test(input.getItem(i + j * input.width()))) {
                    return false;
                }
            }
        }
        return true;
    }

    // ================= 连通块 / 坐标映射 =================

    /** 网格上的整数坐标（玩家视角：+x 向右，-y 远离玩家）。 */
    private record GridPos(int x, int y) {
    }

    /**
     * 把世界坐标映射成玩家视角的网格坐标。
     *
     * <p>玩家面朝 {@code facing}，右手方向 {@code right = facing.getClockWise()}：
     * <ul>
     *   <li>gridX = 沿 right 的投影（向右为正）</li>
     *   <li>gridY = 沿 facing 的投影的<b>负数</b>（远离玩家为小 y，即"上"）</li>
     * </ul>
     * 用相对坐标算，网格原点任意（之后会再平移到 0 起）。</p>
     */
    private static GridPos toGridPos(BlockPos pos, Direction facing) {
        Direction right = facing.getClockWise();
        int gx = right.getStepX() * pos.getX() + right.getStepZ() * pos.getZ();
        int gy = -(facing.getStepX() * pos.getX() + facing.getStepZ() * pos.getZ());
        return new GridPos(gx, gy);
    }

    /**
     * 收集连通块（同 Y 水平面、四向相邻的置物台），返回「方块 → 置物台上的物品」。
     *
     * <p>空置物台也是连通块的一部分（BFS 会穿过它），只是它的物品是空栈。</p>
     *
     * <p><b>斜角不连通</b>：只走 {@link Direction.Plane#HORIZONTAL} 的四向（这是设计约束，
     * 不是实现巧合）—— 对角相邻的两个置物台属于两个独立连通块。</p>
     *
     * <p><b>置物台数量上限</b>读 {@code tools.crafting_glove.max_depots}（默认 256）：
     * BFS 收到这个数量就停（用户："最大联通数量应该有个上限"）。Create 对动力合成器的链
     * 没有同类配置，所以这是我们自己加的。</p>
     *
     * <p><b>超上限时不停下整次合成</b>（用户追加要求）：把<b>已经连到的那一片</b>照常拿去查配方
     * —— 相当于"这片区域里能摆出来的配方就算数"。以前是直接返回 {@code null} 判 FAILED，
     * 那对着一大片无关置物台（比如仓库）汇合的地方挥一下手套就什么都没得做，太别扭。
     * 这里只做一次温和的截断：<b>扫描到的顺序</b>（BFS 层序）取前 {@code max_depots} 个，
     * 其余不参与匹配、也不会被扣料。</p>
     *
     * <p><b>每个置物台只算一件</b>（用户要求："只取置物台中心的那个"）：置物台里是
     * {@code ItemStack} 一摞（Create 的置物台只能放一类物品），这里把数量归一成 1 当成
     * <b>一个配方格</b>；那一摞的剩余数量交给扣料阶段 {@code shrink(1)} 去消化，
     * 也就是说堆了 5 个铁锭仍然只顶 1 个配方格，只是能连着合成 5 轮。</p>
     */
    private static Map<BlockPos, ItemStack> collectGrid(Level level, BlockPos start, Direction facing,
                                                        boolean[] cappedOut) {
        Map<BlockPos, ItemStack> result = new LinkedHashMap<>();
        List<BlockPos> frontier = new ArrayList<>();
        java.util.Set<BlockPos> visited = new java.util.HashSet<>();
        frontier.add(start);
        visited.add(start);

        int y = start.getY();
        int limit = Math.max(1, ServerConfig.INSTANCE.craftingGloveMaxDepots.get());

        for (int i = 0; i < frontier.size(); i++) {
            BlockPos pos = frontier.get(i);
            if (!(level.getBlockEntity(pos) instanceof DepotBlockEntity depot)) continue;
            if (result.size() >= limit) {
                // ★ 撞上限：**不**判失败，也不再看后面的置物台 —— 只把已经收集到的这一片
                // 交出去查配方（用户："超过最大连接上限时自动取已经连接的区域查配方"）。
                // 注意这是"取前 limit 个"的软截断，摆法若被截断，匹配结果可能对不上；
                // 但只要配方能用这一片摆出来就算数（不要求整块连通区域都参与）。
                if (cappedOut != null) cappedOut[0] = true;
                break;
            }
            ItemStack held = depot.getHeldItem();
            result.put(pos, held.isEmpty() ? ItemStack.EMPTY : held.copyWithCount(1));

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

    /**
     * 复刻冲压锤的粒子广播：对每个有物品的格子各播一次。
     *
     * <p>冲压锤是对单个置物台调用 {@code PressHammerItem.broadcastParticles(pos, [物品])}；
     * 手套一次合成会涉及多个置物台，所以按格子逐个包一个 {@link PressParticlesPacket}，
     * 只发给 64 格内的玩家（与冲压锤的可见范围一致）。</p>
     */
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
                    PacketDistributor.sendToPlayer(p, packet);
                }
            }
        }
    }

    // ================= 常量 =================

    /**
     * 网格边长上限（防御用，硬编码）。
     *
     * <p><b>不是</b>用户要的那个「最大连通数量」—— 那是配置项
     * {@code tools.crafting_glove.max_depots}（在 {@link #collectGrid} 里生效）。
     * 这里只是包围盒 <b>宽/高</b> 的兜底（摆成那种超长条的置物台链会被直接判 FAILED），
     * 避免一次合成把内存撑爆。</p>
     */
    private static final int MAX_GRID = 64;
}
