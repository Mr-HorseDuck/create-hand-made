package com.alben.createhandmade.compat.jei.category.animations;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.registry.ModItems;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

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

    // ===================== 贴图朝向约定 =====================

    /** handheld 类（锤 / 杖 / 杆）：握把在贴图左下角 (3,14)，作用端在右上角。 */
    private static final float HANDLE_LOCAL_X = 3f;
    private static final float HANDLE_LOCAL_Y = 14f;

    /** 冲压锤：作用端从右上抡到"砸向左下"约 190°。 */
    private static final float HAMMER_ARC_BASE = 190f;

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
        float swing = strike(phase(34f));

        PoseStack ms = graphics.pose();
        ms.pushPose();
        ms.translate(gripX, gripY, z);
        ms.mulPose(Axis.ZP.rotationDegrees(HAMMER_ARC_BASE + amplitudeDeg * swing));
        ms.scale(scale, scale, 1f);
        ms.translate(-HANDLE_LOCAL_X, -HANDLE_LOCAL_Y, 0f);
        GuiGameElement.of(new ItemStack(ModItems.PRESS_HAMMER.get()))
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
        drawRotated(graphics, new ItemStack(ModItems.STIRRING_STAFF.get()), x, y, z, scale,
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
        float swing = strike(phase(34f));

        PoseStack ms = graphics.pose();
        ms.pushPose();
        ms.translate(gripX - ITEM_Z_SHIFT_X, gripY - ITEM_Z_SHIFT_Y, z);
        applyBasinTilt(ms);
        ms.mulPose(Axis.ZP.rotationDegrees(HAMMER_ARC_BASE + amplitudeDeg * swing));
        ms.scale(scale, scale, 1f);
        ms.translate(-HANDLE_LOCAL_X, -HANDLE_LOCAL_Y, 0f);
        GuiGameElement.of(new ItemStack(ModItems.PRESS_HAMMER.get()))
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
        GuiGameElement.of(new ItemStack(ModItems.STIRRING_STAFF.get()))
                .<GuiGameElement.GuiRenderBuilder>at(0f, 0f, 0f)
                .scale(1)
                .render(graphics);
        ms.popPose();
    }

    /** 用物品的 3D 模型（{@link ItemDisplayContext#FIXED}）画工具，并开启深度测试。 */
    public static void drawItem3DInBasin(GuiGraphics graphics, ItemStack stack, float centerX, float centerY,
                                         float z, float pixelScale, float spinDegrees) {
        Minecraft mc = Minecraft.getInstance();
        PoseStack ms = graphics.pose();

        RenderSystem.enableDepthTest();
        ms.pushPose();
        ms.translate(centerX, centerY, z);
        applyBasinTilt(ms);
        ms.mulPose(Axis.ZP.rotationDegrees(spinDegrees));
        ms.scale(pixelScale, pixelScale, pixelScale);
        mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, 15728880,
                OverlayTexture.NO_OVERLAY, ms, graphics.bufferSource(), mc.level, 0);
        ms.popPose();
        graphics.flush();
    }

    /** 工作盆里的搅拌杖（真 3D 版）：模型直接画进盆的坐标系，杖头朝正下方。 */
    public static void drawStirringStaff3DInBasin(GuiGraphics graphics, float centerX, float centerY,
                                                  float z, float pixelScale) {
        float angle = phase(24f) * (float) (Math.PI * 2.0);
        float dx = (float) (Math.sin(angle) * 1.5);
        float dy = (float) (Math.cos(angle) * 1.0);
        drawItem3DInBasin(graphics, new ItemStack(ModItems.STIRRING_STAFF.get()),
                centerX + dx, centerY + dy, z, pixelScale,
                STAFF_HEAD_DOWN + 180f + 10f * (float) Math.sin(angle));
    }

    // ===================== 风箱 / 灌注枪 / 指杆：保持"漂浮" =====================

    /** 风箱：上下轻浮（幅度 2px，速度 0.4）。 */
    public static void drawBellows(GuiGraphics graphics, float x, float y, float z, float scale) {
        drawFloating(graphics, new ItemStack(ModItems.BELLOWS.get()), x, y, z, scale, 2f);
    }

    /** 灌注枪：上下轻浮（幅度 3px）。 */
    public static void drawInfusionGun(GuiGraphics graphics, float x, float y, float z, float scale) {
        drawFloating(graphics, new ItemStack(ModItems.INFUSION_GUN.get()), x, y, z, scale, 3f);
    }

    /** 指杆：上下轻浮（幅度 3px）。 */
    public static void drawPointer(GuiGraphics graphics, float x, float y, float z, float scale) {
        drawFloating(graphics, new ItemStack(ModItems.POINTER.get()), x, y, z, scale, 3f);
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
