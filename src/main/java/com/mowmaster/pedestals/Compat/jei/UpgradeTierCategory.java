package com.mowmaster.pedestals.Compat.jei;

import com.mowmaster.pedestals.ClientSide.ClientRecipes;
import com.mowmaster.pedestals.PedestalReferences;
import com.mowmaster.pedestals.Items.ItemRegistry;
import com.mowmaster.pedestals.Items.Upgrades.UpgradeTier;
import com.mowmaster.pedestals.Recipes.UpgradeTierRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.List;

// JEI page "Upgrade Tiers": the tier-up crafting recipes (Recipes/UpgradeTierRecipe), on a page of their own so an
// upgrade's ordinary crafting page isn't buried under six tier-ups. They're still made in a crafting table (it's
// the page's catalyst), drawn like one:
//
//   [M][M][M]
//   [M][U][M]  ->  [U one tier up]
//   [M][M][M]
//
// UpgradeTierRecipe is one "special" recipe per tier for every upgrade, so JEI can't draw it itself; this page shows
// one TierUp per upgrade (and the upgrade base) per tier, made from the synced recipes, so datapack changes show.
// Bookmarks work through getIdentifier, and the "+" (move items) button through PedestalsJeiPlugin's transfer handlers.
public class UpgradeTierCategory extends AbstractRecipeCategory<UpgradeTierCategory.TierUp>
{
    // One tier-up: the tier's material, the upgrade going in (a tier lower), what comes out
    // (A record nested in the class: UpgradeTierCategory.TierUp from outside.)
    // id: this page's own name for it. JEI can only bookmark recipes that have one (getIdentifier below); it starts with
    // "/" as JEI asks for displays made by a plugin.
    public record TierUp(Identifier id, Ingredient material, ItemStack from, ItemStack to) {}

    public static final IRecipeType<TierUp> TYPE = IRecipeType.create(PedestalReferences.MODID, "upgrade_tier", TierUp.class);

    private static final int WIDTH = 116;
    private static final int HEIGHT = 54;
    private static final int RESULT_X = 94;
    private static final int RESULT_Y = 18;

    public UpgradeTierCategory(IGuiHelper guiHelper)
    {
        super(TYPE, Component.translatable(PedestalReferences.MODID + ".jei.upgrade_tier.title"),
                guiHelper.createDrawableItemStack(UpgradeTier.byTier(3).applyTo(new ItemStack(ItemRegistry.PEDESTAL_UPGRADE_BASE.get()))),
                WIDTH, HEIGHT);
    }

    // For every UpgradeTierRecipe the server sent, one TierUp per upgrade
    public static List<TierUp> recipes()
    {
        List<TierUp> tierUps = new ArrayList<>();
        for (RecipeHolder<CraftingRecipe> holder : ClientRecipes.get().byType(RecipeType.CRAFTING))
        {
            if (!(holder.value() instanceof UpgradeTierRecipe tierRecipe)) continue;
            int tier = tierRecipe.tier();
            for (DeferredItem<? extends Item> upgrade : ItemRegistry.UPGRADES)
            {
                Identifier id = Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "/upgrade_tier/" + upgrade.getId().getPath() + "/" + tier);
                tierUps.add(new TierUp(id, tierRecipe.material(),
                        UpgradeTier.byTier(tier - 1).applyTo(new ItemStack(upgrade.get())),
                        UpgradeTier.byTier(tier).applyTo(new ItemStack(upgrade.get()))));
            }
        }
        return tierUps;
    }

    // What a bookmark saves, and finds the recipe by again
    @Override
    public Identifier getIdentifier(TierUp recipe)
    {
        return recipe.id();
    }

    // The 3x3 grid (slot 4, the middle, is the upgrade), then the result
    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, TierUp recipe, IFocusGroup focuses)
    {
        for (int slot = 0; slot < 9; slot++)
        {
            int x = (slot % 3) * 18;
            int y = (slot / 3) * 18;
            if (slot == 4) builder.addInputSlot(x, y).setStandardSlotBackground().add(recipe.from());
            else builder.addInputSlot(x, y).setStandardSlotBackground().add(recipe.material());
        }
        builder.addOutputSlot(RESULT_X, RESULT_Y).setOutputSlotBackground().add(recipe.to());
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, TierUp recipe, IFocusGroup focuses)
    {
        builder.addRecipeArrowWidget().setPosition(61, RESULT_Y);
    }
}
