package com.mowmaster.pedestals.Blocks.Pedestal;

import com.mowmaster.pedestals.LegacyIds;
import com.mowmaster.pedestals.PedestalReferences;
import com.mowmaster.mowlib.filter.FilterDirection;
import com.mowmaster.mowlib.filter.IFilterHolder;
import com.mowmaster.mowlib.filter.ITransportFilter;
import com.mowmaster.mowlib.ghost.GhostItem;
import com.mowmaster.mowlib.storage.StorageInteractions;
import com.mowmaster.mowlib.tint.CBTintData;
import com.mowmaster.mowlib.tint.ITintHolder;
import com.mowmaster.mowlib.transport.EnergyTransportType;
import com.mowmaster.mowlib.transport.ExperienceTransportType;
import com.mowmaster.mowlib.transport.ItemTransportType;
import com.mowmaster.mowlib.transport.TransportContents;
import com.mowmaster.mowlib.transport.TransportStorage;
import com.mowmaster.mowlib.transport.TransportStorageHost;
import com.mowmaster.mowlib.transport.TransportType;
import com.mowmaster.mowlib.transport.TransportTypes;
import com.mowmaster.mowlib.items.workcards.WorkCardItem;
import com.mowmaster.mowlib.workcard.IWorkCard;
import com.mowmaster.mowlib.workcard.IWorkCardHolder;
import com.mowmaster.mowlib.workcard.WorkCardType;
import com.mowmaster.pedestals.Blocks.libBlockEntityRegistry;
import com.mowmaster.pedestals.Blocks.BlockRegistry;
import com.mowmaster.pedestals.Config;
import com.mowmaster.pedestals.Items.Augments.AugmentType;
import com.mowmaster.pedestals.Items.PedestalDataComponents;
import com.mowmaster.pedestals.Items.Storage.StoragePacketItem;
import com.mowmaster.pedestals.Items.Upgrades.ItemUpgradeBase;
import com.mowmaster.pedestals.Transport.PedestalFluidStorage;
import com.mowmaster.pedestals.Transport.PedestalItemStorage;
import com.mowmaster.pedestals.Transport.PedestalTransportRules;
import com.mowmaster.pedestals.api.upgrade.IPedestalUpgrade;
import com.mowmaster.pedestals.api.upgrade.UpgradeProblem;
import com.mowmaster.pedestals.Menus.PedestalPart;
import com.mowmaster.pedestals.Menus.WorkParticlesPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;

// The pedestal's storage, links, filter, upgrade and colour.
// Storage: one TransportStorage per registered transport type (items, fluids, energy, experience, and any type
// another mod registers; the types are MowLib's), each exposed to pipes through its capability (PedestalCapabilities).
// How much a link moves and how big each storage is are Pedestals' own numbers: PedestalTransportRules.
// Links: every TICKS_TO_TRANSFER ticks it sends to the first linked pedestal that accepts anything, every type at once.
// Upgrades: rows of an upgrade, a tool, a work card and a filter (UpgradeRow; one row up to gold, then +1 diamond,
// +2 netherite, +3 netherstar by default), put in from the offhand or the menu. Every row's upgrade is ticked every server tick (IPedestalUpgrade#tick)
// and keeps its per-pedestal state in getUpgradeData() (see "Upgrade rows" below for how rows share cards and filters).
// Tier (PedestalTier, from the block): ticks between link transfers, link transfer rates, item stacks and how much
// each holds, fluid tanks, storage sizes and the link / work card range, all from Config.TIERS.
// Augments (AugmentType; switched on and off with the menu's buttons, no items): round robin (links take turns), particle & render (hides particles /
// the item / the upgrade) and collision (upgrades also act on touching entities).
// Not ported yet: redstone counts.
public class BasePedestalBlockEntity extends BlockEntity implements ITintHolder, TransportStorageHost, IFilterHolder, IWorkCardHolder
{
    // LinkedHashMap keeps the registry order, so types are always tried in the same order
    private final Map<TransportType<?>, TransportStorage<?>> storages = new LinkedHashMap<>();
    private final CBTintData tints = new CBTintData(this, 1);
    // Pedestals this one sends to
    private final List<BlockPos> links = new ArrayList<>();
    private int transferTicks;
    // A storage that doesn't sync straight away changed since the last client update (see onStorageChanged)
    private boolean clientUpdatePending;

    // The upgrade rows (at least one; see "Upgrade rows"), and the one whose upgrade is running right now
    private final List<UpgradeRow> rows = new ArrayList<>(List.of(new UpgradeRow()));
    private int activeRow;
    // The augments that are on. EnumSet: a set of an enum's values (stored as bits, kept in the enum's order).
    private final EnumSet<AugmentType> augments = EnumSet.noneOf(AugmentType.class);
    // The particle & render augment's mode (what it hides, see AugmentType#hidesParticles...)
    private int diffuserMode;
    // The menu's sound switch: on by default (see PedestalSounds)
    private boolean sounds = true;
    // With the round robin augment: the link to try first next time
    private int roundRobinNext;

    public BasePedestalBlockEntity(BlockPos pos, BlockState state)
    {
        super(libBlockEntityRegistry.PEDESTAL.get(), pos, state);
        for (TransportType<?> type : TransportTypes.REGISTRY)
        {
            storages.put(type, createStorage(type));
        }
    }

    // Items and fluids get Pedestals' own storages (bigger stack slots, several tanks: see PedestalItemStorage /
    // PedestalFluidStorage); every other type makes its own
    private TransportStorage<?> createStorage(TransportType<?> type)
    {
        if (type == TransportTypes.ITEMS.get()) return new PedestalItemStorage(this, TransportTypes.ITEMS.get());
        if (type == TransportTypes.FLUIDS.get()) return new PedestalFluidStorage(this, TransportTypes.FLUIDS.get());
        return type.createStorage(this);
    }

    // Saves, and sends the new contents to nearby clients
    public void update()
    {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- Tier ----

    // The tier comes from the block (each tier is its own block)
    public PedestalTier getTier()
    {
        return getBlockState().getBlock() instanceof BasePedestalBlock block ? block.getTier() : PedestalTier.BASE;
    }

    public Config.TierValues getTierValues()
    {
        return getTier().config();
    }

    // Turns this pedestal into another tier, keeping everything in it (Items/PedestalUpgrades). Each tier is its own
    // block, but they share this block entity type, and BasePedestalBlock#shouldChangedStateKeepBlockEntity tells
    // Minecraft to keep the block entity, so contents, links, upgrades and colour simply stay.
    // withPropertiesOf: the new block's state with the old one's facing, light, filter band and water.
    public void changeTier(PedestalTier tier)
    {
        if (!(level instanceof ServerLevel)) return;
        level.setBlock(worldPosition, BlockRegistry.PEDESTALS.get(tier.tier()).get().withPropertiesOf(getBlockState()), Block.UPDATE_ALL);
        resizeStorages(true);
        resizeRows(true);
        for (UpgradeRow row : rows) row.workPositions = null; // the range is the new tier's
        update();
    }

    // ---- Where it points ----

    public Direction getFacing()
    {
        BlockState state = getBlockState();
        return state.hasProperty(BasePedestalBlock.FACING) ? state.getValue(BasePedestalBlock.FACING) : Direction.UP;
    }

    // The block the pedestal stands on (1.20's getPosOfBlockBelow(level, pos, 1)): the inventory most upgrades use
    public BlockPos getPosBelow()
    {
        return worldPosition.relative(getFacing().getOpposite());
    }

    // The block the top of the pedestal points at
    public BlockPos getPosAbove()
    {
        return worldPosition.relative(getFacing());
    }

    // A redstone signal turns links and upgrades off
    public boolean isPowered()
    {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    // ---- Storage ----

    // The storage for a type. The cast is safe: the map only ever pairs a type with the storage it made.
    @SuppressWarnings("unchecked")
    public <R extends Resource> TransportStorage<R> getStorage(TransportType<R> type)
    {
        return (TransportStorage<R>) storages.get(type);
    }

    public TransportStorage<ItemResource> getItemStorage()
    {
        return getStorage(TransportTypes.ITEMS.get());
    }

    // How big a type's storage is (MowLib's storages ask this): the tier's value
    @Override
    public int getCapacity(TransportType<?> type)
    {
        return PedestalTransportRules.of(type).capacity(this);
    }

    // How much of one item a stack slot holds (PedestalItemStorage asks this): the tier's stack capacity for items
    // that normally stack to 64, the same share of it for items that stack to less (16 -> a quarter), and still 1
    // for unstackable items (upgrades count on one potion per slot)
    public int getItemSlotLimit(ItemResource resource)
    {
        int normal = Math.min(resource.getMaxStackSize(), Item.ABSOLUTE_MAX_STACK_SIZE);
        if (normal <= 1) return normal;
        long limit = (long) getTierValues().itemStackCapacity().getAsInt() * normal / Item.DEFAULT_MAX_STACK_SIZE;
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, limit));
    }

