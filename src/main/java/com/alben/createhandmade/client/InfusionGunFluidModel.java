package com.alben.createhandmade.client;

import com.alben.createhandmade.item.InfusionGunItem;
import com.mojang.serialization.MapCodec;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

/**
 * 灌注枪的<b>液体层</b>模型：枪本体仍由普通 JSON 模型绘制，本模型只负责在枪身之后
 * 追加一层「按容量填充的液体」。
 *
 * <h3>接法</h3>
 * <p>{@code assets/create_hand_made/items/infusion_gun.json} 用 {@code minecraft:composite}
 * 把 {@code minecraft:model}（枪本体）与本模型拼起来，顺序<b>本体在前</b>：</p>
 * <pre>
 * {
 *   "model": {
 *     "type": "minecraft:composite",
 *     "models": [
 *       { "type": "minecraft:model", "model": "create_hand_made:item/infusion_gun" },
 *       { "type": "create_hand_made:infusion_gun_fluid" }
 *     ]
 *   }
 * }
 * </pre>
 *
 * <h3>为什么不整体重写枪的 ItemModel</h3>
 * <p>枪本体没有动画也没有多图层，用 {@code minecraft:model} 就够了；只有液体是动态的。
 * 拆成「普通模型 + 一个只加图层的模型」比在 {@code MortarItemModel} 那种大模型里
 * 复制一遍烘焙流程省事得多，也不会在枪的贴图/模型改动时连累液体层。</p>
 *
 * <h3>不显示的上下文</h3>
 * <p>第一/第三人称手持、掉落物（{@code GROUND}）、展示框（{@code FIXED}）不画液体：
 * 这些上下文里枪是斜着贴向镜头的，平面液体看起来像一块浮空的水方块。GUI 槽位、
 * 物品栏、JEI、仓储管理员的 3D 网格照常显示。</p>
 */
public final class InfusionGunFluidModel implements ItemModel {

    /** 模型类型 id（{@code items/infusion_gun.json} 里写 {@code "type": "create_hand_made:infusion_gun_fluid"}）。 */
    public static final Identifier TYPE_ID =
            Identifier.fromNamespaceAndPath("create_hand_made", "infusion_gun_fluid");

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver,
                       ItemDisplayContext displayContext, @Nullable ClientLevel level,
                       @Nullable ItemOwner owner, int seed) {
        if (isFluidHiddenContext(displayContext)) {
            return;
        }

        FluidStack fluid = InfusionGunItem.getContents(item).fluid();
        if (fluid.isEmpty()) {
            return;
        }

        output.appendModelIdentityElement(this);
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        layer.setupSpecialModel(FluidLayerRenderer.INSTANCE, fluid);
    }

    private static boolean isFluidHiddenContext(ItemDisplayContext displayContext) {
        return displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || displayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || displayContext == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || displayContext == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || displayContext == ItemDisplayContext.GROUND
                || displayContext == ItemDisplayContext.FIXED;
    }

    /**
     * 无参数的 {@link ItemModel.Unbaked}：JSON 里只写 {@code "type"} 就行。
     */
    public record Unbaked() implements ItemModel.Unbaked {

        private static final Unbaked INSTANCE = new Unbaked();

        public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(INSTANCE);

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            // 没有依赖的模型文件
        }

        @Override
        public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
            return new InfusionGunFluidModel();
        }
    }
}
