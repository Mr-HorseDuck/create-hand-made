package com.alben.createhandmade.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * {@code Entity.hurtMarked} 那个 public 字段在 26.3 被删掉了，只剩
 * {@code protected void markHurt()}。风箱要按「这堆物品该重新同步了」的语义把那次伤害标记
 * 打上，就通过这个 accessor 调 protected 方法；字段名换方法名，行为与 26.2 的
 * {@code entity.hurtMarked = true} 完全一致（{@code markHurt()} 内部就是
 * {@code this.hurtMarked = true}）。
 */
@Mixin(Entity.class)
public interface EntityAccessor {

    @Invoker("markHurt")
    void createHandMade$markHurt();
}
