package com.alben.createhandmade.enchantment;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.ServerConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup.RegistryLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 用配置控制「批量加工」附魔的两个标签来源：附魔台与图书管理员交易。
 *
 * <p>1.21.1 的附魔来源由原版标签决定（{@code in_enchanting_table} / {@code tradeable}）。
 * 本模组的数据包只把附魔直接写进这两个标签，不放进 {@code non_treasure} ——
 * 这样不会顺带出现在随机生物装备 / 村民装备等其它来源里。</p>
 *
 * <p>配置关闭时，把本附魔从对应的 {@link HolderSet} 里摘掉；重新打开时还原。
 * 触发时机有三处：</p>
 * <ul>
 *   <li>{@link TagsUpdatedEvent}（标签重载 / 建立世界）—— 此时原版刚重建标签，需要按配置再过滤一遍
 *       （配置还没加载时跳过，交给下面两个事件）；</li>
 *   <li>{@link ModConfigEvent.Loading}（配置首次加载）—— 专用服务器的标签事件比 SERVER 配置加载<b>更早</b>，
 *       冷启动要靠它兜底，否则开关白设；</li>
 *   <li>{@link ModConfigEvent.Reloading}（配置变更）—— 世界创建后改开关也能立刻生效，
 *       不用等数据包重载或重进世界。</li>
 * </ul>
 *
 * <p><b>开关在哪：</b>{@code ServerConfig} 的 {@code [batch_crafting]} 组。
 * 放在 SERVER 类型才能跟着存档走（NeoForge 原生：{@code <存档>/serverconfig/create_hand_made-server.toml}
 * 覆盖全局默认 {@code config/create_hand_made-server.toml}）。</p>
 *
 * <p><b>实现说明：</b>原版公开 API 只能读取标签，不能修改 {@code HolderSet.Named} 的内容，
 * 这里用反射调用其包级私有的 {@code bind(List)} 重新绑定。每次绑定前先快照原列表，
 * 这样"关掉再打开"能还原。失败时记录警告并保留原标签（默认开启，不影响正常游玩）。</p>
 *
 * <p><b>已知边界：</b>已经生成并缓存的村民交易列表不会被回溯重建（原版行为），
 * 只有新刷出的交易会按新开关来。</p>
 */
@EventBusSubscriber(modid = CreateHandMade.MODID)
public final class BatchCraftingSources {

    private static volatile Method bindMethod;

    /** 每个标签"原版加载时的完整列表"快照：键是标签 id。用于关闭/重新打开之间来回切换。 */
    private static final Map<ResourceLocation, List<Holder<Enchantment>>> ORIGINAL = new HashMap<>();

    private BatchCraftingSources() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        // 单人游戏里客户端线程的 CLIENT_PACKET_RECEIVED 不应重复改共享的静态数据；
        // 服务端数据加载 / 独立服务器客户端由 shouldUpdateStaticData() 放行。
        if (!event.shouldUpdateStaticData()) return;

        // 专用服务器冷启动时，标签事件（13:13:24）**早于** SERVER 配置加载完成
        // （ConfigTracker 的 "Loaded TOML config file ...-server.toml" 在同秒稍后）。
        // 此时读配置会抛异常、被 catch 成"默认开启"，开关等于白设。
        // 这一轮的过滤交给随后的 ModConfigEvent.Loading 处理。
        if (!ServerConfig.SPEC.isLoaded()) return;

