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
import com.mowmaster.pedestals.PedestalReferences;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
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
// multipliers are the sacrifice's own (the mob's rarity, its number of drops, the offering, the cost level) plus:
//  - variety: each different mob among the recently burned ones (recent_count) after the first adds variety_multiplier;
//  - bloodlust: each sacrifice burned in a row without stopping adds bloodlust_multiplier, up to a maximum.
// Wear: each time a mob is burned again while it's still recent it makes wear_percent less. With 11 different mobs
// taking turns, each is out of the last 10 by the time it comes round again, so none ever wears. To help with that the
// next sacrifice isn't random: it's the one whose mob was burned the longest ago (or never).
//
// The energy comes over burn_ticks (fewer at higher tiers), and the next sacrifice follows at once, as long as there is
// one and the pedestal has room for all the energy it will make. Bloodlust also takes a tick off the burning time for
// each sacrifice in a row, down to half of it. Once the reactor stops, it fades twice as fast as it grew: each time the
// reactor would have burned a sacrifice, it loses two sacrifices' worth of both.
// (A sacrifice that makes more than the pedestal can hold at all burns once it's empty, and pauses whenever it's full;
// nothing is lost.)
//
// The comparator shows the pedestal whose sacrifice is next: 1 for the first selected one, up to 15. The eye over the
// reactor looks at it too (ClientSide/RitualCircle).
public class ItemUpgradeBloodReactor extends ItemUpgradeBase
{
    private static final String ENERGY_LEFT = "blood_energy_left";  // what the burning sacrifice still has to make...
    private static final String TICKS_LEFT = "blood_ticks_left";    // ...and how long it still burns
    private static final String BURN_TICKS = "blood_burn_ticks";    // how long it burns in all
    private static final String NEXT = "blood_next";                // index of the next sacrifice's pedestal, -1 = none
    private static final String STREAK = "blood_streak";            // sacrifices burned in a row without stopping
    private static final String IDLE = "blood_idle";                // ticks since it stopped (only while there's a streak)
    private static final String CHANT = "blood_chant";              // when the last chant was played (game time)
    private static final SacrificeHistory HISTORY = new SacrificeHistory("blood_recent", "blood_wear");
    // For the clients. Game times: since when the circle is there, when the last sacrifice lit up, and when it all ended
    // (not there: it's still going). Then the ticks between heartbeats and how far into one the last sacrifice started
    // (0 to 1), where the next sacrifice is, and what the bloodlust adds.
    private static final String RITUAL_START = "blood_ritual_start";
    private static final String RITUAL_FLARE = "blood_ritual_flare";
    private static final String RITUAL_END = "blood_ritual_end";
    private static final String BEAT_TICKS = "blood_beat_ticks";
    private static final String BEAT_PHASE = "blood_beat_phase";
    private static final String NEXT_POS = "blood_next_pos";
    private static final String BLOODLUST = "blood_lust";

    private static final int LOOK_TICKS = 5;            // ticks between looking for something to burn, while stopped
    private static final float HEARTBEAT = 40;          // ticks between heartbeats at normal speed
    private static final int CHANT_TICKS = 60;          // ticks between chants: a fast reactor would drown in its own
    private static final int RITUAL_GAP = 20;           // a burn starting this soon after the last one keeps the circle going

    public ItemUpgradeBloodReactor(Properties properties)
    {
        super(properties, UpgradeModifiers.SPEED);
    }

    @Override
    public WorkCardType getWorkCardType(ItemStack upgrade)
    {
        return WorkCardType.MACHINES;
    }

    // One operation is one sacrifice burning (without bloodlust)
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

    // 1-15 for the next sacrifice's pedestal, 0 when there's none or it's the 16th or later
    @Override
    public int getComparatorSignal(BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        int next = pedestal.getUpgradeData().getIntOr(NEXT, -1);
        return next >= 0 && next < 15 ? next + 1 : 0;
    }

    // "Bloodlust: +0.65"
    @Override
    public @Nullable Component getStatus(BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        float bloodlust = pedestal.getUpgradeData().getFloatOr(BLOODLUST, 0);
        return bloodlust <= 0 ? null : Component.translatable(PedestalReferences.MODID + ".blood_reactor.bloodlust", BloodSacrificeItem.number(bloodlust));
    }

    // Every tick while it burns (or its bloodlust fades); otherwise it only looks for something to burn now and then
    @Override
    public void tick(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        CompoundTag data = pedestal.getUpgradeData();
        if (isBurning(data) || data.getIntOr(STREAK, 0) > 0 || pedestal.isTurn(LOOK_TICKS)) upgradeAction(level, pedestal, upgrade);
    }

