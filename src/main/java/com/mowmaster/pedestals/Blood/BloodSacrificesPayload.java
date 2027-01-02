package com.mowmaster.pedestals.Blood;

import com.mowmaster.pedestals.PedestalReferences;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

// Server -> client, when joining and after /reload: every mob that can be sacrificed, with its rarity and drops. Clients
// don't have loot tables or this mod's data maps, so JEI's Blood Sacrifices page is made from this.
// energy, killedEnergy: what a sacrifice is worth before the multipliers, ordinary and powered up (the server's config).
public record BloodSacrificesPayload(int energy, int killedEnergy, List<Entry> entries) implements CustomPacketPayload
{
    public static final Type<BloodSacrificesPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "blood_sacrifices"));

    // drops: in comparator order, the first is signal 1
    public record Entry(Identifier mob, float rarity, float dropBonus, int leastExperience, int mostExperience, List<Ingredient> drops)
    {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, Entry::mob,
                ByteBufCodecs.FLOAT, Entry::rarity,
                ByteBufCodecs.FLOAT, Entry::dropBonus,
                ByteBufCodecs.VAR_INT, Entry::leastExperience,
                ByteBufCodecs.VAR_INT, Entry::mostExperience,
                Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()), Entry::drops,
                Entry::new);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, BloodSacrificesPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BloodSacrificesPayload::energy,
            ByteBufCodecs.VAR_INT, BloodSacrificesPayload::killedEnergy,
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list()), BloodSacrificesPayload::entries,
            BloodSacrificesPayload::new);

    // The client's copy (only handle writes it, on the client's main thread)
    private static BloodSacrificesPayload received = new BloodSacrificesPayload(0, 0, List.of());

    public static BloodSacrificesPayload received()
    {
        return received;
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }

    public static void handle(BloodSacrificesPayload payload, IPayloadContext context)
    {
        received = payload;
    }
}
