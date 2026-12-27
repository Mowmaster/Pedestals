package com.mowmaster.ironpedestals.Menus;

import com.mowmaster.ironpedestals.IronPedestalReferences;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

// Server -> client: puffs of coloured dust where a pedestal's upgrades worked. One packet for everything a pedestal
// did in the last few ticks (BasePedestalBlockEntity#sendParticles), instead of a vanilla particle packet per block.
public record WorkParticlesPayload(List<Spot> spots) implements CustomPacketPayload
{
    public static final Type<WorkParticlesPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(IronPedestalReferences.MODID, "work_particles"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorkParticlesPayload> STREAM_CODEC = StreamCodec.composite(
            Spot.STREAM_CODEC.apply(ByteBufCodecs.list()), WorkParticlesPayload::spots,
            WorkParticlesPayload::new);

    // One puff: where, and its colour (0xRRGGBB)
    public record Spot(Vec3 pos, int rgb)
    {
        public static final StreamCodec<RegistryFriendlyByteBuf, Spot> STREAM_CODEC = StreamCodec.composite(
                Vec3.STREAM_CODEC, Spot::pos,
                ByteBufCodecs.INT, Spot::rgb,
                Spot::new);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }

    // Runs on the client's main thread. The same puff vanilla's packet made: 4 particles, spread 0.1, standing still.
    public static void handle(WorkParticlesPayload payload, IPayloadContext context)
    {
        Level level = context.player().level();
        RandomSource random = level.getRandom();
        for (Spot spot : payload.spots())
        {
            DustParticleOptions dust = new DustParticleOptions(spot.rgb(), 1.0F);
            for (int count = 0; count < 4; count++)
            {
                level.addParticle(dust, spot.pos().x + random.nextGaussian() * 0.1, spot.pos().y + random.nextGaussian() * 0.1,
                        spot.pos().z + random.nextGaussian() * 0.1, 0, 0, 0);
            }
        }
    }
}
