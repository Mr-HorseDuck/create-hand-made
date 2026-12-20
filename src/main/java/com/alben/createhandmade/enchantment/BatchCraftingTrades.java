package com.alben.createhandmade.enchantment;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.registry.ModRegistries;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraftforge.event.village.VillagerTradesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * 让图书管理员出售「批量加工」附魔书。
 *
 * <p>原版村民交易表里，附魔书是按随机附魔生成的，本项目这个附魔虽然
 * {@code isTradeable() = true}，但要靠运气才能在书商那里刷到。这里直接塞两条
 * 固定交易，保证它稳定出现：老手（3 级）卖 I 级，大师（5 级）卖 II 级。</p>
 */
@Mod.EventBusSubscriber(modid = CreateHandMade.MODID)
public final class BatchCraftingTrades {

    /** 老手书商：I 级书。 */
    private static final int APPRENTICE_LEVEL = 3;
    /** 专家书商：II 级书。 */
    private static final int EXPERT_LEVEL = 4;
    /** 大师书商：III 级书。 */
    private static final int MASTER_LEVEL = 5;

    private BatchCraftingTrades() {}

    @SubscribeEvent
    public static void onVillagerTrades(VillagerTradesEvent event) {
        if (!BatchCraftingSources.villagerTradesEnabled()) return;   // batch_crafting.villager_trades 关闭：不加固定交易
        if (event.getType() != VillagerProfession.LIBRARIAN) return;

        Int2ObjectMap<List<VillagerTrades.ItemListing>> trades = event.getTrades();
        // 1-5 级都保证有列表，不会返回 null（见 Forge VillagerTradesEvent 文档）
        trades.get(APPRENTICE_LEVEL).add((trader, random) -> createOffer(1, 14 + random.nextInt(7), 6, 15));
        trades.get(EXPERT_LEVEL).add((trader, random) -> createOffer(2, 26 + random.nextInt(9), 4, 22));
        trades.get(MASTER_LEVEL).add((trader, random) -> createOffer(3, 42 + random.nextInt(15), 3, 30));
    }

    /** 每次 getOffer 都新建 ItemStack，避免多个村民共享同一份可被改写的栈。 */
    private static MerchantOffer createOffer(int bookLevel, int emeralds, int maxUses, int xp) {
        ItemStack price = new ItemStack(Items.EMERALD, emeralds);
        ItemStack book = EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(ModRegistries.Enchantments.BATCH_CRAFTING.get(), bookLevel));
        return new MerchantOffer(price, book, maxUses, xp, 0.05F);
    }
}
