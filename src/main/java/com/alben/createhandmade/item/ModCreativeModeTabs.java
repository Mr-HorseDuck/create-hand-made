package com.alben.createhandmade.item;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.enchantment.BatchCrafting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModCreativeModeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CreateHandMade.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CREATE_HAND_MADE_TAB =
            CREATIVE_MODE_TABS.register("create_hand_made_tab", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.create_hand_made"))
                    .icon(() -> new ItemStack(ModItems.POINTER.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.PRESS_HAMMER.get());
                        output.accept(ModItems.MORTAR.get());
                        output.accept(ModItems.CRUSHER_MORTAR.get());
                        output.accept(ModItems.POINTER.get());
                        output.accept(ModItems.STIRRING_STAFF.get());
                        output.accept(ModItems.INFUSION_GUN.get());
                        output.accept(ModItems.BELLOWS.get());
                        output.accept(ModItems.HAND_SAW.get());
                        output.accept(ModItems.CRAFTING_GLOVE.get());
                        output.accept(ModItems.HANDBOOK.get());

                        // 「批量加工」附魔书 1~3 级：附魔本身是宝藏附魔（附魔台不出），
                        // 正常获取靠 /enchant 与铁砧，这里给整合包作者和测试者一个直接入口。
                        for (int level = 1; level <= BatchCrafting.MAX_LEVEL; level++) {
                            output.accept(batchCraftingBook(parameters.holders(), level));
                        }
                    })
                    .build());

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

    public static void register(IEventBus eventBus) {
        CREATIVE_MODE_TABS.register(eventBus);
    }
}