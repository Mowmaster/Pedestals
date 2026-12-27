package com.mowmaster.ironpedestals.Blocks.Pedestal;

import com.mowmaster.ironpedestals.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.BitSet;
import java.util.List;
import java.util.function.Predicate;

// How far an upgrade is through its work card's positions, and which of them are worth looking at (one per upgrade
// row, never saved; BasePedestalBlockEntity#getWork). It keeps upgrades that work on every position at once (super
// speed) cheap, however big the area:
//  - Only "candidates" are looked at each operation: positions with a kind of block the upgrade works on (a crop, but
//    not the air above it). The whole area is read again a slice at a time, once every performance.rescan_ticks, so a
//    new crop is noticed within that time and there's never one big burst.
//  - At most performance.max_work_per_operation blocks are worked on per operation; the next one goes on from there.
//  - When a whole pass finds nothing to do it rests a little: 1 operation, then 2, 4... up to
//    performance.idle_ticks, and wakes as soon as a pass finds work.
// Without super speed it's what it always was: one position per operation, in turn, empty ones included.
//
//   work.start(level, positions, superSpeed, operationTicks, state -> ...is this a kind of block I work on...);
//   for (BlockPos target = work.next(); target != null; target = work.next()) { ...; work.did(); }
//   work.finish();
public final class UpgradeWork
{
    // Positions read straight away when an area is new, per operation (then it slows down to the rescan speed)
    private static final int FIRST_SCAN = 1024;

    private List<BlockPos> positions = List.of();
    // BitSet: a growable row of true/false bits, one per position; nextSetBit(i) finds the next true one quickly
    private final BitSet candidates = new BitSet();
    private int scanAt;
    private boolean scannedOnce;
    // Where the next operation goes on
    private int cursor;

    // This operation
    private boolean all;
    private boolean running;
    private boolean passed;
    private boolean wrapped;
    private int startAt;
    private int index;
    private int done;
    private int limit;
    private int operationTicks;

    // Resting: operations left, and how many passes in a row found nothing
    private int rest;
    private int idlePasses;

    // Begins an operation. all: every position (super speed) or just the next one.
    // The list is compared with "!=" on purpose: the pedestal makes a new list when the card, range or upgrade changes.
    public void start(ServerLevel level, List<BlockPos> workPositions, boolean all, int operationTicks, Predicate<BlockState> worthChecking)
    {
        if (workPositions != positions)
        {
            positions = workPositions;
            candidates.clear();
            scanAt = 0;
            scannedOnce = false;
            cursor = 0;
            rest = 0;
            idlePasses = 0;
        }
        this.all = all;
        this.operationTicks = operationTicks;
        done = 0;
        passed = false;
        running = !positions.isEmpty();
        if (!running || !all) return;

        scan(level, worthChecking);
        if (resting())
        {
            running = false;
            return;
        }
        passed = true;
        limit = Config.MAX_WORK.getAsInt();
        startAt = cursor < positions.size() ? cursor : 0;
        index = startAt - 1;
        wrapped = false;
    }

    // The next position to work on, or null when this operation is over
    public @Nullable BlockPos next()
    {
        if (!running) return null;
        if (!all)
        {
            running = false;
            index = cursor < positions.size() ? cursor : 0;
            cursor = (index + 1) % positions.size();
            return positions.get(index);
        }
        if (done >= limit)
        {
            running = false;
            cursor = index + 1;
            return null;
        }
        int found = candidates.nextSetBit(index + 1);
        if (found < 0 && !wrapped)
        {
            wrapped = true;
            found = candidates.nextSetBit(0);
        }
        if (found < 0 || (wrapped && found >= startAt))
        {
            // Been round once
            running = false;
            cursor = 0;
            return null;
        }
        index = found;
        return positions.get(index);
    }

    // Something was done at the current position (counts towards the limit)
    public void did()
    {
        done++;
    }

    // Can't go on (out of fuel): the next operation starts at this position again
    public void stop()
    {
        if (all) cursor = Math.max(index, 0);
        running = false;
    }

    public void finish()
    {
        if (all && passed) finished(done > 0, operationTicks);
    }

    // ---- Resting (also used on its own by upgrades that look for entities) ----

    // true: skip this operation
    public boolean resting()
    {
        if (rest <= 0) return false;
        rest--;
        return true;
    }

    // After a pass: rests longer each time nothing was done. 1 << n is 2 to the power n.
    public void finished(boolean worked, int operationTicks)
    {
        if (worked)
        {
            idlePasses = 0;
            return;
        }
        rest = Math.min(1 << Math.min(idlePasses, 10), Config.IDLE_TICKS.getAsInt() / Math.max(1, operationTicks));
        idlePasses++;
    }

    // Reads the next slice of the area. Positions in unloaded chunks aren't candidates (reading them would load the
    // chunk).
    private void scan(ServerLevel level, Predicate<BlockState> worthChecking)
    {
        int size = positions.size();
        int rescan = Config.RESCAN_TICKS.getAsInt();
        // Rounded up: enough per operation to get round the whole area in rescan ticks
        int count = (int) Math.min(size, ((long) size * operationTicks + rescan - 1) / rescan);
        if (!scannedOnce) count = Math.min(size, Math.max(count, FIRST_SCAN));
        for (int read = 0; read < count; read++)
        {
            BlockPos pos = positions.get(scanAt);
            candidates.set(scanAt, level.isLoaded(pos) && worthChecking.test(level.getBlockState(pos)));
            if (++scanAt >= size)
            {
                scanAt = 0;
                scannedOnce = true;
            }
        }
    }
}
