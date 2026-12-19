package com.alben.createhandmade.item;

import java.lang.reflect.Method;
import java.util.function.Consumer;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.guidebook.GuideBookGiver;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * 手搓学手册（物品本体）。
 *
 * <p><b>为什么用自己的物品而不是 Patchouli 的 {@code patchouli:guide_book}</b>：</p>
 * <ul>
 *   <li>Patchouli 是<b>可选依赖</b>。用它的物品，配方里就必须挂条件——
 *       没装 Patchouli 的玩家会看到解析错误。</li>
 *   <li>自己的物品永远存在：配方无条件有效、JEI 可见；没装 Patchouli 时它只是一本"打不开的书"，
 *       悬停有提示，日志干净。</li>
 * </ul>
 *
 * <p>打开书本走 Patchouli 的<b>服务端</b>入口
 * {@code PatchouliAPI.get().openBookGUI(ServerPlayer, Identifier)}（它自己发打开界面的包），
 * 所以不需要客户端类、也不需要编译依赖。</p>
 */
public class HandbookItem extends Item {

    public HandbookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            openBook(serverPlayer);
        }
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS_SERVER;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        if (!FabricLoader.getInstance().isModLoaded("patchouli")) {
            tooltip.accept(Component.translatable("item.create_hand_made.handbook.no_patchouli")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    /** 反射调 Patchouli 的服务端开书入口；没装 / API 未就绪时静默失败。 */
    public static void openBook(ServerPlayer player) {
        try {
            Class<?> apiClass = Class.forName("vazkii.patchouli.api.PatchouliAPI");
            Object api = apiClass.getMethod("get").invoke(null);
            if (api == null) return;

            Class<?> apiInterface = Class.forName("vazkii.patchouli.api.PatchouliAPI$IPatchouliAPI");
            if (Boolean.TRUE.equals(apiInterface.getMethod("isStub").invoke(api))) return;

            Method open = apiInterface.getMethod("openBookGUI", ServerPlayer.class, Identifier.class);
            open.invoke(api, player, GuideBookGiver.BOOK_ID);
        } catch (Throwable t) {
            CreateHandMade.LOGGER.debug("[HandMade] 打开手册失败（Patchouli 不可用？）", t);
        }
    }
}
