package com.mowmaster.pedestals.Items.Upgrades.Pedestal;

import com.mowmaster.mowlib.transport.AmountResource;
import com.mowmaster.mowlib.transport.EnergyTransportType;
import com.mowmaster.mowlib.transport.TransportStorage;
import com.mowmaster.mowlib.transport.TransportTypes;
import com.mowmaster.mowlib.workcard.WorkCardType;
import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.pedestals.Blood.BloodEffects;
import com.mowmaster.pedestals.Blood.BloodSacrifice;
import com.mowmaster.pedestals.Config;
import com.mowmaster.pedestals.Items.BloodSacrificeItem;
import com.mowmaster.pedestals.Items.Upgrades.ItemUpgradeBase;
import com.mowmaster.pedestals.Items.Upgrades.UpgradeModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// Blood Sacrifice Reactor: burns blood sacrifices (from the sacrifice upgrade in blood mode) for energy. They sit on
// pedestals selected with a pedestals work card.
//
// A sacrifice makes: its energy (1000 per heart, 5000 more if the mob died) x its multipliers, added up, x wear. The
// multipliers are the sacrifice's own (the mob's rarity, its number of drops, the offering) plus variety: each different
// mob among the recently burned ones (recent_count) after the first adds variety_multiplier. Wear: each time a mob is
// burned again while it's still recent it makes wear_percent less.
// With 11 different mobs taking turns, each is out of the last 10 by the time it comes round again, so none ever wears.
// To help with that the next sacrifice isn't random: it's the one whose mob was burned the longest ago (or never).
//
// The energy comes over burn_ticks (fewer at higher tiers). When the energy storage is full it pauses; nothing is lost.
// Once a burn is over and the stored energy has all been taken out, the next sacrifice is used. The comparator shows
// its pedestal: 1 for the first selected one, up to 15.
public class ItemUpgradeBloodReactor extends ItemUpgradeBase
{
    private static final String ENERGY_LEFT = "blood_energy_left";      // what this sacrifice still has to make
    private static final String ENERGY_PER_STEP = "blood_energy_per_step";
    private static final String NEXT = "blood_next";                    // index of the next sacrifice's pedestal, -1 = none
    private static final SacrificeHistory HISTORY = new SacrificeHistory("blood_recent", "blood_wear");
    // For the circle the clients draw (game times): since when it's there, when the last sacrifice lit up, and when it
    // ended (not there: it's still going)
    private static final String RITUAL_START = "blood_ritual_start";
    private static final String RITUAL_FLARE = "blood_ritual_flare";
    private static final String RITUAL_END = "blood_ritual_end";

    private static final int STEP = 5;              // ticks between portions of energy
    public static final int HEARTBEAT = 40;         // ticks between heartbeats (the sound, and the circle's pulse)
    private static final int RITUAL_GAP = 20;       // a burn starting this soon after the last one keeps the circle going

    public ItemUpgradeBloodReactor(Properties properties)
    {
        super(properties, UpgradeModifiers.SPEED);
    }

    @Override
    public WorkCardType getWorkCardType(ItemStack upgrade)
    {
        return WorkCardType.MACHINES;
    }

    // One operation is one sacrifice burning
    @Override
    public int getOperationTicks(ItemStack upgrade)
    {
        return Math.max(1, Config.BLOOD_BURN_TICKS.getAsInt() - getModifier(upgrade, UpgradeModifiers.SPEED));
    }

    @Override
    protected int speedMultiplier()
    {
        return 2;
    }

    @Override
    public void tick(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        if (!pedestal.isTurn(STEP) || pedestal.isPowered()) return;
        upgradeAction(level, pedestal, upgrade);
    }

    // 1-15 for the next sacrifice's pedestal, 0 when there's none or it's the 16th or later
    @Override
    public int getComparatorSignal(BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        int next = pedestal.getUpgradeData().getIntOr(NEXT, -1);
        return next >= 0 && next < 15 ? next + 1 : 0;
    }

    @Override
    protected void upgradeAction(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        CompoundTag data = pedestal.getUpgradeData();
        List<BlockPos> positions = pedestal.getWorkPositions();
        if (data.getIntOr(ENERGY_LEFT, 0) > 0) burn(level, pedestal, data);
        else if (data.getIntOr(NEXT, -1) >= 0 && energy(pedestal).getAmountAsInt(0) <= 0) consume(level, pedestal, upgrade, data, positions);
        // Once a second: a better one may have appeared, or the chosen one was taken away
        if (pedestal.isTurn(20)) chooseNext(level, pedestal, data, positions);
    }

    // ---- Burning ----

    private static void burn(ServerLevel level, BasePedestalBlockEntity pedestal, CompoundTag data)
    {
        int left = data.getIntOr(ENERGY_LEFT, 0);
        TransportStorage<AmountResource> energy = energy(pedestal);
        int room = energy.getCapacityAsInt(0, EnergyTransportType.ENERGY) - energy.getAmountAsInt(0);
        int made = Math.min(Math.min(left, data.getIntOr(ENERGY_PER_STEP, left)), room);
        if (made <= 0) return; // paused: the energy storage is full
        try (Transaction transaction = Transaction.openRoot())
        {
            made = energy.insert(EnergyTransportType.ENERGY, made, transaction);
            if (made <= 0) return;
            transaction.commit();
        }
        data.putInt(ENERGY_LEFT, left - made);
        pedestal.upgradeDataChanged();
        if (pedestal.isTurn(HEARTBEAT)) BloodEffects.burn(level, pedestal);
        if (made >= left)
        {
            data.putLong(RITUAL_END, level.getGameTime());
            pedestal.update(); // also sends the upgrade data to the clients, for the circle
        }
    }

