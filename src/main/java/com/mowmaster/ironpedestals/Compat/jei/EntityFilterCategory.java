package com.mowmaster.ironpedestals.Compat.jei;

import com.mowmaster.ironpedestals.IronPedestalReferences;
import com.mowmaster.ironpedestals.Items.ItemRegistry;
import com.mowmaster.ironpedestals.Recipes.EntityFilterRecipe;
import com.mowmaster.ironpedestals.Recipes.PedestalRecipes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

// JEI page for the attacker and fan upgrades' mob filters: the block under the pedestal, and which mobs it picks.
//
//   [block]  Block below the pedestal
//            Mobs: Monsters (babies only)
public class EntityFilterCategory extends AbstractRecipeCategory<RecipeHolder<EntityFilterRecipe>>
{
    public static final Supplier<IRecipeHolderType<EntityFilterRecipe>> TYPE =
            IRecipeHolderType.createDeferred(PedestalRecipes.ENTITY_FILTER::get);

    private static final int WIDTH = 150;
    private static final int HEIGHT = 30;
    private static final int TEXT_X = 24;

    public EntityFilterCategory(IGuiHelper guiHelper)
    {
        super(TYPE.get(), Component.translatable(IronPedestalReferences.MODID + ".jei.entity_filter"),
                guiHelper.createDrawableItemLike(ItemRegistry.PEDESTAL_UPGRADE_ATTACKER.get()), WIDTH, HEIGHT);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<EntityFilterRecipe> holder, IFocusGroup focuses)
    {
        builder.addInputSlot(1, (HEIGHT - 16) / 2)
                .setStandardSlotBackground()
                .add(holder.value().input());
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<EntityFilterRecipe> holder, IFocusGroup focuses)
    {
        List<FormattedText> lines = new ArrayList<>();
        lines.add(Component.translatable(IronPedestalReferences.MODID + ".jei.block_below"));
        lines.add(targetLine(holder.value()));
        builder.addText(lines, WIDTH - TEXT_X, HEIGHT)
                .setPosition(TEXT_X, 0)
                .setTextAlignment(HorizontalAlignment.LEFT)
                .setTextAlignment(VerticalAlignment.CENTER)
                .setColor(0xFF404040);
    }

    // "Mobs: Monsters", "Mob: Wolf", "Any mob", plus " (babies only)"
    private static Component targetLine(EntityFilterRecipe recipe)
    {
        String key = IronPedestalReferences.MODID + ".jei.entity_filter.";
        Component line;
        if (recipe.entity().isPresent())
        {
            // The entity's own name if that entity exists, else its id
            Component name = BuiltInRegistries.ENTITY_TYPE.getOptional(recipe.entity().get())
                    .map(EntityType::getDescription)
                    .orElse(Component.literal(recipe.entity().get().toString()));
            line = Component.translatable(key + "entity", name);
        }
        else if (recipe.category().isPresent())
        {
            // translatableWithFallback: shows the raw category name ("water_ambient") if the lang file has no entry
            String category = recipe.category().get().getSerializedName();
            line = Component.translatable(key + "category", Component.translatableWithFallback(key + "category." + category, category));
        }
        else
        {
            line = Component.translatable(key + "any");
        }
        if (recipe.baby()) line = Component.empty().append(line).append(Component.translatable(key + "baby").withStyle(ChatFormatting.DARK_GRAY));
        return line;
    }
}