    // How many fluid tanks the pedestal has (PedestalFluidStorage asks this): the tier's value
    public int getFluidTankCount()
    {
        return getTierValues().fluidTanks().getAsInt();
    }

    // How much one link transfer moves: the tier's value
    public int getTransferRate(TransportType<?> type)
    {
        return PedestalTransportRules.of(type).transferRate(this);
    }

    // Items go to clients straight away (the renderer shows them). Fluids, energy, experience and add-on types change
    // far more often (every tick, for some), so they're only saved now and sent to clients at most twice a second
    // (serverTick), which keeps the menu's gauges and the sneak summary current.
    public void onStorageChanged(TransportType<?> type)
    {
        if (type.syncsToClient()) update();
        else
        {
            setChanged();
            clientUpdatePending = true;
        }
    }

    // Takes energy and experience for an upgrade's work, both or neither. false (and nothing taken) if there
    // isn't enough of either. simulate = only check.
    public boolean removeFuel(int energy, int experience, boolean simulate)
    {
        if (energy <= 0 && experience <= 0) return true;
        try (Transaction transaction = Transaction.openRoot())
        {
            if (energy > 0 && getStorage(TransportTypes.ENERGY.get()).extract(EnergyTransportType.ENERGY, energy, transaction) < energy) return false;
            if (experience > 0 && getStorage(TransportTypes.EXPERIENCE.get()).extract(ExperienceTransportType.EXPERIENCE, experience, transaction) < experience) return false;
            if (!simulate) transaction.commit();
            return true;
        }
    }

    // ---- Fluids (a tier may have several tanks, each holding its own fluid) ----

    // The fluid in the first tank whose fluid passes the test (EMPTY if none does)
    public FluidResource findFluid(Predicate<FluidResource> test)
    {
        TransportStorage<FluidResource> fluids = getStorage(TransportTypes.FLUIDS.get());
        for (int index = 0; index < fluids.size(); index++)
        {
            FluidResource stored = fluids.getResource(index);
            if (!stored.isEmpty() && test.test(stored)) return stored;
        }
        return FluidResource.EMPTY;
    }

    // How much of this fluid the pedestal holds, every tank together. Taking it out works across tanks too:
    // storage.extract(fluid, amount, transaction) without an index takes from every tank holding it.
    public int getFluidAmount(FluidResource fluid)
    {
        if (fluid.isEmpty()) return 0;
        TransportStorage<FluidResource> fluids = getStorage(TransportTypes.FLUIDS.get());
        long total = 0;
        for (int index = 0; index < fluids.size(); index++)
        {
            if (fluids.getResource(index).equals(fluid)) total += fluids.getAmountAsLong(index);
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    // ---- Items (used by the block's clicks, the renderer and upgrades) ----

    public boolean hasItem()
    {
        return !getItemStorage().isEmpty();
    }

    // The stack shown on top: the first slot that has something
    public ItemStack getItemInPedestal()
    {
        TransportStorage<ItemResource> items = getItemStorage();
        for (int index = 0; index < items.size(); index++)
        {
            ItemStack stack = ItemUtil.getStack(items, index);
            if (!stack.isEmpty()) return stack;
        }
        return ItemStack.EMPTY;
    }

    // Copies of every stack in the pedestal
    public List<ItemStack> getItemStacks()
    {
        TransportStorage<ItemResource> items = getItemStorage();
        List<ItemStack> stacks = new ArrayList<>();
        for (int index = 0; index < items.size(); index++)
        {
            ItemStack stack = ItemUtil.getStack(items, index);
            if (!stack.isEmpty()) stacks.add(stack);
        }
        return stacks;
    }

    // Puts as much of the stack in as fits (and as the filter allows); returns how many went in
    public int insertItem(ItemStack stack, boolean simulate)
    {
        return StorageInteractions.insertStack(getItemStorage(), stack, simulate);
    }

    // true if the whole stack fits
    public boolean canInsertItem(ItemStack stack)
    {
        return stack.isEmpty() || insertItem(stack, true) == stack.getCount();
    }

    // Takes up to maxAmount (and at most one normal stack) from the last slot that has something, like 1.20
    public ItemStack removeItem(int maxAmount)
    {
        return StorageInteractions.extractStack(getItemStorage(), maxAmount);
    }

    // Puts as much of each stack in as fits, all in one go (one transaction, so one save and one client update).
    // The stacks shrink by what went in; what's left in them didn't fit (or the filter doesn't allow it).
    public void insertStacks(List<ItemStack> stacks)
    {
        int[] inserted = new int[stacks.size()];
        // try-with-resources: the transaction is always closed, and is undone if anything throws before commit
        try (Transaction transaction = Transaction.openRoot())
        {
            for (int index = 0; index < inserted.length; index++)
            {
                ItemStack stack = stacks.get(index);
                if (!stack.isEmpty()) inserted[index] = ResourceHandlerUtil.insertStacking(getItemStorage(), ItemResource.of(stack), stack.getCount(), transaction);
            }
            transaction.commit();
        }
        for (int index = 0; index < inserted.length; index++) stacks.get(index).shrink(inserted[index]);
    }

    // Takes up to amount of this exact item (any slots); returns how many were taken
    public int removeItem(ItemResource resource, int amount, boolean simulate)
    {
        if (resource.isEmpty() || amount <= 0) return 0;
        try (Transaction transaction = Transaction.openRoot())
        {
            int extracted = getItemStorage().extract(resource, amount, transaction);
            if (!simulate) transaction.commit();
            return extracted;
        }
    }

    public @Nullable Component describeItems()
    {
        return getItemStorage().describe();
    }

    // Everything but items, one line per type (fluid, energy, experience...), then each row's upgrade, tool and work card
    public List<Component> describeOtherContents()
    {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(PedestalReferences.MODID + ".pedestal.message_tier", getTier().tier(), getLinkingRange(), getTransferTicks())
                .withStyle(ChatFormatting.GOLD));
        storages.forEach((type, storage) -> {
            if (type == TransportTypes.ITEMS.get()) return; // "return" in a lambda just skips this entry
            Component line = storage.describe();
            if (line != null) lines.add(line);
        });
        for (int index = 0; index < rows.size(); index++)
        {
            UpgradeRow row = rows.get(index);
            if (!row.upgrade.isEmpty()) lines.add(Component.translatable(PedestalReferences.MODID + ".pedestal.message_upgrade").append(row.upgrade.getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE));
            Component status = getUpgradeStatus(index);
            if (status != null) lines.add(Component.literal(" ").append(status).withStyle(ChatFormatting.DARK_RED));
            if (!row.tool.isEmpty()) lines.add(Component.translatable(PedestalReferences.MODID + ".pedestal.message_tool").append(row.tool.getHoverName()).withStyle(ChatFormatting.GRAY));
            if (!row.workCard.isEmpty()) lines.add(Component.translatable(PedestalReferences.MODID + ".pedestal.message_workcard").append(row.workCard.getHoverName()).withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    // 0-15: the first upgrade's own signal (by row) if one has one, otherwise how full the item slots are (same maths
    // as a chest)
    public int getRedstoneSignal()
    {
        for (int row = 0; row < rows.size(); row++)
        {
            ItemStack upgrade = rows.get(row).upgrade;
            if (!(upgrade.getItem() instanceof IPedestalUpgrade pedestalUpgrade)) continue;
            int signal = inRow(row, () -> pedestalUpgrade.getComparatorSignal(this, upgrade));
            if (signal >= 0) return Math.min(signal, 15);
        }
        return ResourceHandlerUtil.getRedstoneSignalFromResourceHandler(getItemStorage());
    }

    // Called by vanilla just before the block is removed (broken, exploded, replaced)
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state)
    {
        super.preRemoveSideEffects(pos, state);
        if (level == null) return;
        for (TransportType<?> type : storages.keySet()) dropStorage(level, pos, type);
        for (int index = 0; index < rows.size(); index++)
        {
            UpgradeRow row = rows.get(index);
            if (!row.upgrade.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), takeUpgrade(index));
            for (ItemStack part : List.of(row.tool, row.workCard, row.filter)) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), part);
        }
        if (level instanceof ServerLevel serverLevel) removeLinksTo(serverLevel, pos);
    }