    // ---- Starting the next sacrifice ----

    private void consume(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade, CompoundTag data, List<BlockPos> positions)
    {
        int next = chooseNext(level, pedestal, data, positions);
        BasePedestalBlockEntity source = pedestalAt(level, positions, next);
        ItemStack stack = source == null ? ItemStack.EMPTY : firstSacrifice(source);
        BloodSacrifice sacrifice = BloodSacrificeItem.get(stack);
        if (sacrifice == null) return;
        try (Transaction transaction = Transaction.openRoot())
        {
            if (source.getItemStorage().extract(ItemResource.of(stack), 1, transaction) != 1) return;
            transaction.commit();
        }

        int made = energyOf(sacrifice, HISTORY.add(data, kind(sacrifice), Config.BLOOD_RECENT.getAsInt()));
        int steps = Math.max(1, getOperationTicks(upgrade) / STEP);
        data.putInt(ENERGY_LEFT, made);
        // ceilDiv: divided and rounded up, so the last portion is the small one
        data.putInt(ENERGY_PER_STEP, Math.ceilDiv(made, steps));

        long now = level.getGameTime();
        if (!data.contains(RITUAL_START) || now - data.getLongOr(RITUAL_END, now) > RITUAL_GAP) data.putLong(RITUAL_START, now);
        data.putLong(RITUAL_FLARE, now);
        if (made > 0) data.remove(RITUAL_END);
        else data.putLong(RITUAL_END, now); // everything set to 0 in the config: it only flares up
        BloodEffects.consume(level, pedestal, source);
        chooseNext(level, pedestal, data, positions);
        pedestal.update();
    }

    // (its energy) x (its multipliers + variety) x wear
    private static int energyOf(BloodSacrifice sacrifice, SacrificeHistory.Use use)
    {
        double variety = Config.BLOOD_VARIETY.getAsDouble() * (use.kinds() - 1);
        double wear = Math.max(Config.BLOOD_WEAR_MINIMUM.getAsInt() / 100.0, Math.pow(1 - Config.BLOOD_WEAR.getAsInt() / 100.0, use.uses()));
        return (int) Math.min(Integer.MAX_VALUE, Math.round(sacrifice.energy() * (sacrifice.multiplier() + variety) * wear));
    }

    // Picks the next sacrifice's pedestal and updates the comparator signal; returns its index (-1 = none). The mob that
    // was burned the longest ago wins, and one that isn't among the recent ones at all beats every other; between equals
    // the one already chosen stays, or it's random.
    private static int chooseNext(ServerLevel level, BasePedestalBlockEntity pedestal, CompoundTag data, List<BlockPos> positions)
    {
        int current = data.getIntOr(NEXT, -1);
        List<String> recent = HISTORY.recent(data);
        List<Integer> best = new ArrayList<>();
        int bestAge = Integer.MAX_VALUE;
        for (int index = 0; index < positions.size(); index++)
        {
            BasePedestalBlockEntity source = pedestalAt(level, positions, index);
            BloodSacrifice sacrifice = source == null ? null : BloodSacrificeItem.get(firstSacrifice(source));
            if (sacrifice == null) continue;
            // Where it's last in the list of recent ones, oldest first: -1 = not in it
            int age = recent.lastIndexOf(kind(sacrifice));
            if (age > bestAge) continue;
            if (age < bestAge) best.clear();
            bestAge = age;
            best.add(index);
        }
        int next = best.isEmpty() ? -1 : best.contains(current) ? current : best.get(level.getRandom().nextInt(best.size()));
        if (next != current)
        {
            data.putInt(NEXT, next);
            pedestal.upgradeDataChanged();
            level.updateNeighbourForOutputSignal(pedestal.getBlockPos(), pedestal.getBlockState().getBlock());
        }
        return next;
    }

    private static String kind(BloodSacrifice sacrifice)
    {
        return sacrifice.mob().toString();
    }

    private static @Nullable BasePedestalBlockEntity pedestalAt(ServerLevel level, List<BlockPos> positions, int index)
    {
        if (index < 0 || index >= positions.size()) return null;
        return level.getBlockEntity(positions.get(index)) instanceof BasePedestalBlockEntity source ? source : null;
    }

    private static ItemStack firstSacrifice(BasePedestalBlockEntity source)
    {
        for (ItemStack stack : source.getItemStacks())
        {
            if (BloodSacrificeItem.get(stack) != null) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static TransportStorage<AmountResource> energy(BasePedestalBlockEntity pedestal)
    {
        return pedestal.getStorage(TransportTypes.ENERGY.get());
    }

    // ---- The circle (clients read it from the synced upgrade data) ----

    // When the circle appeared, last flared up, and ended (Long.MAX_VALUE: it's still going), in game time
    public record Ritual(long start, long flare, long end) {}

    // The ritual of the first row that burns, or last burned, something (null = none yet)
    public static @Nullable Ritual ritual(BasePedestalBlockEntity pedestal)
    {
        for (int row = 0; row < pedestal.getUpgradeRowCount(); row++)
        {
            if (!(pedestal.getUpgrade(row).getItem() instanceof ItemUpgradeBloodReactor)) continue;
            CompoundTag data = pedestal.inRow(row, pedestal::getUpgradeData);
            if (data.contains(RITUAL_START))
            {
                return new Ritual(data.getLongOr(RITUAL_START, 0), data.getLongOr(RITUAL_FLARE, 0), data.getLongOr(RITUAL_END, Long.MAX_VALUE));
            }
        }
        return null;
    }
}
