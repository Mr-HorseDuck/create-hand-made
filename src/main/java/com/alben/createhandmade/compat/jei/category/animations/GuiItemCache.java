package com.alben.createhandmade.compat.jei.category.animations;

import com.zurrtum.create.client.catnip.gui.element.GuiGameElement;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * {@code GuiGameElement.of(ItemStack)} 的 builder 缓存（0.8.1-hotfix）。
 *
 * <h3>为什么必须缓存：不缓存会吃光显存</h3>
 * <p>Create Fly 的 {@code GuiGameElement.of(ItemStack)} 每次都 new 一个
 * {@code ItemTransformRenderKey}，而 {@code ItemTransformElementRenderer.TEXTURES} 是
 * {@code IdentityHashMap<ItemTransformRenderKey, GpuTexture>} —— key 没有
 * {@code equals/hashCode}，只有 {@code static clear(key)} 会释放贴图。也就是说
 * 「每帧 new 一个 builder」等于每帧在显存里新建一张 PiP 贴图、并且永远不释放。</p>
 *
 * <p>实测症状：在 JEI 配方页挂几分钟后崩溃
 * {@code java.lang.IllegalStateException: VK_ERROR_OUT_OF_DEVICE_MEMORY: Failed to create image}
 * （栈：{@code ItemTransformElementRenderer.prepare} → {@code GpuTexture.create}）。</p>
 *
 * <h3>怎么用</h3>
 * <p>同一个「物品 + 缩放 + 内边距 + 旋转」复用同一个 builder（同一个 key），
 * 所以只建一次贴图；位置可以每帧用 {@code at(x, y, z)} 改 —— x/y/z 不进 key。
 * 不要自己调用 {@code .clear()}，那会把缓存里的贴图释放掉。</p>
 */
public final class GuiItemCache {

    private record Key(Item item, float scale, int padding, float xRotDeg, float yRotDeg, float zRotDeg) {
    }

    private static final Map<Key, GuiGameElement.GuiItemRenderBuilder> BUILDERS = new HashMap<>();

    private GuiItemCache() {
    }

    /** 无旋转、无内边距的常用情形。 */
    public static GuiGameElement.GuiItemRenderBuilder builder(ItemStack stack, float scale) {
        return builder(stack, scale, 0, 0f, 0f, 0f);
    }

    /**
     * @param scale   16 px 的倍数（{@code size = scale * 16 + padding}）
     * @param padding 贴图内边距（像素）
     * @param xRotDeg / yRotDeg / zRotDeg 角度制旋转（{@code GuiGameElement.rotate} 收的就是角度）
     */
    public static GuiGameElement.GuiItemRenderBuilder builder(ItemStack stack, float scale, int padding,
                                                              float xRotDeg, float yRotDeg, float zRotDeg) {
        Key key = new Key(stack.getItem(), scale, padding, xRotDeg, yRotDeg, zRotDeg);
        GuiGameElement.GuiItemRenderBuilder builder = BUILDERS.get(key);
        if (builder == null) {
            builder = GuiGameElement.of(stack.copyWithCount(1)).scale(scale).padding(padding);
            if (xRotDeg != 0f || yRotDeg != 0f || zRotDeg != 0f) {
                builder.rotate(xRotDeg, yRotDeg, zRotDeg);
            }
            BUILDERS.put(key, builder);
        }
        return builder;
    }
}
