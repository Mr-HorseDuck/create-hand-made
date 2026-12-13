package com.alben.createhandmade.api;

import com.alben.createhandmade.recipe.ToolType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * 手搓工具成功完成一次加工后触发（走 {@link ToolUseEvents#TOOL_USED} 静态回调，**服务端**）。
 *
 * // PORT NOTE: Forge 版继承 net.minecraftforge.eventbus.api.Event，经由 MinecraftForge.EVENT_BUS 投递。
 * // PORT NOTE: Fabric 没有 Forge 事件总线（整个 classpath 都不含 net.minecraftforge.eventbus），
 * // PORT NOTE: 因此本类退化为纯数据对象；投递通道改为 ToolUseEvents.TOOL_USED
 * // PORT NOTE: （Fabric Event + EventFactory.createArrayBacked）。
 * // PORT NOTE: 类名、构造器参数、五个访问器、isCancelable() 的签名与语义均保持不变，
 * // PORT NOTE: 第三方只需把 @SubscribeEvent 监听换成 ToolUseEvents.TOOL_USED.register(listener)。
 *
 * <p>用途：附属模组 / KubeJS 想做"每次加工都记一笔"（统计、进度、奖励、触发连锁）时，
 * 不必再包一层写操作。事件在加工**已经生效之后**发出，属于通知性质，**不可取消**——
 * 想拦截请在调用写操作之前用查询方法（或 {@code simulate} 重载）自己判断。</p>
 *
 * <p>发出点（0.7.1.1 起）：每条加工路径成功时都会发一次，且一次加工只发一次——玩家手搓、
 * 第三方通过 {@code CreateHandMadeApi} 的写操作，两者共用同一处汇聚点。
 * 模拟调用（{@code simulate = true}）和加工失败不发。可以在配置
 * {@code [api] fire_tool_used_events} 里整体关掉（默认开）。</p>
 *
 * <p>0.7.0 及以前只覆盖"第三方通过 API 触发的加工"，监听方升级后会看到数值跳一档，属预期。</p>
 */
public class HandMadeToolUsedEvent {

    private final ToolType tool;
    private final Level level;
    private final BlockPos pos;
    private final ItemStack toolStack;
    @Nullable
    private final ItemStack target;

    public HandMadeToolUsedEvent(ToolType tool, Level level, BlockPos pos,
                                 ItemStack toolStack, @Nullable ItemStack target) {
        this.tool = tool;
        this.level = level;
        this.pos = pos.immutable();
        this.toolStack = toolStack;
        this.target = target;
    }

    /** 哪个手搓工具干的。 */
    public ToolType tool() {
        return tool;
    }

    public Level level() {
        return level;
    }

    /** 加工发生的方块位置（工作盆 / 置物台 / 传送带等）；手锯、研钵这类没有方块坐标的操作用使用者所在位置。 */
    public BlockPos pos() {
        return pos;
    }

    /** 发起加工的工具栈（可能为空栈，例如第三方场景拿不到）。 */
    public ItemStack toolStack() {
        return toolStack;
    }

    /** 被加工的目标物品；有些操作（工作盆、纯流体转移）拿不到单一目标，此时为 null。 */
    @Nullable
    public ItemStack target() {
        return target;
    }

    /**
     * // PORT NOTE: 原为 {@code @Override} 覆写 Forge {@code Event#isCancelable()}。
     * // PORT NOTE: 脱离 Forge 事件体系后不再有父类，方法名与返回值原样保留，供既有调用点继续编译。
     * 本事件不可取消。
     */
    public boolean isCancelable() {
        return false;
    }
}
