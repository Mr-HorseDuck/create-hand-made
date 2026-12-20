package com.alben.createhandmade.enchantment;

import com.alben.createhandmade.registry.ModRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 让「批量加工」附魔书出现在指定宝箱战利品表里。
 *
 * <p>1.20.1 的 Forge 没有"往掉落物里塞物品"的内置修改器，所以要自己写一个
 * {@link IGlobalLootModifier}：读取战利品表 id、按概率决定是否追加一本附魔书。</p>
 *
 * <p>用独立实现而不是继承 {@code LootModifier}：基类强制要求 JSON 里带非空的
 * {@code conditions} 数组，而这里表与概率本来就是我们自己的字段，没必要再叠一层。</p>
 *
 * <p>JSON 位置：{@code data/create_hand_made/loot_modifiers/*.json}，并在
 * {@code data/forge/loot_modifiers/global_loot_modifiers.json} 里登记。</p>
 */
public final class BatchCraftingLootModifier implements IGlobalLootModifier {

    public static final Codec<BatchCraftingLootModifier> CODEC = RecordCodecBuilder.create(inst -> inst.group(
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

    @NotNull
    @Override
    public ObjectArrayList<ItemStack> apply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        // batch_crafting.chest_loot 关闭时直接放行原战利品表（不改概率、不追加）
        if (!BatchCraftingSources.chestLootEnabled()) return generatedLoot;

        ResourceLocation queried = context.getQueriedLootTableId();
        if (queried == null || !tables.contains(queried.toString())) return generatedLoot;

        RandomSource random = context.getRandom();
        if (random.nextFloat() >= chance) return generatedLoot;

        generatedLoot.add(createBook(random));
        return generatedLoot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }

    private ItemStack createBook(RandomSource random) {
        Enchantment enchantment = ModRegistries.Enchantments.BATCH_CRAFTING.get();
        return EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(enchantment, rollLevel(random)));
    }

    /** 按权重表掷等级：权重越靠后等级越高，越难出。表为空/全零时退回 I 级。 */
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
