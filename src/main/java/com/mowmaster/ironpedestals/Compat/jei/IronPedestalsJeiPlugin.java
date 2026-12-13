package com.mowmaster.ironpedestals.Compat.jei;

import com.mowmaster.ironpedestals.ClientSide.ClientRecipes;
import com.mowmaster.ironpedestals.IronPedestalReferences;
import com.mowmaster.ironpedestals.Items.ItemRegistry;
import com.mowmaster.ironpedestals.Items.Upgrades.UpgradeTier;
import com.mowmaster.ironpedestals.Recipes.PedestalRecipes;
import com.mowmaster.ironpedestals.Recipes.UpgradeSmithingRecipe;
import com.mowmaster.ironpedestals.Recipes.UpgradeTierRecipe;
import com.mowmaster.ironpedestals.Recipes.UpgradeCraftingRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.vanilla.IVanillaRecipeFactory;
import mezz.jei.api.recipe.vanilla.IJeiShapedRecipeBuilder;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;

// JEI integration. JEI is optional: it finds this class by its @JeiPlugin annotation when it is installed, and
// nothing else in the mod refers to the Compat/jei package, so without JEI these classes are never loaded (and the
// mezz.jei classes they use are never looked for).
//
// JEI calls the register... methods in this order on each world join (once the recipes have arrived):
//   registerCategories -> registerVanillaCategoryExtensions -> registerRecipes -> registerRecipeCatalysts
@JeiPlugin
public class IronPedestalsJeiPlugin implements IModPlugin
{
    private static final Identifier UID = Identifier.fromNamespaceAndPath(IronPedestalReferences.MODID, "jei_plugin");

    @Override
    public Identifier getPluginUid()
    {
        return UID;
    }

