package com.alben.createhandmade.compat.jei.category.animations;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.registry.ModItems;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.compat.jei.category.animations.AnimatedKinetics;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.opengl.GL11;

/**
 * JEI 配方页里那几把「手搓工具」的动画。
 *
 * <p>工具图标是 {@code item/generated} / {@code item/handheld} 的扁平贴图，没有 3D 模型，
 * 所以动画靠「绕握把转 + 平移 + 非等比压扁」表达"在用"。时间轴统一走
 * {@link AnimationTickHolder}（与 Create 的 JEI 动画同一套时钟）。</p>
 *
 * <p>所有坐标都是 GUI 像素坐标，{@code scale} 沿用 2（16×16 贴图放成 32 像素）；
 * 旋转一律是绕贴图中心的 Z 轴转，让工具作用端指向左下（配方输入槽那一侧）。</p>
 */
public final class AnimatedHandTool {

    private AnimatedHandTool() {
    }

    // ============ 渲染热路径复用的 ItemStack（整个类共用一份，不再每帧 new） ============

    /*
     * 下面这些堆栈只在渲染里当图标用，而 draw() 是每帧调用的：以前每帧 new ItemStack(...)，
     * 等于每帧往 GC 里塞垃圾（一个配方页里同时有动画 + 若干步骤列，很容易堆起来）。
     * 渲染对 ItemStack 只读不写，所以一份复用到底；首次用到时才构造 —— ModItems 的
     * RegistryObject 必须等物品注册完成后才能 get()，静态初始化里直接造不安全。
     */

    private static ItemStack pressHammerStack;
    private static ItemStack stirringStaffStack;
    private static ItemStack bellowsStack;
    private static ItemStack infusionGunStack;
    private static ItemStack pointerStack;

    private static ItemStack pressHammer() {
        return pressHammerStack != null ? pressHammerStack
                : (pressHammerStack = new ItemStack(ModItems.PRESS_HAMMER.get()));
    }

    private static ItemStack stirringStaff() {
        return stirringStaffStack != null ? stirringStaffStack
                : (stirringStaffStack = new ItemStack(ModItems.STIRRING_STAFF.get()));
    }

    private static ItemStack bellows() {
        return bellowsStack != null ? bellowsStack
                : (bellowsStack = new ItemStack(ModItems.BELLOWS.get()));
    }

    private static ItemStack infusionGun() {
        return infusionGunStack != null ? infusionGunStack
                : (infusionGunStack = new ItemStack(ModItems.INFUSION_GUN.get()));
    }

    private static ItemStack pointer() {
        return pointerStack != null ? pointerStack
                : (pointerStack = new ItemStack(ModItems.POINTER.get()));
    }

    // ===================== 贴图（研钵的杵是独立贴图，不在物品图标里） =====================

    private static final ResourceLocation MORTAR_TEX = tex("mortar");
    private static final ResourceLocation MORTAR_PESTLE_TEX = tex("mortar_pestle");
    private static final ResourceLocation CRUSHER_MORTAR_TEX = tex("crusher_mortar");
    private static final ResourceLocation CRUSHER_PESTLE_TEX = tex("crusher_mortar_pestle");

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(CreateHandMade.MODID, "textures/item/" + name + ".png");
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
     * 「抬起 → 砸下 → 停顿」的锤击曲线，返回值恒在 [0,1]。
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

    /**
     * 冲压锤专用的锤击曲线：<b>蓄力更长、下落更快</b>（"更有力量感"）。
     *
     * <p>与 {@link #strike} 的区别只是三个分段点：抬起占 68%（原 55%，缓入缓出更久）、
     * 下砸只占 8.5%（原 17% —— 同样的位移、一半的时间 ⇒ 速度翻倍）、其余 23.5% 停在最低位。
     * 返回值恒在 [0,1]。</p>
     */
    private static float hammerStrike(float phase) {
        if (phase < 0.68f) {
            float t = phase / 0.68f;
            return t * t * (3f - 2f * t);
        }
        if (phase < 0.765f) {
            return 1f - (phase - 0.68f) / 0.085f;
        }
        return 0f;
    }

    // ===================== 贴图朝向约定 =====================

