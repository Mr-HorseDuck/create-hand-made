package com.alben.createhandmade.item;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/**
 * 研钵 / 碾钵「碗里的东西」：原料 + 本次加工时长（不含起手）。
 */
public record MortarContents(ItemStack stack, int durationTicks) {

    private static final Codec<MortarContents> NEW_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ItemStack.CODEC.fieldOf("stack").forGetter(MortarContents::stack),
            Codec.INT.optionalFieldOf("duration_ticks", 0).forGetter(MortarContents::durationTicks)
    ).apply(instance, MortarContents::new));

    public static final Codec<MortarContents> CODEC = Codec.either(NEW_CODEC, ItemStack.CODEC)
            .xmap(either -> either.map(contents -> contents, stack -> new MortarContents(stack, 0)),
                    Either::left);

    public static final StreamCodec<RegistryFriendlyByteBuf, MortarContents> STREAM_CODEC = StreamCodec.composite(
            ItemStack.STREAM_CODEC, MortarContents::stack,
            ByteBufCodecs.VAR_INT, MortarContents::durationTicks,
            MortarContents::new);

    /**
     * 值语义相等：{@code ItemStack} 没有覆写 {@code equals}，record 自动生成的 {@code equals}
     * 会退化成引用比较（连带 {@code isSameItemSameComponents} 恒 false）。这里按业务字段比较。
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof MortarContents other)) return false;
        return durationTicks == other.durationTicks
                && stack.getCount() == other.stack.getCount()
                && ItemStack.isSameItemSameComponents(stack, other.stack);
    }

    @Override
    public int hashCode() {
        // 只取 item + count + durationTicks：与 equals 一致（相等对象必然同 item/count），
        // 避开 26.1 中不确定是否存在的 ItemStack.hashItemAndComponents。
        return Objects.hash(stack.getItem(), stack.getCount(), durationTicks);
    }
}
