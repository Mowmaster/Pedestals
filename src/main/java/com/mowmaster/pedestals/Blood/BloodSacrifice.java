package com.mowmaster.pedestals.Blood;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.pedestals.Config;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;

// What a blood sacrifice holds (the pedestals:blood_sacrifice item component), worked out when it's made, so a config or
// datapack change doesn't touch the ones already lying around:
//   mob       whose blood it is (also its "kind" for the reactor's variety and wear)
//   energy    what it's worth before the multipliers, the kill bonus included
//   killed    the mob died giving it: it's powered up (and glints)
//   rarity, drops, offering, level   its multipliers (level: for the sacrifices the mob gave before this one); the
//             reactor adds its own (variety, bloodlust) to them, then multiplies
public record BloodSacrifice(Identifier mob, int energy, boolean killed, float rarity, float drops, float offering, float level)
{
    public static final Codec<BloodSacrifice> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Identifier.CODEC.fieldOf("mob").forGetter(BloodSacrifice::mob),
            Codec.INT.fieldOf("energy").forGetter(BloodSacrifice::energy),
            Codec.BOOL.optionalFieldOf("killed", false).forGetter(BloodSacrifice::killed),
            Codec.FLOAT.optionalFieldOf("rarity", 1f).forGetter(BloodSacrifice::rarity),
            Codec.FLOAT.optionalFieldOf("drops", 0f).forGetter(BloodSacrifice::drops),
            Codec.FLOAT.optionalFieldOf("offering", 0f).forGetter(BloodSacrifice::offering),
            Codec.FLOAT.optionalFieldOf("level", 0f).forGetter(BloodSacrifice::level))
            .apply(instance, BloodSacrifice::new));

    public static final StreamCodec<ByteBuf, BloodSacrifice> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, BloodSacrifice::mob,
            ByteBufCodecs.VAR_INT, BloodSacrifice::energy,
            ByteBufCodecs.BOOL, BloodSacrifice::killed,
            ByteBufCodecs.FLOAT, BloodSacrifice::rarity,
            ByteBufCodecs.FLOAT, BloodSacrifice::drops,
            ByteBufCodecs.FLOAT, BloodSacrifice::offering,
            ByteBufCodecs.FLOAT, BloodSacrifice::level,
            BloodSacrifice::new);

    // What a new one is worth before the multipliers: its hearts, and the bonus if the mob died giving them
    public static int baseEnergy(boolean killed)
    {
        double energy = Config.BLOOD_HEARTS.getAsDouble() * Config.BLOOD_ENERGY_PER_HEART.getAsInt() + (killed ? Config.BLOOD_KILL_BONUS.getAsInt() : 0);
        return (int) Math.min(Integer.MAX_VALUE, Math.round(energy));
    }

    // Its own multipliers together (without the reactor's)
    public float multiplier()
    {
        return rarity + drops + offering + level;
    }

    // The mob's name, or its id if it no longer exists (its mod was removed)
    public Component mobName()
    {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(mob).map(EntityType::getDescription).orElseGet(() -> Component.literal(mob.toString()));
    }
}