    /** handheld 类（锤 / 杖 / 杆）：握把在贴图左下角 (3,14)，作用端在右上角。 */
    private static final float HANDLE_LOCAL_X = 3f;
    private static final float HANDLE_LOCAL_Y = 14f;

    /** 冲压锤：作用端从右上抡到"砸向左下"约 190°。 */
    private static final float HAMMER_ARC_BASE = 190f;

    /**
     * 冲压锤在盆里的额外 X 轴小旋转（在盆的 {@code XP(-15.5)·YP(22.5)} 之后）。
     * 目的是把锤面往玩家"立"起来一点（倾斜 22.5° 看着斜）；正负号/大小按实机效果调，0 = 不旋转。
     */
    private static final float HAMMER_EXTRA_TILT_X = 14f;

    /** 搅拌杖：杖头从右上转到"垂直向下"是 144°。 */
    private static final float STAFF_HEAD_DOWN = 144f;

    // ===================== 冲压锤：绕握把末端抡 =====================

    /**
     * 冲压锤：<b>(x, y) 是握把末端</b>（不是贴图左上角），整片绕它旋转。
     *
     * @param amplitudeDeg 抡起幅度：工作盆类别给 44（画面高、放得开），置物台类别画面矮，要给小一点
     */
    public static void drawPressHammer(GuiGraphics graphics, float gripX, float gripY, float z, float scale,
                                       float amplitudeDeg) {
        float swing = hammerStrike(phase(34f));

        PoseStack ms = graphics.pose();
        ms.pushPose();
        ms.translate(gripX, gripY, z);
        ms.mulPose(Axis.ZP.rotationDegrees(HAMMER_ARC_BASE + amplitudeDeg * swing));
        ms.scale(scale, scale, 1f);
        ms.translate(-HANDLE_LOCAL_X, -HANDLE_LOCAL_Y, 0f);
        GuiGameElement.of(pressHammer())
                .<GuiGameElement.GuiRenderBuilder>at(0f, 0f, 0f)
                .scale(1)
                .render(graphics);
        ms.popPose();
    }

    // ===================== 搅拌杖：杖头垂直向下、探进盆里搅 =====================

    /**
     * 搅拌杖：杖头朝<b>正下方</b>（144°），整片绕中心小幅左右摆 ±10°，
     * 同时叠一个小椭圆并整体下探 3 像素压在盆口上。
     */
    public static void drawStirringStaff(GuiGraphics graphics, float x, float y, float z, float scale) {
        float angle = phase(24f) * (float) (Math.PI * 2.0);
        float dx = (float) (Math.sin(angle) * 3.5);
        float dy = (float) (Math.cos(angle) * 2.0 + 3.0);   // 常驻 +3：整体下探，杖头压进盆口
        drawRotated(graphics, stirringStaff(), x, y, z, scale,
                STAFF_HEAD_DOWN + 10f * (float) Math.sin(angle), dx, dy);
    }

    // ===================== 工作盆里的 3D 版本 =====================

    /** 工作盆类别专用的"3D 平面"变换：套用与盆完全相同的 X/Y 倾角。 */
    private static void applyBasinTilt(PoseStack ms) {
        ms.mulPose(Axis.XP.rotationDegrees(-15.5f));
        ms.mulPose(Axis.YP.rotationDegrees(22.5f));
    }

    /** 倾斜坐标系下 GuiGameElement 内部 translate(0,0,100) 在屏幕上的投影偏移。 */
    private static final float ITEM_Z_SHIFT_X = 38.3f;
    private static final float ITEM_Z_SHIFT_Y = 24.7f;

    /** 工作盆里的冲压锤：与 {@link #drawPressHammer} 同一条曲线，但整片跟着盆倾斜。 */
    public static void drawPressHammerInBasin(GuiGraphics graphics, float gripX, float gripY, float z,
                                              float scale, float amplitudeDeg) {
        float swing = hammerStrike(phase(34f));

        PoseStack ms = graphics.pose();
        ms.pushPose();
        ms.translate(gripX - ITEM_Z_SHIFT_X, gripY - ITEM_Z_SHIFT_Y, z);
        applyBasinTilt(ms);
        ms.mulPose(Axis.ZP.rotationDegrees(HAMMER_ARC_BASE + amplitudeDeg * swing));
        ms.scale(scale, scale, 1f);
        ms.translate(-HANDLE_LOCAL_X, -HANDLE_LOCAL_Y, 0f);
        GuiGameElement.of(pressHammer())
                .<GuiGameElement.GuiRenderBuilder>at(0f, 0f, 0f)
                .scale(1)
                .render(graphics);
        ms.popPose();
    }

