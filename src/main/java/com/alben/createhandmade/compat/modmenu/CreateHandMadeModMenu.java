package com.alben.createhandmade.compat.modmenu;

import com.alben.createhandmade.client.config.ConfigScreens;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu 入口点（{@code fabric.mod.json} 里键名 {@code modmenu}）。
 *
 * <p>只有装了 Mod Menu 的客户端才会加载这个类——Mod Menu 读到 entrypoint 时才实例化，
 * 没装时这个类连加载都不会发生，所以 compileOnly 依赖足够，运行时不需要硬依赖。</p>
 */
public final class CreateHandMadeModMenu implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        // HandMadeConfigScreen 需要 (parent, categories, saveCallback, multiplayer) 四参，
        // 由 ConfigScreens.create(parent) 负责装配这四项。
        return ConfigScreens::create;
    }
}
