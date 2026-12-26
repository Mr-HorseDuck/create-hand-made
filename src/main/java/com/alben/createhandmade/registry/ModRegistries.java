package com.alben.createhandmade.registry;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.enchantment.BatchCrafting;
import com.alben.createhandmade.enchantment.BatchCraftingLootModifier;
import com.alben.createhandmade.item.BellowsItem;
import com.alben.createhandmade.item.CraftingGloveItem;
import com.alben.createhandmade.item.CrusherMortarItem;
import com.alben.createhandmade.item.HandSawItem;
import com.alben.createhandmade.item.InfusionGunItem;
import com.alben.createhandmade.item.MortarItem;
import com.alben.createhandmade.item.PointerItem;
import com.alben.createhandmade.item.PressHammerItem;
import com.alben.createhandmade.item.StirringStaffItem;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import io.github.fabricators_of_create.porting_lib.attributes.PortingLibAttributes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * 除物品（{@link ModItems}）以外的注册入口与属性数据，四合一。
 *
 * <ul>
 *   <li>{@link Enchantments} —— 批量加工附魔</li>
 *   <li>{@link EnchantmentCategories} —— 该附魔的自定义类别</li>
 *   <li>{@link CreativeTabs} —— 创造模式物品栏</li>
 *   <li>{@link ItemAttributes} —— 工具属性修饰（原为 Forge 事件订阅者，现为纯数据 + 一次构建）</li>
 *   <li>{@link LootModifiers} —— 宝箱战利品里的附魔书（Forge 全局战利品修饰器的 Fabric 对位）</li>
 * </ul>
 *
 * <p>物品单独留在 {@link ModItems}：它被 80 多处引用，合并没有收益。</p>
 *
 * // PORT NOTE: Forge 的 DeferredRegister / RegistryObject / @Mod.EventBusSubscriber 全部消失：
 * // PORT NOTE:   - 注册改为 BuiltInRegistries + Registry.register，在 onInitialize() 期间执行；
 * // PORT NOTE:   - 对外仍暴露 Supplier<T>，这样既有调用点的 .get() 无需改动；
 * // PORT NOTE:   - ItemAttributeModifierEvent 在 Fabric 没有对位，改为静态数据方法，
 * // PORT NOTE:     由物品类覆写 getDefaultAttributeModifiers(EquipmentSlot) 调用 modifiersFor(...)。
 */
public final class ModRegistries {

    private ModRegistries() {}

    // ==================== 批量加工附魔 ====================

    public static class Enchantments {

        public static final ResourceLocation BATCH_CRAFTING_ID =
                new ResourceLocation(CreateHandMade.MODID, "batch_crafting");

        // 延迟解析：字面量注册在 register() 里完成，静态初始化阶段不触碰注册表
        private static Enchantment BATCH_CRAFTING_VALUE;

        public static final Supplier<Enchantment> BATCH_CRAFTING = () -> BATCH_CRAFTING_VALUE;

        public static void register() {
            BATCH_CRAFTING_VALUE = Registry.register(
                    BuiltInRegistries.ENCHANTMENT, BATCH_CRAFTING_ID, new BatchCrafting.Enchant());
        }
    }

    /**
     * 全局战利品修饰器（让批量加工附魔书能从宝箱里开出来）。
     *
     * <p>Forge 侧注册的是 {@code Codec<? extends IGlobalLootModifier>}，由
     * {@code data/forge/loot_modifiers/global_loot_modifiers.json} 索引；Fabric 没有这套注册表，
     * 对位是 {@code LootTableEvents.MODIFY} 事件钩子：数据包加载时读本模组自己的
     * {@code data/create_hand_made/loot_modifiers/*.json}，命中表名的宝箱在掷骰时追加一本附魔书。
     * 详见 {@link BatchCraftingLootModifier}。</p>
     */
    public static final class LootModifiers {

        public static void register() {
            BatchCraftingLootModifier.register();
        }

