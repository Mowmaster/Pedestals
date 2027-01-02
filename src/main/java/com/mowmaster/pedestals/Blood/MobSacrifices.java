package com.mowmaster.pedestals.Blood;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import com.mowmaster.pedestals.Config;
import com.mowmaster.pedestals.PedestalDataMaps;
import com.mowmaster.pedestals.PedestalReferences;
import com.mowmaster.pedestals.PedestalTags;
import com.mowmaster.pedestals.Pedestals;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

// What sacrifices of each kind of mob are like: how rare it is, the drops they ask for (the comparator's order) and the
// experience they cost. It comes from the pedestals:blood_sacrifice data map (MobSacrifice); drops the data map doesn't
// list are read from the mob's loot table, so mobs of other mods work without any setup. Worked out once per kind of
// mob and kept until the datapacks are reloaded. Server side; clients get the list for JEI (BloodSacrificesPayload).
@EventBusSubscriber(modid = PedestalReferences.MODID)
public final class MobSacrifices
{
    private MobSacrifices() {}

    // drops: one entry per comparator signal, from 1 up; empty = the mob drops nothing
    public record Info(Optional<Float> rarityOverride, List<Ingredient> drops, Optional<Integer> experience)
    {
        // The config's default is read each time, so changing it works without a reload
        public float rarity()
        {
            return rarityOverride.orElseGet(() -> (float) Config.BLOOD_DEFAULT_RARITY.getAsDouble());
        }

        // 0.1 (by default) for each possible drop
        public float dropBonus()
        {
            return (float) (Config.BLOOD_DROP_BONUS.getAsDouble() * drops.size());
        }
    }

    // The experience a mob of this kind is worth, smallest and largest (animals give a random amount)
    private record Experience(int least, int most) {}

    private static final Map<EntityType<?>, Info> INFO = new HashMap<>();
    private static final Map<EntityType<?>, Optional<Experience>> SAMPLES = new HashMap<>();

    public static Info of(ServerLevel level, EntityType<?> type)
    {
        Info known = INFO.get(type);
        if (known != null) return known;
        // builtInRegistryHolder(): the type's place in its registry, which is what tags and data maps hang on
        MobSacrifice entry = type.builtInRegistryHolder().getData(PedestalDataMaps.BLOOD_SACRIFICE);
        if (entry == null) entry = MobSacrifice.NONE;
        // (an empty tag can't be paid with anything, so it isn't asked for)
        List<Ingredient> drops = entry.drops().orElseGet(() -> dropsFromLootTable(level, type)).stream()
                .filter(drop -> drop.items().findAny().isPresent()).toList();
        Info info = new Info(entry.rarity(), drops, entry.experience());
        INFO.put(type, info);
        return info;
    }

    // ---- Reading loot tables ----

    // The items the mob's loot table can give, in the table's order, each once (chances, and conditions like "killed by
    // a player", don't matter here)
    private static List<Ingredient> dropsFromLootTable(ServerLevel level, EntityType<?> type)
    {
        List<Ingredient> drops = new ArrayList<>();
        try
        {
            type.getDefaultLootTable().ifPresent(table -> readTable(level.getServer().reloadableRegistries(), table, drops, new HashSet<>()));
        }
        catch (RuntimeException e)
        {
            Pedestals.LOGGER.warn("Couldn't read what {} drops; list its drops in the pedestals:blood_sacrifice data map", EntityType.getKey(type), e);
        }
        return drops;
    }

    // A loot table doesn't let other code look at its entries, so it's turned back into JSON with its own codec (the
    // same way it was read from its file) and the entries are read from that. done: tables already read, in case two
    // include each other.
    private static void readTable(ReloadableServerRegistries.Holder tables, ResourceKey<LootTable> key, List<Ingredient> drops, Set<ResourceKey<LootTable>> done)
    {
        if (!done.add(key)) return;
        // RegistryOps: JSON reading and writing that also knows the registries (enchantments, other loot tables...)
        RegistryOps<JsonElement> ops = tables.lookup().createSerializationContext(JsonOps.INSTANCE);
        LootTable.DIRECT_CODEC.encodeStart(ops, tables.getLootTable(key))
                .resultOrPartial(error -> Pedestals.LOGGER.warn("Couldn't read loot table {}: {}", key.identifier(), error))
                .ifPresent(json -> readEntries(tables, ops, json, drops, done));
    }

