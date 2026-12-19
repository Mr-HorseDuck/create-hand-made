package com.alben.createhandmade.recipe;

import com.alben.createhandmade.bellows.BellowsFanTypeNames;
import com.alben.createhandmade.bellows.BellowsFanTypes;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.item.ModItems;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.zurrtum.create.content.processing.recipe.ProcessingOutput;
import com.zurrtum.create.foundation.recipe.CreateSingleStackRollableRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 风箱的 L3 独占配方（{@code fan_type} + 单品输入，瞬发）。
 *
 * <p>介质体系 v2 起，{@code fan_type} 不再局限于模组内置的四个鼓风类型，
 * 而是任意已注册的 {@code create:fan_processing_type} 的 id —— 第三方模组
 * （Create: Dragons Plus 的 {@code coloring_*}、Create: More Catalysts 的
 * {@code exploding} 等）注册的类型也能写进配方。所以这里用
 * {@link Identifier} 而不是枚举，序列化格式也从裸名（{@code "blasting"}）
 * 升级为完整 id（{@code "create:blasting"}），旧写法经
 * {@link BellowsFanTypes#CODEC} 自动补全命名空间。</p>
 *
 * <p>0.8.0 起它还能当<b>手搓流水线的一步</b>（实现 {@link HandMadeAssemblyStep}）：
 * {@code create_hand_made:hand_sequenced_assembly} 的 {@code sequence} 里可以直接写一条
 * {@code create_hand_made:bellows_recipe}。推进走 {@code BellowsItem#selectBestType}
 * 的「命中过渡物品当前步骤」通道。</p>
 */
public record HandMadeBellowsRecipe(Identifier fanType, List<ProcessingOutput> results, Ingredient ingredient)
        implements CreateSingleStackRollableRecipe, HandMadeAssemblyStep {

    public static final MapCodec<HandMadeBellowsRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BellowsFanTypes.CODEC.fieldOf("fan_type").forGetter(HandMadeBellowsRecipe::fanType),
            ProcessingOutput.CODEC.listOf().optionalFieldOf("results", List.of()).forGetter(HandMadeBellowsRecipe::results),
            Ingredient.CODEC.fieldOf("ingredient").forGetter(HandMadeBellowsRecipe::ingredient)
    ).apply(instance, HandMadeBellowsRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, HandMadeBellowsRecipe> STREAM_CODEC = StreamCodec.composite(
            BellowsFanTypes.STREAM_CODEC, HandMadeBellowsRecipe::fanType,
            ProcessingOutput.STREAM_CODEC.apply(ByteBufCodecs.list()), HandMadeBellowsRecipe::results,
            Ingredient.CONTENTS_STREAM_CODEC, HandMadeBellowsRecipe::ingredient,
            HandMadeBellowsRecipe::new);

    /** 这一步显示什么：有译名的类型名 → 触媒示例 → 原始 id（兜底顺序）。 */
    public Component displayName() {
        if (fanType != null && BellowsFanTypeNames.findKey(fanType) != null) {
            return fanTypeName();
        }
        return mediaExample();
    }

    /**
     * 这一步的「示例触媒」：优先 {@code minecraft:} 命名空间的原版物品（沙子 / 细雪桶 / 灵魂营火…），
     * 没有就取第一个；一个触媒都没有时退回类型名。
     */
    public Component mediaExample() {
        List<ItemStack> media = BellowsMediaRegistry.mediaFor(fanType);
        if (media.isEmpty()) {
            return fanTypeName();
        }

        ItemStack example = media.getFirst();
        for (ItemStack stack : media) {
            if (BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("minecraft")) {
                example = stack;
                break;
            }
        }

        Component name = example.getHoverName();
        return media.size() == 1
                ? name
                : Component.translatable("create_hand_made.recipe.assembly.bellows_media_more", name, media.size());
    }

    /** 鼓风类型的显示名：有语言键就用译名，否则退回原始 id。 */
    public Component fanTypeName() {
        if (fanType == null) {
            return Component.literal("?");
        }
        String key = BellowsFanTypeNames.findKey(fanType);
        return key != null ? Component.translatable(key) : Component.literal(fanType.toString());
    }

    /** 鼓风类型的原始 id（诊断用：JEI 类别靠它标出是哪家的类型）。 */
    public String fanTypeLabel() {
        return fanType == null ? "?" : fanType.toString();
    }

    /** 风箱步骤的触媒物品（JEI 显示用）。 */
    public static net.minecraft.world.item.Item catalystItem() {
        return ModItems.BELLOWS;
    }

    @Nullable
    public Identifier getFanTypeId() {
        return fanType;
    }

    /** 作为流水线步骤时的描述：{@code 风箱 · <鼓风类型/触媒示例>}。 */
    public Component assemblyDescription() {
        return Component.translatable("create_hand_made.recipe.assembly.bellows", displayName());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public RecipeSerializer<? extends net.minecraft.world.item.crafting.Recipe<net.minecraft.world.item.crafting.SingleRecipeInput>> getSerializer() {
        return (RecipeSerializer) HandMadeRecipeTypes.BELLOWS_RECIPE.getSerializer();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public RecipeType<? extends net.minecraft.world.item.crafting.Recipe<net.minecraft.world.item.crafting.SingleRecipeInput>> getType() {
        return (RecipeType) HandMadeRecipeTypes.BELLOWS_RECIPE.getType();
    }
}
