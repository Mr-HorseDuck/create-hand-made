package com.alben.createhandmade.compat.jei.category.animations;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.item.ModItems;
import com.zurrtum.create.client.catnip.animation.AnimationTickHolder;
import com.zurrtum.create.client.catnip.gui.element.GuiGameElement;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

/**
 * JEI 配方页里那几把「手搓工具」的动画（0.8.0 移植）。
 *
 * <h3>为什么单独一个类</h3>
 * <p>工具图标是扁平贴图，没有 3D 模型，动画只能靠「绕支点转 + 平移」表达"在用"这件事。
 * 上游 1.21 把各类别里各写一段的 {@code sin()} 抖动统一收进这里；本类按同样的曲线与常量
 * 移植到 26.1：{@code GuiGraphics} → {@link GuiGraphicsExtractor}，
 * {@code PoseStack}（3D）→ {@link Matrix3x2fStack}（2D）。</p>
 *
 * <h3>与上游 1.21 的差异（都是 26.1 API 限制，不是省略）</h3>
 * <ul>
 *   <li><b>没有 3D</b>：26.1 的 {@code GuiGraphicsExtractor} 不暴露 {@code BufferSource} /
 *       {@code ItemRenderer.renderStatic} / {@code RenderSystem}，Create Fly 26.1 的
 *       {@code GuiGameElement} 也只有 2D 的 {@code at/rotate/scale/padding} 和物品 PiP 两条路，
 *       没有 {@code lighting()} / {@code atLocal()}。所以上游的 {@code drawItem3DInBasin} /
 *       {@code drawStirringStaff3DInBasin}（依赖深度测试让盆沿挡住插进去的部分）没有移植，
 *       工作盆类别改用 2D 版 {@link #drawStirringStaffInBasin}，并把工具画在盆<b>之前</b>——
 *       盆的 PiP 状态后加入、后绘制，视觉上同样盖住插进去的那段。</li>
 *   <li><b>没有工作盆倾角</b>：{@code Axis.XP(-15.5) / Axis.YP(22.5)} 是 3D 旋转，
 *       2D 矩阵里没有；上游随之做的 {@code ITEM_Z_SHIFT_X/Y} 投影补偿也因此不再适用，这里不减去它。</li>
 *   <li><b>z 无效</b>：26.1 的 {@code GuiGameElement} 走
 *       {@code ItemTransformRenderState.create(graphics, key, x, y)}，不传 z；叠放顺序由绘制顺序决定。
 *       各方法的 {@code z} 参数保留只为与上游调用点对齐。</li>
 *   <li>上游未使用的 {@code drawStirringStaff} 没有移植。</li>
 * </ul>
 *
 * <p>旋转一律是绕<b>贴图中心的 Z 轴</b>；正角在屏幕（y 向下）上是顺时针方向。
 * 时间轴走 {@link AnimationTickHolder}（与 Create 的 JEI 动画同一套时钟）。</p>
 */
public final class AnimatedHandTool {

    private AnimatedHandTool() {
    }

    // ===================== 贴图（研钵的杵是独立贴图，不在物品图标里） =====================