        private LootModifiers() {}
    }

    /**
     * 限定「批量加工」只出现在 8 件支持批量处理的工具上：
     * 手锯 / 冲压锤 / 研钵 / 碾钵 / 风箱 / 指杆 / 搅拌杖 / 灌注枪。
     *
     * <p>PORT NOTE：1.20.1 mojmap 的 {@link EnchantmentCategory} 是枚举，没有 Forge 的
     * {@code EnchantmentCategory.create(...)}。Fabric 侧改用现成的 {@code BREAKABLE}
     * （所有可损耗物品）作为占位类别，真正的白名单在
     * {@link BatchCrafting.Enchant#canEnchant(net.minecraft.world.item.ItemStack)} 里收窄。</p>
     */
    public static final class EnchantmentCategories {

        public static final EnchantmentCategory HAND_MADE_BATCHABLE = EnchantmentCategory.BREAKABLE;

        /** 批量加工附魔允许的物品白名单（供 canEnchant 使用）。0.8.1 起扩到全部 8 件工具。 */
        public static boolean isBatchable(ItemStack stack) {
            if (stack.isEmpty()) return false;
            var item = stack.getItem();
            return item instanceof HandSawItem
                    || item instanceof PressHammerItem
                    || item instanceof MortarItem
                    || item instanceof CrusherMortarItem
                    || item instanceof BellowsItem
                    || item instanceof PointerItem
                    || item instanceof StirringStaffItem
                    || item instanceof InfusionGunItem;
        }

        private EnchantmentCategories() {}
    }

    // ==================== 创造模式物品栏 ====================

    public static class CreativeTabs {

        public static final ResourceLocation CREATE_HAND_MADE_TAB_ID =
                new ResourceLocation(CreateHandMade.MODID, "create_hand_made_tab");

        private static CreativeModeTab CREATE_HAND_MADE_TAB_VALUE;

        public static final Supplier<CreativeModeTab> CREATE_HAND_MADE_TAB = () -> CREATE_HAND_MADE_TAB_VALUE;

