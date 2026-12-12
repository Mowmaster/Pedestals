package com.mowmaster.ironpedestals.Compat.jei;

import com.mowmaster.ironpedestals.IronPedestalReferences;
import com.mowmaster.ironpedestals.Items.ItemRegistry;
import com.mowmaster.mowlib.recipes.DualHandedRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

// JEI page for MowLib's Dual Handed recipes (the Linking Tool: a gem in the offhand, a stick in the main hand,
// right-click a bookshelf; MowLib's Work Card Tool and Filter Tool too). MowLib has no JEI support of its own yet.
//
//   Offhand   Main hand   Right-click
//   [gem]   + [stick]     [bookshelf]  ->  [result]
//   used up   used up     used up
//
// These aren't vanilla recipes (no RecipeHolder): they're a MowLib datapack registry, so the page's type is made
// from the record class itself (IRecipeType.create) and the recipes are read from the client's synced registries.
public class DualHandedCategory extends AbstractRecipeCategory<DualHandedRecipe>
{
    public static final IRecipeType<DualHandedRecipe> TYPE =
            IRecipeType.create(IronPedestalReferences.MODID, "dual_handed", DualHandedRecipe.class);

    private static final int WIDTH = 150;
    private static final int HEIGHT = 46;
    private static final int SLOT_Y = 15;
    private static final int OFFHAND_X = 9;
    private static final int MAINHAND_X = 45;
    private static final int BLOCK_X = 81;
    private static final int RESULT_X = 129;
    private static final String KEY = IronPedestalReferences.MODID + ".jei.dual_handed.";

    public DualHandedCategory(IGuiHelper guiHelper)
    {
        super(TYPE, Component.translatable(KEY + "title"),
                guiHelper.createDrawableItemLike(ItemRegistry.TOOL_LINKINGTOOL.get()), WIDTH, HEIGHT);
    }

    // Every Dual Handed recipe the server sent (MowLib registers them as a world registry synced to clients).
    // The connection's registries hold the synced ones; there's no level yet while JEI loads, so not level().
    // lookup gives an Optional (empty if the registry isn't there); listElements streams its entries.
    public static List<DualHandedRecipe> recipes()
    {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return List.of();
        return connection.registryAccess().lookup(DualHandedRecipe.KEY)
                .map(registry -> registry.listElements().map(holder -> holder.value()).toList())
                .orElse(List.of());
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, DualHandedRecipe recipe, IFocusGroup focuses)
    {
        builder.addInputSlot(OFFHAND_X, SLOT_Y).setStandardSlotBackground().add(recipe.offhand());
        builder.addInputSlot(MAINHAND_X, SLOT_Y).setStandardSlotBackground().add(recipe.mainhand());
        // The block as items (blocks without an item, like air, are left out)
        List<ItemStack> blocks = recipe.block().stream()
                .map(holder -> holder.value().asItem())
                .filter(item -> item != Items.AIR)
                .map(Item::getDefaultInstance)
                .toList();
        builder.addInputSlot(BLOCK_X, SLOT_Y).setStandardSlotBackground().addItemStacks(blocks);
        builder.addOutputSlot(RESULT_X, SLOT_Y).setOutputSlotBackground().add(recipe.result());
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, DualHandedRecipe recipe, IFocusGroup focuses)
    {
        builder.addRecipePlusSignWidget().setPosition(OFFHAND_X + 19, SLOT_Y + 3);
        builder.addRecipeArrowWidget().setPosition(BLOCK_X + 22, SLOT_Y);
        label(builder, Component.translatable(KEY + "offhand"), OFFHAND_X, 0);
        label(builder, Component.translatable(KEY + "mainhand"), MAINHAND_X, 0);
        label(builder, Component.translatable(KEY + "right_click"), BLOCK_X, 0);
        used(builder, recipe.consumeOffhand(), OFFHAND_X);
        used(builder, recipe.consumeMainhand(), MAINHAND_X);
        used(builder, recipe.consumeBlock(), BLOCK_X);
    }

    // A small line centred over (or under) an 18-wide slot
    private static void label(IRecipeExtrasBuilder builder, Component text, int slotX, int y)
    {
        builder.addText(text, 36, 10)
                .setPosition(slotX - 9, y)
                .setTextAlignment(HorizontalAlignment.CENTER)
                .setTextAlignment(VerticalAlignment.TOP)
                .setColor(0xFF404040);
    }

    // "used up" / "kept" under a slot
    private static void used(IRecipeExtrasBuilder builder, boolean consumed, int slotX)
    {
        Component text = Component.translatable(KEY + (consumed ? "used_up" : "kept")).withStyle(ChatFormatting.ITALIC);
        builder.addText(text, 36, 10)
                .setPosition(slotX - 9, SLOT_Y + 21)
                .setTextAlignment(HorizontalAlignment.CENTER)
                .setTextAlignment(VerticalAlignment.TOP)
                .setColor(0xFF707070);
    }
}
