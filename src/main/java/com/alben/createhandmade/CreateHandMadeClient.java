package com.alben.createhandmade;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import com.alben.createhandmade.client.config.HandMadeConfigScreen;


@Mod(value = CreateHandMade.MODID, dist = Dist.CLIENT)

@EventBusSubscriber(modid = CreateHandMade.MODID, value = Dist.CLIENT)
public class CreateHandMadeClient {
    public CreateHandMadeClient(ModContainer container) {


        // 配置界面：默认 NeoForge 原生界面（列表编辑器能编辑 bellows_type_overrides，且是
        // Mods → Config 的惯常入口）；Client 配置里 use_create_style=true 时改用 Create（catnip）
        // 风格 + 我们的中文标签（见 HandMadeConfigScreen）。
        container.registerExtensionPoint(IConfigScreenFactory.class, (modContainer, parent) -> {
            // 标题界面下 SERVER 配置还没加载（要进世界才有），此时 Create 风格界面读不到值，
            // 交回 NeoForge 默认界面去显示「未加载」提示。
            if (ServerConfig.SPEC.isLoaded() && ClientConfig.INSTANCE.useCreateStyle.get())
                return HandMadeConfigScreen.create(parent);

            return new ConfigurationScreen(modContainer, parent);
        });
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {

        CreateHandMade.LOGGER.info("HELLO FROM CLIENT SETUP");
        CreateHandMade.LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
    }
}
