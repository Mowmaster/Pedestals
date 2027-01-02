package com.mowmaster.pedestals.Compat.jei;

import com.mowmaster.pedestals.Items.ItemRegistry;
import com.mowmaster.pedestals.Recipes.FluidConverterRecipe;
import com.mowmaster.pedestals.Recipes.PedestalRecipes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.function.Supplier;

// JEI page for the fluid converter upgrade: fluid -> an item and/or energy and experience.
//
//   [lava]   ->   [charcoal]
//   1000 mB             1 XP
public class FluidConverterCategory extends MachineCategory<FluidConverterRecipe>
{
    public static final Supplier<IRecipeHolderType<FluidConverterRecipe>> TYPE = IRecipeHolderType.createDeferred(PedestalRecipes.FLUID_CONVERTER::get);

    private static final int USES_WIDTH = 50;   // room for the amount on the left; the rest is for what it gives

    public FluidConverterCategory(IGuiHelper guiHelper)
    {
        super(TYPE.get(), "fluid_converter", ItemRegistry.PEDESTAL_UPGRADE_FLUIDCONVERTER.get(), guiHelper);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<FluidConverterRecipe> holder, IFocusGroup focuses)
    {
        FluidConverterRecipe recipe = holder.value();
        addFluid(builder, FIRST_INPUT, recipe.fluid());
        recipe.result().ifPresent(result -> hint(builder.addOutputSlot(RESULT, 1).setOutputSlotBackground().add(result), "into_pedestal"));
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<FluidConverterRecipe> holder, IFocusGroup focuses)
    {
        FluidConverterRecipe recipe = holder.value();
        builder.addRecipeArrowWidget().setPosition(ARROW, 1);
        addAmounts(builder, HorizontalAlignment.LEFT, UNDER_SLOTS, USES_WIDTH, recipe.fluid().amount(), 0, 0);
        // No item (another mod's experience fluid): the amount takes the empty slot's place
        boolean item = recipe.result().isPresent();
        addAmounts(builder, HorizontalAlignment.RIGHT, item ? UNDER_SLOTS : BESIDE_ARROW, item ? WIDTH - USES_WIDTH : WIDTH - ARROW - 26, 0, recipe.energy(), recipe.experience());
    }
}
