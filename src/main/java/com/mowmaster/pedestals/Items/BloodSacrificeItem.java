package com.mowmaster.pedestals.Items;

import com.mowmaster.pedestals.Blood.BloodSacrifice;
import com.mowmaster.pedestals.PedestalReferences;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.Consumer;

// A blood sacrifice: made by the sacrifice upgrade in blood mode, burned by the blood sacrifice reactor. What it's worth
// is in its pedestals:blood_sacrifice component (BloodSacrifice).
public class BloodSacrificeItem extends Item
{
    private static final String TOOLTIP = PedestalReferences.MODID + ".blood_sacrifice.";

    public BloodSacrificeItem(Properties properties)
    {
        super(properties.stacksTo(1));
    }

    public static ItemStack create(BloodSacrifice sacrifice)
    {
        ItemStack stack = new ItemStack(ItemRegistry.BLOOD_SACRIFICE.get());
        stack.set(PedestalDataComponents.BLOOD_SACRIFICE.get(), sacrifice);
        // Powered up: the enchanted shine, without an enchantment
        if (sacrifice.killed()) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return stack;
    }

    // What the stack holds, or null if it isn't a blood sacrifice (or an empty one, from /give)
    public static @Nullable BloodSacrifice get(ItemStack stack)
    {
        return stack.getItem() instanceof BloodSacrificeItem ? stack.get(PedestalDataComponents.BLOOD_SACRIFICE.get()) : null;
    }

    // "Zombie", "Worth 1000 FE", "Multiplier: x3.4", then what the multiplier is made of
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, tooltip, flag);
        BloodSacrifice sacrifice = get(stack);
        if (sacrifice == null) return;
        tooltip.accept(sacrifice.mobName().copy().withStyle(ChatFormatting.DARK_RED));
        if (sacrifice.killed()) tooltip.accept(Component.translatable(TOOLTIP + "killed").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.accept(Component.translatable(TOOLTIP + "energy", sacrifice.energy()).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(TOOLTIP + "multiplier", number(sacrifice.multiplier())).withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable(TOOLTIP + "rarity", number(sacrifice.rarity())).withStyle(ChatFormatting.DARK_GRAY));
        if (sacrifice.drops() > 0) tooltip.accept(Component.translatable(TOOLTIP + "drops", number(sacrifice.drops())).withStyle(ChatFormatting.DARK_GRAY));
        if (sacrifice.offering() > 0) tooltip.accept(Component.translatable(TOOLTIP + "offering", number(sacrifice.offering())).withStyle(ChatFormatting.DARK_GRAY));
        if (sacrifice.level() > 0) tooltip.accept(Component.translatable(TOOLTIP + "level", number(sacrifice.level())).withStyle(ChatFormatting.DARK_GRAY));
    }

    // Two decimals at most, without trailing zeros: 1, 1.5, 2.75
    public static String number(float value)
    {
        String text = String.format(Locale.ROOT, "%.2f", value);
        return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
    }
}
