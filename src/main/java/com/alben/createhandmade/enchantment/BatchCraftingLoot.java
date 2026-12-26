package com.alben.createhandmade.enchantment;

import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.alben.createhandmade.ServerConfig;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * 「批量加工」附魔的宝箱来源。
 *
 * <p>上游（NeoForge）用一个全局战利品修改器
 * （{@code data/create_hand_made/loot_modifiers/batch_crafting_book.json} + NeoForge 的
 * {@code global_loot_modifiers.json}）往 14 张宝箱表里随机塞附魔书。Fabric 没有这套注册表，
 * 这里改为挂 {@link LootTableEvents#MODIFY_DROPS}：表生成完产物后直接往掉落列表里补一本。</p>
 *
 * <p>数值与上游一致：8% 触发率、等级权重 1 级 / 2 级 / 3 级 = 6 / 3 / 1。
 * 开关是 {@code batch_crafting.chest_loot}（{@link ServerConfig#batchCraftingChestLoot}）。</p>
 */
public final class BatchCraftingLoot {

    /** 会掉落附魔书的宝箱表，与上游 loot_modifiers/batch_crafting_book.json 的 tables 保持一致。 */
    private static final Set<Identifier> CHEST_TABLES = Set.of(
            Identifier.withDefaultNamespace("chests/simple_dungeon"),
            Identifier.withDefaultNamespace("chests/abandoned_mineshaft"),
            Identifier.withDefaultNamespace("chests/stronghold_library"),
            Identifier.withDefaultNamespace("chests/woodland_mansion"),
            Identifier.withDefaultNamespace("chests/desert_pyramid"),
            Identifier.withDefaultNamespace("chests/jungle_temple"),
            Identifier.withDefaultNamespace("chests/igloo_chest"),
            Identifier.withDefaultNamespace("chests/shipwreck_treasure"),
            Identifier.withDefaultNamespace("chests/buried_treasure"),
            Identifier.withDefaultNamespace("chests/underwater_ruin_big"),
            Identifier.withDefaultNamespace("chests/ancient_city"),
            Identifier.withDefaultNamespace("chests/nether_bridge"),
            Identifier.withDefaultNamespace("chests/bastion_treasure"),
            Identifier.withDefaultNamespace("chests/end_city_treasure"));

    private static final float CHANCE = 0.08F;

    /** 1 级 / 2 级 / 3 级的抽取权重（上游 {@code levels: [6, 3, 1]}）。 */
    private static final int[] LEVEL_WEIGHTS = { 6, 3, 1 };

    private BatchCraftingLoot() {
    }

    public static void register() {
        LootTableEvents.MODIFY_DROPS.register(BatchCraftingLoot::modifyDrops);
    }

    private static void modifyDrops(Holder<LootTable> table, LootContext context, List<ItemStack> drops) {
        if (!chestLootEnabled()) {
            return;
        }
        Identifier tableId = table.unwrapKey().map(key -> key.identifier()).orElse(null);
        if (tableId == null || !CHEST_TABLES.contains(tableId)) {
            return;
        }
        RandomSource random = context.getRandom();
        if (random.nextFloat() >= CHANCE) {
            return;
        }
        Holder<Enchantment> enchantment = BatchCrafting.holder(context.getLevel().registryAccess());
        if (enchantment == null) {
            return;
        }
        drops.add(createBook(enchantment, rollLevel(random)));
    }

    /** 按 6 : 3 : 1 的权重掷出 1 / 2 / 3 级。 */
    private static int rollLevel(RandomSource random) {
        int total = 0;
        for (int weight : LEVEL_WEIGHTS) {
            total += weight;
        }
        int roll = random.nextInt(total);
        for (int i = 0; i < LEVEL_WEIGHTS.length; i++) {
            roll -= LEVEL_WEIGHTS[i];
            if (roll < 0) {
                return i + 1;
            }
        }
        return 1;
    }

    /**
     * 造一本带指定附魔等级的附魔书。
     *
     * <p>26.x 已没有 {@code EnchantedBookItem}：附魔书写在
     * {@code DataComponents.STORED_ENCHANTMENTS} 里，
     * {@link EnchantmentHelper#setEnchantments} 会按物品自动选组件。</p>
     */
    private static ItemStack createBook(Holder<Enchantment> enchantment, int level) {
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        mutable.set(enchantment, level);
        EnchantmentHelper.setEnchantments(book, mutable.toImmutable());
        return book;
    }

    private static boolean chestLootEnabled() {
        try {
            return ServerConfig.INSTANCE.batchCraftingChestLoot.get();
        } catch (@Nullable Throwable ignored) {
            return true;
        }
    }
}