    // Upgrade tiers are grouped: JEI treats items with different data as the same entry unless a subtype is
    // registered (registerItemSubtypes), and none is, so each upgrade is one entry in the list whatever its tier
    // (the creative tab's seven tiers of every upgrade would fill pages). Its recipe pages show every tier: crafting
    // it from each tier of upgrade base, and each tier-up, with the tiered stacks drawn in the slots.

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration)
    {
        IGuiHelper guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new MaterialGeneratorCategory(guiHelper), new EntityFilterCategory(guiHelper),
                new DualHandedCategory(guiHelper));
    }

    // The smithing table page learns to show the Upgrade template recipes
    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration)
    {
        registration.getSmithingCategory().addExtension(UpgradeSmithingRecipe.class, new UpgradeSmithingExtension());
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration)
    {
        // List.copyOf: byType gives a view of the map; JEI wants a List
        registration.addRecipes(MaterialGeneratorCategory.TYPE.get(), List.copyOf(ClientRecipes.get().byType(PedestalRecipes.MATERIAL_GENERATOR.get())));
        registration.addRecipes(EntityFilterCategory.TYPE.get(), List.copyOf(ClientRecipes.get().byType(PedestalRecipes.ENTITY_FILTER.get())));
        registration.addRecipes(RecipeTypes.CRAFTING, upgradeTierRecipes(registration.getVanillaRecipeFactory()));
        registration.addRecipes(RecipeTypes.CRAFTING, upgradeCraftingRecipes(registration.getVanillaRecipeFactory()));
        // MowLib's Dual Handed recipes (the Linking Tool's): from the synced registry, not the RecipeMap
        registration.addRecipes(DualHandedCategory.TYPE, DualHandedCategory.recipes());
    }

    // Which item opens which page (clicking "show recipes" on the upgrade, and the icons on the page's side)
    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration)
    {
        registration.addCraftingStation(MaterialGeneratorCategory.TYPE.get(), ItemRegistry.PEDESTAL_UPGRADE_COBBLEGEN.get());
        registration.addCraftingStation(EntityFilterCategory.TYPE.get(), ItemRegistry.PEDESTAL_UPGRADE_ATTACKER.get(), ItemRegistry.PEDESTAL_UPGRADE_FAN.get());
    }

    // ---- Upgrade tier-up recipes ----

    // The tier-up recipe (Recipes/UpgradeTierRecipe) is one "special" crafting recipe per tier for every upgrade,
    // which JEI can't draw (it doesn't know the result until an upgrade is in the grid). So for each of those
    // recipes and each upgrade, this makes an ordinary 3x3 display recipe: 8 of the tier's material (read from the
    // synced recipe, so datapack changes show) around the upgrade one tier lower -> the upgrade at the recipe's tier.
    // These only exist in JEI; crafting still uses the real recipe. Their ids start with "/" like JEI's own
    // generated ones, so they can't clash with a datapack recipe id.
    private static List<RecipeHolder<CraftingRecipe>> upgradeTierRecipes(IVanillaRecipeFactory factory)
    {
        List<RecipeHolder<CraftingRecipe>> recipes = new ArrayList<>();
        for (RecipeHolder<CraftingRecipe> holder : ClientRecipes.get().byType(RecipeType.CRAFTING))
        {
            if (!(holder.value() instanceof UpgradeTierRecipe tierRecipe)) continue;
            int tier = tierRecipe.tier();
            for (DeferredItem<? extends Item> upgrade : ItemRegistry.UPGRADES)
            {
                ItemStack from = UpgradeTier.byTier(tier - 1).applyTo(new ItemStack(upgrade.get()));
                ItemStack to = UpgradeTier.byTier(tier).applyTo(new ItemStack(upgrade.get()));
                CraftingRecipe recipe = factory.createShapedRecipeBuilder(CraftingBookCategory.MISC, display(to))
                        .define('M', tierRecipe.material())
                        .define('U', Ingredient.of(upgrade.get()), display(from))
                        .pattern("MMM")
                        .pattern("MUM")
                        .pattern("MMM")
                        .build();
                Identifier id = Identifier.fromNamespaceAndPath(IronPedestalReferences.MODID, "/upgrade_tier/" + upgrade.getId().getPath() + "/" + tier);
                recipes.add(new RecipeHolder<>(ResourceKey.create(Registries.RECIPE, id), recipe));
            }
        }
        return recipes;
    }

    // ---- Upgrades crafted from a base ----

    // Recipes/UpgradeCraftingRecipe makes the upgrade at the base's tier, so JEI gets one display recipe per tier:
    // the base (or upgrade) at that tier plus the other ingredients -> the upgrade at that tier. Drawn as a shaped
    // recipe (JEI's factory only builds shaped ones): the ingredients in a row, three to a line.
    private static List<RecipeHolder<CraftingRecipe>> upgradeCraftingRecipes(IVanillaRecipeFactory factory)
    {
        List<RecipeHolder<CraftingRecipe>> recipes = new ArrayList<>();
        for (RecipeHolder<CraftingRecipe> holder : ClientRecipes.get().byType(RecipeType.CRAFTING))
        {
            if (!(holder.value() instanceof UpgradeCraftingRecipe crafting)) continue;
            List<Ingredient> ingredients = crafting.ingredients();
            for (int tier = 0; tier <= UpgradeTier.MAX; tier++)
            {
                UpgradeTier upgradeTier = UpgradeTier.byTier(tier);
                ItemStack result = upgradeTier.applyTo(crafting.result().create());
                IJeiShapedRecipeBuilder builder = factory.createShapedRecipeBuilder(CraftingBookCategory.MISC, display(result));
                StringBuilder row = new StringBuilder();
                for (int index = 0; index < ingredients.size(); index++)
                {
                    char key = (char) ('A' + index);
                    Ingredient ingredient = ingredients.get(index);
                    Item tiered = tieredItem(ingredient);
                    if (tiered != null) builder.define(key, ingredient, display(upgradeTier.applyTo(new ItemStack(tiered))));
                    else builder.define(key, ingredient);
                    row.append(key);
                    if (row.length() == 3 || index == ingredients.size() - 1)
                    {
                        builder.pattern(row.toString());
                        row.setLength(0);
                    }
                }
                Identifier id = Identifier.fromNamespaceAndPath(IronPedestalReferences.MODID,
                        "/upgrade_crafting/" + holder.id().identifier().getPath() + "/" + tier);
                recipes.add(new RecipeHolder<>(ResourceKey.create(Registries.RECIPE, id), builder.build()));
            }
        }
        return recipes;
    }

    // The upgrade base or upgrade this ingredient takes (the slot that carries the tier), or null
    private static @Nullable Item tieredItem(Ingredient ingredient)
    {
        for (DeferredItem<? extends Item> upgrade : ItemRegistry.UPGRADES)
        {
            if (ingredient.test(new ItemStack(upgrade.get()))) return upgrade.get();
        }
        return null;
    }

    // What a slot shows: this exact stack, data (the tier) included
    private static SlotDisplay display(ItemStack stack)
    {
        return new SlotDisplay.ItemStackSlotDisplay(ItemStackTemplate.fromNonEmptyStack(stack));
    }
}
