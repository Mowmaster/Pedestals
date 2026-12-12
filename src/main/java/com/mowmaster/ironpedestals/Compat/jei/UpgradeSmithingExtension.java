package com.mowmaster.ironpedestals.Compat.jei;

import com.mowmaster.ironpedestals.Items.ItemRegistry;
import com.mowmaster.ironpedestals.Recipes.UpgradeSmithingRecipe;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.recipe.category.extensions.vanilla.smithing.ISmithingCategoryExtension;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SmithingRecipeInput;

import java.util.List;

// Shows the Upgrade smithing template recipes on JEI's smithing table page. JEI can't work them out alone: the base
// ingredient is "#ironpedestals:upgrades" (every upgrade) but only some upgrades take each special, and the result
// depends on the upgrade put in. So the base slot lists only the upgrades this recipe applies to, and the output
// slot the same upgrades with the special added, in the same order (JEI cycles both slots together).
//
// The <T extends IIngredientAcceptor<T>> on each method is a generic method: JEI calls it with its own slot type T,
// and T's add(...) methods return T so they can be chained. We only call add/addItemStacks, so T never needs naming.
public class UpgradeSmithingExtension implements ISmithingCategoryExtension<UpgradeSmithingRecipe>
{
    @Override
    public <T extends IIngredientAcceptor<T>> void setTemplate(UpgradeSmithingRecipe recipe, T acceptor)
    {
        acceptor.add(recipe.template());
    }

    @Override
    public <T extends IIngredientAcceptor<T>> void setBase(UpgradeSmithingRecipe recipe, T acceptor)
    {
        acceptor.addItemStacks(upgradesFor(recipe));
    }

    @Override
    public <T extends IIngredientAcceptor<T>> void setAddition(UpgradeSmithingRecipe recipe, T acceptor)
    {
        acceptor.add(recipe.addition());
    }

    @Override
    public <T extends IIngredientAcceptor<T>> void setOutput(UpgradeSmithingRecipe recipe, T acceptor)
    {
        // assemble only reads the base slot
        acceptor.addItemStacks(upgradesFor(recipe).stream()
                .map(upgrade -> recipe.assemble(new SmithingRecipeInput(ItemStack.EMPTY, upgrade, ItemStack.EMPTY)))
                .toList());
    }

    // Every upgrade (tier 0) that can take this recipe's special
    private static List<ItemStack> upgradesFor(UpgradeSmithingRecipe recipe)
    {
        return ItemRegistry.UPGRADES.stream()
                .map(upgrade -> new ItemStack(upgrade.get()))
                .filter(recipe::canApply)
                .toList();
    }
}
