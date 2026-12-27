package com.mowmaster.ironpedestals.Items.Upgrades.Pedestal;

import com.mowmaster.mowlib.util.MowLibBlockActions;
import com.mowmaster.mowlib.workcard.WorkCardType;
import com.mowmaster.ironpedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.ironpedestals.Blocks.Pedestal.PedestalFakePlayer;
import com.mowmaster.ironpedestals.Blocks.Pedestal.UpgradeWork;
import com.mowmaster.ironpedestals.Config;
import com.mowmaster.ironpedestals.Items.Upgrades.ItemUpgradeBase;
import com.mowmaster.ironpedestals.Items.Upgrades.UpgradeModifiers;
import com.mowmaster.ironpedestals.Items.Upgrades.UpgradeWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// Harvests grown crops at the work card's positions, one position per operation (all of them with super speed),
// with the pedestal's tool (a stone hoe if none is in):
//   crops with an "age" (wheat, carrots, berries, nether wart...): when fully grown
//   tall plants (sugar cane, cactus, bamboo, kelp...): everything above the bottom block
//   melons and pumpkins: always (their stems are left alone)
//   cactus flowers on a cactus: always
// What it harvests goes into its pedestal, and drops on the ground only when there's no room (or with
// performance.harvester_collects_drops off).
// Gentle harvest modifier: crops are replanted (set back to age 0) and one seed is kept back from the drops.
public class ItemUpgradeHarvester extends ItemUpgradeBase
{
    public ItemUpgradeHarvester(Properties properties)
    {
        super(properties, UpgradeModifiers.SPEED, UpgradeModifiers.SUPER_SPEED, UpgradeModifiers.GENTLE_HARVEST);
    }

    @Override
    public WorkCardType getWorkCardType(ItemStack upgrade)
    {
        return WorkCardType.AREA_OR_LOCATIONS;
    }

    @Override
    public ItemStack getDefaultTool()
    {
        return new ItemStack(Items.STONE_HOE);
    }

    @Override
    protected @Nullable Config.FuelCost getFuelCost()
    {
        return Config.HARVESTER_FUEL;
    }

    @Override
    protected @Nullable Config.ToolRules getToolRules()
    {
        return Config.HARVESTER_TOOLS;
    }

    @Override
    protected void upgradeAction(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        List<BlockPos> positions = pedestal.getWorkPositions();
        if (positions.isEmpty() || !canUseTool(level, pedestal)) return;
        boolean gentle = hasModifier(upgrade, UpgradeModifiers.GENTLE_HARVEST);
        boolean free = isFuelFree();
        List<Drop> drops = new ArrayList<>();
        // Only made once there's something to harvest: giving it the tool (and taking it back) isn't free
        PedestalFakePlayer player = null;

        UpgradeWork work = pedestal.getWork();
        work.start(level, positions, hasModifier(upgrade, UpgradeModifiers.SUPER_SPEED), getOperationTicks(upgrade), ItemUpgradeHarvester::mayBeHarvested);
        try
        {
            for (BlockPos target = work.next(); target != null; target = work.next())
            {
                BlockState state = level.getBlockState(target);
                if (!canHarvest(level, target, state) || !UpgradeWorld.canBreak(level, pedestal, target, state)) continue;
                int distance = free ? 0 : distance(pedestal.getBlockPos(), target);
                if (!free && !useFuel(pedestal, distance, true))
                {
                    work.stop();
                    break;
                }
                if (player == null) player = playerWithTool(level, pedestal);
                IntegerProperty age = MowLibBlockActions.ageProperty(state);
                boolean harvested = gentle && age != null && !isTallPlant(state.getBlock())
                        ? replant(level, player, target, state, age, drops)
                        : harvest(level, player, target, state, drops);
                if (harvested)
                {
                    work.did();
                    if (!free) useFuel(pedestal, distance, false);
                    pedestal.spawnParticles(level, target, 0xFFF600); // yellow, as in 1.20
                    if (!canUseTool(level, pedestal)) break; // worn down to its last use by this one
                }
            }
            work.finish();
        }
        finally
        {
            if (player != null) finishWithTool(pedestal, player);
            deliver(level, pedestal, drops);
        }
    }

    private static boolean isTallPlant(Block block)
    {
        return block instanceof GrowingPlantBlock || block instanceof BambooStalkBlock || block instanceof SugarCaneBlock || block instanceof CactusBlock;
    }

