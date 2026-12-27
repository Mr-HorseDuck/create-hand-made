package com.alben.createhandmade.enchantment;

import java.util.stream.Stream;

import com.alben.createhandmade.ServerConfig;

import net.minecraft.core.Holder;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * 「批量加工」附魔的来源开关（附魔台 / 宝箱战利品）。
 *
 * <p>历史上这两个开关只写进了配置、没有任何运行时代码读取，等于摆设。现在：
 * <ul>
 *   <li>{@code batch_crafting.enchanting_table} —— 由
 *       {@code mixin/EnchantingTableGateMixin} 接在附魔台唯一的候选流上；</li>
 *   <li>{@code batch_crafting.chest_loot} —— 由 {@code BatchCraftingLoot} 决定是否往宝箱里塞。
 *       （原先还有 {@code villager_trades}，但 {@code minecraft:tradeable} 只在
 *       {@code VillagerTrades.bootstrap} 的注册期被读一次，运行期拦不到，已删除该键。）</li>
 * </ul>
 */
public final class BatchCraftingSources {

    private BatchCraftingSources() {
    }

    /**
     * 附魔台候选流的放行/剔除。
     *
     * <p>开关打开时原样透传（不复制流，零额外分配）；关掉时只滤掉本模组那一条，
     * 其它附魔不受影响。</p>
     */
    public static Stream<Holder<Enchantment>> gateOnEnchantingTable(Stream<Holder<Enchantment>> candidates) {
        if (ServerConfig.INSTANCE.batchCraftingEnchantingTable.get()) {
            return candidates;
        }
        return candidates.filter(holder -> !isBatchCrafting(holder));
    }

    /** 这个 {@link Holder} 是不是本模组的「批量加工」。 */
    public static boolean isBatchCrafting(Holder<Enchantment> holder) {
        return holder.unwrapKey().map(key -> key.equals(BatchCrafting.KEY)).orElse(false);
    }
}
