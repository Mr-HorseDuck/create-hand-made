package com.alben.createhandmade.compat.jei.category.animations;

import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.client.catnip.gui.element.GuiGameElement;
import com.zurrtum.create.client.foundation.gui.AllGuiTextures;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/**
 * 合成手套 JEI 类别里那个「置物台」小图（0.8.1 移植）。
 *
 * <p><b>照抄上游：</b>上游是 {@code extends AnimatedKinetics} 的三维方块小图 ——
 * 先落阴影，再平移 {@code (3,16)}，镜头倾角 {@code rotateXDegrees(-12.5) / rotateYDegrees(-22.5)}，
 * 方块自转 {@code rotateBlock(0,180,0)}，缩放 22，画的方块是 {@link AllBlocks#DEPOT}（置物台）
 * 而不是 Create 动力合成器类别里的动力合成器 —— 手套读的是置物台。</p>
 *
 * <h3>26.1 适配（与 {@link AnimatedHandTool} 同一套降级）</h3>
 * <ul>
 *   <li>26.1 的 Create Fly <b>没有</b> {@code AnimatedKinetics}（javap 核对 jar 内无此类），
 *       {@code GuiGameElement} 也没有 {@code rotateBlock()} / {@code lighting()} /
 *       {@code atLocal()}，只有 {@code of(...) → at(x,y,z) / scale(s) → render(graphics)}。
 *       所以照 {@link AnimatedHandTool} 的做法走 {@code GuiGameElement.of(ItemStack)}：</li>
 *   <li>物品路径有 GUI 光照（方块状态路径没有），所以用
 *       {@code GuiGameElement.of(new ItemStack(AllBlocks.DEPOT))} 的物品图标而不是
 *       {@code of(BlockState)}；代价是没有上游那 3D 倾角/自转（26.1 的 2D 矩阵做不到），
 *       置物台以 22 px 的物品图标出现（{@code scale = 22 / 16}），阴影位置与上游一致。</li>
 * </ul>
 *
 * <p>没有动画（上游也没有）：置物台是静止的，只有手套类别里那根下箭头和数量是固定的。</p>
 */
public final class AnimatedCraftingGloveDepot {

    /**
     * 置物台图标的边长（像素）：22，对齐上游 {@code AnimatedKinetics} 的 {@code scale(22)}。
     *
     * <p>{@code GuiGameElement} 的 {@code scale} 是 16 px 的倍数
     * （{@code ItemTransformRenderKey} 里 {@code size = scale * 16 + padding}），
     * 直接写 22 会被当成 352 px 的贴图 —— 置物台就整个跑出配方页了。</p>
     */
    private static final float SCALE = 22f / 16f;

    private AnimatedCraftingGloveDepot() {
    }

    /**
     * @param x 上游 {@code draw(graphics, xOffset, yOffset)} 的 {@code xOffset}（呼叫点给 129）
     * @param y 上游的 {@code yOffset}（呼叫点给 25）
     */
    public static void draw(GuiGraphicsExtractor graphics, float x, float y) {
        AllGuiTextures.JEI_SHADOW.render(graphics, (int) (x - 16), (int) (y + 13));

        GuiItemCache.builder(new ItemStack(AllBlocks.DEPOT), SCALE)
                .<GuiGameElement.GuiItemRenderBuilder>at(x + 3, y + 16, 100)
                .render(graphics);
    }
}