        // 标签刚重建，旧快照失效
        ORIGINAL.clear();
        apply(event.getRegistryAccess());
    }

    /**
     * 配置首次加载 / 变更时也重新应用一次。
     *
     * <p>两个时机都要挂：</p>
     * <ul>
     *   <li>{@link ModConfigEvent.Loading}：修上面说的"标签事件早于配置加载"，服务器冷启动靠它兜底；</li>
     *   <li>{@link ModConfigEvent.Reloading}：世界创建后改开关立刻生效，不用等数据包重载或重进世界。</li>
     * </ul>
     *
     * <p>在 mod 总线上；只在服务端线程执行。若此时还没有服务端（标题界面），
     * 就什么都不做 —— 下次进世界 / 标签重载时会按新配置应用。</p>
     */
    @SubscribeEvent
    public static void onConfigChanged(ModConfigEvent event) {
        if (event.getConfig().getSpec() != ServerConfig.SPEC) return;

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        Runnable apply = () -> {
            try {
                apply(server.registryAccess());
            } catch (Throwable t) {
                CreateHandMade.LOGGER.warn("batch_crafting: failed to apply source toggles after config change", t);
            }
        };

        if (server.isSameThread()) {
            apply.run();
        } else {
            server.execute(apply);
        }
    }

    private static void apply(net.minecraft.core.RegistryAccess registryAccess) {
        try {
            RegistryLookup<Enchantment> lookup = registryAccess.lookupOrThrow(Registries.ENCHANTMENT);
            applyOne(lookup, EnchantmentTags.IN_ENCHANTING_TABLE, enchantingTableEnabled(), "enchanting_table");
            applyOne(lookup, EnchantmentTags.TRADEABLE, villagerTradesEnabled(), "villager_trades");
        } catch (Throwable t) {
            CreateHandMade.LOGGER.warn("batch_crafting: failed to apply source toggles to enchantment tags", t);
        }
    }

    private static boolean enchantingTableEnabled() {
        try {
            return ServerConfig.INSTANCE.batchCraftingEnchantingTable.get();
        } catch (Throwable t) {
            return true;   // 配置尚未加载：按默认开启处理
        }
    }

    private static boolean villagerTradesEnabled() {
        try {
            return ServerConfig.INSTANCE.batchCraftingVillagerTrades.get();
        } catch (Throwable t) {
            return true;
        }
    }

    /** 按开关状态把本附魔从标签里摘掉 / 放回去。 */
    private static void applyOne(RegistryLookup<Enchantment> lookup, TagKey<Enchantment> tag,
                                 boolean enabled, String sourceName) {
        lookup.get(tag).ifPresent(tagSet -> {
            ResourceLocation id = tag.location();
            List<Holder<Enchantment>> original = ORIGINAL.get(id);
            if (original == null) {
                // 标签首次处理：记下原样（含本附魔）的快照
                original = List.copyOf(tagSet.stream().toList());
                ORIGINAL.put(id, original);
            }

            boolean contained = tagSet.stream().anyMatch(holder -> holder.is(BatchCrafting.KEY));
            if (enabled == contained) return;   // 已经是想要的状态

            List<Holder<Enchantment>> target = new ArrayList<>(original);
            if (!enabled) {
                target.removeIf(holder -> holder.is(BatchCrafting.KEY));
            }

            if (rebind(tagSet, target)) {
                CreateHandMade.LOGGER.info("batch_crafting: source '{}' {} by config; #{}",
                        sourceName, enabled ? "enabled" : "disabled", id);
            }
        });
    }

    /**
     * 重新绑定一个已加载的命名标签。
     *
     * <p>{@code HolderSet.Named#bind(List)} 是包级私有方法，无法从模组包直接调用；
     * 反射缓存 {@link Method}，避免每次重载都做查找。</p>
     */
    private static boolean rebind(HolderSet.Named<Enchantment> tagSet, List<Holder<Enchantment>> kept) {
        try {
            Method method = bindMethod;
            if (method == null) {
                method = HolderSet.Named.class.getDeclaredMethod("bind", List.class);
                method.setAccessible(true);
                bindMethod = method;
            }
            method.invoke(tagSet, List.copyOf(kept));
            return true;
        } catch (Throwable t) {
            CreateHandMade.LOGGER.warn(
                    "batch_crafting: could not filter enchantment tag; the source toggle will not take effect", t);
            return false;
        }
    }
}
