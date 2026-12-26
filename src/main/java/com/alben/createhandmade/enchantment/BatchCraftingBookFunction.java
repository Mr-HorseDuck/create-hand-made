package com.alben.createhandmade.enchantment;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.registry.ModRegistries;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * 把掉落物替换成指定等级的「批量加工」附魔书。
 *
 * <p>只由 {@link BatchCraftingLootModifier} 在内存里构造（池里的加权条目），也会写进 JSON 供调试；
 * 生成的栈与 Forge 版 {@code EnchantedBookItem.createForEnchantment(...)} 完全一致。</p>
 */
public final class BatchCraftingBookFunction extends LootItemConditionalFunction {

    /** 附魔书等级，1 起。 */
    private final int level;

    public static final Serializer<BatchCraftingBookFunction> SERIALIZER =
            new Serializer<>() {
                @Override
                public BatchCraftingBookFunction deserialize(JsonObject json, JsonDeserializationContext context,
                                                            LootItemCondition[] conditions) {
                    return new BatchCraftingBookFunction(conditions, GsonHelper.getAsInt(json, "level", 1));
                }

                @Override
                public void serialize(JsonObject json, BatchCraftingBookFunction value,
                                      JsonSerializationContext context) {
                    json.addProperty("level", value.level);
                }
            };

    public static final LootItemFunctionType TYPE = Registry.register(
            BuiltInRegistries.LOOT_FUNCTION_TYPE,
            new ResourceLocation(CreateHandMade.MODID, "batch_crafting_book"),
            new LootItemFunctionType(SERIALIZER));

    /** 空转方法，只为强制触发本类的静态初始化（即上面那行注册）。 */
    public static void ensureRegistered() {
        // 无操作：调用即完成类初始化
    }

    public BatchCraftingBookFunction(int level) {
        this(new LootItemCondition[0], level);
    }

    private BatchCraftingBookFunction(LootItemCondition[] conditions, int level) {
        super(conditions);
        this.level = level;
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        Enchantment enchantment = ModRegistries.Enchantments.BATCH_CRAFTING.get();
        if (enchantment == null) {
            return stack;   // 注册尚未完成（理论上不会发生）：原样放行
        }
        return EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(enchantment, Math.max(1, level)));
    }

    @Override
    public LootItemFunctionType getType() {
        return TYPE;
    }
}
