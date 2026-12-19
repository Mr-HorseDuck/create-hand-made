package com.alben.createhandmade.recipe;

/**
 * 「能作为手搓流水线一步」的配方的最小契约 —— {@code create_hand_made:hand_sequenced_assembly}
 * 的 {@code sequence} 数组里允许出现的元素。
 *
 * <p>26.1 Create Fly 的序列组装没有 1.21 的 {@code IAssemblyRecipe} / {@code SequencedRecipe} 包装：
 * 步骤 JSON 在解码期被展开成普通 {@link net.minecraft.world.item.crafting.Recipe} 对象。
 * 所以这里用本模组自己的标记接口区分「手搓步骤」与「机器步骤（{@code create:pressing} 之类）」——
 * 后者能被解码、但本模组的工具永远查不到，写了只会原地停住。</p>
 *
 * <p>本接口<b>不含 {@code tool} 字段</b>，因此风箱（{@code bellows_recipe}，按 {@code fan_type}
 * 而不是 {@code tool} 归类）可以直接实现它；需要工具归属的 L3 家族类走
 * {@link HandMadeToolRecipeLike}（它再 {@code extends} 本接口）。</p>
 */
public interface HandMadeAssemblyStep {

    /**
     * 本步骤是否支持作为手搓流水线的一步。
     *
     * <p>目前全部为 true；保留这个方法的目的是让个别家族将来能单独关掉
     * （例如某些在序列组装里没有意义的家族），而不必改 {@code instanceof} 判定。</p>
     */
    default boolean supportsAssembly() {
        return true;
    }
}
