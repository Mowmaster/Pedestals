package com.mowmaster.pedestals.Items.Upgrades.Pedestal;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

// What a sacrifice reactor burned lately, kept in its upgrade data under these two keys: the kinds of the last
// sacrifices, oldest first (the variety bonus counts the different ones), and how often each of those was burned while
// it stayed among them (wear). Both reactors use it: for one a kind is a set of enchantments, for the other a mob.
public record SacrificeHistory(String recentKey, String wearKey)
{
    private static final Codec<List<String>> RECENT_CODEC = Codec.STRING.listOf();
    private static final Codec<Map<String, Integer>> WEAR_CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT);

    // uses: how often this kind was burned before, while it stayed recent. kinds: how many different ones are recent,
    // this one included.
    public record Use(int uses, int kinds) {}

    public List<String> recent(CompoundTag data)
    {
        return data.read(recentKey, RECENT_CODEC).orElse(List.of());
    }

    // What burning one more of this kind would count as, without doing it
    public Use peek(CompoundTag data, String kind, int remember)
    {
        return next(data, kind, remember, false);
    }

    // Burns one more of this kind; only the last "remember" sacrifices stay recent
    public Use add(CompoundTag data, String kind, int remember)
    {
        return next(data, kind, remember, true);
    }

    private Use next(CompoundTag data, String kind, int remember, boolean save)
    {
        List<String> recent = new ArrayList<>(recent(data));
        Map<String, Integer> wear = new HashMap<>(data.read(wearKey, WEAR_CODEC).orElse(Map.of()));
        int uses = recent.contains(kind) ? wear.getOrDefault(kind, 0) : 0;
        wear.put(kind, uses + 1);
        recent.add(kind);
        while (recent.size() > remember) recent.removeFirst();
        // keySet() is a view of the map: dropping keys from it drops their entries
        wear.keySet().retainAll(recent);
        if (save)
        {
            data.store(recentKey, RECENT_CODEC, recent);
            data.store(wearKey, WEAR_CODEC, wear);
        }
        return new Use(uses, new HashSet<>(recent).size());
    }
}