    // A broken pedestal's links go: its own go with it, and every loaded pedestal close enough to link here stops
    // sending to it. Pedestals in unloaded chunks drop the link the next time they try to send (serverTick).
    // Looks through the chunks within the largest link range any tier has (block entities are kept per chunk).
    private static void removeLinksTo(ServerLevel level, BlockPos pos)
    {
        int range = 0;
        for (Config.TierValues tier : Config.TIERS) range = Math.max(range, tier.linkRange().getAsInt());
        int chunks = (range >> 4) + 1;
        int centreX = pos.getX() >> 4, centreZ = pos.getZ() >> 4;
        for (int chunkX = centreX - chunks; chunkX <= centreX + chunks; chunkX++)
        {
            for (int chunkZ = centreZ - chunks; chunkZ <= centreZ + chunks; chunkZ++)
            {
                if (!level.hasChunk(chunkX, chunkZ)) continue;
                for (BlockEntity blockEntity : level.getChunk(chunkX, chunkZ).getBlockEntities().values())
                {
                    if (blockEntity instanceof BasePedestalBlockEntity sender && !sender.worldPosition.equals(pos)) sender.removeLink(pos);
                }
            }
        }
    }

    // Items spill; the other types become a storage packet if Pedestals has one for them, otherwise whatever the
    // storage itself leaves behind (experience: orbs)
    private <R extends Resource> void dropStorage(Level level, BlockPos pos, TransportType<R> type)
    {
        TransportStorage<R> storage = getStorage(type);
        if (type != TransportTypes.ITEMS.get() && StoragePacketItem.forType(type) != null) StoragePacketItem.dropStorage(level, pos, type, storage);
        else storage.dropContents(level, pos);
    }

    // ---- Upgrade rows ----
    // Each row (UpgradeRow) holds an upgrade, a tool, a work card and a filter; the tier says how many rows there
    // are (Config.TierValues#upgradeRows). Every row's upgrade ticks. The methods without a row number below
    // (getUpgrade(), getTool(), getWorkCard(), getFilter(), getUpgradeData(), getWorkPositions()...) answer for the
    // "active" row: the row whose upgrade is running right now (see inRow), and row 0 the rest of the time. That is
    // how every upgrade works in any row without knowing rows exist.
    // A row with no work card of its own uses the first row's that has one (its positions worked out for this row's
    // upgrade and range); the same for filters. Tools are never shared: a row without one uses its upgrade's default.

    // How many rows this pedestal's tier has. (The list can hold more for up to a second after a config change, until
    // resizeRows drops the extra ones.)
    public int getUpgradeRowCount()
    {
        return Math.clamp(getTierValues().upgradeRows().getAsInt(), 1, Config.TierValues.MAX_UPGRADE_ROWS);
    }

    // Runs action with row as the active row, then puts the previous one back. try/finally: the "finally" part runs
    // however the "try" part ends (normally, by return, or by an exception), so the active row is always restored.
    // Supplier<T>: a function with no arguments that returns a T; <T> lets the caller get back whatever it returns.
    public <T> T inRow(int row, Supplier<T> action)
    {
        int previous = activeRow;
        activeRow = Math.clamp(row, 0, Config.TierValues.MAX_UPGRADE_ROWS - 1);
        row(activeRow); // makes sure the row exists
        try
        {
            return action.get();
        }
        finally
        {
            activeRow = previous;
        }
    }

    // The same for an action that returns nothing (Runnable: no arguments, no result). A different name, because a
    // lambda like () -> list.add(x) fits both a Supplier and a Runnable, and Java would have to guess.
    public void runInRow(int row, Runnable action)
    {
        inRow(row, () -> {
            action.run();
            return null;
        });
    }

    // The active row
    private UpgradeRow row()
    {
        return row(activeRow);
    }

    // A row by number; missing rows are added (a client's copy may not have them yet when a menu asks)
    private UpgradeRow row(int row)
    {
        int index = Math.clamp(row, 0, Config.TierValues.MAX_UPGRADE_ROWS - 1);
        while (rows.size() <= index) rows.add(new UpgradeRow());
        return rows.get(index);
    }

    // The first row (of the tier's rows) where this part's slot is empty, or -1 if they're all full: where an offhand
    // click puts the part
    public int firstFreeRow(PedestalPart part)
    {
        for (int row = 0; row < getUpgradeRowCount(); row++)
        {
            if (part.get(this, row).isEmpty()) return row;
        }
        return -1;
    }

    // The last row whose slot for this part holds something, or -1: where the left-click tools take it from
    public int lastFilledRow(PedestalPart part)
    {
        for (int row = rows.size() - 1; row >= 0; row--)
        {
            if (!part.get(this, row).isEmpty()) return row;
        }
        return -1;
    }

    // The tier now has fewer or more rows (config change, or loading). shrink = false only adds rows (when loading,
    // where nothing can be dropped yet). The parts of rows that no longer exist drop above the pedestal.
    private void resizeRows(boolean shrink)
    {
        int count = getUpgradeRowCount();
        row(count - 1);
        if (!shrink || level == null || rows.size() <= count) return;
        BlockPos above = getPosAbove();
        while (rows.size() > count)
        {
            int last = rows.size() - 1;
            UpgradeRow row = rows.get(last);
            ItemStack upgradeTaken = row.upgrade.isEmpty() ? ItemStack.EMPTY : takeUpgrade(last);
            for (ItemStack stack : List.of(upgradeTaken, row.tool, row.workCard, row.filter))
            {
                if (!stack.isEmpty()) Containers.dropItemStack(level, above.getX(), above.getY(), above.getZ(), stack);
            }
            rows.remove(last);
        }
        filterChanged(); // also saves and sends the change
    }

    // ---- Filter (IFilterHolder) ----

    // The filter links, pipes and the active row's upgrade go by: the active row's own, else the first row's that has
    // one. (hasFilter(), IFilterHolder's default, is "this isn't empty": true if any row has a filter.)
    @Override
    public ItemStack getFilter()
    {
        if (!row().filter.isEmpty()) return row().filter;
        for (UpgradeRow other : rows)
        {
            if (!other.filter.isEmpty()) return other.filter;
        }
        return ItemStack.EMPTY;
    }

    // One row's own filter (empty if it has none)
    public ItemStack getFilter(int row)
    {
        return row(row).filter;
    }

    // Into the first row with no filter (the offhand click); false if every row has one or it isn't a filter
    @Override
    public boolean insertFilter(ItemStack stack)
    {
        int row = firstFreeRow(PedestalPart.FILTER);
        return row >= 0 && insertFilter(row, stack);
    }