    // A table's pools, a pool's entries, or a group of entries: goes down until it finds items, tags and other tables
    private static void readEntries(ReloadableServerRegistries.Holder tables, RegistryOps<JsonElement> ops, @Nullable JsonElement json,
                                    List<Ingredient> drops, Set<ResourceKey<LootTable>> done)
    {
        if (json == null) return;
        if (json.isJsonArray())
        {
            json.getAsJsonArray().forEach(child -> readEntries(tables, ops, child, drops, done));
            return;
        }
        if (!json.isJsonObject()) return;
        JsonObject object = json.getAsJsonObject();
        switch (GsonHelper.getAsString(object, "type", ""))
        {
            case "minecraft:item" -> add(ops, object.get("name"), drops);
            case "minecraft:tag" -> add(ops, tagOf(object), drops);
            case "minecraft:loot_table" ->
            {
                // Another table's name, or a whole table written right here
                JsonElement value = object.get("value");
                if (value instanceof JsonPrimitive) readTable(tables, ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(value.getAsString())), drops, done);
                else readEntries(tables, ops, value, drops, done);
            }
            default ->
            {
                readEntries(tables, ops, object.get("pools"), drops, done);
                readEntries(tables, ops, object.get("entries"), drops, done);
                readEntries(tables, ops, object.get("children"), drops, done);
            }
        }
    }

    // 26.3 writes a tag entry as "items": "#minecraft:wool", 26.1.2 as "name": "minecraft:wool"
    private static @Nullable JsonElement tagOf(JsonObject entry)
    {
        if (entry.has("items")) return entry.get("items");
        return entry.get("name") instanceof JsonPrimitive name ? new JsonPrimitive("#" + name.getAsString()) : null;
    }

    // Adds an item, tag or list of items, unless earlier drops already cover all of it
    private static void add(RegistryOps<JsonElement> ops, @Nullable JsonElement json, List<Ingredient> drops)
    {
        if (json == null) return;
        Ingredient.CODEC.parse(ops, json).result().ifPresent(drop -> {
            // allMatch is also true for an empty tag, which then isn't added either
            boolean known = drop.items().allMatch(item -> drops.stream().anyMatch(earlier -> earlier.acceptsItem(item)));
            if (!known) drops.add(drop);
        });
    }

    // ---- The list for JEI ----

    // Every kind of mob that can be sacrificed: those with a spawn egg (every normal mob has one) or a data map entry
    private static List<BloodSacrificesPayload.Entry> list(ServerLevel level)
    {
        List<BloodSacrificesPayload.Entry> entries = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE)
        {
            if (type.builtInRegistryHolder().is(PedestalTags.CANNOT_BE_SACRIFICED)) continue;
            Optional<Experience> sample = SAMPLES.computeIfAbsent(type, unknown -> sampleExperience(level, unknown));
            if (sample.isEmpty()) continue;
            Info info = of(level, type);
            int none = Config.BLOOD_DEFAULT_EXPERIENCE.getAsInt(); // what mobs that give nothing cost
            int least = info.experience().orElse(sample.get().least() > 0 ? sample.get().least() : none);
            int most = info.experience().orElse(sample.get().most() > 0 ? sample.get().most() : none);
            entries.add(new BloodSacrificesPayload.Entry(EntityType.getKey(type), info.rarity(), info.dropBonus(), least, most,
                    info.drops().stream().map(MobSacrifices::withoutTag).toList()));
        }
        return entries;
    }

    // The same items as a plain list: after /reload this is sent before the tags are, and a client that gets a tag it
    // doesn't know yet can't read the packet
    private static Ingredient withoutTag(Ingredient drop)
    {
        return Ingredient.of(drop.items().map(Holder::value));
    }

    // Makes one such mob (without putting it in the world) and asks it. Empty: it isn't a mob, or couldn't be made.
    private static Optional<Experience> sampleExperience(ServerLevel level, EntityType<?> type)
    {
        // Only living things have attributes (health...), and every normal mob has a spawn egg
        if (!DefaultAttributes.hasSupplier(type)) return Optional.empty();
        if (SpawnEggItem.byId(type).isEmpty() && type.builtInRegistryHolder().getData(PedestalDataMaps.BLOOD_SACRIFICE) == null) return Optional.empty();
        try
        {
            Entity entity = type.create(level, EntitySpawnReason.LOAD);
            if (!(entity instanceof Mob mob)) return Optional.empty();
            // Slimes and magma cubes are worth their size, which they only get when they spawn: a medium one
            //? if >=26.3 {
            if (mob instanceof net.minecraft.world.entity.monster.cubemob.AbstractCubeMob cube) cube.setSize(2, true);
            //?} else {
            /*if (mob instanceof net.minecraft.world.entity.monster.Slime cube) cube.setSize(2, true);
            *///?}
            int least = Integer.MAX_VALUE;
            int most = 0;
            for (int roll = 0; roll < 30; roll++)
            {
                int experience = mob.getExperienceReward(level, null);
                least = Math.min(least, experience);
                most = Math.max(most, experience);
            }
            return Optional.of(new Experience(least, most));
        }
        // Another mod's mob may not like being made like this; "A | B" catches either kind of error
        catch (RuntimeException | LinkageError e)
        {
            Pedestals.LOGGER.debug("Couldn't make a {} to see what it's worth", EntityType.getKey(type), e);
            return Optional.empty();
        }
    }

    // A player joined, or the datapacks were reloaded (getPlayer() is null then, and everyone gets the new list)
    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event)
    {
        if (event.getPlayer() == null) clear();
        BloodSacrificesPayload payload = new BloodSacrificesPayload(BloodSacrifice.baseEnergy(false), BloodSacrifice.baseEnergy(true),
                list(event.getPlayerList().getServer().overworld()));
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event)
    {
        clear();
    }

    private static void clear()
    {
        INFO.clear();
        SAMPLES.clear();
    }
}
