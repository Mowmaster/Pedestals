package com.mowmaster.ironpedestals.Items.Upgrades;

import com.mowmaster.ironpedestals.IronPedestalReferences;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

// The blank upgrade every upgrade is crafted from. It isn't an upgrade itself, but it has a tier like one (crafted up
// with the same recipes, UpgradeTierRecipe), and an upgrade crafted from it comes out at that tier
// (UpgradeCraftingRecipe). The tooltip says which tier it is; the model is tinted like the upgrades'.
public class UpgradeBaseItem extends Item
{
    private static final String MODID = IronPedestalReferences.MODID;

    public UpgradeBaseItem(Properties properties)
    {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag)
    {
        super.appendHoverText(stack, context, display, tooltip, flag);
        UpgradeTier tier = UpgradeTier.of(stack);
        tooltip.accept(Component.translatable(MODID + ".upgrade_tier", tier.tier(), Component.translatable(MODID + ".upgrade_tier." + tier.key()))
                .withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable(MODID + ".upgrade_base_tooltip").withStyle(ChatFormatting.GRAY));
    }
}
