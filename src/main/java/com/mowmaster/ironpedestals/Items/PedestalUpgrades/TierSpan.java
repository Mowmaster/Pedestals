package com.mowmaster.ironpedestals.Items.PedestalUpgrades;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.ironpedestals.Blocks.Pedestal.PedestalTier;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

// The tiers a pedestal upgrade covers: it takes a pedestal of tier "from" up to tier "to" (copper upgrade: 0 -> 1;
// copper + iron + gold: 0 -> 3).
public record TierSpan(int from, int to)
{
    public static final int MAX = PedestalTier.values().length - 1;

    // validate: a span that goes down or nowhere is refused when loading (with this message) instead of misbehaving later
    public static final Codec<TierSpan> CODEC = RecordCodecBuilder.<TierSpan>create(instance -> instance.group(
                    Codec.intRange(0, MAX).fieldOf("from").forGetter(TierSpan::from),
                    Codec.intRange(0, MAX).fieldOf("to").forGetter(TierSpan::to))
            .apply(instance, TierSpan::new))
            .validate(span -> span.from() < span.to() ? DataResult.success(span) : DataResult.error(() -> "\"to\" must be above \"from\": " + span));

    public static final StreamCodec<ByteBuf, TierSpan> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TierSpan::from,
            ByteBufCodecs.VAR_INT, TierSpan::to,
            TierSpan::new);

    // These joined end to end (in any order), or null if there's a gap, a tier twice, or fewer than two
    public static @Nullable TierSpan join(List<TierSpan> spans)
    {
        if (spans.size() < 2) return null;
        List<TierSpan> sorted = spans.stream().sorted(Comparator.comparingInt(TierSpan::from)).toList();
        for (int index = 1; index < sorted.size(); index++)
        {
            if (sorted.get(index).from() != sorted.get(index - 1).to()) return null;
        }
        return new TierSpan(sorted.getFirst().from(), sorted.getLast().to());
    }
}
