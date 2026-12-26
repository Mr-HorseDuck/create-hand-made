package com.alben.createhandmade.registry;

import com.alben.createhandmade.item.*;
import com.alben.createhandmade.item.renderer.BellowsItemRenderer;
import com.alben.createhandmade.item.renderer.HandSawItemRenderer;
import com.alben.createhandmade.item.renderer.InfusionGunRenderer;
import com.alben.createhandmade.item.renderer.MortarItemRenderer;
import com.alben.createhandmade.item.renderer.StirringStaffRenderer;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.tterrag.registrate.util.entry.ItemEntry;

import static com.alben.createhandmade.CreateHandMade.REGISTRATE;

/**
 * 本模组的 8 件物品。
 *
 * // PORT NOTE: Forge 版靠各物品类覆写 IClientItemExtensions#getCustomRenderer() 提供自定义
 * // PORT NOTE: 渲染器；create-fabric 里没有 IClientItemExtensions / SimpleCustomRenderer，
 * // PORT NOTE: 官方对位是把渲染器挂在注册链上：
 * // PORT NOTE:   .transform(CreateRegistrate.customRenderedItem(() -> XRenderer::new))
 * // PORT NOTE: 该调用内部等价于 onClient(...) -> EnvExecutor.runWhenOn(CLIENT, ...)，
 * // PORT NOTE: 所以 { ...Renderer } 这些客户端类在物理服务端不会被加载/链接（已核 sources）。
 * // PORT NOTE: 仅 6 个物品有自定义渲染（研钵/碾钵共用 MortarItemRenderer）；冲压锤与指杆没有。
 */
public class ModItems {

    public static final ItemEntry<PressHammerItem> PRESS_HAMMER = REGISTRATE
            .item("press_hammer", PressHammerItem::new)
            .properties(p -> p.stacksTo(1).durability(256))
            .register();

    public static final ItemEntry<MortarItem> MORTAR = REGISTRATE
            .item("mortar", MortarItem::new)
            .properties(p -> p.stacksTo(1).durability(256))
            .transform(CreateRegistrate.customRenderedItem(() -> MortarItemRenderer::new))
            .register();

    public static final ItemEntry<CrusherMortarItem> CRUSHER_MORTAR = REGISTRATE
            .item("crusher_mortar", CrusherMortarItem::new)
            .properties(p -> p.stacksTo(1).durability(512))
            .transform(CreateRegistrate.customRenderedItem(() -> MortarItemRenderer::new))
            .register();

    public static final ItemEntry<PointerItem> POINTER = REGISTRATE
            .item("pointer", PointerItem::new)
            .properties(p -> p.stacksTo(1).durability(512))
            .register();

    public static final ItemEntry<StirringStaffItem> STIRRING_STAFF = REGISTRATE
            .item("stirring_staff", StirringStaffItem::new)
            .properties(p -> p.stacksTo(1).durability(256))
            .transform(CreateRegistrate.customRenderedItem(() -> StirringStaffRenderer::new))
            .register();

    public static final ItemEntry<BellowsItem> BELLOWS = REGISTRATE
            .item("bellows", BellowsItem::new)
            .properties(p -> p.stacksTo(1).durability(256))
            .transform(CreateRegistrate.customRenderedItem(() -> BellowsItemRenderer::new))
            .register();

    public static final ItemEntry<InfusionGunItem> INFUSION_GUN = REGISTRATE
            .item("infusion_gun", InfusionGunItem::new)
            .properties(p -> p.stacksTo(1).durability(256))
            .transform(CreateRegistrate.customRenderedItem(() -> InfusionGunRenderer::new))
            .register();

    public static final ItemEntry<HandSawItem> HAND_SAW = REGISTRATE
            .item("hand_saw", HandSawItem::new)
            .properties(p -> p.stacksTo(1).durability(512))
            .transform(CreateRegistrate.customRenderedItem(() -> HandSawItemRenderer::new))
            .register();

    /** 合成手套（0.8.1 新增）：一手持套、对着置物台蓄力右键合成，本体不需要自定义渲染。 */
    public static final ItemEntry<CraftingGloveItem> CRAFTING_GLOVE = REGISTRATE
            .item("crafting_glove", CraftingGloveItem::new)
            .properties(p -> p.stacksTo(1).durability(256))
            .register();

    /**
     * // PORT NOTE: 保留空方法体以维持调用点不变；实际注册由各字段的静态初始化完成，
     * // PORT NOTE: 最后的投递由 CreateHandMade.onInitialize() 末尾的 REGISTRATE.register() 完成。
     */
    public static void register() {
    }
}
