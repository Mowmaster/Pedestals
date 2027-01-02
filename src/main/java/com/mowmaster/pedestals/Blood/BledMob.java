package com.mowmaster.pedestals.Blood;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;

// What a mob that's being sacrificed carries around (an entity data attachment, PedestalAttachments.BLED_MOB; saved with
// the mob). It's kept on the mob rather than in the pedestal, so the rising cost belongs to that mob whichever pedestal
// uses it, and is gone with it when it dies.
//   sacrifices   how many it gave (each makes the next one cost more)
//   experience   the points it's worth, asked once (animals give a random amount, and asking a baby zombie makes it
//                worth more every time); -1 = not asked yet
//   pedestal     the sacrifice pedestal it belongs to, until heldUntil (a game time): others leave it alone. The pedestal
//                renews this every operation, so a mob is free again soon after its pedestal is gone.
public record BledMob(int sacrifices, int experience, BlockPos pedestal, long heldUntil)
{
    // No pedestal is ever here: a mob held by it is left alone by all of them (one that can't be hurt, for a while)
    public static final BlockPos NOBODY = new BlockPos(0, Integer.MIN_VALUE, 0);

    public static final BledMob FRESH = new BledMob(0, -1, NOBODY, 0);

    public static final MapCodec<BledMob> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.INT.optionalFieldOf("sacrifices", 0).forGetter(BledMob::sacrifices),
            Codec.INT.optionalFieldOf("experience", -1).forGetter(BledMob::experience),
            BlockPos.CODEC.optionalFieldOf("pedestal", NOBODY).forGetter(BledMob::pedestal),
            Codec.LONG.optionalFieldOf("held_until", 0L).forGetter(BledMob::heldUntil))
            .apply(instance, BledMob::new));

    // Records can't be changed, so each of these returns a changed copy ("wither" methods)
    public BledMob heldBy(BlockPos pedestal, long until)
    {
        return new BledMob(sacrifices, experience, pedestal, until);
    }

    public BledMob worth(int points)
    {
        return new BledMob(sacrifices, points, pedestal, heldUntil);
    }

    public BledMob oneMore()
    {
        return new BledMob(sacrifices + 1, experience, pedestal, heldUntil);
    }

    public boolean isHeldByAnother(BlockPos asking, long now)
    {
        return heldUntil > now && !pedestal.equals(asking);
    }
}
