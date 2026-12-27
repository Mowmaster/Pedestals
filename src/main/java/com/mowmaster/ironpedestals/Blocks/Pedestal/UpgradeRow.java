package com.mowmaster.ironpedestals.Blocks.Pedestal;

import com.mowmaster.mowlib.ghost.GhostItem;
import com.mowmaster.ironpedestals.api.upgrade.UpgradeProblem;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// One row of a pedestal's upgrade slots: an upgrade, its tool, work card and filter, and the upgrade's own state for
// this pedestal. A pedestal has one row per Config.TierValues#upgradeRows (1 up to gold; diamond 2, netherite 3, netherstar 4 by default), and
// every row's upgrade ticks.
//
// Only BasePedestalBlockEntity touches these fields (package-private: no "public"). Upgrades never see a row: the
// pedestal runs each upgrade "in" its row (BasePedestalBlockEntity#inRow), and getUpgrade(), getTool(),
// getWorkCard(), getFilter(), getUpgradeData()... answer for that row. So every upgrade works in any row unchanged.
final class UpgradeRow
{
    ItemStack upgrade = ItemStack.EMPTY;
    ItemStack tool = ItemStack.EMPTY;
    ItemStack workCard = ItemStack.EMPTY;
    ItemStack filter = ItemStack.EMPTY;
    // The upgrade's own saved state for this pedestal (1.20 kept it on the upgrade item's NBT)
    CompoundTag upgradeData = new CompoundTag();
    // Items the upgrade is missing, shown to players (synced to clients)
    List<GhostItem> ghosts = List.of();
    // What stops the upgrade working (synced to clients: the menu's red "!"), worked out once a second
    // (BasePedestalBlockEntity#refreshProblems)
    List<UpgradeProblem> problems = List.of();
    // Problems the upgrade reported while working, each with the game time it stops counting unless reported again
    // (never saved). LinkedHashMap: a map that keeps the order things were put in.
    final Map<UpgradeProblem, Long> reported = new LinkedHashMap<>();
    // Worked out from the work card when first needed, never saved (see BasePedestalBlockEntity#getWorkPositions)
    @Nullable List<BlockPos> workPositions;
    // Which positions are worth checking, and where the upgrade is up to (never saved)
    final UpgradeWork work = new UpgradeWork();
    // The player the upgrade acts as; made again when the upgrade changes (it belongs to the upgrade's owner)
    @Nullable PedestalFakePlayer fakePlayer;

    boolean isEmpty()
    {
        return upgrade.isEmpty() && tool.isEmpty() && workCard.isEmpty() && filter.isEmpty();
    }
}
