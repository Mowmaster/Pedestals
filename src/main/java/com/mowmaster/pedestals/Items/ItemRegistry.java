package com.mowmaster.pedestals.Items;

import com.mowmaster.pedestals.LegacyIds;
import com.mowmaster.pedestals.PedestalReferences;
import com.mowmaster.mowlib.MowLibReferences;
import com.mowmaster.mowlib.registry.MowLibItems;
import com.mowmaster.mowlib.transport.TransportTypes;
import com.mowmaster.pedestals.Config;
import com.mowmaster.pedestals.Blocks.Pedestal.PedestalTier;
import com.mowmaster.pedestals.Items.PedestalUpgrades.PedestalUpgradeItem;
import com.mowmaster.pedestals.Items.PedestalUpgrades.TierSpan;
import com.mowmaster.pedestals.Items.Storage.StoragePacketItem;
import com.mowmaster.pedestals.Items.Tools.LinkingToolItem;
import com.mowmaster.pedestals.Items.Upgrades.Pedestal.*;
import com.mowmaster.pedestals.Items.Upgrades.UpgradeBaseItem;
import com.mowmaster.pedestals.Items.WorkCards.WorkCardPedestalsItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Arrays;
import java.util.List;

public class ItemRegistry {

    public static final DeferredRegister.Items PEDESTAL_ITEMS = DeferredRegister.createItems(PedestalReferences.MODID);

    // ---- Tools (same ids as 1.20) ----
    // The linking tool (Send To / Receive From switched with the activation key; the backwards tool is gone, see register)
    public static final DeferredItem<LinkingToolItem> TOOL_LINKINGTOOL = PEDESTAL_ITEMS.registerItem("tool_linkingtool", LinkingToolItem::new);

    // ---- Work cards: the area and locations cards are MowLib's; this one only takes pedestals. MowLib's Blank Work
    // Card turns into any IWorkCard through its picker menu, so this card is picked there too (no recipe). ----
    public static final DeferredItem<WorkCardPedestalsItem> WORKCARD_PEDESTALS = PEDESTAL_ITEMS.registerItem("workcard_belocations", WorkCardPedestalsItem::new);

    // ---- Storage packets, one per transport type (same ids as 1.20's mechanical storage items) ----
    // The transport type holders are Suppliers, so the item finds its type once registries are done
    public static final DeferredItem<StoragePacketItem> MECHANICAL_STORAGE_ITEM = PEDESTAL_ITEMS.registerItem("mechanical_storage_item",
            properties -> new StoragePacketItem(properties, TransportTypes.ITEMS));
    public static final DeferredItem<StoragePacketItem> MECHANICAL_STORAGE_FLUID = PEDESTAL_ITEMS.registerItem("mechanical_storage_fluid",
            properties -> new StoragePacketItem(properties, TransportTypes.FLUIDS));
    public static final DeferredItem<StoragePacketItem> MECHANICAL_STORAGE_ENERGY = PEDESTAL_ITEMS.registerItem("mechanical_storage_energy",
            properties -> new StoragePacketItem(properties, TransportTypes.ENERGY));
    public static final DeferredItem<StoragePacketItem> MECHANICAL_STORAGE_XP = PEDESTAL_ITEMS.registerItem("mechanical_storage_xp",
            properties -> new StoragePacketItem(properties, TransportTypes.EXPERIENCE));

