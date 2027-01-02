package com.mowmaster.pedestals.Items.Upgrades.Pedestal;

import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.pedestals.Items.Upgrades.ItemUpgradeBase;
import com.mowmaster.pedestals.Items.Upgrades.UpgradeModifiers;
import com.mowmaster.pedestals.Recipes.BottlerRecipe;
import com.mowmaster.pedestals.Recipes.PedestalRecipeInput;
import com.mowmaster.pedestals.Recipes.PedestalRecipes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

// Fills items from the inventory below with what's in the pedestal (pedestals:bottler recipes): buckets with fluid,
// glass bottles with experience... The result goes into the pedestal. One item per operation.
public class ItemUpgradeBottler extends ItemUpgradeBase
{
    public ItemUpgradeBottler(Properties properties)
    {
        super(properties, UpgradeModifiers.SPEED);
    }

    // Works on the inventory of the block it stands on: the menu says so when there's none
    @Override
    protected boolean needsInventoryBelow(ItemStack upgrade)
    {
        return true;
    }

    @Override
    protected void upgradeAction(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        ResourceHandler<ItemResource> inventory = getInventoryBelow(level, pedestal);
        if (inventory == null) return;
        for (int index = 0; index < inventory.size(); index++)
        {
            ItemResource resource = inventory.getResource(index);
            if (resource.isEmpty()) continue;
            ItemStack item = resource.toStack(1);
            if (!pedestal.machineFilterAllows(item)) continue;

            // An item can fit several recipes (a glass bottle: water, experience...): the first one that works is used
            for (RecipeHolder<BottlerRecipe> recipe : PedestalRecipes.matching(level, PedestalRecipes.BOTTLER.get(), new PedestalRecipeInput(item, pedestal)))
            {
                if (fill(pedestal, inventory, index, resource, recipe.value())) return;
            }
        }
    }

    // One item out of that slot, the recipe's cost out of the pedestal and the result into it: all of it, or nothing
    private static boolean fill(BasePedestalBlockEntity pedestal, ResourceHandler<ItemResource> inventory, int slot, ItemResource item, BottlerRecipe recipe)
    {
        ItemStack result = recipe.result().create();
        try (Transaction transaction = Transaction.openRoot())
        {
            if (inventory.extract(slot, item, 1, transaction) != 1) return false;
            if (!recipe.cost().take(pedestal, 1, transaction)) return false;
            if (ResourceHandlerUtil.insertStacking(pedestal.getItemStorage(), ItemResource.of(result), result.getCount(), transaction) != result.getCount()) return false;
            transaction.commit();
            return true;
        }
    }
}