    // Takes one filter from the stack into that row; false if the row has one already or it isn't a filter
    public boolean insertFilter(int row, ItemStack stack)
    {
        if (!getFilter(row).isEmpty() || !(stack.getItem() instanceof ITransportFilter)) return false;
        row(row).filter = stack.split(1);
        filterChanged();
        return true;
    }

    // Out of the last row that has one (the filter tool's left-click)
    @Override
    public ItemStack removeFilter()
    {
        int row = lastFilledRow(PedestalPart.FILTER);
        return row < 0 ? ItemStack.EMPTY : removeFilter(row);
    }

    public ItemStack removeFilter(int row)
    {
        ItemStack removed = row(row).filter;
        row(row).filter = ItemStack.EMPTY;
        filterChanged();
        return removed;
    }

    // Shows whitelist/blacklist on the block (the first row's filter, or the first one there is) and resyncs
    private void filterChanged()
    {
        if (level != null)
        {
            int status = inRow(0, this::filterStatus);
            BlockState state = getBlockState();
            if (state.getValue(BasePedestalBlock.FILTER_STATUS) != status)
            {
                level.setBlock(worldPosition, state.setValue(BasePedestalBlock.FILTER_STATUS, status), Block.UPDATE_ALL);
            }
        }
        update();
    }

    // TransportStorageHost and IFilterHolder both have a default for these two, so Java makes the class pick one:
    // Interface.super.method(...) calls that interface's default (a filter only acts in the direction it's set to)
    @Override
    public <R extends Resource> boolean filterAllows(TransportType<R> type, R resource, FilterDirection direction)
    {
        return IFilterHolder.super.filterAllows(type, resource, direction);
    }

    // For upgrades that read the filter themselves (breakers, placers...): only NEUTRAL filters apply, as in 1.20
    public <R extends Resource> boolean machineFilterAllows(TransportType<R> type, R resource)
    {
        return filterAllows(type, resource, FilterDirection.NEUTRAL);
    }

    @Override
    public boolean machineFilterAllows(ItemStack stack)
    {
        return stack.isEmpty() || machineFilterAllows(TransportTypes.ITEMS.get(), ItemResource.of(stack));
    }

    @Override
    public <R extends Resource> int filterLimit(TransportType<R> type, R resource, int capacity)
    {
        return IFilterHolder.super.filterLimit(type, resource, capacity);
    }

    // ---- Upgrade ----

    // The active row's upgrade
    public boolean hasUpgrade()
    {
        return !row().upgrade.isEmpty();
    }

    // The active row's upgrade itself (not a copy): upgrades may change its components
    public ItemStack getUpgrade()
    {
        return row().upgrade;
    }

    public ItemStack getUpgrade(int row)
    {
        return row(row).upgrade;
    }

    // Into the first row with no upgrade (the offhand click)
    public boolean insertUpgrade(ItemStack stack, @Nullable Player player)
    {
        int row = firstFreeRow(PedestalPart.UPGRADE);
        return row >= 0 && insertUpgrade(row, stack, player);
    }

    // Takes one upgrade from the stack into that row; false if the row has one already or it isn't an upgrade
    public boolean insertUpgrade(int row, ItemStack stack, @Nullable Player player)
    {
        if (!getUpgrade(row).isEmpty() || !(stack.getItem() instanceof IPedestalUpgrade pedestalUpgrade)) return false;
        runInRow(row, () -> {
            row().upgrade = stack.split(1);
            resetUpgradeState();
            if (level instanceof ServerLevel serverLevel) pedestalUpgrade.onAdded(serverLevel, this, row().upgrade, player);
        });
        update();
        return true;
    }

    // Out of the last row that has one (the upgrade tool's left-click)
    public ItemStack removeUpgrade()
    {
        int row = lastFilledRow(PedestalPart.UPGRADE);
        return row < 0 ? ItemStack.EMPTY : removeUpgrade(row);
    }

    public ItemStack removeUpgrade(int row)
    {
        ItemStack removed = takeUpgrade(row);
        update();
        return removed;
    }

    private ItemStack takeUpgrade(int row)
    {
        return inRow(row, () -> {
            if (row().upgrade.getItem() instanceof IPedestalUpgrade pedestalUpgrade && level instanceof ServerLevel serverLevel)
            {
                pedestalUpgrade.onRemoved(serverLevel, this, row().upgrade);
            }
            ItemStack removed = row().upgrade;
            row().upgrade = ItemStack.EMPTY;
            resetUpgradeState();
            return removed;
        });
    }

    // What a row's upgrade says it's doing (IPedestalUpgrade#getStatus), or null
    public @Nullable Component getUpgradeStatus(int row)
    {
        ItemStack upgrade = getUpgrade(row);
        return upgrade.getItem() instanceof IPedestalUpgrade pedestalUpgrade ? inRow(row, () -> pedestalUpgrade.getStatus(this, upgrade)) : null;
    }

    // The active row's per-pedestal state for its upgrade. Change it freely, then call upgradeDataChanged() so it's saved.
    public CompoundTag getUpgradeData()
    {
        return row().upgradeData;
    }

    public void upgradeDataChanged()
    {
        setChanged();
    }

    // The active row's upgrade starts over: saved state, work positions and fake player are thrown away
    // (1.20's actionOnRemovedFromPedestal / resetCachedValidWorkCardPositions)
    public void resetUpgradeState()
    {
        UpgradeRow row = row();
        // Lets the upgrade hand back anything it was keeping in its data (the XP anvil's collected inputs)
        if (row.upgrade.getItem() instanceof IPedestalUpgrade pedestalUpgrade && level instanceof ServerLevel serverLevel)
        {
            pedestalUpgrade.onUpgradeDataReset(serverLevel, this, row.upgrade);
        }
        row.upgradeData = new CompoundTag();
        row.workPositions = null;
        row.fakePlayer = null;
        row.ghosts = List.of();
        row.problems = List.of();
        row.reported.clear();
        setChanged();
    }

    // ---- Tool ----

    // What counts as a tool (1.20's isAllowedTool): anything that mines or fights, bows, tridents and shears
    public static boolean isAllowedTool(ItemStack stack)
    {
        if (stack.isEmpty()) return false;
        if (stack.has(DataComponents.TOOL) || stack.has(DataComponents.WEAPON)) return true;
        if (stack.getItem() instanceof ProjectileWeaponItem || stack.getItem() instanceof TridentItem || stack.getItem() instanceof ShearsItem) return true;
        return stack.canPerformAction(ItemAbilities.SHEARS_HARVEST) || stack.canPerformAction(ItemAbilities.SWORD_SWEEP);
    }

    // The active row's tool (rows never share tools)
    public boolean hasTool()
    {
        return !row().tool.isEmpty();
    }

    // The active row's inserted tool itself (empty if none)
    public ItemStack getTool()
    {
        return row().tool;
    }

    public ItemStack getTool(int row)
    {
        return row(row).tool;
    }

    // The tool the active row's upgrade uses: the inserted one, or the upgrade's default tool
    public ItemStack getToolStack()
    {
        if (hasTool()) return row().tool;
        return row().upgrade.getItem() instanceof IPedestalUpgrade pedestalUpgrade ? pedestalUpgrade.getDefaultTool() : ItemStack.EMPTY;
    }

    // Into the first row with no tool (the offhand click)
    public boolean insertTool(ItemStack stack)
    {
        int row = firstFreeRow(PedestalPart.TOOL);
        return row >= 0 && insertTool(row, stack);
    }

    public boolean insertTool(int row, ItemStack stack)
    {
        if (!getTool(row).isEmpty() || !isAllowedTool(stack)) return false;
        runInRow(row, () -> {
            row().tool = stack.split(1);
            resetUpgradeState();
        });
        update();
        return true;
    }

    // Out of the last row that has one (the tool swapper's left-click)
    public ItemStack removeTool()
    {
        int row = lastFilledRow(PedestalPart.TOOL);
        return row < 0 ? ItemStack.EMPTY : removeTool(row);
    }