    private static final Identifier MORTAR_TEX = tex("mortar");
    private static final Identifier MORTAR_PESTLE_TEX = tex("mortar_pestle");
    private static final Identifier CRUSHER_MORTAR_TEX = tex("crusher_mortar");
    private static final Identifier CRUSHER_PESTLE_TEX = tex("crusher_mortar_pestle");

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(CreateHandMade.MODID, "textures/item/" + name + ".png");
    }

    // ===================== 公共曲线 =====================

    /** 当前动画时间（tick，含部分帧）。 */
    private static float time() {
        return AnimationTickHolder.getTicks() + AnimationTickHolder.getPartialTicks();
    }

    /** 把时间折成 [0,1) 的周期相位。 */
    private static float phase(float periodTicks) {
        return (time() % periodTicks) / periodTicks;
    }

    /**
     * 「抬起 → 砸下 → 停顿」的锤击曲线，返回值恒在 [0,1]。与上游同一套节奏：
     * 抬起缓入缓出（前 55%）、下砸只用 17% 周期、末段停在最低位。
     */
    private static float strike(float phase) {
        if (phase < 0.55f) {
            float t = phase / 0.55f;
            return t * t * (3f - 2f * t);
        }
        if (phase < 0.72f) {
            return 1f - (phase - 0.55f) / 0.17f;
        }
        return 0f;
    }

    // ===================== 贴图朝向约定 =====================

    /** handheld 类（锤 / 杖）：握把在贴图左下角 (3,14)，作用端在右上角。 */
    private static final float HANDLE_LOCAL_X = 3f;
    private static final float HANDLE_LOCAL_Y = 14f;

    /** 冲压锤：作用端从右上抡到"砸向左下"约 190°。 */
    private static final float HAMMER_ARC_BASE = 190f;

    /** 搅拌杖：杖头从右上转到"垂直向下"是 144°。 */
    private static final float STAFF_HEAD_DOWN = 144f;

    // ===================== 冲压锤：绕握把末端抡 =====================

    /**
     * 冲压锤：<b>(x, y) 是握把末端</b>（不是贴图左上角），整片绕它旋转 —— 看起来才是"握着手柄抡"。
     *
     * @param amplitudeDeg 抡起幅度：工作盆类别给 44（画面高、放得开），置物台类别画面矮，要给小一点
     */
    public static void drawPressHammer(GuiGraphicsExtractor graphics, float gripX, float gripY, float z,
                                       float scale, float amplitudeDeg) {
        float swing = strike(phase(34f));

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(gripX, gripY);
        pose.rotate((float) Math.toRadians(HAMMER_ARC_BASE + amplitudeDeg * swing));
        pose.scale(scale, scale);
        pose.translate(-HANDLE_LOCAL_X, -HANDLE_LOCAL_Y);
        // scale==1 且无旋转的 GuiGameElement 路径就是 graphics.item(stack, (int)x, (int)y)，
        // 而 graphics.item 会把当前 pose 拷进 GuiItemRenderState —— 旋转/缩放由 pose 承担。
        graphics.item(new ItemStack(ModItems.PRESS_HAMMER), 0, 0);
        pose.popMatrix();
    }

    /**
     * 工作盆里的冲压锤。上游 1.21 会先套上盆的 3D 倾角（{@code XP(-15.5)·YP(22.5)}）并减掉
     * {@code GuiGameElement} 内部 {@code translate(0,0,100)} 的投影偏移（38.3, 24.7）；
     * 26.1 的 2D 矩阵没有这两步，所以直接复用 {@link #drawPressHammer}（调用方把锤子画在盆<b>之前</b>）。
     */
    public static void drawPressHammerInBasin(GuiGraphicsExtractor graphics, float gripX, float gripY, float z,
                                              float scale, float amplitudeDeg) {
        drawPressHammer(graphics, gripX, gripY, z, scale, amplitudeDeg);
    }

    // ===================== 搅拌杖：杖头垂直向下、探进盆里搅 =====================

    /**
     * 工作盆里的搅拌杖：杖头朝正下方（144°），整片绕握把小幅左右摆 ±10°，
     * 同时叠一个小椭圆并整体下探 3 像素压在盆口上。
     *
     * <p><b>(x, y) 是握把末端</b>，和冲压锤同一个约定。上游 1.21 另有 3D 深度测试版
     * （{@code drawStirringStaff3DInBasin}）；26.1 没有可用的 3D 路径，这里用 2D 版，
     * 调用方把工具画在盆<b>之前</b>，让后加入的盆 PiP 盖住插进去的那段。</p>
     */
    public static void drawStirringStaffInBasin(GuiGraphicsExtractor graphics, float gripX, float gripY, float z,
                                                float scale) {
        float angle = phase(24f) * (float) (Math.PI * 2.0);
        float dx = (float) (Math.sin(angle) * 3.5);
        float dy = (float) (Math.cos(angle) * 2.0 + 3.0);

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(gripX + dx, gripY + dy);
        pose.rotate((float) Math.toRadians(STAFF_HEAD_DOWN + 10f * (float) Math.sin(angle)));
        pose.scale(scale, scale);
        pose.translate(-HANDLE_LOCAL_X, -HANDLE_LOCAL_Y);
        graphics.item(new ItemStack(ModItems.STIRRING_STAFF), 0, 0);
        pose.popMatrix();
    }

    // ===================== 风箱 / 灌注枪 / 指杆：保持原来的"漂浮" =====================

    /** 风箱：上下轻浮（幅度 2px，速度 0.4）。 */
    public static void drawBellows(GuiGraphicsExtractor graphics, float x, float y, float z, float scale) {
        drawFloating(graphics, new ItemStack(ModItems.BELLOWS), x, y, z, scale, 2f);
    }

    /** 灌注枪：上下轻浮（幅度 3px）。 */
    public static void drawInfusionGun(GuiGraphicsExtractor graphics, float x, float y, float z, float scale) {
        drawFloating(graphics, new ItemStack(ModItems.INFUSION_GUN), x, y, z, scale, 3f);
    }

    /** 指杆：上下轻浮（幅度 3px）。 */
    public static void drawPointer(GuiGraphicsExtractor graphics, float x, float y, float z, float scale) {
        drawFloating(graphics, new ItemStack(ModItems.POINTER), x, y, z, scale, 3f);
    }

    /** 上下轻浮：{@code sin(t * 0.4) * amplitude}。 */
    private static void drawFloating(GuiGraphicsExtractor graphics, ItemStack stack, float x, float y, float z,
                                     float scale, float amplitude) {
        float dy = (float) Math.sin(time() * 0.4f) * amplitude;
        GuiGameElement.of(stack)
                .<GuiGameElement.GuiItemRenderBuilder>at(x, y + dy, z)
                .scale(scale)
                .render(graphics);
    }

    // ===================== 研钵 / 碾钵：把杵拿出来捣 =====================

    /**
     * 研钵（{@code crusher = false}）与碾钵（{@code crusher = true}）：钵留在原地，<b>杵</b>按
     * {@link #strike} 抬起再砸下。两张贴图都用 {@code blit} 直接画（不走 GuiGameElement），
     * 光照一致，不会出现"钵被物品光栅化、杵是纯贴图"的色差。
     */
    public static void drawMortar(GuiGraphicsExtractor graphics, float x, float y, float z, float scale,
                                  boolean crusher) {
        float pound = strike(phase(20f));

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);

        // 钵（静态）
        // 26.1 的 blit(Identifier, x0, y0, x1, y1, u0, u1, v0, v1) 是「整张归一化 UV」：
        // 顺序是 (u0, u1, v0, v1)，不是 1.21 的 (x, y, u, v, w, h, texW, texH)。
        // 传成 (0, 0, 1, 1) 会得到 u1-u0 = 0、v1-v0 = 0 的退化四边形 —— 钵和杵整块画不出来。
        graphics.blit(crusher ? CRUSHER_MORTAR_TEX : MORTAR_TEX, 0, 0, 16, 16, 0f, 1f, 0f, 1f);

        // 杵：抬起 3 像素（× scale）+ 绕自身中心小幅翻转
        pose.pushMatrix();
        pose.translate(8f, 9f);
        pose.rotate((float) Math.toRadians(-7f * pound));
        pose.translate(-8f, -9f);
        pose.translate(0f, -3f * pound);
        graphics.blit(crusher ? CRUSHER_PESTLE_TEX : MORTAR_PESTLE_TEX, 0, 0, 16, 16, 0f, 1f, 0f, 1f);
        pose.popMatrix();

        pose.popMatrix();
    }
}
