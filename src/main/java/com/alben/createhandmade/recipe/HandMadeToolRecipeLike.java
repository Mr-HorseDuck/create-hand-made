package com.alben.createhandmade.recipe;

import org.jetbrains.annotations.Nullable;

/**
 * 工具独占配方的公共接口：能读出「归属工具」，同时可以当手搓流水线的一步
 * （见 {@link HandMadeAssemblyStep}）。
 */
public interface HandMadeToolRecipeLike extends HandMadeAssemblyStep {

    @Nullable
    HandMadeTool getTool();
}
