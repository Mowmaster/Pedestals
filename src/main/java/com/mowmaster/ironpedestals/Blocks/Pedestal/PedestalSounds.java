package com.mowmaster.ironpedestals.Blocks.Pedestal;

import com.mowmaster.ironpedestals.IronPedestalReferences;
import com.mowmaster.ironpedestals.Menus.QuietBlockPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;

// The pedestal's sound switch (the disc button in its menu, BasePedestalBlockEntity#hasSounds). While the upgrades of a
// pedestal with its sounds off run (quietly), every sound the server plays is cancelled, whoever plays it: the
// upgrade itself, the fake player's tool swings, the mob it hits, a block it places... so upgrades don't each have to
// check the switch.
// Breaking a block and bone meal are different: the server sends one "level event" and each client makes its own sound
// (and particles) from it. For those the clients nearby are told first which block to be quiet about
// (QuietBlockPayload), and ClientSide/PedestalQuietBlocks drops that sound. Packets arrive in the order they're sent.
@EventBusSubscriber(modid = IronPedestalReferences.MODID)
public final class PedestalSounds
{
    private PedestalSounds() {}

    // How far away a client can get a level event (vanilla's distance)
    private static final double LEVEL_EVENT_RANGE = 64;
    // How long a client waits for the sound it was told about
    private static final long QUIET_NANOS = 500_000_000L;

    // Server thread only: a pedestal with its sounds off is working right now
    private static boolean quiet;
    // Client thread only: blocks whose next sound is dropped, and until when (System.nanoTime)
    private static final Map<BlockPos, Long> QUIET_BLOCKS = new HashMap<>();

    // Runs action, without its sounds if sounds is false. try/finally: the old value comes back even after an exception.
    public static void run(boolean sounds, Runnable action)
    {
        boolean previous = quiet;
        quiet = !sounds;
        try
        {
            action.run();
        }
        finally
        {
            quiet = previous;
        }
    }

    // ---- Server: sounds the server plays ----

    @SubscribeEvent
    public static void onSoundAt(PlayLevelSoundEvent.AtPosition event)
    {
        cancelIfQuiet(event);
    }

    @SubscribeEvent
    public static void onSoundFrom(PlayLevelSoundEvent.AtEntity event)
    {
        cancelIfQuiet(event);
    }

    // The side is checked first: in singleplayer the client's own sounds come through here too, on another thread
    private static void cancelIfQuiet(PlayLevelSoundEvent event)
    {
        if (!event.getLevel().isClientSide() && quiet) event.setCanceled(true);
    }

    // ---- Server: sounds the clients make ----

    // LOWEST: after protection mods, so it only runs for a block that really breaks (cancelled events skip it)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BreakBlockEvent event)
    {
        if (event.getLevel() instanceof ServerLevel level) beforeLevelEvent(level, event.getPos());
    }

    // Call before a level event with a sound (level.levelEvent(...)): tells the clients nearby to leave its sound out
    // if the working pedestal's sounds are off
    public static void beforeLevelEvent(ServerLevel level, BlockPos pos)
    {
        if (!quiet) return;
        PacketDistributor.sendToPlayersNear(level, null, pos.getX(), pos.getY(), pos.getZ(), LEVEL_EVENT_RANGE, new QuietBlockPayload(pos.immutable()));
    }

    // ---- Client ----

    public static void quietNext(BlockPos pos)
    {
        long now = System.nanoTime();
        QUIET_BLOCKS.values().removeIf(until -> until - now < 0);
        QUIET_BLOCKS.put(pos, now + QUIET_NANOS);
    }

    // Whether the sound about to play at pos is one to drop (once per quietNext)
    public static boolean takeQuiet(BlockPos pos)
    {
        Long until = QUIET_BLOCKS.remove(pos);
        return until != null && until - System.nanoTime() >= 0;
    }
}
