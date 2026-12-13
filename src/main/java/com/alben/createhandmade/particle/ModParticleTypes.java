package com.alben.createhandmade.particle;

import com.alben.createhandmade.CreateHandMade;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * 粒子类型注册 + 客户端粒子工厂注册（同一个粒子，放同一个文件）。
 *
 * <p>Forge 的 {@code DeferredRegister} 在 Fabric 上换成直接往
 * {@link BuiltInRegistries#PARTICLE_TYPE} 里 {@code Registry.register}；
 * {@code RegisterParticleProvidersEvent} 换成
 * {@code ParticleFactoryRegistry.getInstance().register(type, provider)}（第二个参数是
 * {@code (SpriteSet) -> ParticleProvider<T>}）。</p>
 *
 * <p>两侧入口分开（都不可省）：</p>
 * <ul>
 *   <li>common：{@link #register()} —— 在 {@code CreateHandMade.onInitialize()} 里调用；</li>
 *   <li>client：{@link #registerClientFactories()} —— 在
 *       {@code CreateHandMadeClient.onInitializeClient()} 里调用，
 *       且必须在 {@code ModNetwork.registerClientListener()} 之后（粒子包会用到）。</li>
 * </ul>
 */
public class ModParticleTypes {

    /**
     * 风箱气流粒子。
     *
     * <p>类型对象在这里就先造出来（{@code Data#createType()} 不依赖注册表），
     * 真正的 {@code Registry.register} 放在 {@link #register()} 里，
     * 保证注册发生在 mod 初始化阶段而不是类加载阶段。</p>
     */
    public static final ParticleType<BellowsAirParticle.Data> BELLOWS_AIR =
            new BellowsAirParticle.Data().createType();

    private static boolean registered;

    /** common 侧注册入口（无参；原来收 {@code IEventBus}，Fabric 下不需要总线）。 */
    public static void register() {
        if (registered) return;
        registered = true;

        net.minecraft.core.Registry.register(
                BuiltInRegistries.PARTICLE_TYPE,
                new ResourceLocation(CreateHandMade.MODID, "bellows_air"),
                BELLOWS_AIR
        );
    }

    /**
     * 客户端侧：把粒子工厂挂到对应的 sprite set 上。
     *
     * <p>只能在客户端调 —— {@link ParticleFactoryRegistry} 是 client-only 类。</p>
     */
    @Environment(EnvType.CLIENT)
    public static void registerClientFactories() {
        ParticleFactoryRegistry.getInstance().register(
                BELLOWS_AIR,
                BellowsAirParticle.Provider::new
        );
    }
}