    // Kinds of blocks worth checking every operation, ripe or not (see UpgradeWork)
    private static boolean mayBeHarvested(BlockState state)
    {
        Block block = state.getBlock();
        if (isTallPlant(block) || state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN) || state.is(Blocks.CACTUS_FLOWER)) return true;
        return !(block instanceof StemBlock) && MowLibBlockActions.ageProperty(state) != null;
    }

    private static boolean canHarvest(ServerLevel level, BlockPos pos, BlockState state)
    {
        Block block = state.getBlock();
        if (isTallPlant(block)) return level.getBlockState(pos.below()).is(block); // keep the bottom one
        if (state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN)) return true;
        if (state.is(Blocks.CACTUS_FLOWER)) return level.getBlockState(pos.below()).is(Blocks.CACTUS); // not ones placed elsewhere
        if (block instanceof StemBlock) return false;
        IntegerProperty age = MowLibBlockActions.ageProperty(state);
        return age != null && state.getValue(age).equals(Collections.max(age.getPossibleValues()));
    }

    // ---- Harvesting ----

    // What came off, and where (all of one item together, at the first place it came from)
    private record Drop(ItemStack stack, BlockPos pos) {}

    private static void collect(List<Drop> drops, List<ItemStack> stacks, BlockPos pos)
    {
        for (ItemStack stack : stacks)
        {
            if (stack.isEmpty()) continue;
            boolean added = false;
            for (Drop drop : drops)
            {
                if (!ItemStack.isSameItemSameComponents(drop.stack(), stack)) continue;
                drop.stack().grow(stack.getCount());
                added = true;
                break;
            }
            if (!added) drops.add(new Drop(stack.copy(), pos));
        }
    }

    // Everything from this operation into the pedestal at once; what doesn't fit drops where it grew
    private static void deliver(ServerLevel level, BasePedestalBlockEntity pedestal, List<Drop> drops)
    {
        if (drops.isEmpty()) return;
        if (Config.HARVESTER_COLLECTS.getAsBoolean()) pedestal.insertStacks(drops.stream().map(Drop::stack).toList());
        for (Drop drop : drops)
        {
            // split takes at most one normal stack off each time (the total can be more than one item entity may hold)
            while (!drop.stack().isEmpty()) Block.popResource(level, drop.pos(), drop.stack().split(drop.stack().getMaxStackSize()));
        }
    }

    // Breaks the block like MowLib's breakBlock (the break event first, so protection mods can stop it), but hands the
    // drops over instead of dropping them
    private static boolean harvest(ServerLevel level, PedestalFakePlayer player, BlockPos pos, BlockState state, List<Drop> drops)
    {
        if (CommonHooks.fireBlockBreak(level, GameType.SURVIVAL, player, pos, state).isCanceled()) return false;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        ItemStack tool = player.getMainHandItem();
        boolean canDrop = !state.requiresCorrectToolForDrops() || player.hasCorrectToolForDrops(state);
        List<ItemStack> stacks = canDrop ? Block.getDrops(state, level, pos, blockEntity, player, tool) : List.of();
        int experience = canDrop ? state.getExpDrop(level, pos, blockEntity, player, tool) : 0;
        if (!state.onDestroyedByPlayer(level, pos, player, tool, canDrop, level.getFluidState(pos))) return false;
        state.getBlock().destroy(level, pos, state);
        if (!tool.isEmpty()) tool.mineBlock(level, state, pos, player);
        collect(drops, stacks, pos);
        if (experience > 0) ExperienceOrb.award(level, Vec3.atCenterOf(pos), experience);
        return true;
    }

    // Gentle harvest: the drops, minus one of the crop's own item (its seed), and the crop goes back to age 0.
    // Done by hand rather than breaking the block, but still asks protection mods first (the break event).
    private static boolean replant(ServerLevel level, PedestalFakePlayer player, BlockPos pos, BlockState state, IntegerProperty age, List<Drop> drops)
    {
        if (CommonHooks.fireBlockBreak(level, GameType.SURVIVAL, player, pos, state).isCanceled()) return false;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        ItemStack tool = player.getMainHandItem();
        List<ItemStack> stacks = Block.getDrops(state, level, pos, blockEntity, player, tool);
        // A crop block's item is its seed (wheat -> wheat seeds, carrots -> carrot)
        for (ItemStack stack : stacks)
        {
            if (stack.is(state.getBlock().asItem()))
            {
                stack.shrink(1);
                break;
            }
        }
        level.setBlockAndUpdate(pos, state.setValue(age, Collections.min(age.getPossibleValues())));
        if (!tool.isEmpty()) tool.mineBlock(level, state, pos, player);
        collect(drops, stacks, pos);
        return true;
    }
}