    public ItemStack removeTool(int row)
    {
        ItemStack removed = inRow(row, () -> {
            ItemStack tool = row().tool;
            row().tool = ItemStack.EMPTY;
            resetUpgradeState();
            return tool;
        });
        update();
        return removed;
    }

    // Call after an upgrade wore the active row's tool down (it may have broken: then the slot is empty)
    public void toolChanged()
    {
        if (row().tool.isEmpty()) row().tool = ItemStack.EMPTY;
        update();
    }

    // ---- Work card ----

    // The active row has a work card to use (its own or the first row's)
    public boolean hasWorkCard()
    {
        return !getWorkCard().isEmpty();
    }

    // The work card the active row's upgrade uses: its own, else the first row's that has one
    public ItemStack getWorkCard()
    {
        if (!row().workCard.isEmpty()) return row().workCard;
        for (UpgradeRow other : rows)
        {
            if (!other.workCard.isEmpty()) return other.workCard;
        }
        return ItemStack.EMPTY;
    }

    // The active row's own work card (empty if it uses the first row's, or none)
    public ItemStack getOwnWorkCard()
    {
        return row().workCard;
    }

    // One row's own work card (empty if it has none)
    public ItemStack getWorkCard(int row)
    {
        return row(row).workCard;
    }

    // Into the first row with no work card (the offhand click)
    public boolean insertWorkCard(ItemStack stack)
    {
        int row = firstFreeRow(PedestalPart.WORK_CARD);
        return row >= 0 && insertWorkCard(row, stack);
    }

    public boolean insertWorkCard(int row, ItemStack stack)
    {
        if (!getWorkCard(row).isEmpty() || !(stack.getItem() instanceof IWorkCard)) return false;
        row(row).workCard = stack.split(1);
        workCardChanged(row);
        update();
        return true;
    }

    // Out of the last row that has one (the work card tool's left-click)
    public ItemStack removeWorkCard()
    {
        int row = lastFilledRow(PedestalPart.WORK_CARD);
        return row < 0 ? ItemStack.EMPTY : removeWorkCard(row);
    }

    public ItemStack removeWorkCard(int row)
    {
        ItemStack removed = row(row).workCard;
        row(row).workCard = ItemStack.EMPTY;
        workCardChanged(row);
        update();
        return removed;
    }

    // A row's card changed: that row starts over, and so does every row without a card of its own (it may have been
    // using that one)
    private void workCardChanged(int changed)
    {
        for (int row = 0; row < rows.size(); row++)
        {
            if (row == changed || rows.get(row).workCard.isEmpty()) runInRow(row, this::resetUpgradeState);
        }
    }

    // The work card's positions in range of the active row's upgrade, if the card is a kind the upgrade uses. Worked
    // out once and kept until the upgrade or card changes (the card's positions can't change while it's in the
    // pedestal), so upgrades still need to check what's at each position every time.
    public List<BlockPos> getWorkPositions()
    {
        UpgradeRow row = row();
        if (row.workPositions == null)
        {
            row.workPositions = List.of();
            ItemStack card = getWorkCard();
            if (row.upgrade.getItem() instanceof IPedestalUpgrade pedestalUpgrade && card.getItem() instanceof IWorkCard workCard)
            {
                WorkCardType wanted = pedestalUpgrade.getWorkCardType(row.upgrade);
                if (wanted != null && wanted.accepts(workCard.getWorkCardType()))
                {
                    row.workPositions = List.copyOf(workCard.getPositions(card, this, pedestalUpgrade.getWorkRange(this, row.upgrade)));
                }
            }
        }
        return row.workPositions;
    }

    // The active row's place in its work (see UpgradeWork)
    public UpgradeWork getWork()
    {
        return row().work;
    }

    // IWorkCardHolder: with require_sized_area on, an area card's box may be no bigger than the active row's
    // upgrade's area size
    @Override
    public int getMaxAreaSize()
    {
        if (!Config.REQUIRE_SIZED_AREA.getAsBoolean() || !(row().upgrade.getItem() instanceof ItemUpgradeBase base)) return -1;
        return base.getAreaSize(this, row().upgrade);
    }

    // An area work card's box (for finding entities), if the active row's upgrade uses it and it's in range
    public Optional<AABB> getWorkArea()
    {
        ItemStack card = getWorkCard();
        if (row().upgrade.getItem() instanceof IPedestalUpgrade pedestalUpgrade && card.getItem() instanceof IWorkCard workCard)
        {
            WorkCardType wanted = pedestalUpgrade.getWorkCardType(row().upgrade);
            if (wanted != null && wanted.accepts(workCard.getWorkCardType()))
            {
                return workCard.getArea(card, this, pedestalUpgrade.getWorkRange(this, row().upgrade));
            }
        }
        return Optional.empty();
    }

    // How far the work card's positions may be from the pedestal: the active row's upgrade's work range if it uses a
    // work card, otherwise the tier's work range (what a card gets once an upgrade that uses one goes in)
    public int getWorkRange()
    {
        ItemStack upgrade = row().upgrade;
        if (upgrade.getItem() instanceof IPedestalUpgrade pedestalUpgrade && pedestalUpgrade.getWorkCardType(upgrade) != null)
        {
            return pedestalUpgrade.getWorkRange(this, upgrade);
        }
        return getTierValues().workRange().getAsInt();
    }

    // The largest work range of any row (the linking tool's range edges show this one)
    public int getLargestWorkRange()
    {
        int largest = 0;
        for (int row = 0; row < rows.size(); row++) largest = Math.max(largest, inRow(row, this::getWorkRange));
        return largest;
    }

    // The active row's work card's saved positions further away than getWorkRange (upgrades skip them). Empty
    // without a card.
    // Stream.filter(...).toList(): keeps the positions the test is true for, as an unmodifiable list (Java 16+).
    public List<BlockPos> getWorkCardPositionsOutOfRange()
    {
        ItemStack card = getWorkCard();
        if (!(card.getItem() instanceof WorkCardItem)) return List.of();
        int range = getWorkRange();
        return WorkCardItem.getStoredPositions(card).stream().filter(pos -> !isInRange(pos, range)).toList();
    }

    // ---- Ghost items ----

    // The active row's ghost items
    public List<GhostItem> getGhosts()
    {
        return row().ghosts;
    }

    // Every row's ghost items together (what the renderer shows)
    public List<GhostItem> getAllGhosts()
    {
        if (rows.size() == 1) return rows.getFirst().ghosts;
        List<GhostItem> all = new ArrayList<>();
        for (UpgradeRow row : rows) all.addAll(row.ghosts);
        return all;
    }

    // Replaces the active row's ghost items; clients are only sent an update when they actually changed
    public void setGhosts(List<GhostItem> newGhosts)
    {
        if (GhostItem.same(row().ghosts, newGhosts)) return;
        row().ghosts = List.copyOf(newGhosts);
        update();
    }

    // ---- Problems (the menu's red "!") ----
    // Each row keeps a list of what stops its upgrade working (UpgradeProblem: which slot, and why). Once a second
    // the upgrade lists what it can see (IPedestalUpgrade#findProblems: wrong work card, no tool...), plus what it
    // reported while working (reportProblem: not enough energy for that block...). Clients only get the list when
    // it changed.

    // How long a reported problem stays without being reported again: a few operations, so it doesn't flicker
    private static final int REPORTED_PROBLEM_TICKS = 60;

    // The active row's upgrade can't do something right now, and the player should know why
    public void reportProblem(UpgradeProblem problem)
    {
        if (level == null || level.isClientSide()) return;
        int hold = REPORTED_PROBLEM_TICKS;
        if (row().upgrade.getItem() instanceof ItemUpgradeBase base) hold = Math.max(hold, base.getOperationTicks(row().upgrade) * 2 + 20);
        row().reported.put(problem, level.getGameTime() + hold);
    }

