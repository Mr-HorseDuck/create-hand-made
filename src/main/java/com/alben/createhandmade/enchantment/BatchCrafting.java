package com.alben.createhandmade.enchantment;

import com.alben.createhandmade.registry.ModRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * 批量加工附魔 + 工具侧辅助，二合一。
 *
 * <p>等级 → 份数：1 级 = 2 份，2 级 = 4 份，3 级 = 8 份，无附魔 = 1 份。</p>
 */
public final class BatchCrafting {

    private BatchCrafting() {}

    /**
     * 读取手持物品上的批量附魔等级，返回本次应处理的最大份数。
     */
    public static int getBatchSize(ItemStack stack) {
        if (stack.isEmpty()) return 1;
        int level = net.minecraft.world.item.enchantment.EnchantmentHelper
                .getItemEnchantmentLevel(ModRegistries.Enchantments.BATCH_CRAFTING.get(), stack);
        if (level <= 0) return 1;
        return 1 << level;   // 2^level：1→2, 2→4, 3→8
    }

    /**
     * 在可处理数量限制下取实际份数。
     */
    public static int clampToAvailable(int batchSize, int available) {
        return Math.min(batchSize, available);
    }

    /**
     * 批量加工附魔本体。
     *
     * <p>非宝藏附魔：附魔台可以刷出，也能从宝箱 / 交易 / 钓鱼 / 掠夺获得。
     * 三个来源分别受 {@code [batch_crafting]} 配置组的开关控制
     * （见 {@link BatchCraftingSources}）：{@code enchanting_table} 管附魔台与随机附魔战利品，
     * {@code villager_trades} 管图书管理员交易，{@code chest_loot} 管本模组的宝箱战利品修饰器。</p>
     */
    public static class Enchant extends Enchantment {

        public Enchant() {
            super(Rarity.UNCOMMON,
                    ModRegistries.EnchantmentCategories.HAND_MADE_BATCHABLE,
                    new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND});
        }

        @Override
        public boolean canEnchant(ItemStack stack) {
            // PORT NOTE: 1.20.1 无自定义 EnchantmentCategory，白名单在此收窄。
            return ModRegistries.EnchantmentCategories.isBatchable(stack);
        }

        @Override
        public int getMaxLevel() {
            return 3;
        }

        @Override
        public int getMinCost(int level) {
            return 15 + (level - 1) * 9;
        }

        @Override
        public int getMaxCost(int level) {
            return 60 + (level - 1) * 9;
        }

        /** 始终不是宝藏附魔（与 1.21 的 non_treasure 标签一致）。 */
        @Override
        public boolean isTreasureOnly() {
            return false;
        }

        /**
         * 是否可村民交易：受 {@code batch_crafting.villager_trades} 开关控制
         * （原版图书管理员的随机附魔书交易会过滤掉 {@code isTradeable() == false} 的附魔）。
         */
        @Override
        public boolean isTradeable() {
            return BatchCraftingSources.villagerTradesEnabled();
        }

        /**
         * 是否可被发现：受 {@code batch_crafting.enchanting_table} 开关控制
         * （附魔台候选与随机附魔战利品都会过滤掉 {@code isDiscoverable() == false} 的附魔）。
         */
        @Override
        public boolean isDiscoverable() {
            return BatchCraftingSources.enchantingTableEnabled();
        }
    }
}
