package com.mowmaster.ironpedestals.Menus;

import com.mowmaster.ironpedestals.Blocks.Pedestal.PedestalSounds;
import com.mowmaster.ironpedestals.IronPedestalReferences;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Server -> client: a pedestal with its sounds off is about to break (or bone meal) the block at pos, so don't play the
// sound that comes with it. See PedestalSounds.
public record QuietBlockPayload(BlockPos pos) implements CustomPacketPayload
{
    public static final Type<QuietBlockPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(IronPedestalReferences.MODID, "quiet_block"));

    public static final StreamCodec<RegistryFriendlyByteBuf, QuietBlockPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, QuietBlockPayload::pos,
            QuietBlockPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }

    // Runs on the client's main thread
    public static void handle(QuietBlockPayload payload, IPayloadContext context)
    {
        PedestalSounds.quietNext(payload.pos());
    }
}
