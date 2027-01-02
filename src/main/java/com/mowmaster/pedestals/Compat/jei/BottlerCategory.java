package com.mowmaster.pedestals.Compat.jei;

import com.mowmaster.pedestals.Items.ItemRegistry;
import com.mowmaster.pedestals.Recipes.BottlerRecipe;
import com.mowmaster.pedestals.Recipes.MachineCost;
import com.mowmaster.pedestals.Recipes.PedestalRecipes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.function.Supplier;

// JEI page for the bottler upgrade: an item from the container below + what it's filled with -> the filled item.
//
//   [bottle] [water]  ->  [water bottle]
//   250 mB
public class BottlerCategory extends MachineCategory<BottlerRecipe>
{
    // Made when first used (JEI start-up, after the registries are filled), not when the class loads
    public static final Supplier<IRecipeHolderType<BottlerRecipe>> TYPE = IRecipeHolderType.createDeferred(PedestalRecipes.BOTTLER::get);

    public BottlerCategory(IGuiHelper guiHelper)
    {
        super(TYPE.get(), "bottler", ItemRegistry.PEDESTAL_UPGRADE_BOTTLER.get(), guiHelper);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<BottlerRecipe> holder, IFocusGroup focuses)
    {
        BottlerRecipe recipe = holder.value();
        hint(builder.addInputSlot(FIRST_INPUT, 1).setStandardSlotBackground().add(recipe.input()), "container_below");
        recipe.cost().fluid().ifPresent(fluid -> addFluid(builder, SECOND_INPUT, fluid));
        hint(builder.addOutputSlot(RESULT, 1).setOutputSlotBackground().add(recipe.result()), "into_pedestal");
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<BottlerRecipe> holder, IFocusGroup focuses)
    {
        builder.addRecipeArrowWidget().setPosition(ARROW, 1);
        MachineCost cost = holder.value().cost();
        addAmounts(builder, HorizontalAlignment.LEFT, UNDER_SLOTS, WIDTH, cost.fluid().map(SizedFluidIngredient::amount).orElse(0), cost.energy(), cost.experience());
    }
}