    public void reportProblem(PedestalPart part, String key, Object... args)
    {
        reportProblem(UpgradeProblem.of(part, key, args));
    }

    // One row's problems (the client's copy is what the server last sent)
    public List<UpgradeProblem> getProblems(int row)
    {
        return row(row).problems;
    }

    private void refreshProblems(ServerLevel serverLevel)
    {
        boolean changed = false;
        long now = serverLevel.getGameTime();
        for (int index = 0; index < rows.size(); index++)
        {
            UpgradeRow row = rows.get(index);
            // LinkedHashSet: no doubles, in the order they were added
            Set<UpgradeProblem> found = new LinkedHashSet<>();
            if (row.upgrade.getItem() instanceof IPedestalUpgrade pedestalUpgrade)
            {
                ItemStack upgrade = row.upgrade;
                runInRow(index, () -> pedestalUpgrade.findProblems(serverLevel, this, upgrade, found::add));
            }
            // Map#values() is a live view: removeIf on it removes those entries from the map
            row.reported.values().removeIf(until -> until < now);
            found.addAll(row.reported.keySet());
            List<UpgradeProblem> problems = List.copyOf(found);
            if (!problems.equals(row.problems))
            {
                row.problems = problems;
                changed = true;
            }
        }
        if (changed) update();
        // Red dust above a pedestal with a problem in any row, once a second (1.20 showed it when an upgrade stopped)
        if (rows.stream().anyMatch(row -> !row.problems.isEmpty()))
        {
            BlockPos above = getPosAbove();
            spawnParticles(serverLevel, above.getX() + 0.5, above.getY() + 0.2, above.getZ() + 0.5, 0xFF3737);
        }
    }

    // ---- Fake player ----

    // The player the active row's upgrade acts as, standing on the pedestal. Made again when the upgrade changes
    // (new owner). Each row has its own, so two upgrades never share a held tool.
    public PedestalFakePlayer getFakePlayer(ServerLevel serverLevel)
    {
        UpgradeRow row = row();
        boolean asOwner = Config.ACT_AS_OWNER.getAsBoolean();
        if (row.fakePlayer == null || row.fakePlayer.level() != serverLevel || row.fakePlayer.actsAsOwner() != asOwner)
        {
            row.fakePlayer = new PedestalFakePlayer(serverLevel, row.upgrade.get(PedestalDataComponents.UPGRADE_OWNER.get()), asOwner);
        }
        row.fakePlayer.standOn(worldPosition);
        return row.fakePlayer;
    }

    // ---- Particles (1.20 sent its own particle packets; vanilla's dust particle takes any colour) ----

    // They're collected and sent together every few ticks (sendParticles), and only when a player is near enough to see
    // them: a packet per block was a real cost on busy servers.

    private static final int PARTICLE_TICKS = 5;
    private static final int MAX_PARTICLE_SPOTS = 64;
    private static final double PARTICLE_RANGE = 32;
    private final List<WorkParticlesPayload.Spot> particleSpots = new ArrayList<>();
    // How many were asked for since the last packet (more than are kept, on a big farm)
    private int particlesAsked;
    // Whether anyone could see this pedestal's particles, checked each time they're sent
    private boolean particlesWatched;

    public void spawnParticles(ServerLevel serverLevel, double x, double y, double z, int rgb)
    {
        if (!particlesWatched || !canSpawnParticles()) return;
        particlesAsked++;
        if (particleSpots.size() < MAX_PARTICLE_SPOTS)
        {
            particleSpots.add(new WorkParticlesPayload.Spot(new Vec3(x, y, z), rgb));
            return;
        }
        // Full: take the place of a random one, less often the more there are, so the puffs stay spread over the whole
        // area instead of only its first blocks ("reservoir sampling")
        int slot = serverLevel.getRandom().nextInt(particlesAsked);
        if (slot < MAX_PARTICLE_SPOTS) particleSpots.set(slot, new WorkParticlesPayload.Spot(new Vec3(x, y, z), rgb));
    }

    // One packet per nearby player with the puffs that player can see
    private void sendParticles(ServerLevel serverLevel)
    {
        double reach = getTierValues().workRange().getAsInt() * 2.0 + PARTICLE_RANGE; // * 2: an area's corners are further off
        boolean watched = false;
        if (Config.WORK_PARTICLES.getAsBoolean())
        {
            for (ServerPlayer player : serverLevel.players())
            {
                if (player.distanceToSqr(Vec3.atCenterOf(worldPosition)) > reach * reach) continue;
                watched = true;
                if (particleSpots.isEmpty()) break;
                List<WorkParticlesPayload.Spot> near = new ArrayList<>();
                for (WorkParticlesPayload.Spot spot : particleSpots)
                {
                    if (player.distanceToSqr(spot.pos()) <= PARTICLE_RANGE * PARTICLE_RANGE) near.add(spot);
                }
                if (!near.isEmpty()) PacketDistributor.sendToPlayer(player, new WorkParticlesPayload(near));
            }
        }
        particlesWatched = watched;
        particleSpots.clear();
        particlesAsked = 0;
    }

    public void spawnParticles(ServerLevel serverLevel, BlockPos pos, int rgb)
    {
        spawnParticles(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, rgb);
    }

    // ---- Links ----

    public List<BlockPos> getLinks()
    {
        return List.copyOf(links);
    }

    // The tier's link range
    public int getLinkingRange()
    {
        return getTierValues().linkRange().getAsInt();
    }

    // Within the range on every axis (a cube around the pedestal, as in 1.20)
    public boolean isInRange(BlockPos target)
    {
        return isInRange(target, getLinkingRange());
    }

    @Override
    public boolean isInRange(BlockPos target, int range)
    {
        return Math.abs(target.getX() - worldPosition.getX()) <= range
                && Math.abs(target.getY() - worldPosition.getY()) <= range
                && Math.abs(target.getZ() - worldPosition.getZ()) <= range;
    }

    // What toggleLink did, with the message the linking tools show. An enum can hold fields and methods like a class.
    public enum LinkResult
    {
        ADDED(true, null),
        REMOVED(true, ".tool_link_removed"),
        OUT_OF_RANGE(false, ".tool_link_distance"),
        SELF(false, ".tool_link_itsself"),
        FULL(false, ".tool_link_unsucess");

        private final boolean changed;
        private final @Nullable String messageKey;

        LinkResult(boolean changed, @Nullable String messageKey)
        {
            this.changed = changed;
            this.messageKey = messageKey;
        }

        public boolean changed()
        {
            return changed;
        }

        // receiving: the link was made from the receiving end (the linking tool's Receive From mode)
        public Component message(boolean receiving)
        {
            String key = messageKey != null ? messageKey : receiving ? ".tool_link_success_receive" : ".tool_link_success_send";
            return Component.translatable(PedestalReferences.MODID + key).withStyle(changed ? ChatFormatting.WHITE : ChatFormatting.RED);
        }
    }

    // Removes a link (the pedestal menu's X buttons); false if it wasn't linked
    public boolean removeLink(BlockPos target)
    {
        if (!links.remove(target)) return false;
        update();
        return true;
    }

    // Adds a link to target (if it's already there: ADDED, nothing changes). A pair of pedestals links one way only,
    // so a link back from target to this one is removed (that pedestal updates too).
    public LinkResult addLink(BlockPos target)
    {
        if (target.equals(worldPosition)) return LinkResult.SELF;
        if (links.contains(target)) return LinkResult.ADDED;
        if (!isInRange(target)) return LinkResult.OUT_OF_RANGE;
        if (links.size() >= Config.MAX_LINKS.getAsInt()) return LinkResult.FULL;
        links.add(target.immutable());
        update();
        if (level != null && level.getBlockEntity(target) instanceof BasePedestalBlockEntity other) other.removeLink(worldPosition);
        return LinkResult.ADDED;
    }

