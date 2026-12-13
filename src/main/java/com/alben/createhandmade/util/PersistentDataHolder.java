package com.alben.createhandmade.util;

import net.minecraft.nbt.CompoundTag;

/**
 * 给 {@code Entity} 补一个「持久化自定义数据」的口子。
 *
 * <p>PORT NOTE（Forge → Fabric）：Forge 给所有实体加了 {@code getPersistentData()}，
 * 返回的 {@code CompoundTag} 会自动跟着实体存进/读出 NBT。Fabric 完全没有这个机制，
 * 而本模组只有「手册已赠送」这一个标记需要它（{@code GuideBookGiver}）。</p>
 *
 * <p>做法：{@code EntityPersistentDataMixin} 把本接口加到 {@code Entity} 上，并在
 * {@code saveWithoutId} 的 RETURN 处写入、{@code load} 的 TAIL 处读出
 * 键 {@code create_hand_made:data}（不能挂 abstract 的 addAdditionalSaveData/readAdditionalSaveData，
 * 见该 mixin 的注释）。语义与 Forge 版一致：按实体、随存档保存，
 * 换存档 = 另一份数据（"每存档每人一次"）。</p>
 *
 * <p>⚠ 本接口<b>不能</b>放在 {@code com.alben.createhandmade.mixin} 包里：mixin 配置把
 * {@code com.alben.createhandmade.mixin.*} 整个包声明为 mixin 包，包内普通类被别的类直接引用会抛
 * {@code IllegalClassLoadError: ... is in a defined mixin package ... and cannot be referenced directly}。
 * 所以它住在 {@code util} 包。</p>
 *
 * <p>用 {@code instanceof} 判断即可，服务端任何 {@code ServerPlayer} 都是它的实例。</p>
 */
public interface PersistentDataHolder {

    /** 拿到（必要时创建）该实体的持久化自定义数据。永不返回 null。 */
    CompoundTag chm$persistentData();
}