    // ---- Upgrades (same ids as 1.20) ----
    // The blank coin every upgrade is crafted from; it isn't an upgrade itself, but it has a tier (UpgradeBaseItem)
    public static final DeferredItem<UpgradeBaseItem> PEDESTAL_UPGRADE_BASE = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_base", UpgradeBaseItem::new);
    public static final DeferredItem<ItemUpgradeImport> PEDESTAL_UPGRADE_IMPORT = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_import", ItemUpgradeImport::new);
    public static final DeferredItem<ItemUpgradeExport> PEDESTAL_UPGRADE_EXPORT = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_export", ItemUpgradeExport::new);
    public static final DeferredItem<ItemUpgradeMagnet> PEDESTAL_UPGRADE_MAGNET = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_magnet", ItemUpgradeMagnet::new);
    public static final DeferredItem<ItemUpgradeBreaker> PEDESTAL_UPGRADE_BREAKER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_breaker", ItemUpgradeBreaker::new);
    public static final DeferredItem<ItemUpgradePlacer> PEDESTAL_UPGRADE_PLACER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_placer", ItemUpgradePlacer::new);
    public static final DeferredItem<ItemUpgradeFiller> PEDESTAL_UPGRADE_FILLER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_filler", ItemUpgradeFiller::new);
    public static final DeferredItem<ItemUpgradeQuarry> PEDESTAL_UPGRADE_QUARRY = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_quarry", ItemUpgradeQuarry::new);
    public static final DeferredItem<ItemUpgradeChopper> PEDESTAL_UPGRADE_CHOPPER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_chopper", ItemUpgradeChopper::new);
    public static final DeferredItem<ItemUpgradeHarvester> PEDESTAL_UPGRADE_HARVESTER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_harvester", ItemUpgradeHarvester::new);
    public static final DeferredItem<ItemUpgradePlanter> PEDESTAL_UPGRADE_PLANTER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_planter", ItemUpgradePlanter::new);
    public static final DeferredItem<ItemUpgradeFertilizer> PEDESTAL_UPGRADE_FERTILIZER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_fertilizer", ItemUpgradeFertilizer::new);
    public static final DeferredItem<ItemUpgradeHiveHarvester> PEDESTAL_UPGRADE_HIVEHARVESTER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_hiveharvester", ItemUpgradeHiveHarvester::new);
    public static final DeferredItem<ItemUpgradeVoid> PEDESTAL_UPGRADE_VOID = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_void", ItemUpgradeVoid::new);
    public static final DeferredItem<ItemUpgradeRecycler> PEDESTAL_UPGRADE_RECYCLER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_recycler", ItemUpgradeRecycler::new);
    public static final DeferredItem<ItemUpgradeFluidConverter> PEDESTAL_UPGRADE_FLUIDCONVERTER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_fluidconverter", ItemUpgradeFluidConverter::new);
    public static final DeferredItem<ItemUpgradeDropper> PEDESTAL_UPGRADE_DROPPER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_dropper", ItemUpgradeDropper::new);
    public static final DeferredItem<ItemUpgradePump> PEDESTAL_UPGRADE_PUMP = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_pump", ItemUpgradePump::new);
    public static final DeferredItem<ItemUpgradeDrain> PEDESTAL_UPGRADE_DRAIN = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_drain", ItemUpgradeDrain::new);
    // "sheerer" is 1.20's spelling; the id stays so recipes and worlds keep working
    public static final DeferredItem<ItemUpgradeShearer> PEDESTAL_UPGRADE_SHEARER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_sheerer", ItemUpgradeShearer::new);
    public static final DeferredItem<ItemUpgradeMilker> PEDESTAL_UPGRADE_MILKER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_milker", ItemUpgradeMilker::new);
    public static final DeferredItem<ItemUpgradeBreeder> PEDESTAL_UPGRADE_BREEDER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_breeder", ItemUpgradeBreeder::new);
    public static final DeferredItem<ItemUpgradeAttacker> PEDESTAL_UPGRADE_ATTACKER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_attacker", ItemUpgradeAttacker::new);
    public static final DeferredItem<ItemUpgradeFan> PEDESTAL_UPGRADE_FAN = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_fan", ItemUpgradeFan::new);
    public static final DeferredItem<ItemUpgradeBottler> PEDESTAL_UPGRADE_BOTTLER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_bottler", ItemUpgradeBottler::new);
    public static final DeferredItem<ItemUpgradeUnbottler> PEDESTAL_UPGRADE_UNBOTTLER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_unbottler", ItemUpgradeUnbottler::new);
    public static final DeferredItem<ItemUpgradePackager> PEDESTAL_UPGRADE_PACKAGER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_packager", ItemUpgradePackager::new);
    public static final DeferredItem<ItemUpgradeUnpackager> PEDESTAL_UPGRADE_UNPACKAGER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_unpackager", ItemUpgradeUnpackager::new);
    public static final DeferredItem<ItemUpgradeCrafter> PEDESTAL_UPGRADE_CRAFTER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_crafter", ItemUpgradeCrafter::new);
    public static final DeferredItem<ItemUpgradeCooking<SmeltingRecipe>> PEDESTAL_UPGRADE_SMELTER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_smelter",
            properties -> new ItemUpgradeCooking<>(properties, RecipeType.SMELTING, Config.SMELTER_ENERGY));
    public static final DeferredItem<ItemUpgradeCooking<SmokingRecipe>> PEDESTAL_UPGRADE_SMOKER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_smoker",
            properties -> new ItemUpgradeCooking<>(properties, RecipeType.SMOKING, Config.SMOKER_ENERGY));
    public static final DeferredItem<ItemUpgradeCooking<BlastingRecipe>> PEDESTAL_UPGRADE_BLASTER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_blaster",
            properties -> new ItemUpgradeCooking<>(properties, RecipeType.BLASTING, Config.BLASTER_ENERGY));
    public static final DeferredItem<ItemUpgradeGenerator> PEDESTAL_UPGRADE_GENERATOR = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_generator", ItemUpgradeGenerator::new);
    public static final DeferredItem<ItemUpgradeMaterialGenerator> PEDESTAL_UPGRADE_COBBLEGEN = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_cobblegen", ItemUpgradeMaterialGenerator::new);
    // From 1.16 (coin/xpenchanter)
    public static final DeferredItem<ItemUpgradeEnchanter> PEDESTAL_UPGRADE_ENCHANTER = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_enchanter", ItemUpgradeEnchanter::new);
    // From 1.16 (coin/xpanvil)
    public static final DeferredItem<ItemUpgradeAnvil> PEDESTAL_UPGRADE_ANVIL = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_anvil", ItemUpgradeAnvil::new);
    public static final DeferredItem<ItemUpgradeSacrifice> PEDESTAL_UPGRADE_SACRIFICE = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_sacrifice", ItemUpgradeSacrifice::new);
    public static final DeferredItem<ItemUpgradeReactor> PEDESTAL_UPGRADE_REACTOR = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_reactor", ItemUpgradeReactor::new);

    public static final DeferredItem<ItemUpgradeBloodReactor> PEDESTAL_UPGRADE_BLOODREACTOR = PEDESTAL_ITEMS.registerItem("upgrade_pedestal_bloodreactor", ItemUpgradeBloodReactor::new);

    // Made by the sacrifice upgrade, each burned by its own reactor
    public static final DeferredItem<SacrificeItem> SACRIFICE = PEDESTAL_ITEMS.registerItem("sacrifice", SacrificeItem::new);
    public static final DeferredItem<BloodSacrificeItem> BLOOD_SACRIFICE = PEDESTAL_ITEMS.registerItem("blood_sacrifice", BloodSacrificeItem::new);

    // ---- Pedestal upgrades: right-click a pedestal to turn it into a higher tier ----
    // One item per pedestal tier (tier 0 only for crafting the next), in tier order, then the combined one
    public static final List<DeferredItem<PedestalUpgradeItem>> PEDESTAL_TIER_UPGRADES = Arrays.stream(PedestalTier.values())
            .map(tier -> PEDESTAL_ITEMS.registerItem(tier.id().replace("block_pedestal", "pedestal_tier_upgrade"),
                    properties -> new PedestalUpgradeItem(properties, tier.tier() == 0 ? null : new TierSpan(tier.tier() - 1, tier.tier())))).toList();
    public static final DeferredItem<PedestalUpgradeItem> PEDESTAL_UPGRADE = PEDESTAL_ITEMS.registerItem("pedestal_upgrade",
            properties -> new PedestalUpgradeItem(properties, null));

    private static final String TEMPLATE_KEY = "item." + PedestalReferences.MODID + ".smithing_template.upgrade.";

    // ---- Upgrade smithing template (found in dungeon chests; 8 diamonds around one make two) ----
    // Template + upgrade + an unlock item in a smithing table unlocks one special modifier (UpgradeSmithingRecipe).
    // SmithingTemplateItem's arguments: what it applies to, which unlock items it takes, the two slot hints, and the
    // icons the empty slots show (sprite ids in the gui atlas: our own for the upgrade, vanilla's for the additions).
    public static final DeferredItem<SmithingTemplateItem> SMITHING_TEMPLATE_UPGRADE = PEDESTAL_ITEMS.registerItem("smithing_template_upgrade",
            properties -> new SmithingTemplateItem(
                    Component.translatable(TEMPLATE_KEY + "applies_to").withStyle(ChatFormatting.BLUE),
                    Component.translatable(TEMPLATE_KEY + "ingredients").withStyle(ChatFormatting.BLUE),
                    Component.translatable(TEMPLATE_KEY + "base_slot_description"),
                    Component.translatable(TEMPLATE_KEY + "additions_slot_description"),
                    List.of(Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "container/slot/upgrade")),
                    List.of(Identifier.withDefaultNamespace("container/slot/ingot"), Identifier.withDefaultNamespace("container/slot/emerald"),
                            Identifier.withDefaultNamespace("container/slot/diamond"), Identifier.withDefaultNamespace("container/slot/potion"),
                            Identifier.withDefaultNamespace("container/slot/quartz")),
                    properties.rarity(Rarity.UNCOMMON)));

    // For the creative tab, in display order (1.20's order)
    public static final List<DeferredItem<? extends Item>> UPGRADES = List.of(PEDESTAL_UPGRADE_BASE, PEDESTAL_UPGRADE_IMPORT,
            PEDESTAL_UPGRADE_EXPORT, PEDESTAL_UPGRADE_MAGNET, PEDESTAL_UPGRADE_BREAKER, PEDESTAL_UPGRADE_PLACER, PEDESTAL_UPGRADE_FILLER,
            PEDESTAL_UPGRADE_QUARRY, PEDESTAL_UPGRADE_CHOPPER, PEDESTAL_UPGRADE_HARVESTER, PEDESTAL_UPGRADE_PLANTER,
            PEDESTAL_UPGRADE_FERTILIZER, PEDESTAL_UPGRADE_HIVEHARVESTER, PEDESTAL_UPGRADE_VOID, PEDESTAL_UPGRADE_RECYCLER,
            PEDESTAL_UPGRADE_FLUIDCONVERTER, PEDESTAL_UPGRADE_DROPPER, PEDESTAL_UPGRADE_PUMP, PEDESTAL_UPGRADE_DRAIN,
            PEDESTAL_UPGRADE_SHEARER, PEDESTAL_UPGRADE_MILKER, PEDESTAL_UPGRADE_BREEDER, PEDESTAL_UPGRADE_ATTACKER,
            PEDESTAL_UPGRADE_FAN, PEDESTAL_UPGRADE_BOTTLER, PEDESTAL_UPGRADE_UNBOTTLER, PEDESTAL_UPGRADE_PACKAGER,
            PEDESTAL_UPGRADE_UNPACKAGER, PEDESTAL_UPGRADE_CRAFTER, PEDESTAL_UPGRADE_SMELTER,
            PEDESTAL_UPGRADE_SMOKER, PEDESTAL_UPGRADE_BLASTER, PEDESTAL_UPGRADE_GENERATOR, PEDESTAL_UPGRADE_COBBLEGEN,
            PEDESTAL_UPGRADE_ENCHANTER, PEDESTAL_UPGRADE_ANVIL, PEDESTAL_UPGRADE_SACRIFICE, PEDESTAL_UPGRADE_REACTOR,
            PEDESTAL_UPGRADE_BLOODREACTOR);

    // For the creative tab: MowLib's work cards, then Pedestals' own
    public static final List<DeferredItem<? extends Item>> WORKCARDS = List.of(MowLibItems.WORKCARD_BASE, MowLibItems.WORKCARD_AREA,
            MowLibItems.WORKCARD_LOCATIONS, WORKCARD_PEDESTALS);

    public static final List<DeferredItem<? extends Item>> PACKETS = List.of(MECHANICAL_STORAGE_ITEM, MECHANICAL_STORAGE_FLUID,
            MECHANICAL_STORAGE_ENERGY, MECHANICAL_STORAGE_XP);

    // Items that moved to MowLib, under the ids they have there (1.20's MowLib ids again)
    private static final List<String> MOVED_TO_MOWLIB = List.of("tool_filter", "tool_work", "filter_base", "filter_item",
            "filter_itemstack", "filter_mod", "filter_restricted", "filter_durability", "filter_enchanted", "filter_enchantedcount",
            "filter_enchantedexact", "filter_enchantedfuzzy", "filter_food", "workcard_area", "workcard_locations");

    public static void register(IEventBus eventBus)
    {
        // Old worlds keep these items as pedestals:<id>: aliases (old id -> new id) point those at mowlib:<id>.
        // It has to happen before the registry is built, so before PEDESTAL_ITEMS is registered.
        for (String id : MOVED_TO_MOWLIB)
        {
            LegacyIds.moved(PEDESTAL_ITEMS, id, MowLibReferences.id(id));
        }
        // The backwards linking tool was folded into the linking tool: old ones load as linking tools
        LegacyIds.moved(PEDESTAL_ITEMS, "tool_linkingtoolbackwards", Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "tool_linkingtool"));
        LegacyIds.aliasAll(PEDESTAL_ITEMS);
        PEDESTAL_ITEMS.register(eventBus);
    }
}