    // Adds a link to target, or removes it if it's already linked (the linking tool)
    public LinkResult toggleLink(BlockPos target)
    {
        if (target.equals(worldPosition)) return LinkResult.SELF;
        if (removeLink(target)) return LinkResult.REMOVED;
        return addLink(target);
    }

    // Turns the link between this pedestal and other round: this -> other becomes other -> this, and the other way.
    // Both pedestals update. If the new sender can't take the link (out of its range, no room), nothing changes.
    public LinkResult flipLink(BlockPos other)
    {
        if (level == null || !(level.getBlockEntity(other) instanceof BasePedestalBlockEntity otherPedestal)) return LinkResult.OUT_OF_RANGE;
        BasePedestalBlockEntity sender = links.contains(other) ? this : otherPedestal.links.contains(worldPosition) ? otherPedestal : null;
        if (sender == null) return LinkResult.OUT_OF_RANGE;
        BasePedestalBlockEntity receiver = sender == this ? otherPedestal : this;
        sender.removeLink(receiver.worldPosition);
        LinkResult result = receiver.addLink(sender.worldPosition);
        if (!result.changed())
        {
            sender.links.add(receiver.worldPosition.immutable()); // put it back as it was
            sender.update();
        }
        return result;
    }

    // ---- Pedestals loaded on the client ----
    // The client keeps a set of its loaded pedestals, so the link beams (ClientSide/PedestalBeams) and the menu's list
    // of pedestals sending here can find them. Only filled on the client; a set of objects, not positions, so each
    // dimension's pedestals are told apart by their level.

    public static final Set<BasePedestalBlockEntity> CLIENT_LOADED = ConcurrentHashMap.newKeySet();

    @Override
    public void onLoad()
    {
        super.onLoad();
        if (level != null && level.isClientSide()) CLIENT_LOADED.add(this);
    }

    @Override
    public void onChunkUnloaded()
    {
        super.onChunkUnloaded();
        CLIENT_LOADED.remove(this);
    }

    @Override
    public void setRemoved()
    {
        super.setRemoved();
        CLIENT_LOADED.remove(this);
    }

    // The loaded pedestals (client) that send to this one
    public List<BasePedestalBlockEntity> getClientSenders()
    {
        List<BasePedestalBlockEntity> senders = new ArrayList<>();
        for (BasePedestalBlockEntity other : CLIENT_LOADED)
        {
            if (other != this && other.level == level && other.links.contains(worldPosition)) senders.add(other);
        }
        senders.sort(java.util.Comparator.comparingDouble(other -> other.worldPosition.distSqr(worldPosition)));
        return senders;
    }

    // ---- Ticking (server only, called every tick by the block's ticker) ----

    // true once every so many ticks. Each pedestal has its own turn (from its position), so pedestals with the same speed
    // don't all work in the same tick. floorMod: a remainder that's never negative (the hash can be).
    public boolean isTurn(int ticks)
    {
        return level != null && Math.floorMod(level.getGameTime() + worldPosition.hashCode(), ticks) == 0;
    }

    public void serverTick()
    {
        if (!(level instanceof ServerLevel serverLevel)) return;

        // Once a second: item stacks, fluid tanks and upgrade rows follow the tier's config, so config changes apply
        // on the fly
        if (isTurn(20))
        {
            resizeStorages(true);
            resizeRows(true);
            refreshProblems(serverLevel);
        }

        // Every half second at most: send clients the fluid / energy / experience changes (onStorageChanged)
        if (clientUpdatePending && isTurn(10))
        {
            clientUpdatePending = false;
            update();
        }

        // Every row's upgrade, each in its own row (so it sees its own tool, card, filter and data)
        for (int row = 0; row < rows.size(); row++)
        {
            ItemStack upgrade = rows.get(row).upgrade;
            if (upgrade.getItem() instanceof IPedestalUpgrade pedestalUpgrade)
            {
                // The loop variable changes, and a lambda can only use variables that don't, so it gets a copy
                int working = row;
                PedestalSounds.run(sounds, () -> runInRow(working, () -> pedestalUpgrade.tick(serverLevel, this, upgrade)));
            }
        }

        if (isTurn(PARTICLE_TICKS)) sendParticles(serverLevel);

        if (links.isEmpty()) return;
        if (++transferTicks < getTransferTicks()) return;
        transferTicks = 0;
        if (isPowered()) return;

        // One receiver per transfer, like 1.20: the first that takes anything. With the round robin augment the
        // links take turns: the search starts after the last one that received.
        boolean roundRobin = hasAugment(AugmentType.ROUND_ROBIN);
        int count = links.size();
        int start = roundRobin ? Math.floorMod(roundRobinNext, count) : 0;
        List<BlockPos> gone = new ArrayList<>();
        for (int step = 0; step < count; step++)
        {
            int index = (start + step) % count;
            BlockPos target = links.get(index);
            if (!level.isLoaded(target)) continue;
            if (!(level.getBlockEntity(target) instanceof BasePedestalBlockEntity receiver))
            {
                gone.add(target); // the pedestal there is gone
                continue;
            }
            if (!isInRange(target) || level.hasNeighborSignal(target)) continue;
            if (sendTo(receiver))
            {
                if (roundRobin) roundRobinNext = index + 1;
                break;
            }
        }
        if (!gone.isEmpty())
        {
            links.removeAll(gone);
            setChanged();
        }
    }

    // Ticks between link transfers: the config's, less the tier's ticks_reduced (at least 1)
    public int getTransferTicks()
    {
        return Math.max(1, Config.TICKS_TO_TRANSFER.getAsInt() - getTierValues().ticksReduced().getAsInt());
    }

    // ---- Augments ----

    public boolean hasAugment(AugmentType type)
    {
        return augments.contains(type);
    }

    // Switches an augment on or off (the menu's buttons, PedestalMenu#clickMenuButton)
    public void toggleAugment(AugmentType type)
    {
        if (!augments.remove(type)) augments.add(type);
        update(); // clients need the augments too (the particle & render augment changes what's drawn)
    }

    public int getDiffuserMode()
    {
        return diffuserMode;
    }

    // The particle & render augment's next mode
    public void cycleDiffuserMode()
    {
        diffuserMode = (diffuserMode + 1) % AugmentType.DIFFUSER_MODES;
        update();
    }

    // Whether this pedestal's upgrades make sounds (the menu's disc button; PedestalSounds does the muting)
    public boolean hasSounds()
    {
        return sounds;
    }

    public void toggleSounds()
    {
        sounds = !sounds;
        update();
    }

    // Item stacks and fluid tanks follow the tier (the storages resize to what getCapacity / getFluidTankCount say).
    // shrink = false only grows them (when loading, where nothing can be dropped yet). Stacks that no longer fit drop
    // above the pedestal; fluid from tanks that no longer exist drops as a fluid packet.
    private void resizeStorages(boolean shrink)
    {
        BlockPos above = getPosAbove();
        if (getItemStorage() instanceof ItemTransportType.Storage itemStorage)
        {
            List<ItemStack> overflow = itemStorage.resize(shrink);
            if (level != null) overflow.forEach(stack -> Containers.dropItemStack(level, above.getX(), above.getY(), above.getZ(), stack));
        }
        if (getStorage(TransportTypes.FLUIDS.get()) instanceof PedestalFluidStorage fluidStorage)
        {
            List<FluidStack> overflow = fluidStorage.resize(shrink);
            if (level != null && !overflow.isEmpty())
            {
                // ResourceStack: NeoForge's (resource, amount) pair, what a packet's contents are made of
                List<ResourceStack<FluidResource>> contents = overflow.stream()
                        .map(stack -> new ResourceStack<>(FluidResource.of(stack), stack.getAmount())).toList();
                ItemStack packet = StoragePacketItem.create(new TransportContents<>(TransportTypes.FLUIDS.get(), contents));
                Containers.dropItemStack(level, above.getX(), above.getY(), above.getZ(), packet);
            }
        }
    }

