package com.mowmaster.pedestals.Compat.jei;

import com.mowmaster.pedestals.Items.ItemRegistry;
import com.mowmaster.pedestals.Recipes.MachineReturn;
import com.mowmaster.pedestals.Recipes.PedestalRecipes;
import com.mowmaster.pedestals.Recipes.UnbottlerRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidStackTemplate;

import java.util.function.Supplier;

// JEI page for the unbottler upgrade: an item from the container below -> what was in it, and the empty item if it
// leaves one.
//
//   [water bucket]  ->  [water] [bucket]
//                                1000 mB
public class UnbottlerCategory extends MachineCategory<UnbottlerRecipe>
{
    public static final Supplier<IRecipeHolderType<UnbottlerRecipe>> TYPE = IRecipeHolderType.createDeferred(PedestalRecipes.UNBOTTLER::get);

    private static final int FLUID = RESULT - 25;    // next to the item (or in its place, if there's none)
    private static final int ARROW = 32;    // further left than on the other pages: there are two slots on the right here

    public UnbottlerCategory(IGuiHelper guiHelper)
    {
        super(TYPE.get(), "unbottler", ItemRegistry.PEDESTAL_UPGRADE_UNBOTTLER.get(), guiHelper);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<UnbottlerRecipe> holder, IFocusGroup focuses)
    {
        UnbottlerRecipe recipe = holder.value();
        hint(builder.addInputSlot(FIRST_INPUT, 1).setStandardSlotBackground().add(recipe.input()), "container_below");
        recipe.returned().fluid().ifPresent(fluid -> {
            FluidStack stack = fluid.create();
            hint(builder.addOutputSlot(recipe.result().isPresent() ? FLUID : RESULT, 1)
                    .setStandardSlotBackground()
                    .setFluidRenderer(stack.getAmount(), false, 16, 16)
                    .add(NeoForgeTypes.FLUID_STACK, stack), "into_pedestal");
        });
        recipe.result().ifPresent(result -> hint(builder.addOutputSlot(RESULT, 1).setOutputSlotBackground().add(result), "into_pedestal"));
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<UnbottlerRecipe> holder, IFocusGroup focuses)
    {
        builder.addRecipeArrowWidget().setPosition(ARROW, 1);
        MachineReturn gives = holder.value().returned();
        // Only energy or experience (an experience gem): the amount takes the empty slots' place
        boolean slots = gives.fluid().isPresent() || holder.value().result().isPresent();
        addAmounts(builder, HorizontalAlignment.RIGHT, slots ? UNDER_SLOTS : BESIDE_ARROW, slots ? WIDTH : WIDTH - ARROW - 26,
                gives.fluid().map(FluidStackTemplate::amount).orElse(0), gives.energy(), gives.experience());
    }
}
