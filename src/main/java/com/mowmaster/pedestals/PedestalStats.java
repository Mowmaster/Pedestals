package com.mowmaster.pedestals;

import com.mowmaster.pedestals.Blocks.Pedestal.PedestalFakePlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

// What a player's pedestals have done, as statistics of their own (Statistics screen > General), so none of it is
// mixed up with what the player did: "Blocks Broken by Pedestals", "Mobs Killed by Pedestals"... Servers can use them
// like any other statistic, e.g. a scoreboard objective of minecraft.custom:pedestals.mobs_killed.
// The player's own statistics and the kill scoreboards never count pedestal work (see PedestalFakePlayer).
// They go to the upgrade's owner (whoever put it in), online or not; an upgrade without an owner counts for nobody.
@EventBusSubscriber(modid = PedestalReferences.MODID)
public final class PedestalStats
{
    private PedestalStats() {}

    // A custom statistic is just a name in the custom_stat registry (the value is that same name)
    private static final DeferredRegister<Identifier> STATS = DeferredRegister.create(Registries.CUSTOM_STAT, PedestalReferences.MODID);

    public static final DeferredHolder<Identifier, Identifier> BLOCKS_BROKEN = STATS.register("blocks_broken", id -> id);
    public static final DeferredHolder<Identifier, Identifier> BLOCKS_PLACED = STATS.register("blocks_placed", id -> id);
    public static final DeferredHolder<Identifier, Identifier> MOBS_KILLED = STATS.register("mobs_killed", id -> id);
    public static final DeferredHolder<Identifier, Identifier> ANIMALS_BRED = STATS.register("animals_bred", id -> id);

    // Statistics of owners who aren't online: the game only saves online players' own, so these are saved here
    private static final Set<ServerStatsCounter> OFFLINE = new HashSet<>();

    public static void register(IEventBus modEventBus)
    {
        STATS.register(modEventBus);
        // Stats.CUSTOM.get makes the statistic itself (and says how it's shown: a plain number). Without this it wouldn't be in
        // the Statistics screen until first used. enqueueWork: on the main thread, as setup runs in parallel.
        modEventBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> {
            for (DeferredHolder<Identifier, Identifier> stat : List.of(BLOCKS_BROKEN, BLOCKS_PLACED, MOBS_KILLED, ANIMALS_BRED))
            {
                Stats.CUSTOM.get(stat.get(), StatFormatter.DEFAULT);
            }
        }));
    }

    // One more for the fake player's owner
    public static void count(PedestalFakePlayer player, DeferredHolder<Identifier, Identifier> name)
    {
        MinecraftServer server = player.level().getServer();
        if (player.getOwner() == null || server == null) return;
        Stat<Identifier> stat = Stats.CUSTOM.get(name.get());
        ServerPlayer owner = server.getPlayerList().getPlayer(player.getOwner().profile().id());
        if (owner != null)
        {
            owner.awardStat(stat); // also updates scoreboards made from this statistic
            return;
        }
        ServerStatsCounter counter = server.getPlayerList().getPlayerStats(player.ownerLookup());
        counter.increment(player, stat, 1);
        OFFLINE.add(counter);
    }

    // ---- Where the numbers come from (kills and breeding: PedestalFakePlayer) ----

    // LOWEST: after protection mods, and cancelled events skip it, so only what really happens counts. Every upgrade
    // that breaks or places blocks fires these.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BreakBlockEvent event)
    {
        if (event.getPlayer() instanceof PedestalFakePlayer player) count(player, BLOCKS_BROKEN);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event)
    {
        if (event.getEntity() instanceof PedestalFakePlayer player) count(player, BLOCKS_PLACED);
    }

    // ---- Saving offline owners' statistics, with the world ----

    @SubscribeEvent
    public static void onSave(LevelEvent.Save event)
    {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        OFFLINE.forEach(ServerStatsCounter::save);
        OFFLINE.clear();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event)
    {
        OFFLINE.forEach(ServerStatsCounter::save);
        OFFLINE.clear();
    }
}
