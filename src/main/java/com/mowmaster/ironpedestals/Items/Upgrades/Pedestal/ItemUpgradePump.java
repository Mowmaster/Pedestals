package com.mowmaster.ironpedestals.Items.Upgrades.Pedestal;

import com.mowmaster.mowlib.transport.TransportTypes;
import com.mowmaster.mowlib.util.MowLibBlockActions;
import com.mowmaster.mowlib.workcard.IWorkCard;
import com.mowmaster.mowlib.workcard.WorkCardType;
import com.mowmaster.ironpedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.ironpedestals.Config;
import com.mowmaster.ironpedestals.Items.Upgrades.ItemUpgradeBase;
import com.mowmaster.ironpedestals.Items.Upgrades.UpgradeModifiers;
import com.mowmaster.ironpedestals.Items.Upgrades.UpgradeWorld;
import com.mowmaster.ironpedestals.IronPedestalTags;
import com.mowmaster.ironpedestals.Menus.PedestalPart;
import com.mowmaster.ironpedestals.api.upgrade.UpgradeProblem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

// Pumps fluid source blocks into the pedestal, a bucket each. Also empties full water/lava cauldrons, and (with the
// config on) waterlogged blocks. If the pedestal holds a block item, it's placed where the fluid was (to stop it
// flowing back in).
//   area card       a column at a time like the quarry ((4 + block capacity) blocks per operation; operate-to-bedrock
//                   works the same)
//   locations card  the selected blocks in turn, up to (4 + block capacity) buckets per operation
// Endless sources (upgrade_pump_infinite_sources): a card selecting one waterlogged block and nothing else, or a pool
// of upgrade_pump_infinite_source_size connected source blocks of one fluid in the card's positions, isn't emptied:
// each operation makes the upgrade tier's pump_infinite_buckets of that fluid instead (1, 2, 4... 64 buckets by
// default). Fluids in ironpedestals:pump_finite never count.
public class ItemUpgradePump extends ItemUpgradeBase
{
    // Upgrade data: the next location (locations card), the endless source found and when it was last looked for
    private static final String LOCATION = "location";
    private static final String ENDLESS = "endless_source";
    private static final String ENDLESS_CHECKED = "endless_checked";
    // How often the pump looks again for an endless pool (counting one is a flood fill of up to
    // upgrade_pump_infinite_source_size blocks, too much to do every operation)
    private static final int ENDLESS_RECHECK_TICKS = 200;
    // The most blocks one search visits (several small pools in a big area)
    private static final int SEARCH_LIMIT = 20000;

    public ItemUpgradePump(Properties properties)
    {
        super(properties, UpgradeModifiers.SPEED, UpgradeModifiers.BLOCK_CAPACITY, UpgradeModifiers.OPERATE_TO_BEDROCK);
    }

    @Override
    public WorkCardType getWorkCardType(ItemStack upgrade)
    {
        return WorkCardType.AREA_OR_LOCATIONS;
    }

    @Override
    protected @Nullable Config.FuelCost getFuelCost()
    {
        return Config.PUMP_FUEL;
    }

    // To bedrock only works through an area (a locations card just pumps its blocks)
    @Override
    public void findProblems(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade, Consumer<UpgradeProblem> problems)
    {
        super.findProblems(level, pedestal, upgrade, problems);
        if (!usesLocations(pedestal)) ColumnWork.findProblems(pedestal, hasModifier(upgrade, UpgradeModifiers.OPERATE_TO_BEDROCK), problems);
    }

    @Override
    protected void upgradeAction(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        List<BlockPos> positions = pedestal.getWorkPositions();
        if (positions.isEmpty()) return;

        BlockPos endless = endlessSource(level, pedestal, positions);
        if (endless != null)
        {
            pumpEndless(level, pedestal, upgrade, endless);
            return;
        }

        int perOperation = Math.max(1, Config.PUMP_BLOCKS.getAsInt() + getModifier(upgrade, UpgradeModifiers.BLOCK_CAPACITY));
        if (usesLocations(pedestal))
        {
            pumpLocations(level, pedestal, positions, perOperation);
            return;
        }

        boolean toBedrock = hasModifier(upgrade, UpgradeModifiers.OPERATE_TO_BEDROCK);
        ColumnWork.Step step = ColumnWork.current(level, pedestal, perOperation, toBedrock);
        if (step == null) return;
        for (BlockPos target : step.blocks())
        {
            if (pumpBlock(level, pedestal, target) == Result.WAIT) return; // carry on with this step once it can
        }
        ColumnWork.advance(level, pedestal, step, toBedrock);
    }

    private static boolean usesLocations(BasePedestalBlockEntity pedestal)
    {
        return pedestal.getWorkCard().getItem() instanceof IWorkCard card && card.getWorkCardType() == WorkCardType.LOCATIONS;
    }

