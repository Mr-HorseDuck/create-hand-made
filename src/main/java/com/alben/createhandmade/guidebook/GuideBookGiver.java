package com.alben.createhandmade.guidebook;


import javax.annotation.Nullable;

import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.item.ModItems;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 帕秋莉手册的「首次进游戏送书」。
 *
 * <p>本类<b>不编译依赖 Patchouli</b>（沿用模组的「零编译依赖」约定），取书的顺序是<b>运行时动态</b>的三级兜底：</p>
 * <ol>
 *   <li><b>Patchouli 官方 API</b>：反射调 {@code vazkii.patchouli.api.PatchouliAPI.get()
 *       .getBookStack(ResourceLocation)} —— 书物品长什么样由 Patchouli 自己决定，
 *       它换物品 / 换组件我们都不用跟着改（1.20.5 之后书本绑定从 NBT 变成组件，正是靠这条兜住的）；</li>
 *   <li>{@code patchouli:guide_book} + {@code patchouli:book} <b>数据组件</b> —— API 不可用时的兜底；</li>
 *   <li>{@code create_hand_made:handbook} 这个独立物品 —— 万一以后真有模组注册了同名物品。</li>
 * </ol>
 *
 * <p>没装 Patchouli 的玩家完全无感（{@link ModList#isLoaded} 直接挡掉，连注册表都不查）。</p>
 *
 * <h2>「每人一次」是怎么判定的</h2>
 * <p>标记写在<b>玩家自己的持久数据</b>里（{@code create_hand_made:guidebook_given}），而且只有本模组会写。
 * 所以：</p>
 * <ul>
 *   <li><b>老存档 / 新装模组的服务器</b>：玩家数据里没有这个标记 → 首次登录就送；</li>
 *   <li>已经送过的玩家：标记在 → 不再送；</li>
 *   <li>换到另一个存档：那是另一份玩家数据 → 会再送一本（"每存档每人一次"）。</li>
 * </ul>
 *
 * <p><b>默认不送</b>：{@code guidebook.give_on_first_join = false}，由整合包作者决定是否开启。
 * 不开启时玩家靠「冲压锤砸书」的配方拿手册。</p>
 */
@EventBusSubscriber(modid = CreateHandMade.MODID)
public final class GuideBookGiver {

    /** 手册的资源路径（同时也是 book.json 所在目录名）。 */
    public static final String BOOK_PATH = "handbook";

    /** 手册完整 ID，喂给 Patchouli API / 写进书物品的组件。 */
    public static final ResourceLocation BOOK_ID =
            ResourceLocation.fromNamespaceAndPath(CreateHandMade.MODID, BOOK_PATH);

    /** Patchouli 用来标记"这本书是哪本"的数据组件。 */
    private static final ResourceLocation BOOK_COMPONENT_ID =
            ResourceLocation.fromNamespaceAndPath("patchouli", "book");

    /** 玩家数据里的"已经送过"标记。 */
    private static final String GIVEN_TAG = "create_hand_made:guidebook_given";

    /** 只为日志：这轮启动里第一次取书走的是哪条路。 */
    private static boolean loggedSource;
    /** 只为日志：「配置里关掉了赠送」只提醒一次。 */
    private static boolean loggedDisabled;

    private GuideBookGiver() {
    }

    // ==================== 事件 ====================

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        tryGive(player, false);
    }

    /**
     * 死亡重生 / 换维度会 Clone 一次玩家对象。
     *
     * <p>正常情况「已赠送」标记会跟着玩家数据一起复制过来，这里是兜底：
     * 万一某个整合包把玩家数据洗了，也不会因为丢标记就再也不给。</p>
     */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            tryGive(player, false);
        }
    }

    // ==================== 赠送 ====================

    /**
     * 送一本（或按标记跳过）。
     *
     * @param force true = 无视「已赠送」标记（调试命令用）
     * @return 真的发出去了一本
     */
    public static boolean tryGive(ServerPlayer player, boolean force) {

        // 配置未加载时（极端早期）按"不送"处理，别让登录事件炸掉
        if (!ServerConfig.SPEC.isLoaded()) {
            return false;
        }
        if (!force && !ServerConfig.INSTANCE.giveGuideBookOnFirstJoin.get()) {
            if (!loggedDisabled) {
                loggedDisabled = true;
                CreateHandMade.LOGGER.info(
                        "[HandMade] 配置 guidebook.give_on_first_join = false，首登不赠送手册");
            }
            return false;
        }

        CompoundTag data = player.getPersistentData();
        if (!force && data.getBoolean(GIVEN_TAG)) {
            return false;
        }

        ItemStack book = createBook();
        if (book.isEmpty()) {
            CreateHandMade.LOGGER.warn(
                    "[HandMade] Patchouli 已加载，但拿不到手册物品（book={}），跳过赠送", BOOK_ID);
            return false;
        }

        // 先打标记再给：万一给的过程中抛异常，也不会变成每次登录都刷一本
        data.putBoolean(GIVEN_TAG, true);

        if (!player.getInventory().add(book)) {
            player.drop(book, false);
        }
        player.containerMenu.broadcastChanges();
        CreateHandMade.LOGGER.info("[HandMade] 已向 {} 赠送手册《{}》",
                player.getGameProfile().getName(), BOOK_ID);
        return true;
    }

    // ==================== 造书 ====================

    /**
     * 造一本手册物品。
     *
     * <p>现在手册是<b>本模组自己的物品</b> {@code create_hand_made:handbook}（右键才去调 Patchouli 打开），
     * 所以这里不需要再问 Patchouli 要物品 —— 也就没有"组件 id 变了 / NBT 变组件"这类跨版本问题。</p>
     */
    public static ItemStack createBook() {
        return new ItemStack(ModItems.HANDBOOK.get());
    }
    // ==================== 调试 ====================

    /** 这本书是否已经发给过该玩家（调试用）。 */
    public static boolean hasBeenGiven(ServerPlayer player) {
        return player.getPersistentData().getBoolean(GIVEN_TAG);
    }

    /** 清掉"已赠送"标记，下次登录会再送一本（调试用）。 */
    public static void resetGivenFlag(@Nullable ServerPlayer player) {
        if (player == null) return;
        player.getPersistentData().remove(GIVEN_TAG);
    }
}
