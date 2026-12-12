package com.mowmaster.ironpedestals.Blocks.Pedestal;

import com.mowmaster.mowlib.ghost.GhostItem;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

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
    // Worked out from the work card when first needed, never saved (see BasePedestalBlockEntity#getWorkPositions)
    @Nullable List<BlockPos> workPositions;
    // The player the upgrade acts as; made again when the upgrade changes (it belongs to the upgrade's owner)
    @Nullable PedestalFakePlayer fakePlayer;

    boolean isEmpty()
    {
        return upgrade.isEmpty() && tool.isEmpty() && workCard.isEmpty() && filter.isEmpty();
    }
}