    // ---- One block ----

    // What happened at one block: a bucket was taken, there was nothing to take, or the pump has to wait (no fuel, or
    // no room for a whole bucket)
    private enum Result { PUMPED, SKIPPED, WAIT }

    private Result pumpBlock(ServerLevel level, BasePedestalBlockEntity pedestal, BlockPos target)
    {
        if (target.equals(pedestal.getBlockPos())) return Result.SKIPPED;
        BlockState state = level.getBlockState(target);
        Fluid fluid = pumpableFluid(state);
        if (fluid == null || state.is(IronPedestalTags.CANT_PUMP)) return Result.SKIPPED;
        FluidResource resource = FluidResource.of(fluid);
        if (!pedestal.machineFilterAllows(TransportTypes.FLUIDS.get(), resource)) return Result.SKIPPED;
        if (!takeBucket(pedestal, resource, distance(pedestal.getBlockPos(), target))) return Result.WAIT;
        removeFluid(level, pedestal, target, state);
        particles(level, pedestal, target, resource);
        return Result.PUMPED;
    }

    // Pays for one block at that distance and puts a bucket of the fluid in the pedestal. The whole bucket must fit,
    // or nothing happens (1.20 behaviour).
    private boolean takeBucket(BasePedestalBlockEntity pedestal, FluidResource resource, int distance)
    {
        if (!useFuel(pedestal, distance, true)) return false;
        try (Transaction transaction = Transaction.openRoot())
        {
            if (pedestal.getStorage(TransportTypes.FLUIDS.get()).insert(resource, FluidType.BUCKET_VOLUME, transaction) < FluidType.BUCKET_VOLUME)
            {
                pedestal.reportProblem(PedestalPart.UPGRADE, "pump_full");
                return false;
            }
            transaction.commit();
        }
        useFuel(pedestal, distance, false);
        return true;
    }

    // ---- Locations card ----

    // The selected blocks in turn, starting where the last operation stopped; each at most once per operation
    private void pumpLocations(ServerLevel level, BasePedestalBlockEntity pedestal, List<BlockPos> positions, int perOperation)
    {
        CompoundTag data = pedestal.getUpgradeData();
        int index = data.getIntOr(LOCATION, 0);
        int pumped = 0;
        for (int visited = 0; visited < positions.size() && pumped < perOperation; visited++)
        {
            if (index >= positions.size()) index = 0;
            Result result = pumpBlock(level, pedestal, positions.get(index));
            if (result == Result.WAIT) break; // try this one again next time
            if (result == Result.PUMPED) pumped++;
            index++;
        }
        data.putInt(LOCATION, index);
        pedestal.upgradeDataChanged();
    }

    // ---- Endless sources ----

    // Where the pump draws endless fluid from, or null. One selected waterlogged block is checked every time (cheap);
    // a big pool is looked for every ENDLESS_RECHECK_TICKS, and the block found is kept in the upgrade data meanwhile.
    private static @Nullable BlockPos endlessSource(ServerLevel level, BasePedestalBlockEntity pedestal, List<BlockPos> positions)
    {
        if (!Config.PUMP_INFINITE.getAsBoolean()) return null;
        if (positions.size() == 1)
        {
            BlockPos only = positions.getFirst();
            BlockState state = level.getBlockState(only);
            boolean waterlogged = state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED);
            if (waterlogged && !state.is(IronPedestalTags.CANT_PUMP) && !Fluids.WATER.is(IronPedestalTags.PUMP_FINITE)) return only;
        }

