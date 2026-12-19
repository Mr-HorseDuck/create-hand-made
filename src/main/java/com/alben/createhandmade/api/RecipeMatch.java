package com.alben.createhandmade.api;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * {@link CreateHandMadeApi#findRecipeMatchFor} 的返回值：配方本体 + 它的数据包 ID。
 *
 * <p>1.21.1 的配方总是包在 {@link RecipeHolder} 里，所以这里的 {@code id} 就是
 * {@code holder.id()}（数据包配方一定非空；没有稳定 ID 的动态配方见
 * {@link #hasId()}）。</p>
 *
 * @since 0.7.1.1
 */
public record RecipeMatch(RecipeHolder<?> recipe, @Nullable ResourceLocation id) {

    /** 有稳定 ID（可以被数据包 / KubeJS 过滤器命中）。 */
    public boolean hasId() {
        return id != null;
    }
}
