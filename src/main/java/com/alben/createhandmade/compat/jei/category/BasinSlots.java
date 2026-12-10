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
 *
 * <p><b>本类也负责画工作盆本体</b>（见 {@link #drawBasin(GuiGraphicsExtractor)}）。Create Fly 里
 * 盆与机器是同一个 {@code PictureInPictureRenderState}——{@code PressRenderState} 与
 * {@code PressBasinRenderState} 都画 {@code MECHANICAL_PRESS_HEAD}，
 * {@code MixingBasinRenderState} 画 {@code MECHANICAL_MIXER_POLE} / {@code MECHANICAL_MIXER_HEAD} /
 * {@code SHAFTLESS_COGWHEEL}（javap 实证），<b>没有「只画盆」的状态</b>，所以盆只能自己画。</p>
 */
final class BasinSlots {

    private BasinSlots() {
    }

    /**
     * 工作盆本体：物品路径，盒子 36.8 px（{@code scale(2.3)}），左上角 {@code (89, 43)}。
     *
     * <p><b>倾角为什么是 +15.5 / −22.5：</b>1.21 上游（`StirringStaffMixingCategory.draw`）是在
     * {@code PoseStack} 上先 {@code Axis.XP.rotationDegrees(-15.5f)} / {@code Axis.YP.rotationDegrees(22.5f)}，
     * 再调 {@code GuiGameElement.render}，而 catnip 的渲染器内部随后做 {@code scale(s, -s, s)}——
     * 即<b>先旋转、后 Y 翻转</b>。26.1 的 {@code ItemTransformElementRenderer.prepare} 顺序相反：
     * 先 {@code scale(size, -size, size)}（字节码 offset 251-262，{@code fload 5; fload 5; fneg; fload 5}），
     * 再压 {@code zRot / xRot / yRot}。翻转在前等于把旋转镜像，所以两个角都要取反才对得上 1.21 的观感。</p>
     *
     * <p>尺寸与位置来自对 1.21 参考截图的像素测量（面板内区 362 px ÷ 177 GUI px = 2.045 倍）：
     * 1.21 的盆视觉包围盒是 GUI {@code 29.3 × 28.4}，左上角 {@code (91.4, 46.9)}；本实现量得
     * {@code 31.3 × 32.3} 于 {@code (90.9, 44.5)}，相差 2-4 px。</p>
     */
    private static final float BASIN_X = 89f;
    private static final float BASIN_Y = 43f;
    private static final float BASIN_Z = 100f;
    private static final float BASIN_SCALE = 2.3f;
    private static final float BASIN_X_ROT = 15.5f;
    private static final float BASIN_Y_ROT = -22.5f;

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
     * <p><b>为什么不用 Create 的 {@code PressRenderState} / {@code MixingBasinRenderState}：</b>
     * 这两个 {@code PictureInPictureRenderState} 把「机器 + 盆」画成一个整体，Create 没有
     * 只画盆的状态。用它们就必然带上机械压机 / 搅拌器头部（用户明确不要）。</p>
     *
     * <p><b>为什么走物品路径而不是方块状态路径：</b>工作盆的 {@code BlockItem} 在 GUI 里由
     * {@code ItemModelResolver} 按 GUI 光照解析，渲染出来就是物品栏里那个带明暗的立体盆；
     * 而方块状态路径（{@code GuiGameElement.of(BlockState)}）的
     * {@code BlockTransformElementRenderer.prepare} 硬写
     * {@code SinglePosVirtualBlockGetter.createFullDark()}，画出来是一块没有明暗的灰黑板。</p>
     *
     * <p><b>尺寸与位置：</b>物品路径的 {@code scale} 同样是 16 px 的倍数
     * （{@code ItemTransformRenderKey.update} 的 {@code size = scale * 16.0f + padding}），
     * {@code scale(2)} = 32 px，与 1.21 上游画出来的盆（约 31 px）基本等大。
     * {@code at(x, y)} 是盒子左上角，取 {@code (91, 34)} 让盆底边落在
     * {@code BasinCategory.drawBackground} 已有的影子（{@code JEI_SHADOW(81,68)}）与
     * 燃烧器（{@code (91,69)}）上方。</p>
     *
     * <p>工具物品在 {@code z = 200}（更靠前），所以锤子 / 搅拌杖叠在盆前面。</p>
     */
    static void drawBasin(GuiGraphicsExtractor graphics) {
        GuiGameElement.of(new ItemStack(AllItems.BASIN))
                .rotate(BASIN_X_ROT, BASIN_Y_ROT, 0f)
                .scale(BASIN_SCALE)
                .<GuiGameElement.GuiItemRenderBuilder>at(BASIN_X, BASIN_Y, BASIN_Z)
                .render(graphics);
    }
}