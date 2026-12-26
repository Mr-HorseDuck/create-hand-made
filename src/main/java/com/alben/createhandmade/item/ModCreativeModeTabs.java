package com.alben.createhandmade.item;

import com.alben.createhandmade.ModRegistration;
import com.alben.createhandmade.enchantment.BatchCrafting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/** 创造模式物品栏标签页。 */
public final class ModCreativeModeTabs {

    public static final ResourceKey<CreativeModeTab> CREATE_HAND_MADE_TAB_KEY =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ModRegistration.id("create_hand_made_tab"));

    public static final CreativeModeTab CREATE_HAND_MADE_TAB = CreativeModeTab
            .builder(CreativeModeTab.Row.TOP, 0)
            .title(Component.translatable("itemGroup.create_hand_made"))
            .icon(() -> new ItemStack(ModItems.POINTER))
            .displayItems((parameters, output) -> {
                output.accept(ModItems.PRESS_HAMMER);
                output.accept(ModItems.MORTAR);
                output.accept(ModItems.CRUSHER_MORTAR);
                output.accept(ModItems.POINTER);
                output.accept(ModItems.STIRRING_STAFF);
                output.accept(ModItems.INFUSION_GUN);
                output.accept(ModItems.BELLOWS);
                output.accept(ModItems.HAND_SAW);
                output.accept(ModItems.CRAFTING_GLOVE);
                output.accept(ModItems.HANDBOOK);

                // 「批量加工」附魔书 1~3 级：附魔本身是宝藏附魔（附魔台不出），
                // 正常获取靠 /enchant 与铁砧，这里给整合包作者和测试者一个直接入口。
                for (int level = 1; level <= BatchCrafting.MAX_LEVEL; level++) {
                    output.accept(batchCraftingBook(parameters.holders(), level));
                }
            })
            .build();

    /** 造一本指定等级的「批量加工」附魔书。 */
    private static ItemStack batchCraftingBook(HolderLookup.Provider holders, int level) {
        ItemStack stack = new ItemStack(Items.ENCHANTED_BOOK);
        Holder<Enchantment> enchantment = BatchCrafting.holder(holders);
        if (enchantment != null) {
            ItemEnchantments.Mutable stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
            stored.set(enchantment, level);
            stack.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
        }
        return stack;
    }

    private ModCreativeModeTabs() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, CREATE_HAND_MADE_TAB_KEY, CREATE_HAND_MADE_TAB);
    }
}
