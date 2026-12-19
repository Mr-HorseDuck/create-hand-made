package com.alben.createhandmade.particle;

import com.alben.createhandmade.CreateHandMade;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModParticleTypes {

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, CreateHandMade.MODID);

    public static final DeferredHolder<ParticleType<?>, ParticleType<BellowsAirParticleData>> BELLOWS_AIR =
            PARTICLE_TYPES.register("bellows_air",
                    () -> new BellowsAirParticleData().createType());

    public static void register(IEventBus modEventBus) {
        PARTICLE_TYPES.register(modEventBus);
    }

    // ★ 客户端工厂注册在 ModParticleTypesClient（独立类）。这里以前还内嵌了一个
    //   ClientEvents 订阅者注册同一个 sprite set —— 两个 @EventBusSubscriber 重复注册，
    //   当前 ParticleEngine.register 是 map.put 覆盖、不会崩，但会白建一个
    //   MutableSpriteSet；将来版本若加重复检测就是客户端启动失败。
}