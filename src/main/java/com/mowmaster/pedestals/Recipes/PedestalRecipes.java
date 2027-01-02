package com.mowmaster.pedestals.Recipes;

import com.mowmaster.pedestals.PedestalReferences;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

// The pedestals' own recipe types (same ids as 1.20, so "type": "pedestals:bottler" etc. in recipe JSON).
// A RecipeType is only a name; a RecipeSerializer (a record of a JSON codec and a network codec) reads the JSON.
public class PedestalRecipes
{
    public static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, PedestalReferences.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, PedestalReferences.MODID);

    public static final DeferredHolder<RecipeType<?>, RecipeType<BottlerRecipe>> BOTTLER = type("bottler");
    public static final DeferredHolder<RecipeType<?>, RecipeType<UnbottlerRecipe>> UNBOTTLER = type("unbottler");
    public static final DeferredHolder<RecipeType<?>, RecipeType<FluidConverterRecipe>> FLUID_CONVERTER = type("fluidconverter");
    public static final DeferredHolder<RecipeType<?>, RecipeType<MaterialGeneratorRecipe>> MATERIAL_GENERATOR = type("cobblegen");
    public static final DeferredHolder<RecipeType<?>, RecipeType<EntityFilterRecipe>> ENTITY_FILTER = type("entity_filter");
    public static final DeferredHolder<RecipeType<?>, RecipeType<AnvilOverlevelRecipe>> ANVIL_OVERLEVEL = type("anvil_overlevel");
    public static final DeferredHolder<RecipeType<?>, RecipeType<AnvilConflictRecipe>> ANVIL_CONFLICT = type("anvil_conflict");

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<BottlerRecipe>> BOTTLER_SERIALIZER =
            SERIALIZERS.register("bottler", () -> new RecipeSerializer<>(BottlerRecipe.MAP_CODEC, BottlerRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<UnbottlerRecipe>> UNBOTTLER_SERIALIZER =
            SERIALIZERS.register("unbottler", () -> new RecipeSerializer<>(UnbottlerRecipe.MAP_CODEC, UnbottlerRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<FluidConverterRecipe>> FLUID_CONVERTER_SERIALIZER =
            SERIALIZERS.register("fluidconverter", () -> new RecipeSerializer<>(FluidConverterRecipe.MAP_CODEC, FluidConverterRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<MaterialGeneratorRecipe>> MATERIAL_GENERATOR_SERIALIZER =
            SERIALIZERS.register("cobblegen", () -> new RecipeSerializer<>(MaterialGeneratorRecipe.MAP_CODEC, MaterialGeneratorRecipe.STREAM_CODEC));
    // Crafting an upgrade from an upgrade base: the result gets the base's tier
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<UpgradeCraftingRecipe>> UPGRADE_CRAFTING_SERIALIZER =
            SERIALIZERS.register("upgrade_crafting", () -> new RecipeSerializer<>(UpgradeCraftingRecipe.MAP_CODEC, UpgradeCraftingRecipe.STREAM_CODEC));
    // Vanilla recipe types (crafting, smithing) with Pedestals' own logic: an upgrade crafted up a tier, and the
    // Upgrade smithing template unlocking a special modifier
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<UpgradeTierRecipe>> UPGRADE_TIER_SERIALIZER =
            SERIALIZERS.register("upgrade_tier", () -> new RecipeSerializer<>(UpgradeTierRecipe.MAP_CODEC, UpgradeTierRecipe.STREAM_CODEC));
    // Pedestal tier upgrades joined into one Pedestal Upgrade
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<PedestalUpgradeRecipe>> PEDESTAL_UPGRADE_SERIALIZER =
            SERIALIZERS.register("pedestal_upgrade", () -> new RecipeSerializer<>(PedestalUpgradeRecipe.MAP_CODEC, PedestalUpgradeRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<UpgradeSmithingRecipe>> UPGRADE_SMITHING_SERIALIZER =
            SERIALIZERS.register("upgrade_smithing", () -> new RecipeSerializer<>(UpgradeSmithingRecipe.MAP_CODEC, UpgradeSmithingRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<EntityFilterRecipe>> ENTITY_FILTER_SERIALIZER =
            SERIALIZERS.register("entity_filter", () -> new RecipeSerializer<>(EntityFilterRecipe.MAP_CODEC, EntityFilterRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AnvilOverlevelRecipe>> ANVIL_OVERLEVEL_SERIALIZER =
            SERIALIZERS.register("anvil_overlevel", () -> new RecipeSerializer<>(AnvilOverlevelRecipe.MAP_CODEC, AnvilOverlevelRecipe.STREAM_CODEC));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AnvilConflictRecipe>> ANVIL_CONFLICT_SERIALIZER =
            SERIALIZERS.register("anvil_conflict", () -> new RecipeSerializer<>(AnvilConflictRecipe.MAP_CODEC, AnvilConflictRecipe.STREAM_CODEC));

    // RecipeType has no methods to implement, so "new RecipeType<>() {...}" makes one on the spot (an anonymous
    // class); toString gives it a readable name in logs
    private static <T extends Recipe<?>> DeferredHolder<RecipeType<?>, RecipeType<T>> type(String name)
    {
        return TYPES.register(name, id -> new RecipeType<T>()
        {
            @Override
            public String toString()
            {
                return id.toString();
            }
        });
    }

    // Every recipe of a type that fits the input, in the order of their ids. RecipeManager#getRecipeFor only gives the
    // first, and that can be one the pedestal can't pay for while another would work (a glass bottle, with water in the
    // pedestal but no experience), so the bottler and the fluid converter try them in turn.
    public static <I extends RecipeInput, T extends Recipe<I>> List<RecipeHolder<T>> matching(ServerLevel level, RecipeType<T> type, I input)
    {
        return level.recipeAccess().recipeMap().getRecipesFor(type, input, level).toList();
    }

    public static void register(IEventBus eventBus)
    {
        TYPES.register(eventBus);
        SERIALIZERS.register(eventBus);
    }
}
