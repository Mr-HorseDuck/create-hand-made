package com.alben.createhandmade.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import com.alben.createhandmade.util.PersistentDataHolder;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 把 {@link PersistentDataHolder} 挂到 {@code Entity} 上 —— 即 Forge {@code getPersistentData()} 的替代品。
 *
 * <p>为什么不注入 {@code addAdditionalSaveData}/{@code readAdditionalSaveData}：1.20.1 里这两个方法
 * 在 {@code Entity} 上是 <b>abstract</b>（{@code protected abstract void readAdditionalSaveData(CompoundTag)}、
 * {@code protected abstract void addAdditionalSaveData(CompoundTag)}），方法体里没有 RETURN 指令，
 * 对它们做 {@code @At("TAIL")} 注入会抛
 * {@code InvalidInjectionException: TAIL could not locate a valid RETURN in the target method}（实测崩溃过）。
 * 因此改为挂在有方法体的 {@code saveWithoutId}（RETURN 处写入）与 {@code load}（TAIL 读取）上 ——
 * 这两个是 Entity 序列化的实际入口，{@code addAdditionalSaveData}/{@code readAdditionalSaveData}
 * 只是被它们内部调用。</p>
 *
 * <p>NBT 键用命名空间前缀，避免和别的东西撞。</p>
 */
@Mixin(Entity.class)
public abstract class EntityPersistentDataMixin implements PersistentDataHolder {

    /** 存档里存放本模组自定义数据的键。 */
    @Unique
    private static final String CHM_DATA_KEY = "create_hand_made:data";

    @Unique
    private CompoundTag chm$data;

    @Override
    public CompoundTag chm$persistentData() {
        if (this.chm$data == null) {
            this.chm$data = new CompoundTag();
        }
        return this.chm$data;
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void chm$writePersistentData(CompoundTag compound, CallbackInfoReturnable<CompoundTag> cir) {
        CompoundTag out = cir.getReturnValue();
        if (out != null && this.chm$data != null && !this.chm$data.isEmpty()) {
            out.put(CHM_DATA_KEY, this.chm$data.copy());
        }
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void chm$readPersistentData(CompoundTag compound, CallbackInfo ci) {
        if (compound.contains(CHM_DATA_KEY, Tag.TAG_COMPOUND)) {
            this.chm$data = compound.getCompound(CHM_DATA_KEY).copy();
        }
    }
}
