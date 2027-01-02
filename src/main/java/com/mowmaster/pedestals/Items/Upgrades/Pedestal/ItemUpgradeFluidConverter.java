package com.mowmaster.pedestals.Items.Upgrades.Pedestal;

import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.pedestals.Items.Upgrades.ItemUpgradeBase;
import com.mowmaster.pedestals.Items.Upgrades.UpgradeModifiers;
import com.mowmaster.pedestals.Recipes.FluidConverterRecipe;
import com.mowmaster.pedestals.Recipes.PedestalRecipeInput;
import com.mowmaster.pedestals.Recipes.PedestalRecipes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

// Turns the pedestal's fluid into items, energy or experience (pedestals:fluidconverter recipes).
public class ItemUpgradeFluidConverter extends ItemUpgradeBase
{
    public ItemUpgradeFluidConverter(Properties properties)
    {
        super(properties, UpgradeModifiers.SPEED);
    }

    @Override
    protected void upgradeAction(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        // With several tanks, more than one recipe can fit: the first one that works is used
        for (RecipeHolder<FluidConverterRecipe> recipe : PedestalRecipes.matching(level, PedestalRecipes.FLUID_CONVERTER.get(), new PedestalRecipeInput(ItemStack.EMPTY, pedestal)))
        {
            if (convert(pedestal, recipe.value())) return;
        }
    }

    // The fluid out of the pedestal and what it makes into it: all of it, or nothing
    private static boolean convert(BasePedestalBlockEntity pedestal, FluidConverterRecipe recipe)
    {
        try (Transaction transaction = Transaction.openRoot())
        {
            if (!recipe.cost().take(pedestal, 1, transaction)) return false;
            if (!recipe.returned().give(pedestal, transaction)) return false;
            if (recipe.result().isPresent())
            {
                ItemStack result = recipe.result().get().create();
                if (ResourceHandlerUtil.insertStacking(pedestal.getItemStorage(), ItemResource.of(result), result.getCount(), transaction) != result.getCount()) return false;
            }
            transaction.commit();
            return true;
        }
    }
}