        CompoundTag data = pedestal.getUpgradeData();
        long now = level.getGameTime();
        if (data.contains(ENDLESS_CHECKED) && now < data.getLongOr(ENDLESS_CHECKED, 0) + ENDLESS_RECHECK_TICKS)
        {
            // Between searches: the block found last time, while it's still a source
            if (!data.contains(ENDLESS)) return null;
            BlockPos saved = BlockPos.of(data.getLongOr(ENDLESS, 0));
            return startFluid(level, saved) != null ? saved : null;
        }
        BlockPos found = findPool(level, positions);
        data.putLong(ENDLESS_CHECKED, now);
        if (found == null) data.remove(ENDLESS);
        else data.putLong(ENDLESS, found.asLong());
        pedestal.upgradeDataChanged();
        return found;
    }

    // The fluid a pool could be counted from here: a source block the pump may take from, of a fluid that may be
    // endless. null otherwise.
    private static @Nullable Fluid startFluid(ServerLevel level, BlockPos pos)
    {
        if (!level.isLoaded(pos)) return null;
        BlockState state = level.getBlockState(pos);
        FluidState fluidState = state.getFluidState();
        if (!fluidState.isSource() || state.is(IronPedestalTags.CANT_PUMP) || fluidState.is(IronPedestalTags.PUMP_FINITE)) return null;
        return fluidState.getType();
    }

    // The first work position in a pool big enough to be endless, or null. seen: every source block counted so far,
    // so a pool reached from several positions is only counted once.
    private static @Nullable BlockPos findPool(ServerLevel level, List<BlockPos> positions)
    {
        int needed = Config.PUMP_INFINITE_SIZE.getAsInt();
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos start : positions)
        {
            if (seen.size() > SEARCH_LIMIT) return null;
            if (seen.contains(start)) continue;
            Fluid fluid = startFluid(level, start);
            if (fluid != null && countPool(level, start, fluid, needed, seen) >= needed) return start;
        }
        return null;
    }

    // Source blocks of this fluid joined to start through their sides (water in kelp and other waterlogged blocks
    // counts), stopping once there are enough. Breadth first: an ArrayDeque used as a queue (add at the back, poll
    // from the front), so the search spreads out evenly from start.
    private static int countPool(ServerLevel level, BlockPos start, Fluid fluid, int needed, Set<BlockPos> seen)
    {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        int count = 0;
        while (!queue.isEmpty() && count < needed)
        {
            BlockPos pos = queue.poll();
            count++;
            for (Direction direction : Direction.values())
            {
                BlockPos next = pos.relative(direction);
                if (seen.contains(next) || !level.isLoaded(next)) continue;
                FluidState fluidState = level.getFluidState(next);
                if (!fluidState.isSource() || !fluidState.getType().isSame(fluid)) continue;
                seen.add(next);
                queue.add(next);
            }
        }
        return count;
    }

    // The upgrade tier's buckets of the source's fluid, without emptying it (as many as fit and are paid for)
    private void pumpEndless(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade, BlockPos source)
    {
        FluidState fluidState = level.getFluidState(source);
        if (!fluidState.isSource()) return;
        FluidResource resource = FluidResource.of(fluidState.getType());
        if (!pedestal.machineFilterAllows(TransportTypes.FLUIDS.get(), resource)) return;
        int buckets = getTier(upgrade).config().pumpInfiniteBuckets().getAsInt();
        int distance = distance(pedestal.getBlockPos(), source);
        int taken = 0;
        while (taken < buckets && takeBucket(pedestal, resource, distance)) taken++;
        if (taken > 0) particles(level, pedestal, source, resource);
    }

    // ---- Blocks ----

    // The fluid a bucket's worth can be taken from here, or null
    private static @Nullable Fluid pumpableFluid(BlockState state)
    {
        if (state.is(Blocks.WATER_CAULDRON) && state.getValue(LayeredCauldronBlock.LEVEL) == LayeredCauldronBlock.MAX_FILL_LEVEL) return Fluids.WATER;
        if (state.is(Blocks.LAVA_CAULDRON)) return Fluids.LAVA;
        if (state.hasProperty(BlockStateProperties.WATERLOGGED))
        {
            return state.getValue(BlockStateProperties.WATERLOGGED) && Config.PUMP_WATERLOGGED.getAsBoolean() ? Fluids.WATER : null;
        }
        FluidState fluidState = state.getFluidState();
        return state.getBlock() instanceof LiquidBlock && fluidState.isSource() ? fluidState.getType() : null;
    }

    private static void removeFluid(ServerLevel level, BasePedestalBlockEntity pedestal, BlockPos target, BlockState state)
    {
        if (state.hasProperty(BlockStateProperties.WATERLOGGED))
        {
            level.setBlockAndUpdate(target, state.setValue(BlockStateProperties.WATERLOGGED, false));
            return;
        }
        if (state.is(Blocks.WATER_CAULDRON) || state.is(Blocks.LAVA_CAULDRON))
        {
            level.setBlockAndUpdate(target, Blocks.CAULDRON.defaultBlockState());
            return;
        }
        level.setBlock(target, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        // Fill the hole with the pedestal's block, if it has one the placer would use
        ItemStack toPlace = pedestal.getItemInPedestal();
        if (UpgradeWorld.canPlace(toPlace) && pedestal.machineFilterAllows(toPlace)
                && MowLibBlockActions.placeBlock(level, pedestal.getFakePlayer(level), toPlace, target))
        {
            pedestal.removeItem(ItemResource.of(toPlace), 1, false);
        }
    }

    // The fluid's particles flying from the block to the pedestal
    private static void particles(ServerLevel level, BasePedestalBlockEntity pedestal, BlockPos from, FluidResource resource)
    {
        if (!pedestal.canSpawnParticles()) return;
        TransportTypes.FLUIDS.get().sendTransferParticles(level, Vec3.atCenterOf(from), Vec3.atCenterOf(pedestal.getBlockPos()).add(0, 0.5, 0), resource);
    }
}
