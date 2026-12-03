package com.alben.createhandmade.client;

import java.util.List;

import com.alben.createhandmade.CreateHandMade;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 让"手动搅拌杖"作用时工作盆里的液体动起来（原先是一个 {@code @Redirect} Mixin，现已不用）。
 *
 * <h3>为什么需要补写</h3>
 * <p>{@code BasinBlockEntity.lazyTick()} 每 10 tick（{@code SmartBlockEntity} 构造器里
 * {@code setLazyTickRate(10)}）只根据"上方是否有正在运行的机械搅拌器"来决定
 * {@code areFluidsMoving}：上方没有搅拌器时直接置 {@code false}。玩家用搅拌杖手搓时上方恰恰
 * 没有搅拌器，于是液面永远是静止的。{@code areFluidsMoving()} / {@code setAreFluidsMoving(boolean)}
 * 都是 Create 的公开方法（Create 6.0.10 的 {@code BasinBlockEntity:738/742}），所以在客户端
 * tick 末尾补写一次即可，不需要注入任何字节码。</p>
 *
 * <h3>为什么放在 {@code ClientTickEvent.Post}</h3>
 * <p>{@code lazyTick()} 在 {@code ClientLevel.tick()} 内执行（由 {@code Minecraft.tick()}
 * 里的 {@code this.level.tick(...)} 触发），而 NeoForge 的 {@code ClientTickEvent.Post}
 * （{@code ClientHooks.fireClientTickPost()}）在该方法末尾才触发，早于本帧渲染 ——
 * 所以这里的赋值一定发生在 lazyTick 之后，本帧看到的就是 {@code true}。</p>
 *
 * <h3>与 Mixin 版本的差别（有意接受）</h3>
 * <p>{@code setAreFluidsMoving} 不只是赋值，它同时把 {@code ingredientRotationSpeed}
 * 的追赶目标设成 20（{@code chase(20, .1f, Chaser.EXP)}）；而 {@code BasinBlockEntity.tick()}
 * 里 {@code ingredientRotationSpeed.tickChaser()} 又在 {@code super.tick()}（含 lazyTick）
 * <b>之后</b>执行。于是每个 lazyTick 的 tick 会先朝 0 走一步，我们在 tick 末尾再拉回 20，
 * 表现是液面转速每 10 tick 有一次很轻的起伏（实测约 19.4↔20，见开发期的对比日志），
 * 而不是 Mixin 版本那样恒定 20。同一 tick 的流体粒子判定也会按"静止"分支走一次
 * （{@code BasinBlockEntity:649} 的 1/8 概率），即每 10 tick 少一次流动粒子。
 * 换来的好处是不注入字节码、Create 内部改名也不会静默失效。</p>
 *
 * <p>上方有<b>正在运行</b>的机械搅拌器时交给 Create 自己管（原版 lazyTick 会置 true，
 * 且 mixer 自己在 {@code MechanicalMixerBlockEntity:115} 也会写），与旧 Mixin 的判定一致。</p>
 */
@EventBusSubscriber(modid = CreateHandMade.MODID, value = Dist.CLIENT)
public final class StirringAnimation {

    private StirringAnimation() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        List<BlockPos> stirring = ClientStirringState.activePositions();
        if (stirring.isEmpty())
            return;

        Level level = Minecraft.getInstance().level;
        if (level == null)
            return;

        for (BlockPos pos : stirring) {
            if (!(level.getBlockEntity(pos) instanceof BasinBlockEntity basin))
                continue;

            BlockEntity above = level.getBlockEntity(pos.above(2));
            if (above instanceof MechanicalMixerBlockEntity mixer && mixer.running)
                continue;

            if (!basin.areFluidsMoving())
                basin.setAreFluidsMoving(true);
        }
    }

    /** 断开 / 退服时清掉会话级状态，避免换存档后同坐标的盆地一直"在搅拌"。 */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientStirringState.clear();
    }
}
