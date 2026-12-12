package com.mowmaster.ironpedestals.Compat.jei;

import com.mowmaster.ironpedestals.IronPedestalReferences;
import com.mowmaster.ironpedestals.Items.ItemRegistry;
import com.mowmaster.ironpedestals.Recipes.MachineCost;
import com.mowmaster.ironpedestals.Recipes.MaterialGeneratorRecipe;
import com.mowmaster.ironpedestals.Recipes.PedestalRecipes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluid;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

// JEI page for the material generator upgrade: block under the pedestal [+ fluid it uses] -> block it makes, with
// the energy / experience cost written underneath.
//
//   [below] [fluid]  ->  [result]
//   100 FE  11 XP
//
// JEI's recipe "type" for this page is the game's own recipe type wrapped as RecipeHolders (IRecipeHolderType):
// the recipes come straight from the synced RecipeMap (ClientSide/ClientRecipes).
public class MaterialGeneratorCategory extends AbstractRecipeCategory<RecipeHolder<MaterialGeneratorRecipe>>
{
    // Made when first used (JEI start-up, after the registries are filled), not when the class loads
    public static final Supplier<IRecipeHolderType<MaterialGeneratorRecipe>> TYPE =
            IRecipeHolderType.createDeferred(PedestalRecipes.MATERIAL_GENERATOR::get);

    private static final int WIDTH = 116;
    private static final int HEIGHT = 38;

    public MaterialGeneratorCategory(IGuiHelper guiHelper)
    {
        super(TYPE.get(), Component.translatable(IronPedestalReferences.MODID + ".jei.material_generator"),
                guiHelper.createDrawableItemLike(ItemRegistry.PEDESTAL_UPGRADE_COBBLEGEN.get()), WIDTH, HEIGHT);
    }

    // The slots: what JEI lets players click through ("uses of" crimson nylium, "recipes for" obsidian...)
    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<MaterialGeneratorRecipe> holder, IFocusGroup focuses)
    {
        MaterialGeneratorRecipe recipe = holder.value();
        builder.addInputSlot(1, 1)
                .setStandardSlotBackground()
                .add(recipe.blockBelow())
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable(IronPedestalReferences.MODID + ".jei.block_below").withStyle(ChatFormatting.GRAY)));

        // Optional: the fluid the pedestal must hold. Every fluid the ingredient accepts, at the cost's amount.
        recipe.cost().fluid().ifPresent(fluid -> {
            IRecipeSlotBuilder slot = builder.addInputSlot(21, 1)
                    .setStandardSlotBackground()
                    .setFluidRenderer(fluid.amount(), false, 16, 16);
            for (Holder<Fluid> each : fluid.ingredient().fluids()) slot.add(each.value(), fluid.amount());
        });

        builder.addOutputSlot(WIDTH - 21, 1)
                .setOutputSlotBackground()
                .add(recipe.result())
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable(IronPedestalReferences.MODID + ".jei.mined_with_tool").withStyle(ChatFormatting.GRAY)));
    }

    // Everything that isn't a slot: the arrow and the cost text
    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<MaterialGeneratorRecipe> holder, IFocusGroup focuses)
    {
        builder.addRecipeArrow().setPosition(48, 1);

        List<FormattedText> lines = costLines(holder.value().cost());
        if (!lines.isEmpty())
        {
            builder.addText(lines, WIDTH, HEIGHT - 20)
                    .setPosition(0, 20)
                    .setTextAlignment(HorizontalAlignment.LEFT)
                    .setTextAlignment(VerticalAlignment.CENTER)
                    .setColor(0xFF404040);
        }
    }

    // "100 FE   11 XP" (the fluid has its own slot)
    private static List<FormattedText> costLines(MachineCost cost)
    {
        List<String> parts = new ArrayList<>();
        if (cost.energy() > 0) parts.add(Component.translatable(IronPedestalReferences.MODID + ".jei.energy", cost.energy()).getString());
        if (cost.experience() > 0) parts.add(Component.translatable(IronPedestalReferences.MODID + ".jei.experience", cost.experience()).getString());
        return parts.isEmpty() ? List.of() : List.of(Component.literal(String.join("   ", parts)));
    }
}
