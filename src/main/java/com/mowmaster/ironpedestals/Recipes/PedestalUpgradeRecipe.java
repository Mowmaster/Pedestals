package com.mowmaster.ironpedestals.Recipes;

import com.mojang.serialization.MapCodec;
import com.mowmaster.ironpedestals.Items.PedestalUpgrades.PedestalUpgradeItem;
import com.mowmaster.ironpedestals.Items.PedestalUpgrades.TierSpan;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// Pedestal tier upgrades crafted together, in any order, into one Pedestal Upgrade that goes through all of them:
// copper + iron + gold takes a plain pedestal to gold; iron + gold + diamond + netherite a copper one to netherite.
// The tiers have to follow on from each other, each once. Combined ones can be joined on too.
// Nothing to set in the JSON: {"type": "ironpedestals:pedestal_upgrade"}
public class PedestalUpgradeRecipe extends CustomRecipe
{
    // unit: a codec for something with no data; it always gives this one recipe
    private static final PedestalUpgradeRecipe INSTANCE = new PedestalUpgradeRecipe();
    public static final MapCodec<PedestalUpgradeRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
    public static final StreamCodec<RegistryFriendlyByteBuf, PedestalUpgradeRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public boolean matches(CraftingInput input, Level level)
    {
        return result(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input)
    {
        TierSpan span = result(input);
        return span == null ? ItemStack.EMPTY : PedestalUpgradeItem.combined(span);
    }

    private static @Nullable TierSpan result(CraftingInput input)
    {
        List<TierSpan> spans = new ArrayList<>();
        for (ItemStack stack : input.items())
        {
            if (stack.isEmpty()) continue;
            TierSpan span = PedestalUpgradeItem.spanOf(stack);
            if (span == null) return null; // something else in the grid, or the plain one
            spans.add(span);
        }
        return TierSpan.join(spans);
    }

    @Override
    public RecipeSerializer<PedestalUpgradeRecipe> getSerializer()
    {
        return PedestalRecipes.PEDESTAL_UPGRADE_SERIALIZER.get();
    }
}
