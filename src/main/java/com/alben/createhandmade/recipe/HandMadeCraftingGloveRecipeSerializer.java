package com.alben.createhandmade.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/**
 * 合成手套 L3 独占配方的 serializer（{@code create_hand_made:crafting_glove_recipe}）。
 *
 * <p><b>为什么不能直接复用原版 {@link ShapedRecipe.Serializer}：</b>它的 codec
 * 返回类型就是 {@link ShapedRecipe}（不给子类留口），且它会把构造出的对象写死成
 * {@code ShapedRecipe}。而 {@link HandMadeCraftingGloveRecipe} 要覆盖
 * {@code getType()} / {@code getSerializer()}，所以必须由自己能构造子类。
 * 于是这里照抄它的字段布局，只把最后一步的工厂换成自己，并多两个可选字段：
 * {@code accept_mirrored}（与 Create 的 {@code mechanical_crafting} 同名字段）与
 * {@code mode}（{@code manual} / {@code motorless}，决定 JEI 归到哪一页）。</p>
 *
 * <p><b>线上格式：</b>先按原版 {@code ShapedRecipe} 的 streamCodec 读/写一格（pattern + result
 * + group/category/showNotification 都在 {@link ShapedRecipe.Serializer#STREAM_CODEC} 里），
 * 再读/写一个布尔 {@code accept_mirrored} 与一个枚举 {@code mode}（按 id 序写，1 字节）。
 * 所以这个 serializer 与 {@code create:mechanical_crafting} 的线上格式只差这两个字段。</p>
 */
public class HandMadeCraftingGloveRecipeSerializer
        implements RecipeSerializer<HandMadeCraftingGloveRecipe> {

    public static final MapCodec<HandMadeCraftingGloveRecipe> CODEC =
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                    ShapedRecipe.Serializer.CODEC.forGetter(r -> r),
                    Codec.BOOL.optionalFieldOf("accept_mirrored",
                                    HandMadeCraftingGloveRecipe.DEFAULT_ACCEPT_MIRRORED)
                            .forGetter(HandMadeCraftingGloveRecipe::acceptsMirrored),
                    Codec.STRING.optionalFieldOf("mode",
                                    HandMadeCraftingGloveRecipe.Mode.MANUAL.key())
                            .forGetter(r -> r.mode().key())
            ).apply(instance, HandMadeCraftingGloveRecipeSerializer::create));

    public static final StreamCodec<RegistryFriendlyByteBuf, HandMadeCraftingGloveRecipe> STREAM_CODEC =
            StreamCodec.composite(
                    ShapedRecipe.Serializer.STREAM_CODEC, r -> r,
                    ByteBufCodecs.BOOL, HandMadeCraftingGloveRecipe::acceptsMirrored,
                    ByteBufCodecs.STRING_UTF8, r -> r.mode().key(),
                    HandMadeCraftingGloveRecipeSerializer::create);

    /**
     * 从刚解出来的原版 {@link ShapedRecipe} 造出本模组的子类。
     *
     * <p>{@code ShapedRecipe} 的 {@code pattern} 是 public 字段，{@code category()} /
     * {@code getGroup()} / {@code getResultItem(null)} 都是公开访问器 —— 只是
     * {@code showNotification} 没有独立访问器，本模组也不需要它
     * （自定义 type 永远不进配方书，见 {@link HandMadeStonecuttingRecipe} 的说明），
     * 所以没有搬运它。</p>
     */
    private static HandMadeCraftingGloveRecipe create(ShapedRecipe shaped, boolean acceptMirrored,
                                                       String mode) {
        CraftingBookCategory category = shaped.category();
        String group = shaped.getGroup();
        ItemStack result = shaped.getResultItem(null);
        ShapedRecipePattern pattern = shaped.pattern;
        return new HandMadeCraftingGloveRecipe(group, category, pattern, result, acceptMirrored,
                HandMadeCraftingGloveRecipe.Mode.byKey(mode));
    }

    @Override
    public MapCodec<HandMadeCraftingGloveRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, HandMadeCraftingGloveRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
