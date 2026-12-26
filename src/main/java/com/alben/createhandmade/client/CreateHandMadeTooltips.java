package com.alben.createhandmade.client;

import com.alben.createhandmade.item.ModItems;
import com.zurrtum.create.client.AllItemTooltips;
import net.minecraft.world.item.Item;

/**
 * 把 8 件手搓工具挂进 Create 的物品提示（tooltip）体系。
 *
 * <p>语言文件里早就写好了一整套 {@code item.create_hand_made.<tool>.tooltip.summary /
 * .conditionN / .behaviourN} 键（这是上游 NeoForge 版的写法），但 26.1 的 Create Fly 只认自己
 * 注册过的物品：{@code ItemStackMixin#appendTooltip} 会去 {@code TooltipModifier.REGISTRY}
 * 里按物品查 {@code TooltipModifier}，查不到就原样返回。所以不注册的话，那些语言键永远不会被读到，
 * 物品提示里只有名字和耐久条。</p>
 *
 * <p>{@link AllItemTooltips#register(Item, String)} 做的两件事正好就是我们要的：
 * <ol>
 *     <li>往 {@code TooltipModifier.REGISTRY} 塞一个 {@code ItemDescription.Modifier}；</li>
 *     <li>用 {@code ItemDescription.useKey(item, key)} 指定这个物品的提示键前缀，</li>
 * </ol>
 * 渲染时前缀会被补成 {@code <key>.tooltip}，再拼出 {@code .summary} / {@code .conditionN} /
 * {@code .behaviourN} —— 与语言文件里的键一一对应。样式（灰底摘要、条件→行为分组、斜体术语）
 * 全部沿用 Create 自己的实现，和原版 Create 物品提示完全一致。</p>
 *
 * <p>必须在客户端入口调用：{@code AllItemTooltips} 位于 {@code com.zurrtum.create.client} 包，
 * 专用服务端不应该触碰这个类。</p>
 */
public final class CreateHandMadeTooltips {

    /** 语言文件里这些物品的提示键统一前缀。 */
    private static final String KEY_PREFIX = "item.create_hand_made.";

    private CreateHandMadeTooltips() {
    }

    public static void register() {
        register(ModItems.PRESS_HAMMER, "press_hammer");
        register(ModItems.MORTAR, "mortar");
        register(ModItems.CRUSHER_MORTAR, "crusher_mortar");
        register(ModItems.POINTER, "pointer");
        register(ModItems.STIRRING_STAFF, "stirring_staff");
        register(ModItems.INFUSION_GUN, "infusion_gun");
        register(ModItems.BELLOWS, "bellows");
        register(ModItems.HAND_SAW, "hand_saw");
        register(ModItems.CRAFTING_GLOVE, "crafting_glove");
    }

    private static void register(Item item, String path) {
        AllItemTooltips.register(item, KEY_PREFIX + path);
    }
}
