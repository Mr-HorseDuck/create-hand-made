package com.alben.createhandmade.recipe;

import com.simibubi.create.content.processing.sequenced.IAssemblyRecipe;
import com.simibubi.create.foundation.fluid.FluidIngredient;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.List;

/**
 * 「能作为手搓流水线一步」的配方的最小契约 —— {@code create_hand_made:hand_sequenced_assembly}
 * 的 {@code sequence} 数组里允许出现的元素。
 *
 * <h2>为什么要有这一层（而不是直接用 Create 的 {@link IAssemblyRecipe}）</h2>
 * <p>Create 的 {@code SequencedRecipe} 只要求「{@code ProcessingRecipe} +
 * {@link IAssemblyRecipe}」，光按这个口径，整合包作者也能把 {@code create:pressing} 之类
 * <b>机器步骤</b>塞进我们的流水线 —— 而我们这个 recipe type 的桶只有手搓工具会查
 * （{@code HandMadeRecipePool} 之外的显式查询），机器步骤写进来会<b>永远没人执行</b>。
 * 所以本模组自己加一层标记接口，并用它做三件事：</p>
 * <ol>
 *   <li>{@code HandMadeSequencedAssemblyRecipe.initStep} 只对实现了它的步骤把
 *       {@code ingredients[0]} 改写成过渡物品（否则步骤永远匹配不到过渡物品）；</li>
 *   <li>{@code HandMadeSequencedAssemblyRecipeSerializer} 只对它放行，其它步骤打加载期 WARN；</li>
 *   <li>JEI 的流水线类别按它决定怎么画这一步。</li>
 * </ol>
 *
 * <h2>与 {@link HandMadeAssemblyRecipe} 的关系</h2>
 * <p>本接口<b>不含 {@code tool} 字段</b>，因此风箱（{@code bellows_recipe}，按 {@code fan_type}
 * 而不是 {@code tool} 归类）可以直接实现它；需要工具归属的 L3 家族类走
 * {@link HandMadeAssemblyRecipe}（它再 {@code extends} 本接口 + {@code HandMadeToolRecipeLike}），
 * 语义与之前完全一致，6 个家族类一行都不用改。</p>
 *
 * <p>★ 本文件移植自 1.21.1 分支（0.7.1-beta），把 NeoForge 的 {@code SizedFluidIngredient}
 * 换回 1.20.1 / Create 6.0.8 的 {@code FluidIngredient}。</p>
 */
public interface HandMadeAssemblyStep extends IAssemblyRecipe {

    /**
     * 允许 Create 把 {@code ingredients[0]} 改写成序列组装的<b>过渡物品</b>。
     *
     * <p>{@code SequencedRecipe#initFromSequencedAssembly} 与我们的
     * {@code HandMadeSequencedAssemblyRecipe#initStep} 都看这个值；返回 {@code false}
     * 会让这一步永远匹配不上过渡物品（等于写了个不推进的步骤），所以默认 {@code true}。</p>
     */
    @Override
    default boolean supportsAssembly() {
        return true;
    }

    /**
     * 「这一步额外的物品需求」；默认没有。
     *
     * <p>按 Create 的口径，第 0 槽会被换成过渡物品，所以这里只放「除它之外的额外原料」。
     * 风箱的介质（副手触媒）<b>不</b>放进来：它不消耗、由 {@code fan_type} 动态决定，
     * 而且一种类型往往对应一整个 tag。</p>
     */
    @Override
    default void addAssemblyIngredients(List<Ingredient> list) {
    }

    /** 「这一步额外的流体需求」；默认没有（注液家族自行覆盖）。 */
    @Override
    default void addAssemblyFluidIngredients(List<FluidIngredient> list) {
    }
}