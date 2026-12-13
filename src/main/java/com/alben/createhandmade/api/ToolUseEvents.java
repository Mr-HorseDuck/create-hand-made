package com.alben.createhandmade.api;

import com.alben.createhandmade.Config;
import com.alben.createhandmade.recipe.ToolType;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * {@link HandMadeToolUsedEvent} 的唯一发射点。
 *
 * <p>0.7.0 及以前，事件只在 {@link CreateHandMadeApi} 的写操作成功后发——也就是"只有第三方
 * 通过 API 触发的加工"能被监听到，玩家自己手搓用工具不会发。0.7.1.1 起把发射点下沉到
 * 各工具真正成功的那一步（{@code PressHammerItem.tryPressBasin} 之类），于是两种来源都会发：</p>
 *
 * <ul>
 *   <li>玩家手搓；</li>
 *   <li>第三方通过 {@link CreateHandMadeApi} 的写操作。</li>
 * </ul>
 *
 * <p>预演（{@code simulate = true}）永远不发。想彻底静音由配置
 * {@code [api] fire_tool_used_events} 控制（默认 true）。</p>
 *
 * <p><b>只在服务端发射</b>：客户端调用直接 return，接入方不需要自己判 {@code isClientSide}。</p>
 *
 * @since 0.7.1.1
 */
public final class ToolUseEvents {

    /**
     * 监听器合同。
     *
     * // PORT NOTE: Forge 版用 {@code @SubscribeEvent} + MinecraftForge.EVENT_BUS 分发；
     * // PORT NOTE: Fabric 上改成一个普通的函数式接口 + 静态 Event 字段。接入方这么写：
     * // PORT NOTE:   ToolUseEvents.TOOL_USED.register(e -> ...);
     * // PORT NOTE: 返回的 Event 同样支持 .register(Identifier, listener) 做可移除/可覆盖的注册。
     */
    @FunctionalInterface
    public interface Listener {
        void onToolUsed(HandMadeToolUsedEvent event);
    }

    /**
     * 全局唯一的工具使用回调。按注册顺序依次调用所有监听器；任何一个抛异常都会中断后续监听器，
     * 因此监听器内部请自行 try/catch。
     */
    public static final Event<Listener> TOOL_USED = EventFactory.createArrayBacked(Listener.class,
            listeners -> event -> {
                for (Listener listener : listeners) {
                    listener.onToolUsed(event);
                }
            });

    private ToolUseEvents() {
    }

    /**
     * 加工成功后发事件。调用方必须是"已经真的改了世界"的那一步，预演不要调。
     *
     * @param tool      走的哪条工具路径
     * @param level     必须是服务端世界
     * @param pos       被加工的方块坐标（手锯 / 研钵这类没有方块坐标的，用使用者所在位置）
     * @param toolStack 手上的工具；没有就传 null（事件里会变成空栈）
     * @param target    被作用的物品/介质；没有就传 null
     */
    public static void post(ToolType tool, Level level, BlockPos pos,
                            @Nullable ItemStack toolStack, @Nullable ItemStack target) {
        if (level == null || level.isClientSide || pos == null) return;
        if (!Config.INSTANCE.apiFireToolUsedEvents.get()) return;

        TOOL_USED.invoker().onToolUsed(new HandMadeToolUsedEvent(
                tool, level, pos,
                toolStack != null ? toolStack : ItemStack.EMPTY,
                target));
    }
}