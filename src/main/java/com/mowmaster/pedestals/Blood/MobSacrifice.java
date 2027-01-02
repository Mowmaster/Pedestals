package com.mowmaster.pedestals.Blood;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.List;
import java.util.Optional;

// One mob's entry in the pedestals:blood_sacrifice data map (data/<namespace>/data_maps/entity_type/blood_sacrifice.json):
//   "minecraft:zombie": {"rarity": 1.0, "drops": ["minecraft:rotten_flesh", "minecraft:iron_ingot"], "experience": 5}
// Every field is optional:
//   rarity      the multiplier for how rare the mob is (without it: the config's default_rarity)
//   drops       what its sacrifices can ask for, in comparator order: the first is signal 1, the second 2... Each is an
//               item, a tag ("#minecraft:wool") or a list of items, and counts as one drop. [] = the mob drops nothing
//               (it's killed by every sacrifice). Without it, the drops are read from the mob's loot table, in its order.
//   experience  the points a sacrifice costs (without it: what this very mob is worth when killed)
// Another datapack can change or add entries (a later pack's entry for the same mob wins), or take one out with
// "remove": ["minecraft:zombie"]. Entity tags work as keys too: "#c:bosses": {"rarity": 10}.
public record MobSacrifice(Optional<Float> rarity, Optional<List<Ingredient>> drops, Optional<Integer> experience)
{
    public static final MobSacrifice NONE = new MobSacrifice(Optional.empty(), Optional.empty(), Optional.empty());

    public static final Codec<MobSacrifice> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.floatRange(0, 1_000_000).optionalFieldOf("rarity").forGetter(MobSacrifice::rarity),
            Ingredient.CODEC.listOf().optionalFieldOf("drops").forGetter(MobSacrifice::drops),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("experience").forGetter(MobSacrifice::experience))
            .apply(instance, MobSacrifice::new));
}
