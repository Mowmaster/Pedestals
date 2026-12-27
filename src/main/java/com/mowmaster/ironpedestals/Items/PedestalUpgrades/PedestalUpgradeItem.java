package com.mowmaster.ironpedestals.Items.PedestalUpgrades;

import com.mowmaster.ironpedestals.Blocks.BlockRegistry;
import com.mowmaster.ironpedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.ironpedestals.Blocks.Pedestal.PedestalTier;
import com.mowmaster.ironpedestals.IronPedestalReferences;
import com.mowmaster.ironpedestals.Items.ItemRegistry;
import com.mowmaster.ironpedestals.Items.PedestalDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

// Right-click a pedestal with one (BasePedestalBlock#useItemOn) to turn it into a higher tier, keeping everything in it:
//  - the Pedestal Tier Upgrades, one item per tier, take a pedestal of the tier before up to theirs. They're crafted
//    like the pedestals: paper and a linking tool make the plain one, 8 of a tier's material around the upgrade before
//    make the next (recipe/pedestal_upgrades/). The plain one does nothing by itself.
//  - the Pedestal Upgrade, made by crafting a run of tier upgrades together (Recipes/PedestalUpgradeRecipe), goes
//    through all of them at once. Which tiers is in its ironpedestals:tier_span component.
// They only work on a pedestal of the tier they start from, so none of their materials are wasted.
public class PedestalUpgradeItem extends Item
{
    private static final String KEY = IronPedestalReferences.MODID + ".pedestal_upgrade.";

    private final @Nullable TierSpan span;

    // span: what this item always does; null = the plain one, or the combined one (its component says)
    public PedestalUpgradeItem(Properties properties, @Nullable TierSpan span)
    {
        super(properties);
        this.span = span;
    }

    // What a stack does, or null (the plain tier upgrade, or a combined one without its component)
    public static @Nullable TierSpan spanOf(ItemStack stack)
    {
        if (!(stack.getItem() instanceof PedestalUpgradeItem item)) return null;
        return item.span != null ? item.span : stack.get(PedestalDataComponents.TIER_SPAN.get());
    }

    // A combined Pedestal Upgrade for these tiers
    public static ItemStack combined(TierSpan span)
    {
        ItemStack stack = new ItemStack(ItemRegistry.PEDESTAL_UPGRADE.get());
        stack.set(PedestalDataComponents.TIER_SPAN.get(), span);
        return stack;
    }

    // Right-clicked on a pedestal (both sides; only the server does anything)
    public static void use(ItemStack stack, BasePedestalBlockEntity pedestal, Player player)
    {
        if (pedestal.getLevel() == null || pedestal.getLevel().isClientSide()) return;
        TierSpan span = spanOf(stack);
        if (span == null)
        {
            player.sendOverlayMessage(Component.translatable(KEY + "plain"));
            return;
        }
        if (pedestal.getTier().tier() != span.from())
        {
            player.sendOverlayMessage(Component.translatable(KEY + "wrong_tier", tierName(span.from())).withStyle(ChatFormatting.RED));
            return;
        }
        pedestal.changeTier(PedestalTier.values()[span.to()]);
        stack.consume(1, player); // not in creative
        pedestal.getLevel().playSound(null, pedestal.getBlockPos(), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, tooltip, flag);
        TierSpan span = spanOf(stack);
        if (span == null)
        {
            tooltip.accept(Component.translatable(KEY + "plain").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.accept(Component.translatable(KEY + "span", tierName(span.from()), tierName(span.to())).withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable(KEY + "use").withStyle(ChatFormatting.GRAY));
    }

    // The pedestal block's own name ("Copper Pedestal")
    private static Component tierName(int tier)
    {
        return BlockRegistry.PEDESTALS.get(tier).get().getName();
    }
}
