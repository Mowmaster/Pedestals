package com.mowmaster.ironpedestals.Items.Upgrades.Pedestal;

import com.mowmaster.mowlib.workcard.WorkCardType;
import com.mowmaster.ironpedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.ironpedestals.Blocks.Pedestal.PedestalSounds;
import com.mowmaster.ironpedestals.Blocks.Pedestal.UpgradeWork;
import com.mowmaster.ironpedestals.Config;
import com.mowmaster.ironpedestals.Items.Upgrades.ItemUpgradeBase;
import com.mowmaster.ironpedestals.Items.Upgrades.UpgradeModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
// Stonecutter: BonemealSource is new in 26.3 (who bonemealed the block); older versions don't have it
//? if >=26.3
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// Speeds up growth at the work card's positions, one per operation (all with super speed):
//   with bone meal in the pedestal: bone meals anything that takes it (uses one each time)
//   otherwise: gives the block an extra random tick (crops grow, saplings grow, amethyst buds grow...)
public class ItemUpgradeFertilizer extends ItemUpgradeBase
{
    public ItemUpgradeFertilizer(Properties properties)
    {
        super(properties, UpgradeModifiers.SPEED, UpgradeModifiers.SUPER_SPEED);
    }

    @Override
    public WorkCardType getWorkCardType(ItemStack upgrade)
    {
        return WorkCardType.AREA_OR_LOCATIONS;
    }

    @Override
    protected @Nullable Config.FuelCost getFuelCost()
    {
        return Config.FERTILIZER_FUEL;
    }

    @Override
    protected void upgradeAction(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        List<BlockPos> positions = pedestal.getWorkPositions();
        if (positions.isEmpty()) return;
        // Looked up once per operation, not for every block (the item again only after using one up)
        ItemStack item = pedestal.getItemInPedestal();
        if (!pedestal.machineFilterAllows(item)) return;
        boolean free = isFuelFree();

        UpgradeWork work = pedestal.getWork();
        boolean superSpeed = hasModifier(upgrade, UpgradeModifiers.SUPER_SPEED);
        work.start(level, positions, superSpeed, getOperationTicks(upgrade), ItemUpgradeFertilizer::mayGrow);
        for (BlockPos target = work.next(); target != null; target = work.next())
        {
            BlockState state = level.getBlockState(target);
            if (state.isAir() || target.equals(pedestal.getBlockPos())) continue;
            boolean boneMeal = item.getItem() instanceof BoneMealItem && canBoneMeal(level, target, state);
            if (!boneMeal && !canGrow(level, target, state, superSpeed)) continue;

            int distance = free ? 0 : distance(pedestal.getBlockPos(), target);
            if (!free && !useFuel(pedestal, distance, true))
            {
                work.stop();
                break;
            }
            if (boneMeal)
            {
                // growCrop uses up one of the stack it's given, so give it a copy and take one from the pedestal
                if (!BoneMealItem.growCrop(item.copyWithCount(1), level, target)) continue;
                pedestal.removeItem(ItemResource.of(item), 1, false);
                item = pedestal.getItemInPedestal();
                PedestalSounds.beforeLevelEvent(level, target); // the clients make this one's sound
                level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_PLANT_GROWTH, target, 15);
            }
            else
            {
                state.randomTick(level, target, level.getRandom());
                pedestal.spawnParticles(level, target, 0xF0F0F0); // bone meal shows its own; a random tick doesn't
            }
            work.did();
            if (!free) useFuel(pedestal, distance, false);
        }
        work.finish();
    }

    private static boolean canBoneMeal(ServerLevel level, BlockPos pos, BlockState state)
    {
        return state.getBlock() instanceof BonemealableBlock bonemealable
                //? if >=26.3 {
                && bonemealable.isValidBonemealTarget(level, pos, state, BonemealSource.INTERACTION);
                //?} else
                //&& bonemealable.isValidBonemealTarget(level, pos, state);
    }

    // Kinds of blocks worth checking every operation: ones that grow now, or can once they start over (a ripe crop that
    // is about to be harvested and replanted stays on the list, so it loses no time)
    private static boolean mayGrow(BlockState state)
    {
        return state.isRandomlyTicking() || state.getBlock().defaultBlockState().isRandomlyTicking() || state.getBlock() instanceof BonemealableBlock;
    }

    // Whether a random tick can do anything here. Ripe crops don't tick at all (isRandomlyTicking); these do, but
    // nothing would come of it:
    //  - farmland that's already wet. Its tick looks for water in 162 blocks, the most expensive one there is, and could
    //    only dry it out. Dry farmland gets its tick (to become wet), at super speed about once a second.
    //  - sugar cane and cactus with something on top or at full height (the same checks as their own ticks)
    private static boolean canGrow(ServerLevel level, BlockPos pos, BlockState state, boolean superSpeed)
    {
        if (!state.isRandomlyTicking()) return false;
        if (state.hasProperty(BlockStateProperties.MOISTURE))
        {
            return state.getValue(BlockStateProperties.MOISTURE) < 7
                    && (!superSpeed || Math.floorMod(level.getGameTime() + pos.hashCode(), 20) == 0);
        }
        boolean cactus = state.is(Blocks.CACTUS);
        if (cactus || state.is(Blocks.SUGAR_CANE))
        {
            if (!level.isEmptyBlock(pos.above())) return false;
            if (cactus && state.getValue(CactusBlock.AGE) < 15) return true;
            return !level.getBlockState(pos.below()).is(state.getBlock()) || !level.getBlockState(pos.below(2)).is(state.getBlock());
        }
        return true;
    }
}
