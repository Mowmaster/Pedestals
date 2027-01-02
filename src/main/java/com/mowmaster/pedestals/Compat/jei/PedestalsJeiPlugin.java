package com.mowmaster.pedestals.Compat.jei;

import com.mowmaster.pedestals.ClientSide.ClientRecipes;
import com.mowmaster.pedestals.PedestalReferences;
import com.mowmaster.pedestals.Items.ItemRegistry;
import com.mowmaster.pedestals.Items.PedestalDataComponents;
import com.mowmaster.pedestals.Items.PedestalUpgrades.PedestalUpgradeItem;
import com.mowmaster.pedestals.Items.PedestalUpgrades.TierSpan;
import com.mowmaster.pedestals.Items.Upgrades.UpgradeTier;
import com.mowmaster.pedestals.Recipes.PedestalRecipes;
import com.mowmaster.pedestals.Recipes.UpgradeSmithingRecipe;
import com.mowmaster.pedestals.Recipes.UpgradeCraftingRecipe;
import com.mowmaster.pedestals.Pedestals;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.vanilla.IVanillaRecipeFactory;
import mezz.jei.api.recipe.vanilla.IJeiShapedRecipeBuilder;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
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
//   registerItemSubtypes -> registerCategories -> registerVanillaCategoryExtensions -> registerRecipes -> registerRecipeCatalysts
@JeiPlugin
public class PedestalsJeiPlugin implements IModPlugin
{
    private static final Identifier UID = Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "jei_plugin");

    @Override
    public Identifier getPluginUid()
    {
        return UID;
    }

    // Each tier of an upgrade is its own entry in the list: JEI treats items with different data as the same entry
    // unless a subtype says which data counts, so the upgrade_tier component is registered as one
    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration)
    {
        for (DeferredItem<? extends Item> upgrade : ItemRegistry.UPGRADES)
            registration.registerFromDataComponentTypes(upgrade.get(), PedestalDataComponents.UPGRADE_TIER.get());
        // A combined Pedestal Upgrade per run of tiers
        registration.registerFromDataComponentTypes(ItemRegistry.PEDESTAL_UPGRADE.get(), PedestalDataComponents.TIER_SPAN.get());
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration)
    {
        IGuiHelper guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new MaterialGeneratorCategory(guiHelper), new BottlerCategory(guiHelper),
                new UnbottlerCategory(guiHelper), new FluidConverterCategory(guiHelper), new EntityFilterCategory(guiHelper),
                new BloodSacrificeCategory(guiHelper), new DualHandedCategory(guiHelper), new UpgradeTierCategory(guiHelper));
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
        registration.addRecipes(BottlerCategory.TYPE.get(), List.copyOf(ClientRecipes.get().byType(PedestalRecipes.BOTTLER.get())));
        registration.addRecipes(UnbottlerCategory.TYPE.get(), List.copyOf(ClientRecipes.get().byType(PedestalRecipes.UNBOTTLER.get())));
        registration.addRecipes(FluidConverterCategory.TYPE.get(), List.copyOf(ClientRecipes.get().byType(PedestalRecipes.FLUID_CONVERTER.get())));
        registration.addRecipes(EntityFilterCategory.TYPE.get(), List.copyOf(ClientRecipes.get().byType(PedestalRecipes.ENTITY_FILTER.get())));
        // What each mob's blood sacrifices ask for: worked out by the server, which sends it before the recipes
        registration.addRecipes(BloodSacrificeCategory.TYPE, BloodSacrificeCategory.pages());
        // Tier-ups on their own page (UpgradeTierCategory), so an upgrade's crafting page only shows how it's made
        registration.addRecipes(UpgradeTierCategory.TYPE, UpgradeTierCategory.recipes());
        registration.addRecipes(RecipeTypes.CRAFTING, upgradeCraftingRecipes(registration.getVanillaRecipeFactory()));
        registration.addRecipes(RecipeTypes.CRAFTING, pedestalUpgradeRecipes(registration.getVanillaRecipeFactory()));
        // MowLib's Dual Handed recipes (the Linking Tool's): from the synced registry, not the RecipeMap
        registration.addRecipes(DualHandedCategory.TYPE, DualHandedCategory.recipes());
    }

    // Which item opens which page (clicking "show recipes" on the upgrade, and the icons on the page's side)
    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration)
    {
        // Every tier: with the tier registered as a subtype, the plain item would only be the tier 0 upgrade
        registration.addCraftingStation(MaterialGeneratorCategory.TYPE.get(), allTiers(ItemRegistry.PEDESTAL_UPGRADE_COBBLEGEN.get()));
        registration.addCraftingStation(BottlerCategory.TYPE.get(), allTiers(ItemRegistry.PEDESTAL_UPGRADE_BOTTLER.get()));
        registration.addCraftingStation(UnbottlerCategory.TYPE.get(), allTiers(ItemRegistry.PEDESTAL_UPGRADE_UNBOTTLER.get()));
        registration.addCraftingStation(FluidConverterCategory.TYPE.get(), allTiers(ItemRegistry.PEDESTAL_UPGRADE_FLUIDCONVERTER.get()));
        registration.addCraftingStation(EntityFilterCategory.TYPE.get(), allTiers(ItemRegistry.PEDESTAL_UPGRADE_ATTACKER.get(), ItemRegistry.PEDESTAL_UPGRADE_FAN.get()));
        registration.addCraftingStation(EntityFilterCategory.TYPE.get(), bloodMode(allTiers(ItemRegistry.PEDESTAL_UPGRADE_SACRIFICE.get())));
        registration.addCraftingStation(BloodSacrificeCategory.TYPE, bloodMode(allTiers(ItemRegistry.PEDESTAL_UPGRADE_SACRIFICE.get())));
        registration.addCraftingStation(BloodSacrificeCategory.TYPE, allTiers(ItemRegistry.PEDESTAL_UPGRADE_BLOODREACTOR.get()));
        registration.addCraftingStation(UpgradeTierCategory.TYPE, Items.CRAFTING_TABLE);
    }

    // The "+" button that moves a recipe's items into the open table. JEI does this for its own crafting page only, so
    // the Upgrade Tiers page gets the same two (same slot numbers as JEI's): the crafting table (grid slots 1-9, the
    // player's inventory from 10) and the crafter block (grid 0-8, inventory from 9).
    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration)
    {
        registration.addRecipeTransferHandler(CraftingMenu.class, MenuType.CRAFTING, UpgradeTierCategory.TYPE, 1, 9, 10, 36);
        registration.addRecipeTransferHandler(CrafterMenu.class, MenuType.CRAFTER_3x3, UpgradeTierCategory.TYPE, 0, 9, 9, 36);
    }

    // Each item at every upgrade tier (0 to UpgradeTier.MAX). Item... is a varargs parameter: any number of items,
    // seen inside the method as an array; toArray(ItemStack[]::new) makes the array addCraftingStation's
    // ItemStack... takes.
    private static ItemStack[] allTiers(Item... items)
    {
        List<ItemStack> stacks = new ArrayList<>();
        for (Item item : items)
        {
            for (int tier = 0; tier <= UpgradeTier.MAX; tier++) stacks.add(UpgradeTier.byTier(tier).applyTo(new ItemStack(item)));
        }
        return stacks.toArray(ItemStack[]::new);
    }

    // Sacrifice upgrades switched to blood (their icon shows the mode; for JEI it's the same item, only the tier counts)
    private static ItemStack[] bloodMode(ItemStack... upgrades)
    {
        for (ItemStack upgrade : upgrades) upgrade.set(PedestalDataComponents.SACRIFICE_MOB.get(), Unit.INSTANCE);
        return upgrades;
    }

    // ---- Upgrades crafted from a base ----

    // Recipes/UpgradeCraftingRecipe makes the upgrade at the base's tier, so JEI gets one display recipe per tier:
    // the base (or upgrade) at that tier plus the other ingredients -> the upgrade at that tier. Drawn as a shaped
    // recipe (JEI's factory only builds shaped ones): the ingredients in a row, three to a line. JEI wants every line
    // of a pattern the same width, so a short last line is padded with spaces (empty slots): 4 ingredients are
    // "ABC" + "D  ". A recipe JEI still refuses is skipped and logged, so it can't hide all the others.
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
                Identifier id = Identifier.fromNamespaceAndPath(PedestalReferences.MODID,
                        "/upgrade_crafting/" + holder.id().identifier().getPath() + "/" + tier);
                try
                {
                    IJeiShapedRecipeBuilder builder = factory.createShapedRecipeBuilder(CraftingBookCategory.MISC, display(result));
                    int width = Math.min(3, ingredients.size());
                    StringBuilder row = new StringBuilder();
                    for (int index = 0; index < ingredients.size(); index++)
                    {
                        char key = (char) ('A' + index);
                        Ingredient ingredient = ingredients.get(index);
                        Item tiered = tieredItem(ingredient);
                        if (tiered != null) builder.define(key, ingredient, display(upgradeTier.applyTo(new ItemStack(tiered))));
                        else builder.define(key, ingredient);
                        row.append(key);
                        if (row.length() == width || index == ingredients.size() - 1)
                        {
                            // " ".repeat(n): n spaces (String.repeat, Java 11)
                            builder.pattern(row + " ".repeat(width - row.length()));
                            row.setLength(0);
                        }
                    }
                    recipes.add(new RecipeHolder<>(ResourceKey.create(Registries.RECIPE, id), builder.build()));
                }
                catch (RuntimeException e)
                {
                    Pedestals.LOGGER.warn("JEI: couldn't show upgrade crafting recipe {}", id, e);
                }
            }
        }
        return recipes;
    }

    // ---- Combined Pedestal Upgrades ----

    // Recipes/PedestalUpgradeRecipe joins any run of tier upgrades: one display per run (copper + iron, copper + iron +
    // gold, iron + gold...), its single upgrades in a row, three to a line
    private static List<RecipeHolder<CraftingRecipe>> pedestalUpgradeRecipes(IVanillaRecipeFactory factory)
    {
        List<RecipeHolder<CraftingRecipe>> recipes = new ArrayList<>();
        for (int from = 0; from < TierSpan.MAX; from++)
        {
            for (int to = from + 2; to <= TierSpan.MAX; to++)
            {
                IJeiShapedRecipeBuilder builder = factory.createShapedRecipeBuilder(CraftingBookCategory.MISC, display(PedestalUpgradeItem.combined(new TierSpan(from, to))));
                StringBuilder keys = new StringBuilder();
                for (int tier = from + 1; tier <= to; tier++)
                {
                    char key = (char) ('A' + keys.length());
                    builder.define(key, Ingredient.of(ItemRegistry.PEDESTAL_TIER_UPGRADES.get(tier).get()));
                    keys.append(key);
                }
                int width = Math.min(3, keys.length());
                while (keys.length() % width != 0) keys.append(' '); // every line as wide (JEI insists)
                for (int start = 0; start < keys.length(); start += width) builder.pattern(keys.substring(start, start + width));
                Identifier id = Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "/pedestal_upgrade/" + from + "_" + to);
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
