package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.recipe.HandMadeToolRecipe;
import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.client.catnip.gui.element.GuiGameElement;
import com.zurrtum.create.content.kinetics.mixer.CompactingRecipe;
import com.zurrtum.create.content.kinetics.mixer.MixingRecipe;
import com.zurrtum.create.content.processing.basin.BasinRecipe;
import com.zurrtum.create.content.processing.recipe.ProcessingOutput;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;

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
 */
final class BasinSlots {

    private BasinSlots() {
    }

    /**
     * 工作盆：方块状态路径。{@code at()} 是盒子左上角，与 1.21 的 {@code translate(91, 34)}
     * 对齐；盆边长 31 px ⇒ {@code 31 / 16 = 1.9375f}。
     */
    private static final float BASIN_X = 91f;
    private static final float BASIN_Y = 34f;
    private static final float BASIN_Z = 100f;
    private static final float BASIN_SCALE = 1.95f;
    /** 1.21 上游的倾角：X -15.5°、Y 22.5°。 */
    private static final float BASIN_X_ROT = -15.5f;
    private static final float BASIN_Y_ROT = 22.5f;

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
     * 画面板中央的工作盆（照抄 1.21 上游的摆位与倾角）。
     *
     * <p><b>1.21 上游的样子</b>（{@code neo-source/.../StirringStaffMixingCategory.java:64-76}）：
     * <pre>{@code
     * ms.translate(getBackground().getWidth() / 2f + 3, 34, 100);
     * ms.mulPose(Axis.XP.rotationDegrees(-15.5f));
     * ms.mulPose(Axis.YP.rotationDegrees(22.5f));
     * GuiGameElement.of(AllBlocks.BASIN.getDefaultState())
     *         .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
     *         .atLocal(0, 1.65, 0)
     *         .scale(23)
     *         .render(graphics);
     * }</pre>
     * 也就是「倾斜 {-15.5°X, 22.5°Y} 的 3D 方块」。所以必须走<b>方块状态路径</b>；
     * 物品路径画出来是平面图标，不是那个盆。</p>
     *
     * <p><b>两个版本 {@code scale} 的语义不同，不能照抄 23：</b>{@code javap -p -c} 实测 26.1 的
     * {@code BlockTransformRenderKey.update} 第一条指令是 {@code size = scale * 16.0f + padding}
     * —— {@code scale(23)} 会画出 <b>368 px</b> 的巨块盖住整个面板。1.21 的 {@code scale} 是「像素」，
     * 26.1 的 {@code scale} 是「16 px 的倍数」。对照两张截图里盆与槽位的比例，1.21 实际画出的盆边长约
     * <b>31 px</b>，所以取 {@code 31 / 16 = 1.9375} ⇒ {@code 1.95f}。</p>
     *
     * <p><b>位置还原 1.21 的 {@code translate(91, 34)}：</b>26.1 的 {@code at(x, y)} 是盒子的<b>左上角</b>
     * （{@code BlockTransformRenderState.create} 里 {@code x1 = x0 + size}、{@code y1 = y0 + size}），
     * 1.21 的 {@code translate} 同样是左上角——证据是盆底边 {@code 34 + 31 = 65} 正好压住
     * {@code drawBackground} 在 {@code 68} 的影子与 {@code 69} 的燃烧器。所以直接 {@code at(91, 34)}。</p>
     *
     * <p><b>燃烧器不要自己画</b>：{@code BasinCategory.drawBackground} 已经画过
     * {@code BasinBlazeBurnerRenderState(new Matrix3x2f(pose), 91, 69, heat.visualizeAsBlazeBurner())}
     * （javap 实证：offset 94-120），连带 {@code JEI_HEAT_BAR(80,88)} / {@code JEI_NO_HEAT_BAR(80,88)} /
     * {@code JEI_SHADOW(81,68)} / 加热等级文字。</p>
     *
     * <p><b>燃烧器不要自己画</b>：{@code BasinCategory.drawBackground} 已经画过
     * {@code BasinBlazeBurnerRenderState(new Matrix3x2f(pose), 91, 69, heat.visualizeAsBlazeBurner())}
     * （javap 实证：offset 94-120），连带 {@code JEI_HEAT_BAR(80,88)} / {@code JEI_NO_HEAT_BAR(80,88)} /
     * {@code JEI_SHADOW(81,68)} / 加热等级文字。</p>
     *
     * <p><b>光照：</b>26.1 的 {@code BlockTransformElementRenderer.prepare} 硬写
     * {@code SinglePosVirtualBlockGetter.createFullDark()}，没有 1.21 的 {@code lighting}/{@code atLocal}，
     * 所以盆会比上游略暗——这是 26.1 侧的能力缺口，不是参数问题。</p>
     *
     * <p>工具物品在 {@code z = 200}（更靠前），所以锤子 / 搅拌杖叠在盆前面。</p>
     */
    static void drawBasin(GuiGraphicsExtractor graphics) {
        GuiGameElement.of(AllBlocks.BASIN.defaultBlockState())
                .rotate(BASIN_X_ROT, BASIN_Y_ROT, 0f)
                .scale(BASIN_SCALE)
                .<GuiGameElement.GuiBlockStateRenderBuilder>at(BASIN_X, BASIN_Y, BASIN_Z)
                .render(graphics);
    }
}
