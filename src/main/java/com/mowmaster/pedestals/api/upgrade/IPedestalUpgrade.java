package com.mowmaster.pedestals.api.upgrade;

import com.mowmaster.mowlib.workcard.WorkCardType;
import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.function.Consumer;

// Implemented by upgrade items. A pedestal holds one upgrade and calls it every server tick.
// Most upgrades should extend ItemUpgradeBase instead, which adds the work speed, modifiers, fuel, tools, mode
// switching and tooltips; this interface is what the pedestal itself needs, so another mod can write an upgrade
// from scratch if it wants to.
// Per-pedestal state (positions reached, timers...) goes in pedestal.getUpgradeData(), not on the upgrade item:
// the pedestal clears it whenever the upgrade, tool or work card changes.
public interface IPedestalUpgrade
{
    // Every server tick while the upgrade is in a pedestal
    void tick(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade);

    // Just put in a pedestal. player is null when it wasn't a player (e.g. loaded from an old world).
    default void onAdded(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade, @Nullable Player player)
    {
    }

    // About to be taken out, or dropped because the pedestal broke
    default void onRemoved(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
    }

    // Just before the pedestal throws away its upgrade data (the tool or work card changed, or a new upgrade went in).
    // Not called when the upgrade itself is taken out: onRemoved runs then instead.
    default void onUpgradeDataReset(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
    }

    // With the pedestal's collision augment, once per operation: the entities touching the pedestal (in its block
    // space: lying on top of it, or a player standing on it). ItemUpgradeBase calls this from its tick.
    default void onCollide(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade, List<Entity> touching)
    {
    }

    // The comparator output while this upgrade is in (0-15), or -1 to use the pedestal's item fill level
    default int getComparatorSignal(BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        return -1;
    }

    // A short line about what the upgrade is doing right now, for the label shown when looking at the pedestal and the
    // chat summary (null = nothing to say). Runs on the client too, in the upgrade's row, so it can only use what's synced
    // (the upgrade data, after a pedestal.update()).
    default @Nullable Component getStatus(BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        return null;
    }

    // Which work cards the upgrade uses (null = none), and how far away their positions may be from this pedestal
    // (ItemUpgradeBase: the pedestal tier's range plus the upgrade's range modifier)
    default @Nullable WorkCardType getWorkCardType(ItemStack upgrade)
    {
        return null;
    }

    default int getWorkRange(BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        return 0;
    }

    // What stops the upgrade working right now (a missing or wrong work card, no tool, no energy...), each as an
    // UpgradeProblem: the menu shows a red "!" on that slot and explains it. The pedestal calls this once a second,
    // in the upgrade's row (so getWorkCard(), getTool()... are this row's). Consumer<T>: something you hand values to
    // (here: problems.accept(problem)).
    default void findProblems(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade, Consumer<UpgradeProblem> problems)
    {
    }

    // The tool used when none is inserted (e.g. the breaker acts like a stone pickaxe)
    default ItemStack getDefaultTool()
    {
        return ItemStack.EMPTY;
    }
}
