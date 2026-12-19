package com.alben.createhandmade;

import com.alben.createhandmade.enchantment.BatchCraftingLootModifier;
import com.mojang.serialization.MapCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 全局战利品修改器（GLM）的序列化器注册。
 *
 * <p>批量加工宝箱来源使用自定义 {@link IGlobalLootModifier}；1.21.1 的序列化器类型是
 * {@code MapCodec<? extends IGlobalLootModifier>}，注册在 NeoForge 的
 * {@code neoforge:global_loot_modifier_serializers} 注册表里。</p>
 */
public final class ModLootModifiers {

    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, CreateHandMade.MODID);

    static {
        SERIALIZERS.register("batch_crafting_book", () -> BatchCraftingLootModifier.CODEC);
    }

    private ModLootModifiers() {
    }

    public static void register(IEventBus modEventBus) {
        SERIALIZERS.register(modEventBus);
    }
}
