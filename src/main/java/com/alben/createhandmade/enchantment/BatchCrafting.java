package com.alben.createhandmade.enchantment;

import javax.annotation.Nullable;

import com.alben.createhandmade.CreateHandMade;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;

/**
 * 「批量加工」附魔的读取辅助。
 *
 * <p>1.21 起附魔是<b>数据驱动</b>的：没有 {@code Enchantment} 子类、没有 {@code Rarity}、
 * 没有 {@code EnchantmentCategory}，定义在
 * {@code data/create_hand_made/enchantment/batch_crafting.json}。所以这里只做两件事：
 * 拿到 {@link Holder}、把等级换成份数。</p>
 *
 * <p>等级 → 份数：1 级 = 2 份，2 级 = 4 份，3 级 = 8 份，无附魔 = 1 份。</p>
 *
 * <p>按 {@code HolderLookup.Provider} 缓存 {@link Holder}：每个存档/维度切换一次，
 * 避免每次加工都查一次注册表（手锯 HUD 这类逐帧路径会走到）。</p>
 */
public final class BatchCrafting {

    /** 最高等级，与 {@code batch_crafting.json} 的 {@code max_level} 保持一致。 */
    public static final int MAX_LEVEL = 3;

    public static final ResourceKey<Enchantment> KEY = ResourceKey.create(
            Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath(CreateHandMade.MODID, "batch_crafting"));

    @Nullable
    private static HolderLookup.Provider cachedProvider;
    @Nullable
    private static Holder<Enchantment> cachedHolder;

    private BatchCrafting() {
    }

    /** 查附魔的 {@link Holder}；存档里没有这条附魔（例如数据包删了）时返回 null。 */
    @Nullable
    public static Holder<Enchantment> holder(HolderLookup.Provider provider) {
        if (cachedProvider == provider) {
            return cachedHolder;
        }
        Holder<Enchantment> found = provider.lookupOrThrow(Registries.ENCHANTMENT).get(KEY).orElse(null);
        cachedProvider = provider;
        cachedHolder = found;
        return found;
    }

    /**
     * 本次操作应处理的份数。
     *
     * @return 1（没有附魔）或 2/4/8
     */
    public static int batchSize(@Nullable Level level, ItemStack tool) {
        if (level == null || tool.isEmpty()) {
            return 1;
        }
        Holder<Enchantment> holder = holder(level.registryAccess());
        if (holder == null) {
            return 1;
        }
        int level_ = EnchantmentHelper.getItemEnchantmentLevel(holder, tool);
        if (level_ <= 0) {
            return 1;
        }
        return 1 << Math.min(level_, MAX_LEVEL);
    }

    /** 在「手上只有这么多个」的前提下取实际份数（至少 1）。 */
    public static int clampToAvailable(int batchSize, int available) {
        return Math.max(1, Math.min(batchSize, available));
    }
}
