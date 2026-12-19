package com.alben.createhandmade.enchantment;

import com.alben.createhandmade.ServerConfig;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.storage.loot.LootContext;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;

import java.util.List;

/**
 * 让「批量加工」附魔书按固定概率出现在指定宝箱战利品表里。
 *
 * <p>这是 1.20.1 的 14 张宝箱表 / 8% 概率 / I:II:III 权重 6:3:1 来源在 1.21.1 的移植。
 * 与标签来源不同，本体是一个 {@link IGlobalLootModifier}：读取查询的战利品表 id，
 * 掷概率后追加一本附魔书，受 {@code batch_crafting.chest_loot} 配置开关控制。</p>
 *
 * <p>JSON 位置：{@code data/create_hand_made/loot_modifiers/batch_crafting_book.json}；
 * 在 {@code data/neoforge/loot_modifiers/global_loot_modifiers.json} 里登记。</p>
 */
public final class BatchCraftingLootModifier implements IGlobalLootModifier {

    public static final MapCodec<BatchCraftingLootModifier> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Codec.STRING.listOf().fieldOf("tables").forGetter(m -> m.tables),
            Codec.FLOAT.fieldOf("chance").forGetter(m -> m.chance),
            Codec.INT.listOf().optionalFieldOf("levels", List.of(1)).forGetter(m -> m.levelWeights)
    ).apply(inst, BatchCraftingLootModifier::new));

    /** 生效的战利品表 id（完整字符串，如 {@code minecraft:chests/simple_dungeon}）。 */
    private final List<String> tables;

    /** 每个宝箱出书的概率，0~1。 */
    private final float chance;

    /** 各等级的权重：下标 0 = I 级、下标 1 = II 级、下标 2 = III 级…… */
    private final List<Integer> levelWeights;

    public BatchCraftingLootModifier(List<String> tables, float chance, List<Integer> levelWeights) {
        this.tables = List.copyOf(tables);
        this.chance = chance;
        this.levelWeights = List.copyOf(levelWeights);
    }

    @Override
    public ObjectArrayList<ItemStack> apply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        if (!chestLootEnabled()) return generatedLoot;

        ResourceLocation queried = context.getQueriedLootTableId();
        if (queried == null || !tables.contains(queried.toString())) return generatedLoot;

        RandomSource random = context.getRandom();
        if (random.nextFloat() >= chance) return generatedLoot;

        Holder.Reference<Enchantment> enchantment = context.getResolver()
                .get(Registries.ENCHANTMENT, BatchCrafting.KEY)
                .orElse(null);
        if (enchantment == null) return generatedLoot;

        generatedLoot.add(EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(enchantment, rollLevel(random))));
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }

    private static boolean chestLootEnabled() {
        try {
            return ServerConfig.INSTANCE.batchCraftingChestLoot.get();
        } catch (Throwable t) {
            return true;   // 配置尚未加载：按默认开启处理
        }
    }

    /** 按权重表掷等级：权重越靠后等级越高，越难出。表为空 / 全零时退回 I 级。 */
    private int rollLevel(RandomSource random) {
        int total = 0;
        for (int weight : levelWeights) {
            if (weight > 0) total += weight;
        }
        if (total <= 0) return 1;

        int roll = random.nextInt(total);
        for (int i = 0; i < levelWeights.size(); i++) {
            int weight = Math.max(0, levelWeights.get(i));
            if (roll < weight) return i + 1;
            roll -= weight;
        }
        return 1;
    }
}
