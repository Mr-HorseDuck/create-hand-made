package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.mixin.client.GuiGraphicsExtractorAccessor;
import com.alben.createhandmade.recipe.HandMadeToolRecipe;
import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.client.foundation.gui.render.ManualBlockRenderState;
import com.zurrtum.create.content.kinetics.mixer.CompactingRecipe;
import com.zurrtum.create.content.kinetics.mixer.MixingRecipe;
import com.zurrtum.create.content.processing.basin.BasinRecipe;
import com.zurrtum.create.content.processing.recipe.ProcessingOutput;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix3x2f;

import java.util.List;

/**
 * 从 {@link BasinRecipe} 接口上取「产物列表」的小工具（切片 3 专用）。
 *
 * <p><b>为什么需要它：</b>26.1 的 {@code BasinRecipe} 接口<b>不</b>声明
 * {@code results()} / {@code fluidResults()}（{@code javap -p} 实测：接口只有
 * {@code getIngredientSize / ingredients / fluidIngredients / heat / apply / assemble}），
 * 这两个 accessor 是各具体 record 自己的分量。Create 的 {@code CompactingCategory} /
 * {@code MixingCategory} 能直接调，是因为它们的类型参数是<b>具体 record</b>：
 * {@code BasinCategory<CompactingRecipe>}。</p>
 *
 * <p>本模组做不到这一点 —— 工作盆家族的显示类型必须是接口 {@code BasinRecipe}，
 * 因为 L3 的 {@link HandMadeToolRecipe} 既不是 {@code CompactingRecipe} 也不是
 * {@code MixingRecipe}（JEI 的 {@code IRecipeType<T>} 不变型，绑具体 record 就塞不进 L3）。
 * 所以这里做一次「接口 → 具体 record」的分派，把产物列表交给
 * {@code BasinCategory.addResultSlots / addFluidResultSlots} 处理。</p>
 *
 * <p><b>分派表刻意只列本模组真正会碰到的 4 个 record：</b>
 * {@code MixingRecipe}（MIXING）、{@code CompactingRecipe}（COMPACTING）、
 * {@link HandMadeToolRecipe}（L3）。{@code PotionRecipe}（POTION）的产出是<b>流体</b>，
 * 且只有一个 {@code result()} 字段，酿造类别自己直接取（见
 * {@link StirringStaffMixingCategory.Brewing}），不经这里。未知实现返回空表
 * —— 表现为「只显示输入、没有产物」，比抛异常安全（JEI 注册期抛异常会让整个插件失效）。</p>
 *
 * <p><b>本类也负责画工作盆本体</b>（见 {@link #drawBasin(GuiGraphicsExtractor)}）——
 * 用的是 Create 自己的 PIP 方块状态渲染 {@link ManualBlockRenderState}，
 * 相机与 Create 原生类别里画的盆<b>完全一致</b>。</p>
 */
final class BasinSlots {

    private BasinSlots() {
    }

    /**
     * 工作盆的 PIP 盒子左上角。
     *
     * <p>{@code ManualBlockRenderState} 固定 {@code 27 × 27} px、{@code scale() = 20}
     * （20 px / 方块），盒子中心 x ≈ {@code x0 + 13.5}、块底边落在 {@code y0 + 27} 附近。
     * {@code BasinCategory.drawBackground} 的影子画在 {@code (81, 68)}（48 × 16）→
     * 盆中心 x ≈ 105、盆底 ≈ 76，于是 {@code x0 = 92}、{@code y0 = 49}。</p>
     */
    private static final int BASIN_PIP_X = 92;
    private static final int BASIN_PIP_Y = 49;

    /** 物品产物（含概率）；工作盆家族的三类里只有药水没有物品产物。 */
    static List<ProcessingOutput> results(BasinRecipe recipe) {
        if (recipe instanceof MixingRecipe mixing) {
            return mixing.results();
        }
        if (recipe instanceof CompactingRecipe compacting) {
            return compacting.results();
        }
        if (recipe instanceof HandMadeToolRecipe handMade) {
            return handMade.results();
        }
        return List.of();
    }

    /** 流体产物；{@code CompactingRecipe} 没有流体产物字段，只可能在混合 / L3 里出现。 */
    static List<FluidStack> fluidResults(BasinRecipe recipe) {
        if (recipe instanceof MixingRecipe mixing) {
            return mixing.fluidResults();
        }
        if (recipe instanceof HandMadeToolRecipe handMade) {
            return handMade.fluidResults();
        }
        return List.of();
    }

    /**
     * 画面板中央的<b>工作盆本体</b>——只有盆，没有压机 / 搅拌器。
     *
     * <p><b>为什么用 {@link ManualBlockRenderState}：</b>Create Fly 里盆与机器是同一个
     * {@code PictureInPictureRenderState} —— {@code PressRenderState} /
     * {@code PressBasinRenderState} 会带上 {@code MECHANICAL_PRESS_HEAD}，
     * {@code MixingBasinRenderState} 会带上搅拌头（用户明确不要），而
     * {@code ManualBlockRenderState} 是<b>唯一「只画一个方块」</b>的状态。</p>
     *
     * <p><b>为什么角度对得上：</b>{@code ManualBlockRenderer.prepare} 的变换与
     * {@code BasinBlazeBurnerRenderer} / {@code PressBasinRenderer} 逐行相同：
     * {@code scale(1, 1, -1)} → {@code rotateX(-15.5°)} → {@code rotateY(22.5°)} →
     * {@code translate(-0.5, …, -0.5)} → {@code scale(1, -1, 1)}，光照走
     * {@code SinglePosVirtualBlockGetter.createFullBright()}（不是之前方块路径的
     * {@code createFullDark()}）。之前用物品模型（{@code GuiGameElement.of(ItemStack)}）
     * 画的是 {@code BlockItem} 已烘好的等轴测贴图，相机与 Create 的原生类别天然不同。</p>
     *
     * <p><b>注意：</b>{@code BasinCategory.drawBackground} 只在 {@code heat != NONE} 时
     * 发 {@code BasinBlazeBurnerRenderState}（它<b>只画火焰棒本体</b>，不含盆），
     * {@code heat == NONE} 时只画影子 —— 所以加热 / 无需加热两页的盆都得由这里画。</p>
     */
    static void drawBasin(GuiGraphicsExtractor graphics) {
        GuiRenderState state = ((GuiGraphicsExtractorAccessor) (Object) graphics).createHandMade$guiRenderState();
        state.addPicturesInPictureState(new ManualBlockRenderState(
                new Matrix3x2f(graphics.pose()),
                AllBlocks.BASIN.defaultBlockState(),
                BASIN_PIP_X,
                BASIN_PIP_Y));
    }
}
