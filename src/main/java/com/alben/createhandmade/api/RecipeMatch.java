package com.alben.createhandmade.api;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * {@link CreateHandMadeApi#findRecipeMatchFor} 的返回值：配方本体 + 它的数据包 ID。
 *
 * @since 0.7.1.1
 */
public record RecipeMatch(RecipeHolder<?> recipe, @Nullable Identifier id) {

    /** 有稳定 ID（可以被数据包 / KubeJS 过滤器命中）。 */
    public boolean hasId() {
        return id != null;
    }
}
