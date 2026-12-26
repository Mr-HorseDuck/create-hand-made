package com.alben.createhandmade.api;

import com.alben.createhandmade.ServerConfig;
import com.alben.createhandmade.recipe.HandMadeTool;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * {@link HandMadeToolUsedEvent} 的唯一发射点。
 *
 * <p>事件覆盖玩家手搓与第三方通过 {@link CreateHandMadeApi} 的写操作：
 * 发射点下沉到各工具真正成功的那一步，两种来源各发一次。预演（{@code simulate = true}）
 * 永远不发。想彻底静音由配置 {@code api.fire_tool_used_events} 控制（默认 true）。</p>
 *
 * <p><b>只在服务端发射</b>：客户端调用直接 return，接入方不需要自己判 {@code isClientSide}。</p>
 *
 * <p>Fabric 订阅方式：{@code ToolUseEvents.EVENT.register(event -> { ... })}。</p>
 *
 * @since 0.8.0-beta（API v3）
 */
public final class ToolUseEvents {

    /** 事件回调接口。 */
    @FunctionalInterface
    public interface Listener {
        void onToolUsed(HandMadeToolUsedEvent event);
    }

    /** Fabric 事件：注册即订阅。 */
    public static final Event<Listener> EVENT = EventFactory.createArrayBacked(Listener.class,
            listeners -> event -> {
                for (Listener listener : listeners) {
                    listener.onToolUsed(event);
                }
            });

    private ToolUseEvents() {
    }

    /**
     * 加工成功后发事件。调用方必须是“已经真的改了世界”的那一步，预演不要调。
     *
     * @param tool      走的哪条工具路径
     * @param level     必须是服务端世界
     * @param pos       被加工的方块坐标（手锯 / 研钵这类没有方块坐标的，用使用者所在位置）
     * @param toolStack 手上的工具；没有就传 null（事件里会变成空栈）
     * @param target    被作用的物品/介质；没有就传 null（事件里会变成空栈）
     */
    public static void post(HandMadeTool tool, Level level, BlockPos pos,
                            ItemStack toolStack, ItemStack target) {
        if (level == null || level.isClientSide() || pos == null) return;
        if (!fireEnabled()) return;

        EVENT.invoker().onToolUsed(new HandMadeToolUsedEvent(
                tool, level, pos,
                toolStack != null ? toolStack : ItemStack.EMPTY,
                target != null ? target : ItemStack.EMPTY));
    }

    /** 读取配置；配置尚未加载（主菜单 / 客户端早期）时按默认 true 处理，避免这里抛异常。 */
    private static boolean fireEnabled() {
        try {
            return ServerConfig.INSTANCE.apiFireToolUsedEvents.get();
        } catch (Throwable t) {
            return true;
        }
    }
}