    @Override
    protected void upgradeAction(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        CompoundTag data = pedestal.getUpgradeData();
        int nextBefore = data.getIntOr(NEXT, -1);
        boolean burning = isBurning(data);
        boolean look = pedestal.isTurn(LOOK_TICKS);
        boolean running = false;    // something burned this tick
        boolean changed = false;    // something the clients should know about
        if ((burning || look) && !pedestal.isPowered())
        {
            if (burning) running = burn(level, pedestal, data);
            // Straight on with the next one when one ends; after a stop, once there's one again and room for its energy
            if (!isBurning(data) && (running || look) && consume(level, pedestal, upgrade, data)) running = changed = true;
        }
        if (burning && !isBurning(data))
        {
            data.putLong(RITUAL_END, level.getGameTime());
            changed = true;
        }
        if (running) data.remove(IDLE);
        else if (fade(upgrade, data)) changed = true;

        // Once a second: a better one may have appeared, or the chosen one was taken away
        if (pedestal.isTurn(20)) chooseNext(level, pedestal, data);
        if (changed || data.getIntOr(NEXT, -1) != nextBefore) pedestal.update(); // also sends the upgrade data to the clients
    }

    private static boolean isBurning(CompoundTag data)
    {
        return data.getIntOr(TICKS_LEFT, 0) > 0 || data.getIntOr(ENERGY_LEFT, 0) > 0;
    }

    // ---- Burning ----

    // One tick's share of the energy. false: there's no room for all of it, so the burning stands still.
    private static boolean burn(ServerLevel level, BasePedestalBlockEntity pedestal, CompoundTag data)
    {
        int left = data.getIntOr(ENERGY_LEFT, 0);
        int ticks = Math.max(1, data.getIntOr(TICKS_LEFT, 0));
        // ceilDiv: divided and rounded up, so nothing is left over at the end
        int share = Math.ceilDiv(left, ticks);
        pedestal.upgradeDataChanged();
        if (share > 0)
        {
            int stored;
            try (Transaction transaction = Transaction.openRoot())
            {
                stored = energy(pedestal).insert(EnergyTransportType.ENERGY, share, transaction);
                transaction.commit();
            }
            data.putInt(ENERGY_LEFT, left - stored);
            if (stored < share) return false;
        }
        data.putInt(TICKS_LEFT, ticks - 1);

        // A heartbeat whenever the count of them goes up. The clients work out the same for the circle's throb.
        int burned = data.getIntOr(BURN_TICKS, ticks) - ticks;
        if (Mth.floor(beats(data, burned + 1)) > Mth.floor(beats(data, burned))) BloodEffects.burn(level, pedestal);
        return true;
    }

    // Heartbeats (and the part of the one going on) this many ticks into the burning sacrifice
    private static float beats(CompoundTag data, int burned)
    {
        return data.getFloatOr(BEAT_PHASE, 0) + burned / data.getFloatOr(BEAT_TICKS, HEARTBEAT);
    }

    // ---- Bloodlust ----

    private static float bonus(int streak)
    {
        return (float) Math.min(Config.BLOODLUST_MAXIMUM.getAsDouble(), streak * Config.BLOODLUST_BONUS.getAsDouble());
    }

    // How long a sacrifice burns after this many in a row (normal: how long without)
    private static int burnTicks(int normal, int streak)
    {
        int least = Math.max(1, Mth.ceil(normal / Config.BLOODLUST_SPEED.getAsDouble()));
        return (int) Math.max(least, normal - (long) streak * Config.BLOODLUST_TICKS.getAsInt());
    }

    private static void setStreak(CompoundTag data, int streak)
    {
        data.putInt(STREAK, streak);
        data.putFloat(BLOODLUST, bonus(streak));
    }

    // Stopped: each time it would have burned a sacrifice, the bloodlust loses some. true if it did now.
    private boolean fade(ItemStack upgrade, CompoundTag data)
    {
        int streak = data.getIntOr(STREAK, 0);
        if (streak <= 0) return false;
        int idle = data.getIntOr(IDLE, 0) + 1;
        boolean lose = idle >= burnTicks(getOperationTicks(upgrade), streak);
        data.putInt(IDLE, lose ? 0 : idle);
        if (lose) setStreak(data, Math.max(0, streak - Config.BLOODLUST_LOSS.getAsInt()));
        return lose;
    }

    // ---- The next sacrifice ----

