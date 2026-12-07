package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.recipe.HandMadeToolRecipe;
import com.zurrtum.create.AllItems;
import com.zurrtum.create.client.catnip.gui.element.GuiGameElement;
import com.zurrtum.create.content.kinetics.mixer.CompactingRecipe;
import com.zurrtum.create.content.kinetics.mixer.MixingRecipe;
import com.zurrtum.create.content.processing.basin.BasinRecipe;
import com.zurrtum.create.content.processing.recipe.ProcessingOutput;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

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

    /** 工作盆：物品路径，{@code scale(2)} = 32 px。位置对准 {@code drawBackground} 的燃烧器。 */
    private static final int BASIN_X = 90;
    private static final int BASIN_Y = 37;
    private static final int BASIN_Z = 100;
    private static final int BASIN_SCALE = 2;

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
     * 画面板中央的工作盆。
     *
     * <p><b>燃烧器不在这里画</b>：{@code BasinCategory.drawBackground} 已经画过
     * {@code BasinBlazeBurnerRenderState(new Matrix3x2f(pose), 91, 69, heat.visualizeAsBlazeBurner())}
     * （javap 实证：该方法 offset 94-120），连带 {@code JEI_HEAT_BAR(80,88)} / {@code JEI_NO_HEAT_BAR(80,88)} /
     * {@code JEI_SHADOW(81,68)} / 加热等级文字。这里只补盆，且位置对准那个燃烧器：
     * 燃烧器占 {@code 91..121 x 69..105}，盆 32 px 居中其上 → {@code (90, 37)}，底边正好压在燃烧器顶边。</p>
     *
     * <p><b>为什么走物品路径而不是方块状态路径：</b>{@code javap -p -c} 实测
     * {@code GuiGameElement$GuiBlockStateRenderBuilder.render} 把 {@code scale} 交给
     * {@code BlockTransformRenderKey.update}，其第一条指令就是
     * {@code size = scale * 16.0f + padding} —— 即 {@code scale(23)} 会画出
     * <b>368 px</b> 的方块，整块盖住面板（用户截图里那块巨大的灰色板就是它）。
     * 而且 {@code BlockTransformElementRenderer.prepare} 里硬写
     * {@code SinglePosVirtualBlockGetter.createFullDark()}，方块状态路径<b>一律不带光照</b>，
     * 所以盆永远是灰黑色。</p>
     *
     * <p>改成走物品路径：{@code GuiGameElement.of(ItemStack)} 的 {@code scale(2)} 是 32 px，
     * 且经过 {@code ItemModelResolver} 的 GUI 光照解析 —— 和面板里的工具物品同一条渲染路径，
     * 也就是玩家在物品栏里看到的那个立体工作盆。</p>
     *
     * <p>工具物品在 {@code z = 200}（更靠前），所以锤子 / 搅拌杖叠在盆前面。</p>
     */
    static void drawBasin(GuiGraphicsExtractor graphics) {
        GuiGameElement.of(new ItemStack(AllItems.BASIN))
                .<GuiGameElement.GuiItemRenderBuilder>at(BASIN_X, BASIN_Y, BASIN_Z)
                .scale(BASIN_SCALE)
                .render(graphics);
    }
}
