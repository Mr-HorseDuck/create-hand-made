package com.alben.createhandmade.item;

import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.ModDataComponents;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.recipe.HandMadeCuttingRecipe;
import com.alben.createhandmade.recipe.HandMadeRecipeFilters;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeSequencedAssemblyRecipe;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.alben.createhandmade.util.CycleSoundWindow;
import com.alben.createhandmade.util.StickyUseSession;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.kinetics.saw.TreeCutter;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.simibubi.create.foundation.item.render.SimpleCustomRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

@EventBusSubscriber
public class HandSawItem extends Item {

    // 切削的起手 / 加工时长已移到 ServerConfig（tools.hand_saw.windup_ticks / vibrate_ticks），
    // 运行时读 —— 见 onUseTick。这里只保留纯音效节奏。

    /** 砍树循环音效间隔（tick） */
    private static final int FELL_SOUND_INTERVAL = 4;

    private static final Set<UUID> CUTTING_PLAYERS = new HashSet<>();
    private static final Map<UUID, BlockPos> FELL_PENDING = new HashMap<>();

    public HandSawItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 15;
    }

    // ★ 已移除 canPerformAction 方法，手锯不再具有破盾能力
    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility itemAbility) {
        return ItemAbilities.DEFAULT_AXE_ACTIONS.contains(itemAbility);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    @SuppressWarnings("removal")
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(SimpleCustomRenderer.create(this, new HandSawItemRenderer()));
    }

    // ================= 使用动画 =================

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        // ★ 连续切削：使用时长恒为"无限"（72000），真正的结算周期由 onUseTick 按「起手 + 加工」控制，
        //   直到副手没料或玩家松手。
        //   必须是常量：LivingEntity.getTicksUsingItem() = getUseDuration() - useItemRemaining，
        //   渲染器（HandSawItemRenderer）依赖它算一阶段/二阶段进度。
        return 72000;
    }

    // ================= 攻击扣耐久 =================

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;

        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.getItem() instanceof HandSawItem) {
            mainHand.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            return;
        }
        ItemStack offHand = player.getOffhandItem();
        if (offHand.getItem() instanceof HandSawItem) {
            offHand.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
        }
    }

    // ================= 左键 START：潜行 + 可锯方块 → 记录候选目标 =================

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        Player player = event.getEntity();
        if (!(player.getMainHandItem().getItem() instanceof HandSawItem)) return;

        Level level = event.getLevel();
        if (level.isClientSide) return;

        BlockPos pos = event.getPos();

        if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
            // ★ 配置开关：关闭时完全不进入「待砍」状态 —— 不记录候选、不播锯木音效，
            //   潜行左键原木等同普通挖掘。与 fellTreeFromBroken 里的判定保持一致。
            if (!ServerConfig.INSTANCE.enableTreeFelling.get()) return;

            if (!player.isShiftKeyDown()) return;

            BlockState state = level.getBlockState(pos);
            if (!SawBlockEntity.isSawable(state)) return;

            FELL_PENDING.put(player.getUUID(), pos.immutable());
        } else if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.ABORT) {
            FELL_PENDING.remove(player.getUUID());
        }
    }

    // ================= 服务端 tick：砍树循环音效（同步给附近玩家） =================

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (FELL_PENDING.isEmpty()) return;

        boolean playSound = (event.getServer().getTickCount() % FELL_SOUND_INTERVAL == 0);

        Iterator<Map.Entry<UUID, BlockPos>> it = FELL_PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, BlockPos> entry = it.next();
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                it.remove();
                continue;
            }

            // 玩家不再满足条件 → 移除
            if (!player.isShiftKeyDown()
                    || !(player.getMainHandItem().getItem() instanceof HandSawItem)) {
                it.remove();
                continue;
            }

            if (!playSound) continue;

            // ★ 服务端播放锯木声，自动同步给 16 格内的所有玩家（包括自己）
            BlockPos pos = entry.getValue();
            player.level().playSound(null, pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT,
                    SoundSource.PLAYERS, 1f,
                    0.7f + player.level().random.nextFloat() * 0.2f);
        }
    }

    // ================= 退服清理 =================

    /**
     * 退服时清掉切削态与待砍目标。这些静态集合不随玩家对象销毁；
     * 不清的话换存档/重进同一存档时 UUID 还在，会「一进服就在单手锯贴图 / 残留待砍位置」。
     */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() == null) return;
        UUID id = event.getEntity().getUUID();
        CUTTING_PLAYERS.remove(id);
        FELL_PENDING.remove(id);
    }

    // ================= 方块真正被挖碎时：判定并触发整树砍伐 =================

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        if (!(player.getMainHandItem().getItem() instanceof HandSawItem)) return;
        if (!player.isShiftKeyDown()) return;

        Level level = player.level();
        if (!(level instanceof ServerLevel serverLevel)) return;

        BlockPos pos = event.getPos();
        BlockState state = event.getState();
        if (!SawBlockEntity.isSawable(state)) return;

        BlockPos pending = FELL_PENDING.get(player.getUUID());
        if (pending == null || !pending.equals(pos)) return;

        FELL_PENDING.remove(player.getUUID());

        ItemStack saw = player.getMainHandItem();
        BlockPos immutablePos = pos.immutable();
        BlockState stateSnapshot = state;

        serverLevel.getServer().execute(() ->
                fellTreeFromBroken(serverLevel, player, saw, immutablePos, stateSnapshot));
    }

    // ================= 右键 =================

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack saw = player.getItemInHand(hand);
        ItemStack off = player.getOffhandItem();

        if (player.isShiftKeyDown() && !off.isEmpty()) {
            if (!level.isClientSide) {
                switchRecipe(level, player, saw, off);
            }
            return InteractionResultHolder.success(saw);
        }

        if (!off.isEmpty() && !getCuttingRecipes(level, off).isEmpty()) {
            CUTTING_PLAYERS.add(player.getUUID());
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(saw);
        }

        return InteractionResultHolder.pass(saw);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        Level level = context.getLevel();
        ItemStack saw = context.getItemInHand();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        ItemStack off = player.getOffhandItem();

        if (player.isShiftKeyDown() && !off.isEmpty()) {
            return switchRecipe(level, player, saw, off);
        }

        if (!off.isEmpty() && !getCuttingRecipes(level, off).isEmpty()) {
            CUTTING_PLAYERS.add(player.getUUID());
            player.startUsingItem(context.getHand());
            return InteractionResult.CONSUME;
        }

        if (canStrip(state, context)) {
            if (!level.isClientSide) {
                stripBlock(level, player, saw, pos, context.getHand());
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return handleAxeAction(context);
    }

    // ================= 切削 tick：服务端广播音效 + 粒子 =================

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        if (!(entity instanceof Player player)) return;
        if (!CUTTING_PLAYERS.contains(player.getUUID())) return;

        // ★ 耐久耗尽：原版 hurtAndBreak 会把锯子栈清空（count → 0），但 LivingEntity.updatingUsingItem()
        //   判定是否继续使用用的是 ItemStack.isSameItem()（只比 item，不比耐久/组件），所以使用状态
        //   不会自动结束 —— 不在这里拦住就会"空手"继续结算（材料照扣、产物照出）。
        if (stack.isEmpty()) {
            player.stopUsingItem();
            CUTTING_PLAYERS.remove(player.getUUID());
            return;
        }

        // 起手 / 加工时长：读 SERVER 配置（运行时读 —— SERVER 配置只在进入世界后加载，
        // 放进静态字段或构造器会抛 checkState）
        int windupTicks = Math.max(0, ServerConfig.INSTANCE.handSawWindupTicks.get());
        int processingTicks = Math.max(1, ServerConfig.INSTANCE.handSawVibrateTicks.get());

        // ★ b2.6：相位改用「会话加工 tick」= 会话 tick − 起手。
        //   会话首次使用时它与旧的 usedTicks - 起手 完全等价（第一份仍在"起手 + 加工"那一刻结算），
        //   续用时相位继续累加 ⇒ 结算周期从（起手 + 加工）变成纯加工，起手不会每份都算一遍。
        //   客户端渲染器（HandSawItemRenderer）用的是同一个会话 tick，所以动画与结算同相位。
        int cutTicks = StickyUseSession.processingElapsedTicks(player, stack, entity.getUsedItemHand(),
                StickyUseSession.DEFAULT_STICKY_TICKS, windupTicks);
        if (cutTicks < 0) return;   // 还在起手期内：不出声、不结算（与旧行为一致）

        // ★ 连续切削：每「加工时长」tick 结算一份
        //   （b2.7c：提成变量 settlement —— 结算 tick 的周期音要"让位"给完成音）
        boolean settlement = cutTicks > 0 && cutTicks % processingTicks == 0;
        if (settlement) {
            if (!level.isClientSide) {
                executeCut(level, player, stack);
                // ★ b2.7c 完成音"保底"（取代 b2.7 的"无条件补"）：
                //   本件窗口 = 结算 tick 之前的 processingTicks 个 tick，即 [cutTicks - P, cutTicks - 1]；
                //   左端点若 > 0，它就是上一次的结算 tick（b2.7c 已让位、没播周期音）⇒ 从窗口里去掉。
                //   窗口里一次 4t 切削音都没真的响过才补这一声 —— 每件至少一声、且不与周期音同 tick。
                int windowLo = cutTicks - processingTicks;
                boolean cycleSoundPlayed = CycleSoundWindow.hasCycleTick(
                        windowLo > 0 ? windowLo + 1 : windowLo, cutTicks - 1, 4, 0);
                if (!cycleSoundPlayed) {
                    level.playSound(null, player.blockPosition(), SoundEvents.UI_STONECUTTER_TAKE_RESULT,
                            SoundSource.PLAYERS, 0.8f, 1.4f + level.random.nextFloat() * 0.2f);
                }
            }
            // 切完这一份后，副手没料 / 已无配方 → 两端停止使用
            ItemStack offAfterCut = player.getOffhandItem();
            if (offAfterCut.isEmpty() || getCuttingRecipes(level, offAfterCut).isEmpty()) {
                player.stopUsingItem();
                CUTTING_PLAYERS.remove(player.getUUID());
                return;
            }
        }

        // 音效/粒子保持 4t 的锯木节奏；相位同样取自会话 ⇒ 跨续用连续，不会每份断一下
        if (cutTicks % 4 != 0) return;

        ItemStack off = player.getOffhandItem();
        if (off.isEmpty()) return;

        // ★ 服务端：音效 + 粒子广播给附近玩家
        if (!level.isClientSide) {
            // ★ b2.7c 让位：结算 tick 的这一声已由上面的完成音接管（粒子照旧）⇒ 避免同 tick 双响
            if (!settlement) {
                level.playSound(null, player.blockPosition(), SoundEvents.UI_STONECUTTER_TAKE_RESULT,
                        SoundSource.PLAYERS, 0.8f,
                        1.4f + level.random.nextFloat() * 0.2f);
            }

            if (level instanceof ServerLevel serverLevel) {
                Vec3 eye = entity.getEyePosition(1f);
                Vec3 look = entity.getLookAngle();
                Vec3 spawnPos = eye.add(look.scale(0.5)).add(0, -0.3, 0);

                for (int i = 0; i < 2; i++) {
                    double angle = level.random.nextDouble() * Math.PI * 2;
                    double speed = 0.05 + level.random.nextDouble() * 0.1;

                    serverLevel.sendParticles(
                            new ItemParticleOption(ParticleTypes.ITEM, off),
                            spawnPos.x, spawnPos.y, spawnPos.z,
                            1,
                            Math.cos(angle) * speed,
                            0.15 + level.random.nextDouble() * 0.15,
                            Math.sin(angle) * speed,
                            0.0
                    );
                }
            }
        }
    }

    // ================= finishUsingItem：仅清理状态 =================

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        // ★ 结算已移到 onUseTick（按「起手 + 加工」周期）。getUseDuration() = 72000 后这里基本不会
        //   自然触发（原版只在 useItemRemaining 归零时调用，且仅服务端），保留清理只为安全。
        if (!(entity instanceof Player player)) return stack;

        CUTTING_PLAYERS.remove(player.getUUID());
        return stack;
    }

    // ================= releaseUsing：切削取消 =================

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;
        CUTTING_PLAYERS.remove(player.getUUID());
    }

    // ================= 切削执行 =================

    /** 旧签名：返回是否成功。 */
    public static boolean executeCut(Level level, Player player, ItemStack saw) {
        return executeCut(level, player, saw, false).isSuccess();
    }

    /**
     * 手锯切削一次（批量附魔时连切 N 份）。
     *
     * @param simulate true = 只判定、不消耗副手、不伤背包、不掉产物；
     *                 要求副手有可切物品且至少有一条切削配方。
     */
    public static com.alben.createhandmade.api.HandMadeResult executeCut(Level level, Player player,
                                                                         ItemStack saw, boolean simulate) {
        if (level == null || player == null || saw == null || saw.isEmpty()) {
            return com.alben.createhandmade.api.HandMadeResult.NO_INPUT;
        }
        if (level.isClientSide) {
            return com.alben.createhandmade.api.HandMadeResult.CLIENT_SIDE;
        }

        ItemStack first = player.getOffhandItem();
        if (first.isEmpty()) {
            return com.alben.createhandmade.api.HandMadeResult.NO_INPUT;
        }

        List<RecipeHolder<? extends Recipe<?>>> recipes = getCuttingRecipes(level, first);
        if (recipes.isEmpty()) {
            return com.alben.createhandmade.api.HandMadeResult.NO_RECIPE;
        }
        if (simulate) {
            return com.alben.createhandmade.api.HandMadeResult.SUCCESS;
        }

        int index = saw.getOrDefault(ModDataComponents.HAND_SAW_RECIPE_INDEX.get(), 0);
        if (index >= recipes.size()) index = 0;

        Recipe<?> recipe = recipes.get(index).value();

        // ★ 批量加工附魔：一次结算连切 N 份（2/4/8），耐久仍只扣 1 点。
        //   只作用于副手那一摞：物品一旦换了、或那摞切空，就提前停（不跨堆叠）。
        //   配置 tools.hand_saw.process_full_stack 打开时整组处理（对应 Create 的 bulkCutting）。
        int batch = fullStackBatch(level, saw, first);
        for (int i = 0; i < batch; i++) {
            ItemStack off = player.getOffhandItem();
            if (off.isEmpty() || !ItemStack.isSameItemSameComponents(off, first)) break;

            List<ItemStack> results = new ArrayList<>();
            // L3 独占配方（切削家族）与 Create 的 CuttingRecipe 一样支持多产物 / 概率产物，
            // 所以必须走 rollResults；切石（原版 StonecutterRecipe）是单产物；
            // 都不是时才退回"取第一个产物"的兜底分支。
            if (recipe instanceof HandMadeCuttingRecipe exclusive) {
                results = exclusive.rollResults(level.random);
            } else if (recipe instanceof CuttingRecipe cr) {
                results = cr.rollResults(level.random);
            } else if (recipe instanceof SingleItemRecipe sc) {
                // ★ 切石段：单产物。覆盖 L1（原版 StonecutterRecipe）与 L3（HandMadeStonecuttingRecipe）。
                //   SingleItemRecipe#getResultItem 返回的是内部 result 实例（不 copy），所以这里必须自己 copy。
                results.add(sc.getResultItem(level.registryAccess()).copy());
            } else {
                results.add(recipe.getResultItem(level.registryAccess()).copy());
            }

            // ★ 容器残留（对齐动力锯 SawBlockEntity.applyRecipe 里的
            //   input.hasCraftingRemainingItem() / getCraftingRemainingItem() 分支）。
            //   必须在 off.shrink(1) 之前取：getCraftingRemainingItem() 是 ItemStack 敏感版本，
            //   而 shrink 会把数量为 1 的副手栈清空 —— 之后再取就依赖"空栈仍记得原物品"这种实现细节。
            ItemStack craftingRemainder = off.getCraftingRemainingItem();

            off.shrink(1);

            if (!craftingRemainder.isEmpty()) {
                results.add(craftingRemainder);
            }

            for (ItemStack result : results) {
                if (result.isEmpty()) continue;
                if (!player.getInventory().add(result.copy())) {
                    player.drop(result.copy(), false);
                }
            }
        }

        saw.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
        com.alben.createhandmade.api.ToolUseEvents.post(HandMadeTool.HAND_SAW, level,
                player.blockPosition(), saw, first.copyWithCount(1));

        level.playSound(null, player.blockPosition(), SoundEvents.WOOD_BREAK,
                SoundSource.PLAYERS, 0.7f, 1.2f);
        return com.alben.createhandmade.api.HandMadeResult.SUCCESS;
    }

    /**
     * 一次切削吃几件：默认看「批量加工」附魔（1 / 2 / 4 / 8）；
     * 配置 {@code tools.hand_saw.process_full_stack} 打开时整组（对应 Create 的 {@code bulkCutting}）。
     */
    private static int fullStackBatch(Level level, ItemStack saw, ItemStack input) {
        if (ServerConfig.INSTANCE.handSawProcessFullStack.get()) {
            return Math.max(1, input.getCount());
        }
        return BatchCrafting.batchSize(level, saw);
    }

    // ================= 切削配方缓存 =================
    // getCuttingRecipes 的调用点很密：每次右键、每个切削周期、HUD、传送带逐物品、
    // 女仆行为都会调用；一次调用要遍历全套 CUTTING 配方做 matches，还要分配
    // ItemStackHandler / RecipeWrapper。这里按「输入物品」做结果缓存。
    //
    // 键里带 RecipeManager 身份：单人客户端/服务端线程各持不同的 manager，
    // 不能"manager 变了就整表清"。过滤表版本号 revision 变化（数据包/脚本重载、
    // 过滤器增删）时整表清空，键里也带上它，避免并发下旧表误命中。
    //
    // ItemStack 没有覆写 equals/hashCode（1.21.1 只有 matches / hashItemAndComponents），
    // 所以键必须用值语义比较，不能直接拿 copyWithCount(1) 的引用做键。

    private static final int CUTTING_CACHE_MAX = 512;
    private static final Map<CuttingKey, List<RecipeHolder<? extends Recipe<?>>>> CUTTING_CACHE =
            new ConcurrentHashMap<>();
    private static final Object CUTTING_CACHE_REVISION_LOCK = new Object();
    private static volatile int cuttingCacheRevision = Integer.MIN_VALUE;

    private static final class CuttingKey {
        private final RecipeManager manager;
        private final int revision;
        private final ItemStack input;
        private final int hash;

        private CuttingKey(RecipeManager manager, int revision, ItemStack input, boolean copy) {
            this.manager = manager;
            this.revision = revision;
            // 入表时拷贝一份并归一数量，防止调用方随后改动原栈；查询探测键可以省这次拷贝。
            this.input = copy ? input.copyWithCount(1) : input;
            int h = System.identityHashCode(manager);
            h = 31 * h + revision;
            h = 31 * h + ItemStack.hashItemAndComponents(this.input);
            this.hash = h;
        }

        private static CuttingKey lookup(RecipeManager manager, int revision, ItemStack input) {
            return new CuttingKey(manager, revision, input, false);
        }

        private static CuttingKey store(RecipeManager manager, int revision, ItemStack input) {
            return new CuttingKey(manager, revision, input, true);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof CuttingKey other)) return false;
            return manager == other.manager
                    && revision == other.revision
                    && ItemStack.isSameItemSameComponents(input, other.input);
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }

    public static List<RecipeHolder<? extends Recipe<?>>> getCuttingRecipes(Level level, ItemStack input) {
        if (level == null || input == null || input.isEmpty()) return List.of();

        RecipeManager manager = level.getRecipeManager();
        int revision = HandMadeRecipeFilters.revision();

        if (revision != cuttingCacheRevision) {
            synchronized (CUTTING_CACHE_REVISION_LOCK) {
                if (revision != cuttingCacheRevision) {
                    CUTTING_CACHE.clear();
                    cuttingCacheRevision = revision;
                }
            }
        }

        CuttingKey lookup = CuttingKey.lookup(manager, revision, input);
        List<RecipeHolder<? extends Recipe<?>>> cached = CUTTING_CACHE.get(lookup);
        if (cached != null) return cached;

        List<RecipeHolder<? extends Recipe<?>>> computed = Collections.unmodifiableList(
                new ArrayList<>(computeCuttingRecipes(level, input)));

        // 简单限长：条目到顶就整体清空，不做 LRU（物品种类不应无上限增长）
        if (CUTTING_CACHE.size() >= CUTTING_CACHE_MAX) {
            CUTTING_CACHE.clear();
        }
        CuttingKey storeKey = CuttingKey.store(manager, revision, input);
        List<RecipeHolder<? extends Recipe<?>>> raced = CUTTING_CACHE.putIfAbsent(storeKey, computed);
        return raced != null ? raced : computed;
    }

    /** 真正干活的部分：不缓存，只由 {@link #getCuttingRecipes} 在未命中时调用。 */
    private static List<RecipeHolder<? extends Recipe<?>>> computeCuttingRecipes(Level level, ItemStack input) {
        if (input.isEmpty()) return List.of();

        // ★ 序列组装不走配方池：它需要按「输入 + 中间物品」的组装进度解析，
        //   不是一条普通的 CUTTING 配方，保持原样。
        // Hand-only sequenced assembly (create_hand_made:hand_sequenced_assembly).
        Optional<RecipeHolder<HandMadeCuttingRecipe>> handSequenced =
                HandMadeSequencedAssemblyRecipe.getStepRecipe(level, input, HandMadeCuttingRecipe.class);
        if (handSequenced.isPresent()
                && handSequenced.get().value().getTool() == HandMadeTool.HAND_SAW) {
            return List.<RecipeHolder<? extends Recipe<?>>>of(handSequenced.get());
        }

        Optional<RecipeHolder<CuttingRecipe>> assembly = SequencedAssemblyRecipe.getRecipe(
                level, input, AllRecipeTypes.CUTTING.getType(), CuttingRecipe.class);
        if (assembly.isPresent()) {
            return List.of(assembly.get());
        }

        // L3 exclusive step: type = create_hand_made:tool_recipe, hand-saw only.
        Optional<RecipeHolder<HandMadeCuttingRecipe>> sequencedExclusive = SequencedAssemblyRecipe.getRecipe(
                level, input, HandMadeAssembly.toolRecipeType(), HandMadeCuttingRecipe.class);
        if (sequencedExclusive.isPresent()
                && sequencedExclusive.get().value().getTool() == HandMadeTool.HAND_SAW) {
            return List.<RecipeHolder<? extends Recipe<?>>>of(sequencedExclusive.get());
        }

        List<RecipeHolder<? extends Recipe<?>>> result = new ArrayList<>();

        // 只有候选配方需要匹配时才创建单槽容器与 wrapper（L3 独占 / Cutting 都可能命中）。
        ItemStackHandler handler = null;
        RecipeWrapper wrapper = null;

        // 候选集改由统一配方池提供；匹配判定仍在本类。
        // 这里用 instanceof 取出具体的 CuttingRecipe 再调 matches：
        // holder.value() 的静态类型是 Recipe<?>，其 matches 的参数是通配符捕获，
        // 无法直接接受 RecipeWrapper，而 instanceof 模式匹配能拿到确切类型，
        // 既不需要 unchecked 强转，也不会在将来类型变化时静默出错。
        for (RecipeHolder<?> holder : HandMadeRecipePool.getBaseRecipes(HandMadeTool.HAND_SAW, level)) {
            // ★ automation 过滤保留在调用方：配方池与 JEI 都不过滤这些"仅手动"配方，
            //   只有游戏内的手锯需要排除它们，行为与改造前一致。L3 独占配方同样受它管辖。
            if (AllRecipeTypes.shouldIgnoreInAutomation(holder)) continue;

            // L3 独占配方（切削家族）：只认归属手锯的那些
            if (holder.value() instanceof HandMadeCuttingRecipe exclusive) {
                if (exclusive.getTool() != HandMadeTool.HAND_SAW) continue;
                if (wrapper == null) {
                    handler = new ItemStackHandler(1);
                    handler.setStackInSlot(0, input.copyWithCount(1));
                    wrapper = new RecipeWrapper(handler);
                }
                if (!exclusive.matches(wrapper, level)) continue;
                result.add(holder);
                continue;
            }

            if (!(holder.value() instanceof CuttingRecipe cuttingRecipe)) continue;
            if (wrapper == null) {
                handler = new ItemStackHandler(1);
                handler.setStackInSlot(0, input.copyWithCount(1));
                wrapper = new RecipeWrapper(handler);
            }
            if (!cuttingRecipe.matches(wrapper, level)) continue;
            result.add(holder);
        }

        // ★ 三段式的第三段（T7 决策 1，方案 B1）：锯木段（序列组装 + 切削）**全部不命中**时，
        //   才退到切石段。这保证「锯木优先」是硬保证 —— 只要有一条切削配方匹配，就永远不会
        //   显示 / 执行切石配方（与 Create 动力锯「合并成一个候选集」的做法刻意不同，
        //   后者会让候选顺序取决于配方管理器的全局顺序）。
        //   门控（跟随 Create 的 allowStonecuttingOnSaw）在配方池里做，这里不重复判断 ——
        //   这样游戏内工具与 JEI 共用同一个门。
        if (result.isEmpty()) {
            for (RecipeHolder<?> holder : HandMadeRecipePool.getBaseRecipes(
                    HandMadeTool.HAND_SAW_STONECUTTING, level)) {
                // 用 SingleItemRecipe 而不是 StonecutterRecipe：切石段同时承载 L1（原版
                // StonecutterRecipe）与 L3（本模组的 HandMadeStonecuttingRecipe，直接继承
                // SingleItemRecipe 而非 StonecutterRecipe）。两者都是 SingleItemRecipe 的子类。
                if (!(holder.value() instanceof SingleItemRecipe stonecutting)) continue;
                // 原版切石是单输入：用 SingleRecipeInput（不是上面的 RecipeWrapper）。
                if (!stonecutting.matches(new SingleRecipeInput(input.copyWithCount(1)), level)) continue;
                result.add(holder);
            }
        }

        return result;
    }

    // ================= 整树砍伐 =================
    public static void fellTreeFromBroken(Level level, Player player, ItemStack saw,
                                           BlockPos pos, BlockState brokenState) {
        // ★ 配置开关：关闭时只破坏当前方块（原版行为）。
        //   放在任何整树扫描之前早退，零开销；不影响切削配方 / 剥皮 / 刮铜 / 去蜡。
        if (!ServerConfig.INSTANCE.enableTreeFelling.get()) return;

        if (!(level instanceof ServerLevel)) return;
        if (!SawBlockEntity.isSawable(brokenState)) return;

        if (pos.distSqr(player.blockPosition()) > 64L * 64L) return;

        TreeCutter.Tree tree = TreeCutter.findTree(level, pos, brokenState);
        if (tree != TreeCutter.NO_TREE) {
            tree.destroyBlocks(level, null, (dropPos, dropStack) -> {
                if (dropStack.isEmpty()) return;
                // ★ 交给原版掉落逻辑：位置=方块中心，无初始速度
                Block.popResource(level, dropPos, dropStack);
            });
            level.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.0f, 1.0f);
        }
    }


    // ================= 去皮 =================

    public static boolean canStrip(BlockState state, UseOnContext context) {
        return state.getToolModifiedState(context, ItemAbilities.AXE_STRIP, false) != null;
    }

    public static void stripBlock(Level level, Player player, ItemStack saw,
                                   BlockPos pos, InteractionHand hand) {
        BlockState state = level.getBlockState(pos);

        UseOnContext ctx = new UseOnContext(level, player, hand, saw,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));

        BlockState stripped = state.getToolModifiedState(ctx, ItemAbilities.AXE_STRIP, false);
        if (stripped == null) return;

        level.setBlock(pos, stripped, 11);
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, stripped));
        level.playSound(null, pos, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 1.0f, 1.0f);
        saw.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
    }

    // ================= 切换配方 =================

    /**
     * 存量数据自愈：旧版本切换回默认配方时会写入 {@code hand_saw_recipe_index = 0}，
     * 而全新手锯没有这个组件——两者外观相同却因为组件存在与否不同而无法堆叠。
     * 这里在服务端把 {@code <= 0} 的组件移除，玩家把旧手锯在背包里放一 tick 就会恢复可堆叠。
     */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity,
                              int slot, boolean selected) {
        if (level.isClientSide) return;
        Integer index = stack.get(ModDataComponents.HAND_SAW_RECIPE_INDEX.get());
        if (index != null && index <= 0) {
            stack.remove(ModDataComponents.HAND_SAW_RECIPE_INDEX.get());
        }
    }

    public static InteractionResult switchRecipe(Level level, Player player, ItemStack saw, ItemStack off) {
        if (level.isClientSide) return InteractionResult.SUCCESS;

        List<RecipeHolder<? extends Recipe<?>>> recipes = getCuttingRecipes(level, off);
        if (recipes.isEmpty()) {
            return InteractionResult.SUCCESS;   // ★ 删掉了原文文字提示
        }

        int current = saw.getOrDefault(ModDataComponents.HAND_SAW_RECIPE_INDEX.get(), 0);
        int next = (current + 1) % recipes.size();
        if (next == 0) {
            // 回到默认（序号 1）⇒ 移除组件而不是写入 0：否则会留下一份 index=0 的组件，
            // 与"全新手锯"看起来完全相同、却因为组件存在与否不同而无法堆叠。
            saw.remove(ModDataComponents.HAND_SAW_RECIPE_INDEX.get());
        } else {
            saw.set(ModDataComponents.HAND_SAW_RECIPE_INDEX.get(), next);
        }

        // ★ 删掉了"已选择：xxx（N/M）"的文字提示，只保留音效
        level.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(),
                SoundSource.PLAYERS, 0.5f, 1.4f);

        return InteractionResult.SUCCESS;
    }

    // ================= 提示 =================

    /**
     * 显示当前选中的切削配方序号。
     *
     * <p>序号存在物品组件 {@code hand_saw_recipe_index} 里（从 0 开始），但玩家看到的编号从 1 开始。
     * 组件存在与否会参与 {@code isSameItemSameComponents} 比对，所以"序号不同的手锯无法堆叠"——
     * 有了这行编号，玩家就能看出差异来源（不再额外加文字说明）。</p>
     */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int index = stack.getOrDefault(ModDataComponents.HAND_SAW_RECIPE_INDEX.get(), 0);
        tooltip.add(Component.translatable("item.create_hand_made.hand_saw.tooltip.recipe_index", index + 1)
                .withStyle(ChatFormatting.GRAY));
    }
    // ================= 斧头兜底 =================

    private InteractionResult handleAxeAction(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;

        BlockState state = level.getBlockState(pos);
        Optional<BlockState> newState = evaluateAxeAction(level, pos, player, state, context);
        if (newState.isEmpty()) return InteractionResult.PASS;

        ItemStack stack = context.getItemInHand();
        level.setBlock(pos, newState.get(), 11);
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, newState.get()));
        stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(context.getHand()));

        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private Optional<BlockState> evaluateAxeAction(Level level, BlockPos pos,
                                                   @Nullable Player player, BlockState state,
                                                   UseOnContext context) {
        Optional<BlockState> stripped = Optional.ofNullable(
                state.getToolModifiedState(context, ItemAbilities.AXE_STRIP, false));
        if (stripped.isPresent()) {
            level.playSound(player, pos, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 1.0f, 1.0f);
            return stripped;
        }

        Optional<BlockState> scraped = Optional.ofNullable(
                state.getToolModifiedState(context, ItemAbilities.AXE_SCRAPE, false));
        if (scraped.isPresent()) {
            level.playSound(player, pos, SoundEvents.AXE_SCRAPE, SoundSource.BLOCKS, 1.0f, 1.0f);
            level.levelEvent(player, 3005, pos, 0);
            return scraped;
        }

        Optional<BlockState> waxedOff = Optional.ofNullable(
                state.getToolModifiedState(context, ItemAbilities.AXE_WAX_OFF, false));
        if (waxedOff.isPresent()) {
            level.playSound(player, pos, SoundEvents.AXE_WAX_OFF, SoundSource.BLOCKS, 1.0f, 1.0f);
            level.levelEvent(player, 3004, pos, 0);
            return waxedOff;
        }

        return Optional.empty();
    }

}
