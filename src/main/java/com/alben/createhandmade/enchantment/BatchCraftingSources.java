package com.alben.createhandmade.enchantment;

import com.alben.createhandmade.Config;
import com.alben.createhandmade.CreateHandMade;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「批量加工」附魔的三个来源开关（{@code [batch_crafting]} 组）。
 *
 * <p>1.21.1 的附魔来源由原版标签决定（{@code in_enchanting_table} / {@code tradeable}），
 * 那边靠反射改 {@code HolderSet.Named} 来开关来源。1.20.1 没有附魔数据标签，来源直接由
 * {@code Enchantment} 的三个方法决定，所以这里只做一件事：把配置读出来给调用方用。</p>
 *
 * <ul>
 *   <li>{@link #enchantingTableEnabled()} → {@code BatchCrafting.Enchant#isDiscoverable()}
 *       （附魔台可刷出 + 随机附魔战利品）；</li>
 *   <li>{@link #villagerTradesEnabled()} → {@code BatchCrafting.Enchant#isTradeable()}
 *       （图书管理员随机附魔书交易）以及 {@code BatchCraftingTrades} 的固定交易；</li>
 *   <li>{@link #chestLootEnabled()} → {@code BatchCraftingLootModifier} 的入口早退
 *       （本模组自己的宝箱战利品修饰器 {@code create_hand_made:batch_crafting_book}）。</li>
 * </ul>
 *
 * <p><b>配置未加载时一律按默认开启处理</b>（引导期 / 单元测试里 {@code ForgeConfigSpec}
 * 还没 build 完，直接读会抛异常），这样最坏情况只是「开关暂时不生效」，不会把附魔藏没了。</p>
 */
public final class BatchCraftingSources {

    /** 各来源上一次记录的状态：只在开关变化时打一条 debug，避免频繁读取刷屏。 */
    private static final Map<String, Boolean> LAST_LOGGED = new ConcurrentHashMap<>();

    private BatchCraftingSources() {
    }

    /** 附魔台 / 随机附魔战利品是否允许出现本附魔（{@code batch_crafting.enchanting_table}）。 */
    public static boolean enchantingTableEnabled() {
        return read("enchanting_table", Config.INSTANCE.batchCraftingEnchantingTable);
    }

    /** 图书管理员交易是否允许出现本附魔（{@code batch_crafting.villager_trades}）。 */
    public static boolean villagerTradesEnabled() {
        return read("villager_trades", Config.INSTANCE.batchCraftingVillagerTrades);
    }

    /** 本模组的宝箱战利品修饰器是否生效（{@code batch_crafting.chest_loot}）。 */
    public static boolean chestLootEnabled() {
        return read("chest_loot", Config.INSTANCE.batchCraftingChestLoot);
    }

    private static boolean read(String sourceName, ForgeConfigSpec.BooleanValue value) {
        boolean enabled;
        try {
            if (value == null || !Config.SPEC.isLoaded()) return true;   // 配置尚未加载：按默认开启处理
            enabled = value.get();
        } catch (Throwable t) {
            return true;   // 配置尚未加载：按默认开启处理
        }

        // ★ 稳态不能每次调用都 put：isDiscoverable/isTradeable 会被 EnchantmentHelper 反复调用
        Boolean previous = LAST_LOGGED.get(sourceName);
        if (previous == null || previous != enabled) {
            LAST_LOGGED.put(sourceName, enabled);
            CreateHandMade.LOGGER.debug("batch_crafting: source '{}' {} by config",
                    sourceName, enabled ? "enabled" : "disabled");
        }
        return enabled;
    }
}
