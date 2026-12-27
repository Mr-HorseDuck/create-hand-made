package com.alben.createhandmade.mixin;

import java.util.stream.Stream;

import com.alben.createhandmade.enchantment.BatchCraftingSources;

import net.minecraft.core.Holder;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.enchantment.Enchantment;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * 让服务端配置 {@code batch_crafting.enchanting_table} 真正生效。
 *
 * <p>26.1 的附魔台只在一处读 {@code minecraft:in_enchanting_table}：
 * {@code EnchantmentMenu#getEnchantmentList} 把 {@code HolderSet$Named#stream()} 直接喂给
 * {@code EnchantmentHelper#selectEnchantment}。这里把那个流包一层 —— 开关关掉时剔除
 * 「批量加工」，其余附魔原样通过。</p>
 *
 * <p>为什么拦这里而不是拦 {@code HolderGetter#get(TagKey)}：附魔台是唯一需要按玩家意图
 * 区别对待的场景，拦得越窄越好；改 tag 解析会波及所有读附魔 tag 的代码。</p>
 */
@Mixin(EnchantmentMenu.class)
public abstract class EnchantingTableGateMixin {

    @ModifyArg(
            method = "getEnchantmentList",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;"
                            + "selectEnchantment(Lnet/minecraft/util/RandomSource;"
                            + "Lnet/minecraft/world/item/ItemStack;"
                            + "ILjava/util/stream/Stream;)Ljava/util/List;"),
            index = 3)
    private Stream<Holder<Enchantment>> createHandMade$gateBatchCrafting(Stream<Holder<Enchantment>> candidates) {
        return BatchCraftingSources.gateOnEnchantingTable(candidates);
    }
}
