package com.mowmaster.pedestals.Recipes;

import com.mowmaster.pedestals.PedestalReferences;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

// Since 1.21.2 the server keeps recipes to itself: a client only gets the recipe types some mod asks for here.
// OnDatapackSyncEvent fires when a player joins and after /reload; sendRecipes adds types to what goes out (it's a
// set, so asking for a type another mod - JEI - also asks for is fine). The client gets them in RecipesReceivedEvent
// (ClientSide/ClientRecipes keeps them for JEI).
//   - the machine upgrades' recipes (material generator, bottler, unbottler, fluid converter) and the entity filters:
//     only this mod uses them, so nobody else sends them.
//   - crafting and smithing: the upgrade tier-up recipes (crafting) and the upgrade template (smithing). JEI sends
//     these itself when it is on the server too; asking here as well means a client with JEI still sees them on a
//     server without it.
@EventBusSubscriber(modid = PedestalReferences.MODID)
public final class PedestalRecipeSync
{
    private PedestalRecipeSync() {}

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event)
    {
        event.sendRecipes(PedestalRecipes.MATERIAL_GENERATOR.get(), PedestalRecipes.BOTTLER.get(), PedestalRecipes.UNBOTTLER.get(),
                PedestalRecipes.FLUID_CONVERTER.get(), PedestalRecipes.ENTITY_FILTER.get(), RecipeType.CRAFTING, RecipeType.SMITHING);
    }
}
