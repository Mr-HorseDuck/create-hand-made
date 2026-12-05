package com.alben.createhandmade.compat.modmenu;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu 的入口点（{@code fabric.mod.json} 里键名 {@code modmenu}）。
 *
 * <p>只有装了 Mod Menu 的客户端才会加载这个类——Mod Menu 自己读 entrypoint 时才实例化，
 * 没装时这个类连加载都不会发生，所以 {@code compileOnly} 依赖足够，不需要
 * {@code depends}/{@code suggests}。</p>
 */
public final class CreateHandMadeModMenu implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return CreateHandMadeConfigScreen::new;
    }
}
