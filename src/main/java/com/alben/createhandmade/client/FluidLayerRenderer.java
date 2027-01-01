package com.alben.createhandmade.client;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.item.InfusionGunContents;
import com.alben.createhandmade.item.InfusionGunItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * 把 {@link FluidStack} 画成「贴在物品平面上的液体方块」的 {@link SpecialModelRenderer}。
 *
 * <h3>为什么需要它</h3>
 * <p>灌注枪的液体层在旧 NeoForge 版里是 BEWLR（{@code CustomRenderedItemModelRenderer}），
 * 26.1 的 Create Fly 已经删掉了那套 API（见 {@link HandSawItemModel} 类注释）。本项目的替代路径是
 * 自定义 {@code ItemModel} + {@link SpecialModelRenderer}：{@link InfusionGunFluidModel} 负责
 * 「什么时候要液体层」，本类负责「怎么把液体画出来」。两者由 {@code items/infusion_gun.json}
 * 里的 {@code minecraft:composite} 与枪本体模型拼在一起。</p>
 *
 * <h3>层序：枪压水</h3>
 * <p>液体 quad 的 z 取 {@link #FLUID_Z}（= {@code 0.49}，物品两个面在 {@code 0.46875 ~ 0.53125}），
 * 也就是<b>落在枪身正面之后</b>。枪贴图不透明的像素天然把它盖住，只有贴图透明的地方
 * （枪管窗口）才看得见液体 —— 这正是旧版「先画液体、再画枪身」的等效做法，
 * 且不依赖两个图层谁的提交顺序在前。</p>
 *
 * <h3>坐标</h3>
 * <p>物品模型空间是 {@code [0,1]³}（管线最后统一做 {@code T(-0.5)}），所以液体从 {@code y = 0}
 * 往上长 {@code fill} 比例，{@code x} 铺满 {@code [0,1]}。</p>
 */
final class FluidLayerRenderer implements SpecialModelRenderer<FluidStack> {

    static final FluidLayerRenderer INSTANCE = new FluidLayerRenderer();

    /** 液体 quad 的 z。必须落在物品两个面（0.46875 / 0.53125）之间且靠后，见类注释「层序」。 */
    private static final float FLUID_Z = 0.49F;

    /** 水的默认染色（原版水体在绝大多数群系下的颜色）。其它流体按原色。 */
    private static final int WATER_TINT = 0x3F76E4;

    private FluidLayerRenderer() {
    }

    @Override
    public void submit(@Nullable FluidStack argument, PoseStack poseStack,
                       SubmitNodeCollector submitNodeCollector, int lightCoords,
                       int overlayCoords, boolean hasFoil, int outlineColor) {
        if (argument == null || argument.isEmpty()) {
            return;
        }

        float fill = Math.min(1.0F, argument.getAmount() / (float) InfusionGunContents.capacity());
        if (fill <= 0.0F) {
            return;
        }

        Fluid fluid = argument.getFluid();
        FluidState state = fluid.defaultFluidState();
        FluidModel model;
        try {
            model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(state);
        } catch (IllegalStateException | NullPointerException e) {
            // 第三方流体的 still 材质还没烘好时这里会拿不到模型。只吞这两种「可预期的缺失」，
            // 其余异常照旧往上报 —— 改造前是 catch Throwable，把真 bug 也一起吞了，只留下一句
            // 「液体层不显示」的黑箱现象，日志里什么都查不到。
            warnMissingModelOnce(state, e);
            return;
        }

        TextureAtlasSprite sprite = model.stillMaterial().sprite();
        // 原版水里 BlockTintSources.water() 的 color() 恒返回 -1（真正的颜色要靠 colorInWorld + 群系），
        // GUI 里没有世界坐标，所以取不到时沿用默认水色；其它流体有 tintSource 就按它的纯状态色，
        // 没有 tintSource（岩浆）按原色。
        BlockTintSource tintSource = model.tintSource();
        int tint = 0xFFFFFF;
        if (tintSource != null) {
            tint = tintSource.color(state.createLegacyBlock());
            if (tint == -1) {
                tint = fluid == Fluids.WATER ? WATER_TINT : 0xFFFFFF;
            }
        }
        int red = (tint >> 16) & 0xFF;
        int green = (tint >> 8) & 0xFF;
        int blue = tint & 0xFF;

        // 精灵来自方块图集（FluidStateModelSet 用 block/xxx_still 烘的），渲染类型必须绑定方块图集：
        // translucentItemSheet() 绑的是物品图集，用方块图集的 UV 会采到完全无关的像素（表现为白色液体）。
        submitNodeCollector.submitCustomGeometry(poseStack, Sheets.translucentBlockItemSheet(),
                (pose, buffer) -> emitQuad(buffer, pose, sprite, fill, red, green, blue, lightCoords, overlayCoords));
    }

    /** 缺模型只报一次，避免逐帧刷日志。 */
    private static boolean warnedMissingModel;

    private static void warnMissingModelOnce(FluidState state, RuntimeException cause) {
        if (warnedMissingModel) {
            return;
        }
        warnedMissingModel = true;
        CreateHandMade.LOGGER.warn(
                "Fluid layer skipped: no baked fluid model for {} ({}) -- later occurrences are silent",
                state.getType(), cause.toString());
    }

    /**
     * 发一个 quad（物品平面，朝 +Z）。
     *
     * <p>顶点格式必须与 {@link Sheets#translucentItemSheet()} 要求的 {@code NEW_ENTITY} 一致：
     * position / color / uv / uv1（overlay）/ uv2（lightmap）/ normal。缺元素会在
     * {@code BufferBuilder#beginVertex} 处抛 {@code IllegalStateException}。</p>
     */
    private static void emitQuad(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, float fill,
                                 int red, int green, int blue, int light, int overlay) {
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        // 纹理 v 轴向下：底边是 v1，液体从底边往上长，所以上边界向 v0 收
        float vTop = v1 - (v1 - v0) * fill;

        float x0 = 0.0F;
        float x1 = 1.0F;
        float yBottom = 0.0F;
        float yTop = fill;

        int alpha = 255;

        // 从 +Z 看逆时针：左下 → 右下 → 右上 → 左上
        vertex(buffer, pose, x0, yBottom, u0, v1, red, green, blue, alpha, light, overlay);
        vertex(buffer, pose, x1, yBottom, u1, v1, red, green, blue, alpha, light, overlay);
        vertex(buffer, pose, x1, yTop, u1, vTop, red, green, blue, alpha, light, overlay);
        vertex(buffer, pose, x0, yTop, u0, vTop, red, green, blue, alpha, light, overlay);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y,
                               float u, float v, int red, int green, int blue, int alpha, int light, int overlay) {
        buffer.addVertex(pose, x, y, FLUID_Z)
                .setColor(red, green, blue, alpha)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        // 液体只贴在物品平面上，不参与物品包围盒
    }

    @Override
    public FluidStack extractArgument(ItemStack stack) {
        return InfusionGunItem.getContents(stack).fluid();
    }
}