        public static void register() {
            // PORT NOTE: 1.20.1 vanilla 的 CreativeModeTab.builder(Row,int) 必须指定行列，
            // 直接用会和原版物品栏抢位置；Fabric API 的 FabricItemGroup.builder() 无参且自动排布。
            CREATE_HAND_MADE_TAB_VALUE = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB,
                    CREATE_HAND_MADE_TAB_ID, net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder()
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

                                // 批量加工附魔书：三个等级各摆一本，方便整合包与测试取用
                                Enchantment batch = Enchantments.BATCH_CRAFTING.get();
                                for (int level = 1; level <= batch.getMaxLevel(); level++) {
                                    output.accept(EnchantedBookItem.createForEnchantment(
                                            new EnchantmentInstance(batch, level)));
                                }
                            })
                            .build());
        }
    }

    // ==================== 工具属性修饰 ====================

    /**
     * // PORT NOTE: Forge 版是 @Mod.EventBusSubscriber + ItemAttributeModifierEvent#addModifier（追加语义）。
     * // PORT NOTE: Fabric 无该事件，改为：物品类覆写 getDefaultAttributeModifiers(EquipmentSlot) 后
     * // PORT NOTE: 把 super 的结果与本方法的结果合并（仍是追加语义）。UUID 与数值逐字保留。
     */
    public static class ItemAttributes {

        private static final UUID PRESS_HAMMER_DAMAGE = UUID.fromString("00000001-0000-0000-0000-000000000001");
        private static final UUID PRESS_HAMMER_SPEED  = UUID.fromString("00000001-0000-0000-0000-000000000002");
        private static final UUID POINTER_DAMAGE      = UUID.fromString("00000002-0000-0000-0000-000000000001");
        private static final UUID POINTER_SPEED       = UUID.fromString("00000002-0000-0000-0000-000000000002");
        private static final UUID POINTER_BLOCK_REACH = UUID.fromString("00000002-0000-0000-0000-000000000003");
        private static final UUID POINTER_ENTITY_REACH= UUID.fromString("00000002-0000-0000-0000-000000000004");
        private static final UUID STAFF_DAMAGE        = UUID.fromString("00000003-0000-0000-0000-000000000001");
        private static final UUID STAFF_SPEED         = UUID.fromString("00000003-0000-0000-0000-000000000002");
        private static final UUID STAFF_REACH         = UUID.fromString("00000003-0000-0000-0000-000000000003");
        private static final UUID SAW_DAMAGE          = UUID.fromString("00000004-0000-0000-0000-000000000001");
        private static final UUID SAW_SPEED           = UUID.fromString("00000004-0000-0000-0000-000000000002");

        /**
         * 返回该物品在该槽位应额外附加的属性修饰（不含物品自身默认值）。
         *
         * @param stack 被查询的物品栈
         * @param slot  查询槽位；只有主手/副手会产生修饰，其余槽位返回空集合
         */
        public static Multimap<Attribute, AttributeModifier> modifiersFor(ItemStack stack, EquipmentSlot slot) {
            // ★ 只对主手和副手生效，跳过护甲槽位（头盔/胸甲/护腿/靴子）
            if (slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND) {
                return ImmutableMultimap.of();
            }

            var item = stack.getItem();
            ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();

            if (item == ModItems.PRESS_HAMMER.get()) {
                builder.put(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(PRESS_HAMMER_DAMAGE, "press_hammer_damage",
                                8.0, AttributeModifier.Operation.ADDITION));
                builder.put(Attributes.ATTACK_SPEED,
                        new AttributeModifier(PRESS_HAMMER_SPEED, "press_hammer_speed",
                                -3.1, AttributeModifier.Operation.ADDITION));

            } else if (item == ModItems.POINTER.get()) {
                builder.put(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(POINTER_DAMAGE, "pointer_damage",
                                3.0, AttributeModifier.Operation.ADDITION));
                builder.put(Attributes.ATTACK_SPEED,
                        new AttributeModifier(POINTER_SPEED, "pointer_speed",
                                -1.8, AttributeModifier.Operation.ADDITION));
                builder.put(PortingLibAttributes.BLOCK_REACH,
                        new AttributeModifier(POINTER_BLOCK_REACH, "pointer_block_reach",
                                2.0, AttributeModifier.Operation.ADDITION));
                builder.put(PortingLibAttributes.ENTITY_REACH,
                        new AttributeModifier(POINTER_ENTITY_REACH, "pointer_entity_reach",
                                2.0, AttributeModifier.Operation.ADDITION));

            } else if (item == ModItems.STIRRING_STAFF.get()) {
                builder.put(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(STAFF_DAMAGE, "stirring_staff_damage",
                                5.0, AttributeModifier.Operation.ADDITION));
                builder.put(Attributes.ATTACK_SPEED,
                        new AttributeModifier(STAFF_SPEED, "stirring_staff_speed",
                                -2.5, AttributeModifier.Operation.ADDITION));
                builder.put(PortingLibAttributes.ENTITY_REACH,
                        new AttributeModifier(STAFF_REACH, "stirring_staff_reach",
                                1.0, AttributeModifier.Operation.ADDITION));

            } else if (item == ModItems.HAND_SAW.get()) {
                builder.put(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(SAW_DAMAGE, "hand_saw_damage",
                                7.0, AttributeModifier.Operation.ADDITION));
                builder.put(Attributes.ATTACK_SPEED,
                        new AttributeModifier(SAW_SPEED, "hand_saw_speed",
                                -3.1, AttributeModifier.Operation.ADDITION));

            }
            // 合成手套（0.8.1 新增）没有属性修饰：上游 CraftingGloveItem 只覆写使用逻辑，未加属性。

            return builder.build();
        }
    }
}
