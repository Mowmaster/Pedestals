package com.mowmaster.ironpedestals.Recipes;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.ironpedestals.Items.Upgrades.UpgradeTier;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.RecipeMatcher;

import java.util.ArrayList;
import java.util.List;

// Crafting an upgrade: a shapeless recipe whose result comes out at the tier of the upgrade base (or the upgrade, for
// import <-> export) in the grid, so a gold upgrade base makes a gold upgrade. Written like a vanilla shapeless recipe
// (recipe/upgrades/):
//   {"type": "ironpedestals:upgrade_crafting", "ingredients": ["ironpedestals:upgrade_pedestal_base", "minecraft:bucket"],
//    "result": {"id": "ironpedestals:upgrade_pedestal_pump"}}
// A CustomRecipe because the result depends on what's in the grid; JEI shows one page per tier
// (IronPedestalsJeiPlugin#upgradeCraftingRecipes).
public class UpgradeCraftingRecipe extends CustomRecipe
{
    public static final MapCodec<UpgradeCraftingRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    Ingredient.CODEC.listOf(1, 9).fieldOf("ingredients").forGetter(UpgradeCraftingRecipe::ingredients),
                    ItemStackTemplate.CODEC.fieldOf("result").forGetter(UpgradeCraftingRecipe::result))
            .apply(instance, UpgradeCraftingRecipe::new));

    // ByteBufCodecs.list(): turns a codec for one ingredient into one for a list of them
    public static final StreamCodec<RegistryFriendlyByteBuf, UpgradeCraftingRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()), UpgradeCraftingRecipe::ingredients,
            ItemStackTemplate.STREAM_CODEC, UpgradeCraftingRecipe::result,
            UpgradeCraftingRecipe::new);

    private final List<Ingredient> ingredients;
    private final ItemStackTemplate result;

    public UpgradeCraftingRecipe(List<Ingredient> ingredients, ItemStackTemplate result)
    {
        this.ingredients = List.copyOf(ingredients);
        this.result = result;
    }

    public List<Ingredient> ingredients()
    {
        return ingredients;
    }

    public ItemStackTemplate result()
    {
        return result;
    }

    // Every ingredient matched by a different item, in any slot, and nothing else in the grid. NeoForge's
    // RecipeMatcher finds a way to give each item its own ingredient (what vanilla shapeless recipes use for
    // ingredients that check data, like a tag plus a component); null if there's none.
    @Override
    public boolean matches(CraftingInput input, Level level)
    {
        if (input.ingredientCount() != ingredients.size()) return false;
        List<ItemStack> items = new ArrayList<>(input.ingredientCount());
        for (ItemStack stack : input.items())
        {
            if (!stack.isEmpty()) items.add(stack);
        }
        return RecipeMatcher.findMatches(items, ingredients) != null;
    }

    // The result at the tier of the first upgrade base or upgrade in the grid (tier 0 if there's none)
    @Override
    public ItemStack assemble(CraftingInput input)
    {
        ItemStack made = result.create();
        for (ItemStack stack : input.items())
        {
            if (UpgradeTier.canHaveTier(stack)) return UpgradeTier.of(stack).applyTo(made).copyWithCount(made.getCount());
        }
        return made;
    }

    @Override
    public RecipeSerializer<UpgradeCraftingRecipe> getSerializer()
    {
        return PedestalRecipes.UPGRADE_CRAFTING_SERIALIZER.get();
    }
}
