package com.alben.createhandmade.enchantment;

import com.alben.createhandmade.CreateHandMade;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.Serializer;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

/**
 * 宝箱战利品来源开关（{@code batch_crafting.chest_loot}）的战利品条件。
 *
 * <p>Forge 版是在 {@code IGlobalLootModifier#apply} 的入口早退；Fabric 侧没有那个入口，
 * 改成挂在池上的条件 —— <b>每次掷战利品时才读配置</b>，所以热重载配置立刻生效，
 * 与 Forge 版的时机一致（不是数据包重载时定死）。</p>
 */
public final class BatchCraftingChestLootCondition implements LootItemCondition {

    public static final Serializer<BatchCraftingChestLootCondition> SERIALIZER =
            new Serializer<>() {
                @Override
                public BatchCraftingChestLootCondition deserialize(JsonObject json, JsonDeserializationContext context) {
                    return new BatchCraftingChestLootCondition();
                }

                @Override
                public void serialize(JsonObject json, BatchCraftingChestLootCondition value,
                                      JsonSerializationContext context) {
                    // 无字段
                }
            };

    public static final LootItemConditionType TYPE = Registry.register(
            BuiltInRegistries.LOOT_CONDITION_TYPE,
            new ResourceLocation(CreateHandMade.MODID, "batch_crafting_chest_loot"),
            new LootItemConditionType(SERIALIZER));

    public BatchCraftingChestLootCondition() {
    }

    /** 空转方法，只为强制触发本类的静态初始化（即 TYPE 那行注册）。 */
    public static void ensureRegistered() {
        // 无操作：调用即完成类初始化
    }

    @Override
    public LootItemConditionType getType() {
        return TYPE;
    }

    @Override
    public boolean test(LootContext context) {
        return BatchCraftingSources.chestLootEnabled();
    }
}
