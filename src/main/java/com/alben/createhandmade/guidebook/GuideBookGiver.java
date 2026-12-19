package com.alben.createhandmade.guidebook;

import org.jetbrains.annotations.Nullable;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.item.ModItems;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;

/**
 * 帕秋莉手册的「首次进游戏送书」。
 *
 * <p>本类<b>不编译依赖 Patchouli</b>：手册是本模组自己的物品 {@code create_hand_made:handbook}
 * （右键才去调 Patchouli 打开），所以这里不需要再问 Patchouli 要物品。</p>
 *
 * <h2>「每人一次」是怎么判定的</h2>
 * <p>标记写在<b>玩家自己的持久数据</b>里：Fabric 没有 NeoForge 的 {@code player.getPersistentData()}，
 * 这里改用原版玩家实体的计分板标签（{@code Tags} NBT 列表，{@code addTag}/{@code entityTags}/{@code removeTag}）。
 * 它随玩家实体一同存盘、跨重登保留，并在重生 / 换维度时由 {@code Entity.restoreFrom} 自动复制。所以：</p>
 * <ul>
 *   <li><b>老存档 / 新装模组的服务器</b>：玩家数据里没有这个标记 → 首次登录就送；</li>
 *   <li>已经送过的玩家：标记在 → 不再送；</li>
 *   <li>换到另一个存档：那是另一份玩家数据 → 会再送一本（"每存档每人一次"）。</li>
 * </ul>
 *
 * <p><b>默认不送</b>：{@code guidebook.give_on_first_join = false}，由整合包作者决定是否开启。
 * 不开启时玩家靠「冲压锤砸书」的配方拿手册。</p>
 */
public final class GuideBookGiver {

    /** 手册的资源路径（同时也是 book.json 所在目录名）。 */
    public static final String BOOK_PATH = "handbook";

    /** 手册完整 ID，喂给 Patchouli API / 写进书物品的组件。 */
    public static final Identifier BOOK_ID =
            Identifier.fromNamespaceAndPath(CreateHandMade.MODID, BOOK_PATH);

    /** 玩家计分板标签里的"已经送过"标记。 */
    private static final String GIVEN_TAG = "create_hand_made:guidebook_given";

    /** 只为日志：「配置里关掉了赠送」只提醒一次。 */
    private static boolean loggedDisabled;

    private GuideBookGiver() {
    }

    /** 事件接线（在模组入口调用一次）。 */
    public static void register() {
        ServerPlayerEvents.JOIN.register(GuideBookGiver::onPlayerLoggedIn);

        // 换维度会在服务端 Clone 一次玩家对象：alive=true 表示旧玩家还活着（非死亡）。
        // 正常情况「已赠送」标记会跟着玩家数据一起复制过来，这里是兜底。
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (!alive) return;
            tryGive(newPlayer, false);
        });
    }

    // ==================== 事件 ====================

    public static void onPlayerLoggedIn(ServerPlayer player) {
        tryGive(player, false);
    }

    // ==================== 赠送 ====================

    /**
     * 送一本（或按标记跳过）。
     *
     * @param force true = 无视「已赠送」标记（调试命令用）
     * @return 真的发出去了一本
     */
    public static boolean tryGive(ServerPlayer player, boolean force) {
        if (!force && !ServerConfig.INSTANCE.giveGuideBookOnFirstJoin.get()) {
            if (!loggedDisabled) {
                loggedDisabled = true;
                CreateHandMade.LOGGER.info(
                        "[HandMade] 配置 guidebook.give_on_first_join = false，首登不赠送手册");
            }
            return false;
        }

        if (!force && hasBeenGiven(player)) {
            return false;
        }

        ItemStack book = createBook();
        if (book.isEmpty()) {
            CreateHandMade.LOGGER.warn(
                    "[HandMade] 拿不到手册物品（book={}），跳过赠送", BOOK_ID);
            return false;
        }

        // 先打标记再给：万一给的过程中抛异常，也不会变成每次登录都刷一本
        player.addTag(GIVEN_TAG);

        if (!player.getInventory().add(book)) {
            player.drop(book, false, Prediction.SERVER_ONLY);
        }
        player.containerMenu.broadcastChanges();
        CreateHandMade.LOGGER.info("[HandMade] 已向 {} 赠送手册《{}》",
                player.getName().getString(), BOOK_ID);
        return true;
    }

    // ==================== 造书 ====================

    /** 造一本手册物品。 */
    public static ItemStack createBook() {
        return new ItemStack(ModItems.HANDBOOK);
    }

    // ==================== 调试 ====================

    /** 这本书是否已经发给过该玩家（调试用）。 */
    public static boolean hasBeenGiven(ServerPlayer player) {
        return player.entityTags().contains(GIVEN_TAG);
    }

    /** 清掉"已赠送"标记，下次登录会再送一本（调试用）。 */
    public static void resetGivenFlag(@Nullable ServerPlayer player) {
        if (player == null) return;
        player.removeTag(GIVEN_TAG);
    }
}
