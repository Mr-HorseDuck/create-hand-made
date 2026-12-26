package com.alben.createhandmade.compat.jei.category.sequenced;

import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.item.ModItems;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeBellowsRecipe;
import com.zurrtum.create.client.catnip.gui.element.GuiGameElement;
import com.zurrtum.create.client.compat.jei.CreateCategory;
import com.zurrtum.create.client.foundation.gui.AllGuiTextures;
import com.zurrtum.create.content.processing.recipe.ProcessingOutput;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import java.util.List;

/**
 * 手工组装里「风箱鼓风」这一步的显示（对应上游 0.8.1 的 {@code BellowsAssemblySubCategory}）。
 *
 * <p><b>为什么不是子类</b>：上游继承 Create 的 {@code SequencedAssemblySubCategory}，而
 * Create Fly 26.1.2 没有这个类（已用 jar 清单核实）。本项目的
 * {@code HandSequencedAssemblyCategory} 直接继承 {@code CreateCategory}，步骤槽位全部在
 * {@code setRecipe(...)} 里逐列摆放 —— 所以这里做成一个纯静态助手：给一列风箱步骤摆
 * 「触媒/流体槽 + 风箱图标槽 + 副产物槽」，并负责画连接箭头和风箱图标。</p>
 *
 * <p><b>0.8.1 布局</b>（与 {@link HandMadeAssemblySubCategory} 同构的 25px 列）：
 * 触媒/流体在 {@code (x+4, 15)}、连接箭头在 {@code (x+3, 34)}（18×14）、风箱图标在
 * {@code (x+4, 50)}、副产物在 {@code (x+4, 68)}。</p>
 *
 * <p><b>触媒槽的 role</b>：上游用 {@code RecipeIngredientRole.CATALYST}；JEI 29.47.0.111 的
 * {@code RecipeIngredientRole} 只有 {@code INPUT / OUTPUT / CRAFTING_STATION / RENDER_ONLY}，
 * 没有 {@code CATALYST}。这里用 {@code RENDER_ONLY}：只展示、不消耗、不进焦点搜索，
 * 与本类别里工具图标槽的用法一致。</p>
 */
public final class BellowsAssemblySubCategory {

    /** 触媒 / 流体槽 x 偏移（相对列）。 */
    public static final int SLOT_DX = HandMadeAssemblySubCategory.SLOT_DX;
    /** 触媒 / 流体槽 y。 */
    public static final int SLOT_Y = HandMadeAssemblySubCategory.SLOT_Y;
    /** 连接箭头宽（居中）。 */
    public static final int CONNECT_W = HandMadeAssemblySubCategory.CONNECT_W;
    /** 连接箭头 y。 */
    public static final int CONNECT_Y = HandMadeAssemblySubCategory.CONNECT_Y;
    /** 风箱图标 x 偏移。 */
    public static final int TOOL_DX = HandMadeAssemblySubCategory.TOOL_DX;
    /** 风箱图标 y。 */
    public static final int TOOL_Y = HandMadeAssemblySubCategory.TOOL_Y;

    /** 流体只作展示，给一个通用量（1000 mB = 1 桶）。 */
    private static final long DISPLAY_AMOUNT = 1000L;

    private BellowsAssemblySubCategory() {
    }

    /**
     * 给一列 {@link HandMadeBellowsRecipe} 摆槽位：
     * <ul>
     *   <li>{@code (x+4, 15)}：该鼓风类型的触媒物品（{@link BellowsMediaRegistry#mediaFor}）
     *       与流体（{@link BellowsMediaRegistry#fluidsFor}），同一槽位里两种角色都可悬停；</li>
     *   <li>{@code (x+4, 50)}：风箱图标（{@code RENDER_ONLY}）；</li>
     *   <li>{@code (x+4, 68)}：第一步副产物（{@code results[1..]}，带概率底图）。</li>
     * </ul>
     *
     * <p>触媒与流体都为空时不放触媒槽（JEI 会为全空槽报错）—— 一条坏配方不该让整个
     * JEI 插件失效。</p>
     */
    public static void addStep(IRecipeLayoutBuilder builder, HandMadeBellowsRecipe recipe, int x) {
        builder.addSlot(RecipeIngredientRole.RENDER_ONLY, x + TOOL_DX, TOOL_Y)
                .setBackground(CreateCategory.SLOT, -1, -1)
                .add(new ItemStack(ModItems.BELLOWS));

        List<ItemStack> stacks = BellowsMediaRegistry.mediaFor(recipe.fanType());
        List<Fluid> fluids = BellowsMediaRegistry.fluidsFor(recipe.fanType());
        if (!stacks.isEmpty() || !fluids.isEmpty()) {
            IRecipeSlotBuilder media = builder
                    .addSlot(RecipeIngredientRole.RENDER_ONLY, x + SLOT_DX, SLOT_Y)
                    .setBackground(CreateCategory.SLOT, -1, -1);
            if (!stacks.isEmpty()) {
                media.addItemStacks(stacks);
            }
            for (Fluid fluid : fluids) {
                media.addFluidStack(fluid, DISPLAY_AMOUNT);
            }
        }

        List<ProcessingOutput> byproducts = HandMadeAssembly.stepByproducts(recipe);
        if (!byproducts.isEmpty()) {
            CreateCategory.addChanceSlot(builder,
                    x + HandMadeAssemblySubCategory.BYPRODUCT_SLOT_DX,
                    HandMadeAssemblySubCategory.BYPRODUCT_SLOT_Y,
                    byproducts.getFirst());
        }
    }

    /**
     * 画一列风箱步骤的装饰：连接箭头 + 风箱图标。
     *
     * <p>26.1 用 {@link GuiGameElement#of(ItemStack)}（物品路径自带 GUI 光照）代替上游的
     * {@code graphics.renderItem}；{@code at(x, y, z)} 是盒子的左上角，1 倍缩放即 16×16。</p>
     */
    public static void draw(GuiGraphicsExtractor graphics, int x) {
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, x + (HandMadeAssemblySubCategory.WIDTH - CONNECT_W) / 2,
                CONNECT_Y);
        GuiGameElement.of(new ItemStack(ModItems.BELLOWS))
                .<GuiGameElement.GuiItemRenderBuilder>at(x + TOOL_DX, TOOL_Y, 0)
                .render(graphics);
    }
}
