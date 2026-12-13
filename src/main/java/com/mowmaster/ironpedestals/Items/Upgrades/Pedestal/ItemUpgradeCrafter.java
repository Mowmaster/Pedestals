package com.mowmaster.ironpedestals.Items.Upgrades.Pedestal;

import com.mowmaster.mowlib.workcard.WorkCardType;
import com.mowmaster.ironpedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.ironpedestals.Items.Upgrades.ItemUpgradeBase;
import com.mowmaster.ironpedestals.Items.Upgrades.UpgradeModifiers;
import com.mowmaster.ironpedestals.api.upgrade.UpgradeProblem;
import com.mowmaster.ironpedestals.Menus.PedestalPart;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

// A crafting table made of ironpedestals: the ironpedestals on a ironpedestals work card are the grid, in the order they were
// selected (4 ironpedestals = 2x2, 9 = 3x3; empty ironpedestals are empty slots). Uses one item from each, leaves container
// items (empty buckets...) behind on their pedestal, and puts the result in this pedestal.
public class ItemUpgradeCrafter extends ItemUpgradeBase
{
    public ItemUpgradeCrafter(Properties properties)
    {
        super(properties, UpgradeModifiers.SPEED);
    }

    @Override
    public WorkCardType getWorkCardType(ItemStack upgrade)
    {
        return WorkCardType.MACHINES;
    }

    // A 3x3 grid at most
    @Override
    public void findProblems(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade, Consumer<UpgradeProblem> problems)
    {
        super.findProblems(level, pedestal, upgrade, problems);
        if (pedestal.getWorkPositions().size() > 9) problems.accept(UpgradeProblem.of(PedestalPart.WORK_CARD, "too_many_locations", 9));
    }

    @Override
    protected void upgradeAction(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        List<BlockPos> positions = pedestal.getWorkPositions();
        if (positions.isEmpty()) return;

        List<BasePedestalBlockEntity> grid = new ArrayList<>();
        List<ItemStack> ingredients = new ArrayList<>();
        for (BlockPos pos : positions)
        {
            if (!(level.getBlockEntity(pos) instanceof BasePedestalBlockEntity ingredientPedestal))
            {
                pedestal.spawnParticles(level, pedestal.getPosAbove(), 0xFF0000); // a selected pedestal is gone
                pedestal.reportProblem(PedestalPart.WORK_CARD, "not_a_pedestal", pos.toShortString());
                return;
            }
            grid.add(ingredientPedestal);
            ingredients.add(ingredientPedestal.getItemInPedestal().copyWithCount(1));
        }

        int size = (int) Math.ceil(Math.sqrt(ingredients.size()));
        while (ingredients.size() < size * size) ingredients.add(ItemStack.EMPTY);
        CraftingInput input = CraftingInput.of(size, size, ingredients);
        Optional<RecipeHolder<CraftingRecipe>> recipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
        if (recipe.isEmpty()) return;
        ItemStack result = recipe.get().value().assemble(input);
        if (result.isEmpty()) return;

        try (Transaction transaction = Transaction.openRoot())
        {
            if (ResourceHandlerUtil.insertStacking(pedestal.getItemStorage(), ItemResource.of(result), result.getCount(), transaction) != result.getCount())
            {
                pedestal.spawnParticles(level, pedestal.getPosAbove(), 0x323232); // no room for the result
                return;
            }
            for (int index = 0; index < grid.size(); index++)
            {
                ItemStack used = ingredients.get(index);
                if (used.isEmpty()) continue;
                BasePedestalBlockEntity ingredientPedestal = grid.get(index);
                if (ingredientPedestal.getItemStorage().extract(ItemResource.of(used), 1, transaction) != 1) return;
                ItemStackTemplate remainder = used.getCraftingRemainder();
                if (remainder != null)
                {
                    ItemStack left = remainder.create();
                    ResourceHandlerUtil.insertStacking(ingredientPedestal.getItemStorage(), ItemResource.of(left), left.getCount(), transaction);
                }
            }
            transaction.commit();
        }
        grid.forEach(ingredientPedestal -> pedestal.spawnParticles(level, ingredientPedestal.getPosAbove(), 0x32C800));
        pedestal.spawnParticles(level, pedestal.getPosAbove(), 0x00FF00);
    }
}
