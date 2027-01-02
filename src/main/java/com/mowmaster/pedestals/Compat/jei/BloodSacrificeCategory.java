package com.mowmaster.pedestals.Compat.jei;

import com.mowmaster.pedestals.Blood.BloodSacrifice;
import com.mowmaster.pedestals.Blood.BloodSacrificesPayload;
import com.mowmaster.pedestals.Items.BloodSacrificeItem;
import com.mowmaster.pedestals.Items.ItemRegistry;
import com.mowmaster.pedestals.PedestalReferences;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.placement.HorizontalAlignment;
import mezz.jei.api.gui.placement.VerticalAlignment;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;

import java.util.ArrayList;
import java.util.List;

// JEI page for blood sacrifices, one per mob (sent by the server: BloodSacrificesPayload). The drops are numbered as the
// sacrifice pedestal's comparator signals them.
//
//   [egg]  Zombie                       [sacrifice]
//          Rarity x1
//          5 XP, drops +0.4
//   [drop] [drop] [drop] [drop]
//     1      2      3      4
public class BloodSacrificeCategory extends AbstractRecipeCategory<BloodSacrificeCategory.Page>
{
    // One page shows up to 8 drops; a mob with more gets another page for the next 8. first: this page's first drop (0 = the mob's first).
    public record Page(BloodSacrificesPayload.Entry mob, int first) {}

    public static final IRecipeType<Page> TYPE = IRecipeType.create(PedestalReferences.MODID, "blood_sacrifice", Page.class);

    private static final int PER_PAGE = 8;
    private static final int WIDTH = PER_PAGE * 19;
    private static final int HEIGHT = 62;
    private static final int TEXT_X = 22;
    private static final int OUTPUT_X = WIDTH - 21;
    private static final int DROPS_Y = 34;
    private static final String KEY = PedestalReferences.MODID + ".jei.blood_sacrifice";

    public BloodSacrificeCategory(IGuiHelper guiHelper)
    {
        super(TYPE, Component.translatable(KEY), guiHelper.createDrawableItemLike(ItemRegistry.BLOOD_SACRIFICE.get()), WIDTH, HEIGHT);
    }

    public static List<Page> pages()
    {
        List<Page> pages = new ArrayList<>();
        for (BloodSacrificesPayload.Entry mob : BloodSacrificesPayload.received().entries())
        {
            int first = 0;
            do
            {
                pages.add(new Page(mob, first));
                first += PER_PAGE;
            }
            while (first < mob.drops().size());
        }
        return pages;
    }

    // JEI can only bookmark recipes that have a name of their own
    @Override
    public Identifier getIdentifier(Page page)
    {
        Identifier mob = page.mob().mob();
        return Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "/blood_sacrifice/" + mob.getNamespace() + "/" + mob.getPath() + "/" + page.first());
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Page page, IFocusGroup focuses)
    {
        BloodSacrificesPayload.Entry mob = page.mob();
        // The mob as its spawn egg (not every mob has one). An Optional's flatMap: goes on only if there's something in it.
        BuiltInRegistries.ENTITY_TYPE.getOptional(mob.mob()).flatMap(SpawnEggItem::byId).ifPresent(egg -> builder.addInputSlot(1, 1)
                .setStandardSlotBackground()
                .add(new ItemStack(egg))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable(KEY + ".mob").withStyle(ChatFormatting.GRAY))));

        for (int index = 0; index < Math.min(PER_PAGE, mob.drops().size() - page.first()); index++)
        {
            int signal = page.first() + index + 1;
            builder.addInputSlot(1 + index * 19, DROPS_Y)
                    .setStandardSlotBackground()
                    .add(mob.drops().get(page.first() + index))
                    .addRichTooltipCallback((view, tooltip) -> {
                        if (signal <= 15) tooltip.add(Component.translatable(KEY + ".signal", signal).withStyle(ChatFormatting.RED));
                        tooltip.add(Component.translatable(KEY + ".one_of").withStyle(ChatFormatting.GRAY));
                    });
        }

        // An ordinary one and a powered-up one (if there are any that aren't), taking turns
        BloodSacrificesPayload all = BloodSacrificesPayload.received();
        var output = builder.addOutputSlot(OUTPUT_X, 5).setOutputSlotBackground();
        if (!mob.drops().isEmpty()) output.add(sacrifice(mob, all.energy(), false));
        output.add(sacrifice(mob, all.killedEnergy(), true));
    }

    private static ItemStack sacrifice(BloodSacrificesPayload.Entry mob, int energy, boolean killed)
    {
        return BloodSacrificeItem.create(new BloodSacrifice(mob.mob(), energy, killed, mob.rarity(), mob.dropBonus(), 0, 0));
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, Page page, IFocusGroup focuses)
    {
        BloodSacrificesPayload.Entry mob = page.mob();
        String points = mob.leastExperience() == mob.mostExperience() ? String.valueOf(mob.mostExperience()) : mob.leastExperience() + "-" + mob.mostExperience();
        Component cost = Component.translatable(KEY + ".experience", points);
        if (mob.dropBonus() > 0) cost = Component.empty().append(cost).append(", ").append(Component.translatable(KEY + ".drops", BloodSacrificeItem.number(mob.dropBonus())));
        List<FormattedText> lines = List.of(
                BuiltInRegistries.ENTITY_TYPE.getOptional(mob.mob()).map(EntityType::getDescription).orElseGet(() -> Component.literal(mob.mob().toString())),
                Component.translatable(KEY + ".rarity", BloodSacrificeItem.number(mob.rarity())),
                cost);
        builder.addText(lines, OUTPUT_X - TEXT_X - 4, 32)
                .setPosition(TEXT_X, 0)
                .setTextAlignment(HorizontalAlignment.LEFT)
                .setTextAlignment(VerticalAlignment.TOP)
                .setColor(0xFF404040);

        if (mob.drops().isEmpty())
        {
            builder.addText(Component.translatable(KEY + ".no_drops"), WIDTH, 18)
                    .setPosition(0, DROPS_Y)
                    .setTextAlignment(HorizontalAlignment.LEFT)
                    .setTextAlignment(VerticalAlignment.CENTER)
                    .setColor(0xFF8B1A1A);
        }
        // The signal under each drop
        for (int index = 0; index < Math.min(PER_PAGE, mob.drops().size() - page.first()); index++)
        {
            builder.addText(Component.literal(String.valueOf(page.first() + index + 1)), 18, 9)
                    .setPosition(index * 19, DROPS_Y + 19)
                    .setTextAlignment(HorizontalAlignment.CENTER)
                    .setTextAlignment(VerticalAlignment.TOP)
                    .setColor(0xFF8B1A1A);
        }
    }
}
