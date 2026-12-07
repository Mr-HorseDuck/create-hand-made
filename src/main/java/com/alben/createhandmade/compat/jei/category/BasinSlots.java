package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.recipe.HandMadeToolRecipe;
import com.zurrtum.create.AllItems;
import com.zurrtum.create.client.catnip.gui.element.GuiGameElement;
import com.zurrtum.create.client.foundation.gui.render.BasinBlazeBurnerRenderState;
import com.zurrtum.create.content.kinetics.mixer.CompactingRecipe;
import com.zurrtum.create.content.kinetics.mixer.MixingRecipe;
import com.zurrtum.create.content.processing.basin.BasinRecipe;
import com.zurrtum.create.content.processing.recipe.HeatCondition;
import com.zurrtum.create.content.processing.recipe.ProcessingOutput;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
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
 */
final class BasinSlots {

    private BasinSlots() {
    }

    /** 工作盆：物品路径，{@code scale(2)} = 32 px。 */
    private static final int BASIN_X = 72;
    private static final int BASIN_Y = 30;
    private static final int BASIN_Z = 100;
    private static final int BASIN_SCALE = 2;

    /** 烈焰燃烧器：{@code BasinBlazeBurnerRenderState} 占位 30 x 36，水平居中于盆、顶边压在盆底。 */
    private static final int BURNER_X = 73;
    private static final int BURNER_Y = 56;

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
     * 面板中央的<b>工作盆</b>（只画盆，不画搅拌器 / 压机）。
     *
     * <p><b>为什么走物品路径而不是方塊状态路径：</b>{@code javap -p -c} 实测
     * {@code GuiGameElement$GuiBlockStateRenderBuilder.render} 把 {@code scale} 交给
     * {@code BlockTransformRenderKey.update}，其第一条指令就是
     * {@code size = scale * 16.0f + padding} —— 即 {@code scale(23)} 会画出
     * <b>368 px</b> 的方塊，整块盖住面板（用户截图里那块巨大的灰色板就是它）。
     * 而且 {@code BlockTransformElementRenderer.prepare} 里硬写
     * {@code SinglePosVirtualBlockGetter.createFullDark()}，方塊状态路径<b>一律不带光照</b>，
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

    /**
     * 画「盆 + 需要时盆下的烈焰燃烧器」，顺序固定为先燃烧器后盆，让盆压住燃烧器顶边。
     *
     * <p><b>燃烧器为什么不用 {@code GuiGameElement}：</b>1.21 上游用的是
     * {@code AnimatedBlazeBurner}（带火焰动画），Create Fly 26.1 把它换成了 GUI 内建的
     * {@code BasinBlazeBurnerRenderState}——{@code com.zurrtum.create.client.compat.jei.category.BasinCategory.draw}
     * 的字节码里就是 {@code new BasinBlazeBurnerRenderState(new Matrix3x2f(graphics.pose()), 91, 69,
     * recipe.getRequiredHeat().visualizeAsBlazeBurner())}。它是
     * {@code PictureInPictureRenderState}，占位 {@code 30 x 36}（构造器 {@code ScreenRectangle(x, y, 30, 30)}、
     * {@code y1() = y + 36}），内部 {@code scale() = 23.0f}。</p>
     */
    static void drawBasin(GuiGraphicsExtractor graphics, HeatCondition heat) {
        drawBurner(graphics, heat);
        drawBasin(graphics);
    }

    private static void drawBurner(GuiGraphicsExtractor graphics, HeatCondition heat) {
        if (heat == null || heat == HeatCondition.NONE) {
            return;
        }
        graphics.guiRenderState.addPicturesInPictureState(new BasinBlazeBurnerRenderState(
                new Matrix3x2f(graphics.pose()), BURNER_X, BURNER_Y, heat.visualizeAsBlazeBurner()));
    }
}
