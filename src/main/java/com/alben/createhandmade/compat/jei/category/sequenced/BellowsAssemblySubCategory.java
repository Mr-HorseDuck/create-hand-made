package com.alben.createhandmade.compat.jei.category.sequenced;

import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.item.ModItems;
import com.alben.createhandmade.recipe.HandMadeBellowsRecipe;
import com.zurrtum.create.client.compat.jei.CreateCategory;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import java.util.List;

/**
 * 手工组装里「风箱鼓风」这一步的显示（对应上游 0.8.0 的 {@code BellowsAssemblySubCategory}）。
 *
 * <p><b>为什么不是子类</b>：上游继承 Create 的 {@code SequencedAssemblySubCategory}，而
 * Create Fly 26.1.2 没有这个类（已用 jar 清单核实）。本项目的
 * {@code HandSequencedAssemblyCategory} 直接继承 {@code CreateCategory}，步骤槽位全部在
 * {@code addStep(...)} 里内联摆放 —— 所以这里做成一个纯静态助手：给一步风箱配方摆
 * 「风箱图标槽 + 触媒/流体槽」，由类别在 {@code addStep} 里调用。</p>
 *
 * <p><b>触媒槽的 role</b>：上游用 {@code RecipeIngredientRole.CATALYST}；JEI 29.47.0.111 的
 * {@code RecipeIngredientRole} 只有 {@code INPUT / OUTPUT / CRAFTING_STATION / RENDER_ONLY}，
 * 没有 {@code CATALYST}。这里用 {@code RENDER_ONLY}：只展示、不消耗、不进焦点搜索，
 * 与本类别里工具图标槽的用法一致。</p>
 *
 * <p><b>图标是真正的 JEI 槽位</b>，所以不需要单独的 {@code draw(...)} —— 与上游在
 * {@code draw} 里画风箱图标的做法等价，还能悬停看物品名。</p>
 *
 * <p>坐标常量与 {@code HandSequencedAssemblyCategory} 的布局常量保持一致：
 * {@code TOOL_Y = 38}（箭头中心上方 22px）、{@code EXTRA_Y = 14}（顶部附加带）。</p>
 */
public final class BellowsAssemblySubCategory {

    /** 步骤图标横带 y（与 HandSequencedAssemblyCategory.TOOL_Y 一致）。 */
    public static final int TOOL_Y = 38;
    /** 附加物 / 触媒 / 流体横带 y（与 HandSequencedAssemblyCategory.EXTRA_Y 一致）。 */
    public static final int EXTRA_Y = 14;

    /** 流体只作展示，给一个通用量（1000 mB = 1 桶）。 */
    private static final long DISPLAY_AMOUNT = 1000L;

    private BellowsAssemblySubCategory() {
    }

    /**
     * 给一步 {@link HandMadeBellowsRecipe} 摆两个槽位：
     * <ul>
     *   <li>{@code (x, TOOL_Y)}：风箱图标（{@code RENDER_ONLY}）；</li>
     *   <li>{@code (x, EXTRA_Y)}：该鼓风类型的触媒物品（{@link BellowsMediaRegistry#mediaFor}）
     *       与流体（{@link BellowsMediaRegistry#fluidsFor}）。</li>
     * </ul>
     *
     * <p>触媒与流体都为空时槽位留空，不抛异常 —— 一条坏配方不该让整个 JEI 插件失效。</p>
     */
    public static void addStep(IRecipeLayoutBuilder builder, HandMadeBellowsRecipe recipe, int x) {
        builder.addSlot(RecipeIngredientRole.RENDER_ONLY, x, TOOL_Y)
                .setBackground(CreateCategory.SLOT, -1, -1)
                .add(new ItemStack(ModItems.BELLOWS));

        List<ItemStack> stacks = BellowsMediaRegistry.mediaFor(recipe.fanType());
        List<Fluid> fluids = BellowsMediaRegistry.fluidsFor(recipe.fanType());
        if (stacks.isEmpty() && fluids.isEmpty()) {
            // 该类型没有登记任何触媒（或 fan_type 缺失）：不放空槽，JEI 会为全空槽报错
            return;
        }

        IRecipeSlotBuilder media = builder.addSlot(RecipeIngredientRole.RENDER_ONLY, x, EXTRA_Y)
                .setBackground(CreateCategory.SLOT, -1, -1);
        if (!stacks.isEmpty()) {
            media.addItemStacks(stacks);
        }
        for (Fluid fluid : fluids) {
            media.addFluidStack(fluid, DISPLAY_AMOUNT);
        }
    }
}
