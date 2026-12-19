package com.alben.createhandmade.api;

import com.alben.createhandmade.recipe.HandMadeTool;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.Event;

/**
 * 手搓工具成功完成一次加工后触发（NeoForge 事件总线，<b>服务端</b>）。
 *
 * <p>用途：附属模组 / KubeJS 想做“每次加工都记一笔”（统计、进度、奖励、触发连锁）时，
 * 不必再包一层写操作。事件在加工<b>已经生效之后</b>发出，属于通知性质，<b>不可取消</b> ——
 * 想拦截请在调用写操作之前用查询方法（或 {@code simulate} 重载）自己判断。</p>
 *
 * <p>发出点：每条加工路径成功时都会发一次，且一次加工只发一次 —— 玩家手搓、
 * 第三方通过 {@link CreateHandMadeApi} 的写操作，两者共用同一处汇聚点。
 * 模拟调用（{@code simulate = true}）和加工失败不发。可以在配置
 * {@code [api] fire_tool_used_events} 里整体关掉（默认开）。</p>
 *
 * @since 0.8.0-beta（API v3）
 */
public class HandMadeToolUsedEvent extends Event {

    private final HandMadeTool tool;
    private final Level level;
    private final BlockPos pos;
    private final ItemStack toolStack;
    private final ItemStack target;

    public HandMadeToolUsedEvent(HandMadeTool tool, Level level, BlockPos pos,
                                 ItemStack toolStack, ItemStack target) {
        this.tool = tool;
        this.level = level;
        this.pos = pos.immutable();
        this.toolStack = toolStack;
        this.target = target;
    }

    /** 哪个手搓工具干的。 */
    public HandMadeTool tool() {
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

    /** 被加工的目标物品；有些操作（工作盆、纯流体转移）拿不到单一目标，此时为 {@link ItemStack#EMPTY}。 */
    public ItemStack target() {
        return target;
    }

}
