package com.alben.createhandmade.command;

import java.util.Collection;
import java.util.List;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.guidebook.GuideBookGiver;
import com.mojang.brigadier.CommandDispatcher;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /chm} 命令树（目前只有手册相关的那一支）。
 *
 * <p>只搬了 {@code book}：{@code /chm config}（打开配置界面）与 {@code /chm reload}（重载 SERVER 配置）
 * 依赖的客户端包 / 配置重载通道在 1.21.1 这边没有对应实现，等需要时再补。</p>
 *
 * <p>权限：整支 {@code book} 要求等级 2（给物品属于作弊类操作）。Brigadier 在<b>解析阶段</b>
 * 就会对沿途每个节点调 {@code canUse}，所以父节点这一道门一关，子树（{@code reset}、{@code targets}）
 * 的补全和用法提示也一起隐藏，不必逐个再写 {@code requires}。</p>
 */
@EventBusSubscriber(modid = CreateHandMade.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class HandMadeCommands {

    private HandMadeCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        // ★ 查重：/chm 可能被其他模组占用
        if (dispatcher.getRoot().getChild("chm") != null) {
            CreateHandMade.LOGGER.warn(
                    "[HandMade] Command '/chm' already taken by another mod, skipping registration.");
            return;
        }

        dispatcher.register(
                Commands.literal("chm")
                        .then(Commands.literal("book")
                                .requires(src -> src.hasPermission(2))
                                // /chm book           → 给自己
                                .executes(ctx -> giveBook(ctx.getSource(), self(ctx.getSource())))
                                // /chm book reset [玩家们] → 清掉「已赠送」标记，下次登录重新送
                                .then(Commands.literal("reset")
                                        .executes(ctx -> resetBook(ctx.getSource(), self(ctx.getSource())))
                                        .then(Commands.argument("targets", EntityArgument.players())
                                                .executes(ctx -> resetBook(ctx.getSource(),
                                                        EntityArgument.getPlayers(ctx, "targets")))))
                                // /chm book <玩家们>  → 批量补发（老存档统一补书用 @a）
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(ctx -> giveBook(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "targets")))))
        );
    }

    /** 命令执行者自己（控制台没有玩家，返回空集合）。 */
    private static Collection<ServerPlayer> self(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player == null ? List.of() : List.of(player);
    }

    /**
     * 手动发手册（补发用）。
     *
     * <p>无视「已赠送」标记，所以老存档 / 老服务器想统一补书，直接 {@code /chm book @a}。
     * 日志里会打印书物品是从哪来的（PatchouliAPI / 组件 / 独立物品）。</p>
     */
    private static int giveBook(CommandSourceStack source, Collection<ServerPlayer> targets) {
        if (targets.isEmpty()) {
            source.sendFailure(Component.translatable("command.create_hand_made.config.player_only"));
            return 0;
        }

        int given = 0;
        for (ServerPlayer target : targets) {
            if (GuideBookGiver.tryGive(target, true)) {
                given++;
            }
        }
        if (given == 0) {
            source.sendFailure(Component.translatable("command.create_hand_made.book.failed"));
            return 0;
        }
        int count = given;
        source.sendSuccess(() -> Component.translatable("command.create_hand_made.book.success", count), true);
        return count;
    }

    /**
     * 清掉「已赠送」标记：下次登录会重新送一本。
     *
     * <p>用于「玩家说没收到 / 数据被别的模组洗过」这类情况，也可以先 reset 再 book 一步到位。</p>
     */
    private static int resetBook(CommandSourceStack source, Collection<ServerPlayer> targets) {
        if (targets.isEmpty()) {
            source.sendFailure(Component.translatable("command.create_hand_made.config.player_only"));
            return 0;
        }
        int cleared = 0;
        for (ServerPlayer target : targets) {
            if (GuideBookGiver.hasBeenGiven(target)) {
                GuideBookGiver.resetGivenFlag(target);
                cleared++;
            }
        }
        int count = cleared;
        source.sendSuccess(() -> Component.translatable("command.create_hand_made.book.reset", count), true);
        return count;
    }
}
