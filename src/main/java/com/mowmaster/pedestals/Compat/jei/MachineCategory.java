package com.mowmaster.pedestals.Compat.jei;

import com.mowmaster.pedestals.PedestalReferences;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.ArrayList;
import java.util.List;

// What the machine upgrades' pages share (material generator, bottler, unbottler, fluid converter): what goes in on the
// left, an arrow, what comes out on the right, and under each side the amounts that aren't items:
//
//   [input] [fluid]  ->  [result]
//   1000 mB                  1 XP
//
// T is the page's recipe class. "T extends Recipe<?>" only lets it be a recipe (of any kind of input).
abstract class MachineCategory<T extends Recipe<?>> extends AbstractRecipeCategory<RecipeHolder<T>>
{
    protected static final int WIDTH = 116;
    protected static final int HEIGHT = 40;

    // The slots' x, and the y of the amounts: in the row under the slots, or in the slots' own row
    protected static final int FIRST_INPUT = 1;
    protected static final int SECOND_INPUT = 21;
    protected static final int ARROW = 48;
    protected static final int RESULT = WIDTH - 21;
    protected static final int UNDER_SLOTS = 22;
    protected static final int BESIDE_ARROW = 1;

    // name: the lang key of the page's title, without "pedestals.jei."
    protected MachineCategory(IRecipeHolderType<T> type, String name, ItemLike upgrade, IGuiHelper guiHelper)
    {
        super(type, text(name), guiHelper.createDrawableItemLike(upgrade), WIDTH, HEIGHT);
    }

    protected static MutableComponent text(String name, Object... values)
    {
        return Component.translatable(PedestalReferences.MODID + ".jei." + name, values);
    }

    // A grey line under the item's name when hovering a slot
    protected static void hint(IRecipeSlotBuilder slot, String name)
    {
        slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(text(name).withStyle(ChatFormatting.GRAY)));
    }

    // A slot with the fluid a recipe uses: every fluid the ingredient accepts in turn, each at the amount it takes.
    // Fluid tags (#c:water) list the flowing fluid too, which JEI can't draw: only the still ones are shown.
    protected static void addFluid(IRecipeLayoutBuilder builder, int x, SizedFluidIngredient fluid)
    {
        IRecipeSlotBuilder slot = builder.addInputSlot(x, 1)
                .setStandardSlotBackground()
                .setFluidRenderer(fluid.amount(), false, 16, 16);
        for (Holder<Fluid> holder : fluid.ingredient().fluids())
        {
            Fluid each = holder.value();
            if (each.isSource(each.defaultFluidState())) slot.add(each, fluid.amount());
        }
    }

    // "1000 mB   100 FE   11 XP" on one side (left: what the recipe uses, right: what it gives), without the ones that
    // are 0. One that doesn't fit next to the others goes on a second line.
    protected static void addAmounts(IRecipeExtrasBuilder builder, HorizontalAlignment side, int y, int width, int fluid, int energy, int experience)
    {
        List<String> parts = new ArrayList<>();
        if (fluid > 0) parts.add(text("fluid", fluid).getString());
        if (energy > 0) parts.add(text("energy", energy).getString());
        if (experience > 0) parts.add(text("experience", experience).getString());
        if (parts.isEmpty()) return;

        List<FormattedText> lines = new ArrayList<>();
        String line = parts.getFirst();
        for (String part : parts.subList(1, parts.size()))
        {
            String longer = line + "   " + part;
            if (Minecraft.getInstance().font.width(longer) <= width) line = longer;
            else
            {
                lines.add(Component.literal(line));
                line = part;
            }
        }
        lines.add(Component.literal(line));
        builder.addText(lines, width, 18)
                .setPosition(side == HorizontalAlignment.LEFT ? 0 : WIDTH - width, y)
                .setTextAlignment(side)
                .setTextAlignment(VerticalAlignment.CENTER)
                .setLineSpacing(0)
                .setColor(0xFF404040);
    }
}
