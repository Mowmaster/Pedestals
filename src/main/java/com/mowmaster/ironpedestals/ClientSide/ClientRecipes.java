package com.mowmaster.ironpedestals.ClientSide;

import com.mowmaster.ironpedestals.IronPedestalReferences;
import net.minecraft.world.item.crafting.RecipeMap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

// The recipes the server sent this client (the types Recipes/PedestalRecipeSync asks for, plus any other mod's).
// The client has no recipe manager of its own, so this is the only place to read them; JEI's plugin does.
// RecipesReceivedEvent hands over one RecipeMap holding every synced type. JEI reads its copy at the lowest event
// priority, so this (normal priority) listener has always stored the map by the time JEI asks our plugin for recipes.
@EventBusSubscriber(modid = IronPedestalReferences.MODID, value = Dist.CLIENT)
public final class ClientRecipes
{
    private static RecipeMap recipes = RecipeMap.EMPTY;

    private ClientRecipes() {}

    public static RecipeMap get()
    {
        return recipes;
    }

    @SubscribeEvent
    public static void onRecipesReceived(RecipesReceivedEvent event)
    {
        recipes = event.getRecipeMap();
    }

    // Leaving a world/server: forget its recipes
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event)
    {
        recipes = RecipeMap.EMPTY;
    }
}
