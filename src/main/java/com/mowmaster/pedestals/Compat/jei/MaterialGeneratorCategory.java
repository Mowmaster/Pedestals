package com.mowmaster.pedestals.Compat.jei;

import com.mowmaster.pedestals.Items.ItemRegistry;
import com.mowmaster.pedestals.Recipes.MachineCost;
import com.mowmaster.pedestals.Recipes.MaterialGeneratorRecipe;
import com.mowmaster.pedestals.Recipes.PedestalRecipes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.function.Supplier;

// JEI page for the material generator upgrade: block under the pedestal [+ fluid it uses] -> block it makes, with
// the energy / experience cost written underneath.
//
//   [below] [fluid]  ->  [result]
//   100 FE  11 XP
//
// JEI's recipe "type" for this page is the game's own recipe type wrapped as RecipeHolders (IRecipeHolderType):
// the recipes come straight from the synced RecipeMap (ClientSide/ClientRecipes).
public class MaterialGeneratorCategory extends MachineCategory<MaterialGeneratorRecipe>
{
    // Made when first used (JEI start-up, after the registries are filled), not when the class loads
    public static final Supplier<IRecipeHolderType<MaterialGeneratorRecipe>> TYPE =
            IRecipeHolderType.createDeferred(PedestalRecipes.MATERIAL_GENERATOR::get);

    public MaterialGeneratorCategory(IGuiHelper guiHelper)
    {
        super(TYPE.get(), "material_generator", ItemRegistry.PEDESTAL_UPGRADE_COBBLEGEN.get(), guiHelper);
    }

    // The slots: what JEI lets players click through ("uses of" crimson nylium, "recipes for" obsidian...)
    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<MaterialGeneratorRecipe> holder, IFocusGroup focuses)
    {
        MaterialGeneratorRecipe recipe = holder.value();
        hint(builder.addInputSlot(FIRST_INPUT, 1).setStandardSlotBackground().add(recipe.blockBelow()), "block_below");
        // Optional: the fluid the pedestal must hold
        recipe.cost().fluid().ifPresent(fluid -> addFluid(builder, SECOND_INPUT, fluid));
        hint(builder.addOutputSlot(RESULT, 1).setOutputSlotBackground().add(recipe.result()), "mined_with_tool");
    }

    // Everything that isn't a slot: the arrow and the cost text (the fluid's amount is in its slot's tooltip)
    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<MaterialGeneratorRecipe> holder, IFocusGroup focuses)
    {
        builder.addRecipeArrowWidget().setPosition(ARROW, 1);
        MachineCost cost = holder.value().cost();
        addAmounts(builder, HorizontalAlignment.LEFT, UNDER_SLOTS, WIDTH, 0, cost.energy(), cost.experience());
    }
}