    /** 工作盆里的搅拌杖：杖头朝正下方，整片跟着盆倾斜，并绕盆口画小圆。(x, y) 是握把末端。 */
    public static void drawStirringStaffInBasin(GuiGraphics graphics, float gripX, float gripY, float z, float scale) {
        float angle = phase(24f) * (float) (Math.PI * 2.0);
        float dx = (float) (Math.sin(angle) * 3.5);
        float dy = (float) (Math.cos(angle) * 2.0 + 3.0);

        PoseStack ms = graphics.pose();
        ms.pushPose();
        ms.translate(gripX + dx - ITEM_Z_SHIFT_X, gripY + dy - ITEM_Z_SHIFT_Y, z);
        applyBasinTilt(ms);
        ms.mulPose(Axis.ZP.rotationDegrees(STAFF_HEAD_DOWN + 10f * (float) Math.sin(angle)));
        ms.scale(scale, scale, 1f);
        ms.translate(-HANDLE_LOCAL_X, -HANDLE_LOCAL_Y, 0f);
        GuiGameElement.of(stirringStaff())
                .<GuiGameElement.GuiRenderBuilder>at(0f, 0f, 0f)
                .scale(1)
                .render(graphics);
        ms.popPose();
    }

    /** 用物品的 3D 模型（{@link ItemDisplayContext#FIXED}）画工具，只在这一段开启深度测试，画完恢复原状态。 */
    public static void drawItem3DInBasin(GuiGraphics graphics, ItemStack stack, float centerX, float centerY,
                                         float z, float pixelScale, float spinDegrees) {
        drawItem3DInBasin(graphics, stack, centerX, centerY, z, pixelScale, spinDegrees, 0f);
    }