    // The particle & render augment's choices (all true without one)
    public boolean canSpawnParticles()
    {
        return !hasAugment(AugmentType.DIFFUSER) || !AugmentType.hidesParticles(diffuserMode);
    }

    public boolean rendersItem()
    {
        return !hasAugment(AugmentType.DIFFUSER) || !AugmentType.hidesItem(diffuserMode);
    }

    public boolean rendersUpgrade()
    {
        return !hasAugment(AugmentType.DIFFUSER) || !AugmentType.hidesUpgrade(diffuserMode);
    }

    private boolean sendTo(BasePedestalBlockEntity receiver)
    {
        boolean sent = false;
        for (TransportType<?> type : storages.keySet())
        {
            // "sent |= x" is "sent = sent | x": every type gets its turn even after one has sent something
            sent |= send(type, receiver);
        }
        return sent;
    }

    // A generic helper so the storages' types line up: Java can't move between two TransportStorage<?> directly,
    // but inside here both are TransportStorage<R> for the same R
    private <R extends Resource> boolean send(TransportType<R> type, BasePedestalBlockEntity receiver)
    {
        TransportStorage<R> from = getStorage(type);
        TransportStorage<R> to = receiver.getStorage(type);
        if (from == null || to == null || from.isEmpty()) return false;
        try (Transaction transaction = Transaction.openRoot())
        {
            int moved = type.transfer(from, to, getTransferRate(type), transaction);
            transaction.commit();
            return moved > 0;
        }
    }

    // ---- Colour (ITintHolder) ----

    @Override public int getColor(int region) { return tints.getColor(region); }
    @Override public void setColor(int region, int color) { tints.setColor(region, color); }
    @Override public int getTint(int tintIndex) { return tints.getTint(tintIndex); }

    // ---- Saving ----
    // Each type saves under storage/<type id>, e.g. storage/mowlib:fluids, so add-on types can't clash. Pedestals saved
    // before the move to MowLib used storage/pedestals:<path> for the built-in types; loading falls back to that.

    @Override
    protected void saveAdditional(ValueOutput output)
    {
        super.saveAdditional(output);
        ValueOutput storageOutput = output.child("storage");
        storages.forEach((type, storage) -> storage.serialize(storageOutput.child(type.getId().toString())));
        if (!links.isEmpty()) output.store("links", BlockPos.CODEC.listOf(), links);
        // Row 0 is saved where a one-row pedestal always kept its parts (so older saves load into it), the others
        // under upgrade_row_<n>
        if (rows.size() > 1) output.putInt("upgrade_rows", rows.size());
        for (int index = 0; index < rows.size(); index++)
        {
            UpgradeRow row = rows.get(index);
            if (index > 0 && row.isEmpty() && row.upgradeData.isEmpty() && row.ghosts.isEmpty()) continue;
            saveRow(index == 0 ? output : output.child("upgrade_row_" + index), row);
        }
        augments.forEach(type -> output.putBoolean("augment_" + type.key(), true));
        if (diffuserMode > 0) output.putInt("diffuser_mode", diffuserMode);
        if (!sounds) output.putBoolean("sounds_off", true);
        if (roundRobinNext > 0) output.putInt("round_robin_next", roundRobinNext);
        tints.save(output);
    }

    private static void saveRow(ValueOutput output, UpgradeRow row)
    {
        if (!row.filter.isEmpty()) output.store("filter", ItemStack.CODEC, row.filter);
        if (!row.upgrade.isEmpty()) output.store("upgrade", ItemStack.CODEC, row.upgrade);
        if (!row.tool.isEmpty()) output.store("tool", ItemStack.CODEC, row.tool);
        if (!row.workCard.isEmpty()) output.store("work_card", ItemStack.CODEC, row.workCard);
        if (!row.ghosts.isEmpty()) output.store("ghosts", GhostItem.CODEC.listOf(), row.ghosts);
        if (!row.upgradeData.isEmpty()) output.store("upgrade_data", CompoundTag.CODEC, row.upgradeData);
        if (!row.problems.isEmpty()) output.store("problems", UpgradeProblem.CODEC.listOf(), row.problems);
    }

    private static UpgradeRow loadRow(ValueInput input)
    {
        UpgradeRow row = new UpgradeRow();
        row.filter = input.read("filter", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        row.upgrade = input.read("upgrade", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        row.tool = input.read("tool", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        row.workCard = input.read("work_card", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        row.ghosts = input.read("ghosts", GhostItem.CODEC.listOf()).orElse(List.of());
        row.upgradeData = input.read("upgrade_data", CompoundTag.CODEC).orElseGet(CompoundTag::new);
        row.problems = input.read("problems", UpgradeProblem.CODEC.listOf()).orElse(List.of());
        return row;
    }

    @Override
    protected void loadAdditional(ValueInput input)
    {
        super.loadAdditional(input);
        augments.clear();
        for (AugmentType type : AugmentType.values())
        {
            String key = "augment_" + type.key();
            // Pedestals saved while augments were items kept the item under the same key: having one means it's on
            if (input.getBooleanOr(key, false) || input.read(key, CompoundTag.CODEC).isPresent()) augments.add(type);
        }
        diffuserMode = Math.clamp(input.getIntOr("diffuser_mode", 0), 0, AugmentType.DIFFUSER_MODES - 1);
        sounds = !input.getBooleanOr("sounds_off", false);
        roundRobinNext = input.getIntOr("round_robin_next", 0);
        ValueInput storageInput = input.childOrEmpty("storage");
        storages.forEach((type, storage) -> storage.deserialize(storageFor(storageInput, type)));
        // A saved storage has the size it was saved with; make room for the tier's stacks and tanks
        resizeStorages(false);
        links.clear();
        input.read("links", BlockPos.CODEC.listOf()).ifPresent(links::addAll);
        // Fresh rows each time (work positions and fake players are never saved, so they start over too). A row with
        // nothing saved loads empty: ValueInput#child is an Optional, map turns a present one into a row.
        rows.clear();
        activeRow = 0;
        int savedRows = Math.clamp(input.getIntOr("upgrade_rows", 1), 1, Config.TierValues.MAX_UPGRADE_ROWS);
        rows.add(loadRow(input));
        for (int index = 1; index < savedRows; index++)
        {
            rows.add(input.child("upgrade_row_" + index).map(BasePedestalBlockEntity::loadRow).orElseGet(UpgradeRow::new));
        }
        resizeRows(false);
        tints.load(input);
    }

    // A type's saved storage: under its id, or for MowLib's built-in types under the id they had in Pedestals.
    // ValueInput#child is an Optional (empty when the key isn't there); Optional#or tries the next one.
    private static ValueInput storageFor(ValueInput storageInput, TransportType<?> type)
    {
        String id = type.getId().toString();
        return storageInput.child(id)
                .or(() -> storageInput.child(Identifier.fromNamespaceAndPath(PedestalReferences.MODID, type.getId().getPath()).toString()))
                .or(() -> storageInput.child(LegacyIds.old(type.getId().getPath()).toString()))
                .orElseGet(() -> storageInput.childOrEmpty(id));
    }

    // ---- Syncing to clients ----

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.Provider registries)
    {
        return saveCustomOnly(registries); // runs saveAdditional into a tag
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket()
    {
        return ClientboundBlockEntityDataPacket.create(this); // uses getUpdateTag
    }

    // ---- Item <-> block (data components) ----

    // Placed from an item with a dyed_color: take that colour
    @Override
    protected void applyImplicitComponents(DataComponentGetter components)
    {
        super.applyImplicitComponents(components);
        DyedItemColor dyed = components.get(DataComponents.DYED_COLOR);
        if (dyed != null) tints.setColor(0, dyed.rgb());
    }

    // Block turned into an item (the loot table's copy_components, creative pick-block): keep the colour
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components)
    {
        super.collectImplicitComponents(components);
        if (isDyed(0)) components.set(DataComponents.DYED_COLOR, new DyedItemColor(getColor(0)));
    }
}