    // Starts to burn the next sacrifice. false: there's none, or not enough room for its energy.
    private boolean consume(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade, CompoundTag data)
    {
        BasePedestalBlockEntity source = pedestalAt(level, pedestal.getWorkPositions(), chooseNext(level, pedestal, data));
        ItemStack stack = source == null ? ItemStack.EMPTY : firstSacrifice(source);
        BloodSacrifice sacrifice = BloodSacrificeItem.get(stack);
        if (sacrifice == null) return false;

        int streak = data.getIntOr(STREAK, 0);
        int remember = Config.BLOOD_RECENT.getAsInt();
        int made = energyOf(sacrifice, HISTORY.peek(data, kind(sacrifice), remember), bonus(streak));
        TransportStorage<AmountResource> energy = energy(pedestal);
        int stored = energy.getAmountAsInt(0);
        // One that's too big even for an empty storage starts anyway (burn pauses it whenever that's full)
        if (stored > 0 && made > energy.getCapacityAsInt(0, EnergyTransportType.ENERGY) - stored) return false;
        try (Transaction transaction = Transaction.openRoot())
        {
            if (source.getItemStorage().extract(ItemResource.of(stack), 1, transaction) != 1) return false;
            transaction.commit();
        }
        HISTORY.add(data, kind(sacrifice), remember);

        long now = level.getGameTime();
        boolean goingOn = data.contains(RITUAL_START) && now - data.getLongOr(RITUAL_END, now) <= RITUAL_GAP;
        // The heart beats on from where it was, faster the faster the reactor runs; a new ritual starts between two beats
        float phase = goingOn ? Mth.frac(beats(data, data.getIntOr(BURN_TICKS, 0))) : 0.5f;
        int normal = getOperationTicks(upgrade);
        int ticks = burnTicks(normal, streak);
        data.putInt(ENERGY_LEFT, made);
        data.putInt(TICKS_LEFT, ticks);
        data.putInt(BURN_TICKS, ticks);
        data.putFloat(BEAT_PHASE, phase);
        data.putFloat(BEAT_TICKS, HEARTBEAT * ticks / normal);
        if (!goingOn) data.putLong(RITUAL_START, now);
        data.putLong(RITUAL_FLARE, now);
        data.remove(RITUAL_END);

        // One more in a row (not counted on once neither the bonus nor the speed can grow any more, so it starts to
        // fade right away when the reactor stops)
        boolean grows = bonus(streak + 1) > bonus(streak) || burnTicks(normal, streak + 1) < ticks;
        setStreak(data, grows ? streak + 1 : streak);

        boolean chant = now - data.getLongOr(CHANT, now - CHANT_TICKS) >= CHANT_TICKS;
        if (chant) data.putLong(CHANT, now);
        BloodEffects.consume(level, pedestal, source, chant);
        chooseNext(level, pedestal, data);
        return true;
    }

    // (its energy) x (its multipliers + variety + bloodlust) x wear
    private static int energyOf(BloodSacrifice sacrifice, SacrificeHistory.Use use, float bloodlust)
    {
        double variety = Config.BLOOD_VARIETY.getAsDouble() * (use.kinds() - 1);
        double wear = Math.max(Config.BLOOD_WEAR_MINIMUM.getAsInt() / 100.0, Math.pow(1 - Config.BLOOD_WEAR.getAsInt() / 100.0, use.uses()));
        return (int) Math.min(Integer.MAX_VALUE, Math.round(sacrifice.energy() * (sacrifice.multiplier() + variety + bloodlust) * wear));
    }

    // Picks the next sacrifice's pedestal and updates the comparator signal; returns its index (-1 = none). The mob that
    // was burned the longest ago wins, and one that isn't among the recent ones at all beats every other; between equals
    // the one already chosen stays, or it's random.
    private static int chooseNext(ServerLevel level, BasePedestalBlockEntity pedestal, CompoundTag data)
    {
        List<BlockPos> positions = pedestal.getWorkPositions();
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
            if (next < 0) data.remove(NEXT_POS);
            else data.store(NEXT_POS, BlockPos.CODEC, positions.get(next));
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

    // ---- The circle and the eye (clients read them from the synced upgrade data) ----

    // start, flare, end: when the circle appeared, last flared up, and ended (Long.MAX_VALUE: it's still going), in game
    // time. beatTicks, beatPhase: the heartbeat since the last flare. next: the pedestal whose sacrifice is next, if any.
    public record Ritual(long start, long flare, long end, float beatTicks, float beatPhase, @Nullable BlockPos next) {}

    // The ritual of the first row that burns, or last burned, something (null = none yet)
    public static @Nullable Ritual ritual(BasePedestalBlockEntity pedestal)
    {
        for (int row = 0; row < pedestal.getUpgradeRowCount(); row++)
        {
            if (!(pedestal.getUpgrade(row).getItem() instanceof ItemUpgradeBloodReactor)) continue;
            CompoundTag data = pedestal.inRow(row, pedestal::getUpgradeData);
            if (data.contains(RITUAL_START))
            {
                return new Ritual(data.getLongOr(RITUAL_START, 0), data.getLongOr(RITUAL_FLARE, 0), data.getLongOr(RITUAL_END, Long.MAX_VALUE),
                        Math.max(1, data.getFloatOr(BEAT_TICKS, HEARTBEAT)), data.getFloatOr(BEAT_PHASE, 0), data.read(NEXT_POS, BlockPos.CODEC).orElse(null));
            }
        }
        return null;
    }
}