    /**
     * 同上，但再绕<b>世界 X 轴</b>补一个小旋转（在 {@link #applyBasinTilt} 之后）。
     *
     * <p>为什么要这个：盆的 {@code YP(22.5)} 同时决定"平面朝向"和"法线相对方向光的方向"——
     * 去掉它平面正了但法线背光（发暗），留着它亮但看着斜。折中办法是 <b>不动 tilt</b>，
     * 另绕 X 轴补一点角度把面往玩家这边"立"起来。</p>
     *
     * @param extraTiltXDeg 额外 X 轴旋转（正负号看实机效果；0 表示与原来完全一致）
     */
    public static void drawItem3DInBasin(GuiGraphics graphics, ItemStack stack, float centerX, float centerY,
                                         float z, float pixelScale, float spinDegrees, float extraTiltXDeg) {
        Minecraft mc = Minecraft.getInstance();
        PoseStack ms = graphics.pose();

        // 深度测试是全局 GL 状态：开之前先记下原值，finally 里恢复。
        // 以前只开不关（也没有 depthMask 配对），一次绘制之后整个 JEI 页面的后续 GUI 绘制
        // 都带着深度测试 —— 后画的东西会被先前写进深度缓冲的像素挡掉。
        boolean depthTestWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        RenderSystem.enableDepthTest();
        ms.pushPose();
        try {
            ms.translate(centerX, centerY, z);
            applyBasinTilt(ms);
            if (extraTiltXDeg != 0f) {
                ms.mulPose(Axis.XP.rotationDegrees(extraTiltXDeg));
            }
            ms.mulPose(Axis.ZP.rotationDegrees(spinDegrees));
            ms.scale(pixelScale, pixelScale, pixelScale);
            mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, 15728880,
                    OverlayTexture.NO_OVERLAY, ms, graphics.bufferSource(), mc.level, 0);
        } finally {
            ms.popPose();
            graphics.flush();
            if (!depthTestWasEnabled) {
                RenderSystem.disableDepthTest();
            }
        }
    }

    /**
     * 工作盆里的冲压锤（真 3D 版）：与 {@link #drawStirringStaff3DInBasin} 同一条路 ——
     * 模型直接画进盆的坐标系、开启深度测试，所以<b>必须在盆之后调用</b>，盆的几何才会挡住插进去的部分。
     *
     * <p>对照：{@link #drawPressHammerInBasin} 是平贴图版（{@code GuiGameElement} /
     * {@code renderItemIntoGUI}），它在 {@code buffer.endBatch()} 时关掉深度测试 → 之后画的盆、
     * 燃烧室都按"不比较深度"的顶点顺序贴上去，火焰就会盖在盆前面。3D 版没有这个问题。</p>
     *
     * @param centerX/centerY 锤子的中心（模型原点）
     * @param pixelScale      1 方块 = 多少像素（与搅拌杖同一档：32）
     * @param amplitudeDeg    抡起幅度（工作盆类别给 44）
     *
     * <p><b>+180°</b>：和搅拌杖一样 —— 3D 模型（FIXED）的朝向与 2D 贴图差半圈，
     * 贴图版那套 HAMMER_ARC_BASE 直接搬过来锤头会朝着反方向；补半圈才和贴图版同向。</p>
     */
    public static void drawPressHammer3DInBasin(GuiGraphics graphics, float centerX, float centerY,
                                                float z, float pixelScale, float amplitudeDeg) {
        float swing = hammerStrike(phase(34f));
        // 走 drawItem3DInBasin：和搅拌杖同一条路（含 applyBasinTilt 的 X -15.5 + Y 22.5）。
        // ★ 21 轮曾为了"摆动面垂直地面"去掉 YP(22.5)，结果锤子整个变暗 —— 那个 Y 倾角同时决定了
        //   平面法线相对方向光的方向；去掉它法线背光，亮度掉一半。所以 Y 倾角不能删。
        // ★ 22 轮：保留 tilt，另绕 X 轴补一个小旋转（HAMMER_EXTRA_TILT_X）把面往玩家"立"起来，
        //   试试能不能既亮又不显得斜。参数为 0 时与本轮之前完全一致。
        drawItem3DInBasin(graphics, pressHammer(),
                centerX, centerY, z, pixelScale,
                HAMMER_ARC_BASE + 180f + amplitudeDeg * swing,
                HAMMER_EXTRA_TILT_X);
    }

    /** 工作盆里的搅拌杖（真 3D 版）：模型直接画进盆的坐标系，杖头朝正下方。 */
    public static void drawStirringStaff3DInBasin(GuiGraphics graphics, float centerX, float centerY,
                                                  float z, float pixelScale) {
        float angle = phase(24f) * (float) (Math.PI * 2.0);
        float dx = (float) (Math.sin(angle) * 1.5);
        float dy = (float) (Math.cos(angle) * 1.0);
        drawItem3DInBasin(graphics, stirringStaff(),
                centerX + dx, centerY + dy, z, pixelScale,
                STAFF_HEAD_DOWN + 180f + 10f * (float) Math.sin(angle));
    }

    // ===================== 风箱 / 灌注枪 / 指杆：保持"漂浮" =====================

    /** 风箱：上下轻浮（幅度 2px，速度 0.4）。 */
    public static void drawBellows(GuiGraphics graphics, float x, float y, float z, float scale) {
        drawFloating(graphics, bellows(), x, y, z, scale, 2f);
    }

    /** 灌注枪：上下轻浮（幅度 3px）。 */
    public static void drawInfusionGun(GuiGraphics graphics, float x, float y, float z, float scale) {
        drawFloating(graphics, infusionGun(), x, y, z, scale, 3f);
    }

    /** 指杆：上下轻浮（幅度 3px）。 */
    public static void drawPointer(GuiGraphics graphics, float x, float y, float z, float scale) {
        drawFloating(graphics, pointer(), x, y, z, scale, 3f);
    }

    // ===================== 置物台（风箱 / 灌注枪 / 指杆 的配方页用） =====================

    /**
     * 置物台（3D 块模型，照 Create 的 {@code AnimatedDeployer} / {@code AnimatedSpout} 画法）：
     * 在工具图标**下方**当"工作台"示意 —— 风箱、灌注枪、指杆的配方都是对<b>置物台 / 传送带上
     * 的物品</b>动手，这就是 Create 各页里那块底座的等价物。
     *
     * <p>数值照抄 Create 的 {@code AnimatedDeployer#draw}：折线 {@code XP(-15.5)·YP(22.5)}、
     * {@code atLocal(0, 2, 0)}、{@code scale} 20，<b>锚点 y 必须是 22、z 必须是 100</b>。
     * 置物台模型只有 1/8 格高，{@code atLocal(0,2,0)} 在 y 上再推 2×20=40 像素 —— 锚点给 22 时落点
     * 在 y≈62（正好压在 {@code JEI_SHADOW.render(62, 57)} 上）；之前锚点给了 26 就落到 66，
     * 超出 177×70 的背景、看起来"被砍了一半"。</p>
     *
     * @param x,y 置物台场景的锚点（与 Create 的 {@code deployer.draw(graphics, width/2-13, 22)} 同坐标）
     */
    public static void drawDepot(GuiGraphics graphics, float x, float y, float z) {
        PoseStack ms = graphics.pose();
        ms.pushPose();
        ms.translate(x, y, z);
        ms.mulPose(Axis.XP.rotationDegrees(-15.5f));
        ms.mulPose(Axis.YP.rotationDegrees(22.5f));
        GuiGameElement.of(AllBlocks.DEPOT.getDefaultState())
                .lighting(AnimatedKinetics.DEFAULT_LIGHTING)
                .atLocal(0, 2, 0)
                .scale(20)
                .render(graphics);
        ms.popPose();
    }

    /** 各工具最早的那套"上下轻浮"：`sin(t * 0.4) * amplitude`。 */
    private static void drawFloating(GuiGraphics graphics, ItemStack stack, float x, float y, float z,
                                     float scale, float amplitude) {
        float dy = (float) Math.sin(time() * 0.4f) * amplitude;
        GuiGameElement.of(stack)
                .<GuiGameElement.GuiRenderBuilder>at(x, y + dy, z)
                .scale(scale)
                .render(graphics);
    }

    /** 画一件贴图物品，绕贴图中心旋转 {@code degrees} 度，再整体平移 {@code (dx, dy)}。 */
    private static void drawRotated(GuiGraphics graphics, ItemStack stack, float x, float y, float z,
                                    float scale, float degrees, float dx, float dy) {
        float half = 8f * scale;
        float centerX = x + half + dx;
        float centerY = y + half + dy;

        PoseStack ms = graphics.pose();
        ms.pushPose();
        ms.translate(centerX, centerY, z);
        ms.mulPose(Axis.ZP.rotationDegrees(degrees));
        GuiGameElement.of(stack)
                .<GuiGameElement.GuiRenderBuilder>at(-half, -half, 0)
                .scale(scale)
                .render(graphics);
        ms.popPose();
    }

    // ===================== 研钵 / 碾钵：把杵拿出来捣 =====================

    /**
     * 研钵（{@code crusher = false}）与碾钵（{@code crusher = true}）：钵留在原地，杵按
     * {@link #strike} 抬起再砸下。两张贴图都用 {@code blit} 直接画，光照一致。
     */
    public static void drawMortar(GuiGraphics graphics, float x, float y, float z, float scale,
                                  boolean crusher) {
        float pound = strike(phase(20f));

        PoseStack ms = graphics.pose();
        ms.pushPose();
        ms.translate(x, y, z);
        ms.scale(scale, scale, 1f);

        // 钵（静态）
        graphics.blit(crusher ? CRUSHER_MORTAR_TEX : MORTAR_TEX, 0, 0, 0, 0, 16, 16, 16, 16);

        // 杵：抬起 3 像素（× scale）+ 绕自身中心小幅翻转
        ms.pushPose();
        ms.translate(8f, 9f, 0f);
        ms.mulPose(Axis.ZP.rotationDegrees(-7f * pound));
        ms.translate(-8f, -9f, 0f);
        ms.translate(0f, -3f * pound, 0f);
        graphics.blit(crusher ? CRUSHER_PESTLE_TEX : MORTAR_PESTLE_TEX, 0, 0, 0, 0, 16, 16, 16, 16);
        ms.popPose();

        ms.popPose();
    }
}
