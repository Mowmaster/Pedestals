package com.mowmaster.pedestals.QOLHandler;

import com.mowmaster.pedestals.Items.Upgrades.UpgradeTier;
import com.mowmaster.mowlib.registry.MowLibItems;
import com.mowmaster.pedestals.Blocks.BlockRegistry;
import com.mowmaster.pedestals.Blood.BloodSacrifice;
import com.mowmaster.pedestals.Items.BloodSacrificeItem;
import com.mowmaster.pedestals.Items.ItemRegistry;
import com.mowmaster.pedestals.Items.PedestalUpgrades.PedestalUpgradeItem;
import com.mowmaster.pedestals.Items.PedestalUpgrades.TierSpan;
import com.mowmaster.pedestals.PedestalReferences;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class CreativeTabRegistry
{
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PedestalReferences.MODID);


    // Tools, filters, work cards, upgrades (each at every tier), (empty) storage packets, the pedestal tiers (plain first), then one
    // pre-dyed plain pedestal per dye colour (the colour rides on dyed_color)
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> PEDESTALS_TAB = TABS.register("pedestals", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.pedestals"))
            .icon(() -> new ItemStack(BlockRegistry.BLOCK_PEDESTAL.get()))
            .displayItems((parameters, output) -> {
                output.accept(ItemRegistry.TOOL_LINKINGTOOL.get());
                output.accept(MowLibItems.TOOL_FILTER.get());
                output.accept(MowLibItems.TOOL_WORK.get());
                MowLibItems.FILTERS.forEach(filter -> output.accept(filter.get()));
                ItemRegistry.WORKCARDS.forEach(card -> output.accept(card.get()));
                // Every upgrade at every tier, in a row (tier 0 = no pedestals:upgrade_tier component). The tab
                // tells stacks apart by their components, so each tier is its own entry.
                ItemRegistry.UPGRADES.forEach(upgrade -> {
                    for (UpgradeTier tier : UpgradeTier.values()) output.accept(tier.applyTo(new ItemStack(upgrade.get())));
                });
                ItemRegistry.PACKETS.forEach(packet -> output.accept(packet.get()));
                output.accept(ItemRegistry.SACRIFICE.get());
                // Ready to burn, like any the sacrifice upgrade makes (this one from a zombie)
                output.accept(BloodSacrificeItem.create(new BloodSacrifice(Identifier.withDefaultNamespace("zombie"), 1000, false, 1, 0.4f, 0, 0)));
                output.accept(ItemRegistry.SMITHING_TEMPLATE_UPGRADE.get());
                BlockRegistry.PEDESTALS.forEach(pedestal -> output.accept(pedestal.get()));
                ItemRegistry.PEDESTAL_TIER_UPGRADES.forEach(upgrade -> output.accept(upgrade.get()));
                // The combined ones that start from a plain pedestal (any other run of tiers can be crafted too)
                for (int tier = 2; tier <= TierSpan.MAX; tier++) output.accept(PedestalUpgradeItem.combined(new TierSpan(0, tier)));

            }).build());

    public static void register(IEventBus eventBus)
    {
        TABS.register(eventBus);
    }
}
