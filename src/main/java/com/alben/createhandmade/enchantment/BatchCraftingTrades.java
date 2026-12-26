package com.alben.createhandmade.enchantment;

import com.alben.createhandmade.registry.ModRegistries;
import net.fabricmc.fabric.api.object.builder.v1.trade.TradeOfferHelper;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * 让图书管理员出售「批量加工」附魔书。
 *
 * <p>原版村民交易表里，附魔书是按随机附魔生成的，本项目这个附魔虽然
 * {@code isTradeable() = true}，但要靠运气才能在书商那里刷到。这里直接塞三条
 * 固定交易，保证它稳定出现：老手（3 级）卖 I 级，专家（4 级）卖 II 级，大师（5 级）卖 III 级。</p>
 *
 * // PORT NOTE: Forge 版靠 {@code @EventBusSubscriber} + {@code VillagerTradesEvent} 在运行时往
 * // PORT NOTE: 交易表里追加，并且能拿到 {@code Int2ObjectMap} 直接改。Fabric 没有交易表事件，
 * // PORT NOTE: 官方对位是 {@link TradeOfferHelper#registerVillagerOffers} —— 一次性登记「列表工厂」，
 * // PORT NOTE: 每次刷新村民交易时由 Fabric 把工厂接进原版列表。
 * // PORT NOTE: 配置开关 {@code batch_crafting.villager_trades} 因此不能在注册时判断（那时配置可能没加载，
 * // PORT NOTE: 而且改了配置就得重进存档）。改为在 getOffer 里判断并返回 null —— 原版
 * // PORT NOTE: {@code Villager#makeOffers} 会跳过 null，效果与 Forge 版「事件里直接不加」一致。
 */
public final class BatchCraftingTrades {

    /** 老手书商：I 级书。 */
    private static final int APPRENTICE_LEVEL = 3;
    /** 专家书商：II 级书。 */
    private static final int EXPERT_LEVEL = 4;
    /** 大师书商：III 级书。 */
    private static final int MASTER_LEVEL = 5;

    private static boolean registered;

    private BatchCraftingTrades() {}

    /** 登记三条固定交易。幂等，由 {@code CreateHandMade#onInitialize()} 调用一次。 */
    public static void register() {
        if (registered) return;
        registered = true;

        TradeOfferHelper.registerVillagerOffers(VillagerProfession.LIBRARIAN, APPRENTICE_LEVEL,
                listings -> listings.add(offer(1, 14, 7, 6, 15)));
        TradeOfferHelper.registerVillagerOffers(VillagerProfession.LIBRARIAN, EXPERT_LEVEL,
                listings -> listings.add(offer(2, 26, 9, 4, 22)));
        TradeOfferHelper.registerVillagerOffers(VillagerProfession.LIBRARIAN, MASTER_LEVEL,
                listings -> listings.add(offer(3, 42, 15, 3, 30)));
    }

    /**
     * 造一条交易。{@code extraEmeralds} 是随机浮动上限（对应 Forge 版的 {@code 14 + random.nextInt(7)}）。
     *
     * <p>每次 {@code getOffer} 都新建 ItemStack，避免多个村民共享同一份可被改写的栈。</p>
     */
    private static VillagerTrades.ItemListing offer(int bookLevel, int emeralds, int extraEmeralds,
                                                    int maxUses, int xp) {
        return (trader, random) -> {
            if (!BatchCraftingSources.villagerTradesEnabled()) {
                return null;   // batch_crafting.villager_trades 关闭：这条交易不出现
            }

            Enchantment enchantment = ModRegistries.Enchantments.BATCH_CRAFTING.get();
            if (enchantment == null) {
                return null;   // 附魔尚未注册（理论上不会发生）
            }

            ItemStack price = new ItemStack(Items.EMERALD, emeralds + random.nextInt(extraEmeralds));
            ItemStack book = EnchantedBookItem.createForEnchantment(
                    new EnchantmentInstance(enchantment, bookLevel));
            return new MerchantOffer(price, book, maxUses, xp, 0.05F);
        };
    }
}
