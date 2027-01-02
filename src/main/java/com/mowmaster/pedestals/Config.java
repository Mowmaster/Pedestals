package com.mowmaster.pedestals;

import com.mowmaster.mowlib.transport.TransportType;
import com.mowmaster.mowlib.transport.TransportTypes;
import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.pedestals.Transport.PedestalTransportRules;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;
import java.util.function.IntSupplier;

// Pedestal and upgrade settings, same names and defaults as 1.20's PedestalConfig (the template's example values
// are gone). The [pedestal] section is tier 0 (the plain pedestal); [tiers] has tiers 1-6 (copper to nether star),
// which replace 1.20's speed, capacity, storage and range augments. Dust values and the packets' discharge timers
// are gone.
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static {
        BUILDER.push("pedestal");
    }

    public static final ModConfigSpec.IntValue TICKS_TO_TRANSFER = BUILDER
            .comment("Ticks between transfers to linked pedestals (before the tier's ticks_reduced), and between upgrade operations (before speed modifiers)")
            .defineInRange("pedestal_ticksToTransfer", 40, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue LINKING_RANGE = BUILDER
            .comment("How far (in blocks, on each axis) a tier 0 pedestal can link")
            .defineInRange("pedestal_baseLinkingRange", 8, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue MAX_LINKS = BUILDER
            .comment("How many pedestals one pedestal can send to")
            .defineInRange("pedestal_maxLinks", 8, 1, 64);

    public static final ModConfigSpec.IntValue ITEM_TRANSFER_RATE = BUILDER
            .comment("Items sent per transfer [tier 0]")
            .defineInRange("pedestal_baseItemTransferRate", 4, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue FLUID_TRANSFER_RATE = BUILDER
            .comment("Fluid (mB) sent per transfer [tier 0]")
            .defineInRange("pedestal_baseFluidTransferRate", 1000, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue ENERGY_TRANSFER_RATE = BUILDER
            .comment("Energy sent per transfer [tier 0]")
            .defineInRange("pedestal_baseEnergyTransferRate", 5000, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue XP_TRANSFER_RATE = BUILDER
            .comment("Experience sent per transfer, in levels (counted from level 0) [tier 0]")
            .defineInRange("pedestal_baseXpTransferRate", 1, 1, Integer.MAX_VALUE);

    public static final ModConfigSpec.IntValue ITEM_SLOTS = BUILDER
            .comment("Item stacks a pedestal holds [tier 0]")
            .defineInRange("pedestal_baseItemStacks", 1, 1, 128);
    public static final ModConfigSpec.IntValue ITEM_STACK_CAPACITY = BUILDER
            .comment("Items one stack slot holds, for items that normally stack to 64 (items that stack to less get the same share: 16-stackers get a quarter; unstackable items stay at 1) [tier 0]")
            .defineInRange("pedestal_baseItemStackCapacity", 64, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue FLUID_TANKS = BUILDER
            .comment("Fluid tanks a pedestal has, each holding one fluid [tier 0]")
            .defineInRange("pedestal_baseFluidTanks", 1, 1, 16);
    public static final ModConfigSpec.IntValue FLUID_STORAGE = BUILDER
            .comment("Fluid one tank holds, in mB [tier 0]")
            .defineInRange("pedestal_baseFluidStorage", 16000, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue ENERGY_STORAGE = BUILDER
            .comment("Energy a pedestal holds [tier 0]")
            .defineInRange("pedestal_baseEnergyStorage", 20000, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue XP_STORAGE = BUILDER
            .comment("Experience a pedestal holds, in levels [tier 0]")
            .defineInRange("pedestal_baseXpStorage", 30, 1, 21000);

    static {
        BUILDER.pop();
        BUILDER.push("upgrades");
    }

    // ---- Every upgrade ----

    public static final ModConfigSpec.BooleanValue BREAK_BLOCK_ENTITIES = BUILDER
            .comment("Lets breakers, quarries and pumps break blocks with block entities (chests, machines...)")
            .define("allowBreakEntities", false);
    public static final ModConfigSpec.BooleanValue ACT_AS_OWNER = BUILDER
            .comment("Upgrades break, place and attack as the player who put them in, so land claims let them work where that player may.",
                    "false: they act as a player called [Pedestals], so no other mod can reward the owner for a pedestal's work (but claims have to allow [Pedestals])",
                    "Either way a player's own statistics and kill scoreboards don't count it; pedestals have statistics of their own")
            .define("upgrades_act_as_owner", true);
    public static final ModConfigSpec.BooleanValue REQUIRE_SIZED_AREA = BUILDER
            .comment("Limit a work card area's size by the upgrade's area modifier (3x3x3 without modifiers)")
            .define("upgrade_toggleable_require_selectable_size", false);
    public static final ModConfigSpec.IntValue SELECTION_RANGE = BUILDER
            .comment("How far (in blocks, on each axis) a work card's positions can be from a tier 0 pedestal (before range modifiers; tiers 1-6 use their own range)")
            .defineInRange("upgrades_baseSelectionRange", 8, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue FURNACE_SPEED_MULTIPLIER = BUILDER
            .comment("The smelter, smoker and blast furnace upgrades use this many times their tier's ticks_reduced as their speed (cooking ticks per operation, at most 200)")
            .defineInRange("upgrade_furnace_speed_multiplier", 5, 1, 200);
    public static final ModConfigSpec.IntValue BLOCK_CAPACITY_DIVISOR = BUILDER
            .comment("Block capacity (extra blocks per operation for the filler, quarry, pump and drain) is the upgrade tier's item_transfer_rate divided by this")
            .defineInRange("upgrade_block_capacity_divisor", 4, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue SUPER_SPEED_TIER = BUILDER
            .comment("From this upgrade tier on, the chopper, fertilizer, harvester, magnet, milker, planter and shearer upgrades work on every position at once (super speed)")
            .defineInRange("upgrade_super_speed_tier", 6, 1, 7);
    public static final ModConfigSpec.IntValue PACKAGE_MAX_STACKS = BUILDER
            .comment("Most item stacks the packager puts in one package")
            .defineInRange("bulkstorage_item_max_stacks", 54, 1, Integer.MAX_VALUE);

    // ---- Transfer rates (per operation, before capacity modifiers). Experience is in points. ----

    public static final TransferRates IMPORT_RATES = TransferRates.define("import", 4, 1000, 5000, 7);
    public static final TransferRates EXPORT_RATES = TransferRates.define("export", 4, 1000, 5000, 7);
    public static final TransferRates DROPPER_RATES = TransferRates.define("dropper", 1, 1000, 5000, 7);

    public static final ModConfigSpec.BooleanValue DROPPER_LIGHTNING = BUILDER
            .comment("The dropper can drop lightning bolts with energy (each bolt costs the dropper's energy amount)")
            .define("upgrade_dropper_can_drop_bolt", true);

    // ---- Tools: whether an upgrade needs a tool inserted, and whether it wears it down ----

    public static final ToolRules BREAKER_TOOLS = ToolRules.define("blockBreaker", "Block Breaker");
    public static final ToolRules QUARRY_TOOLS = ToolRules.define("quarry", "Quarry");
    public static final ToolRules CHOPPER_TOOLS = ToolRules.define("chopper", "Chopper");
    public static final ToolRules HARVESTER_TOOLS = ToolRules.define("harvester", "Harvester");
    public static final ToolRules HIVE_HARVESTER_TOOLS = ToolRules.define("hiveharvester", "Hive Harvester");
    public static final ToolRules SHEARER_TOOLS = ToolRules.define("shearer", "Shearer");
    public static final ToolRules ATTACKER_TOOLS = ToolRules.define("attacker", "Attacker");
    public static final ToolRules MATERIAL_GENERATOR_TOOLS = ToolRules.define("materialGen", "Material Generator");

    // ---- Fuel: energy/experience each operation costs ----

    public static final FuelCost MAGNET_FUEL = FuelCost.define("magnet", "Magnet", 0, true);
    public static final FuelCost BREAKER_FUEL = FuelCost.define("blockbreaker", "Block Breaker", 0, true);
    public static final FuelCost PLACER_FUEL = FuelCost.define("blockplacer", "Block Placer", 0, true);
    public static final FuelCost FILLER_FUEL = FuelCost.define("filler", "Filler", 0, true);
    public static final FuelCost QUARRY_FUEL = FuelCost.define("quarry", "Quarry", 500, false);
    public static final FuelCost CHOPPER_FUEL = FuelCost.define("chopper", "Chopper", 0, true);
    public static final FuelCost HARVESTER_FUEL = FuelCost.define("harvester", "Harvester", 0, true);
    public static final FuelCost PLANTER_FUEL = FuelCost.define("planter", "Planter", 0, true);
    public static final FuelCost FERTILIZER_FUEL = FuelCost.define("fertilizer", "Fertilizer", 0, true);
    public static final FuelCost HIVE_HARVESTER_FUEL = FuelCost.define("hiveharvester", "Hive Harvester", 0, true);
    public static final FuelCost PUMP_FUEL = FuelCost.define("pump", "Pump", 0, true);
    public static final FuelCost DRAIN_FUEL = FuelCost.define("drain", "Drain", 0, true);
    public static final FuelCost SHEARER_FUEL = FuelCost.define("sheerer", "Shearer", 0, true);
    public static final FuelCost MILKER_FUEL = FuelCost.define("milker", "Milker", 0, true);
    public static final FuelCost BREEDER_FUEL = FuelCost.define("breeder", "Mob Breeder", 0, true);
    public static final FuelCost ATTACKER_FUEL = FuelCost.define("attacker", "Attacker", 0, true);
    public static final FuelCost FAN_FUEL = FuelCost.define("fan", "Fan", 0, true);

    // ---- Per-upgrade settings ----

    public static final ModConfigSpec.IntValue FILLER_BLOCKS = BUILDER
            .comment("Blocks the filler places per operation (before block capacity modifiers)")
            .defineInRange("upgrade_filler_base_blocks_placed", 4, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue QUARRY_BLOCKS = BUILDER
            .comment("Blocks the quarry mines per operation (before block capacity modifiers)")
            .defineInRange("upgrade_quarry_base_blocks_mined", 4, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue PUMP_BLOCKS = BUILDER
            .comment("Fluid blocks the pump takes per operation (before block capacity modifiers)")
            .defineInRange("upgrade_pump_base_blocks_mined", 4, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.BooleanValue PUMP_WATERLOGGED = BUILDER
            .comment("The pump also takes water out of waterlogged blocks")
            .define("upgrade_pump_waterlogged", false);
    public static final ModConfigSpec.BooleanValue PUMP_INFINITE = BUILDER
            .comment("The pump treats a big pool of one fluid, or a work card selecting one waterlogged block and nothing else, as an endless source:",
                    "it makes that fluid every operation without emptying anything. Fluids in the pedestals:pump_finite tag never count.")
            .define("upgrade_pump_infinite_sources", true);
    public static final ModConfigSpec.IntValue PUMP_INFINITE_SIZE = BUILDER
            .comment("Connected source blocks of one fluid a pool needs to count as endless (upgrade_pump_infinite_sources)")
            .defineInRange("upgrade_pump_infinite_source_size", 1000, 1, 100000);
    public static final ModConfigSpec.IntValue PUMP_INFINITE_BUCKETS = BUILDER
            .comment("Buckets per operation a plain (tier 0, stone) pump takes from an endless source; tiers 1-6 set theirs in [upgrade_tiers]")
            .defineInRange("upgrade_pump_infinite_buckets", 1, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue DRAIN_BLOCKS = BUILDER
            .comment("Fluid blocks the drain places per operation (before block capacity modifiers)")
            .defineInRange("upgrade_drain_base_blocks_placed", 4, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.BooleanValue BREEDER_LIMIT = BUILDER
            .comment("The mob breeder stops when there are too many animals in its area")
            .define("upgrade_breeder_has_limit", false);
    public static final ModConfigSpec.IntValue BREEDER_LIMIT_COUNT = BUILDER
            .comment("How many animals is too many (with the limit on)")
            .defineInRange("upgrade_breeder_limit_count", 20, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue SMELTER_ENERGY = BUILDER
            .comment("Energy the smelter uses per tick of cooking")
            .defineInRange("upgrade_smelter_base_energy_cost", 20, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue BLASTER_ENERGY = BUILDER
            .comment("Energy the blast furnace upgrade uses per tick of cooking")
            .defineInRange("upgrade_blast_base_energy_cost", 20, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue SMOKER_ENERGY = BUILDER
            .comment("Energy the smoker upgrade uses per tick of cooking")
            .defineInRange("upgrade_smoker_base_energy_cost", 20, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue GENERATOR_ENERGY = BUILDER
            .comment("Energy the generator makes per tick of burning fuel")
            .defineInRange("upgrade_generator_base_energy_production", 20, 0, Integer.MAX_VALUE);

    // ---- Sacrifice upgrade and sacrifice reactor ----

    public static final ModConfigSpec.BooleanValue SACRIFICE_RESET_ALL = BUILDER
            .comment("When the sacrifice upgrade uses up its book, reset every input's cost (false: only the input that ran short)")
            .define("upgrade_sacrifice_reset_all_inputs", true);
    public static final ModConfigSpec.IntValue REACTOR_ENERGY_PER_XP = BUILDER
            .comment("Energy the sacrifice reactor makes per experience point it burns, at tier 1 (before the other multipliers)")
            .defineInRange("upgrade_reactor_energy_per_xp", 100, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue REACTOR_TIER_BONUS = BUILDER
            .comment("Percent more energy per experience point for each tier above 1 (100 = tier 2 makes double, tier 3 triple...)")
            .defineInRange("upgrade_reactor_tier_bonus_percent", 100, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue REACTOR_VARIETY_BONUS = BUILDER
            .comment("Percent more energy for each different kind of sacrifice among the recently burned ones, after the first")
            .defineInRange("upgrade_reactor_variety_bonus_percent", 50, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue REACTOR_WEAR = BUILDER
            .comment("Percent less energy each time the same kind of sacrifice is burned again (it recovers when it drops out of the recent ones)")
            .defineInRange("upgrade_reactor_wear_percent", 5, 0, 100);
    public static final ModConfigSpec.IntValue REACTOR_RECENT = BUILDER
            .comment("How many of the last burned sacrifices count as recent (for wear and variety)")
            .defineInRange("upgrade_reactor_recent_count", 10, 1, 1000);
    public static final ModConfigSpec.IntValue REACTOR_BURN_SECONDS = BUILDER
            .comment("Seconds a sacrifice burns per tier (tier 1 = this, tier 2 = twice this...)")
            .defineInRange("upgrade_reactor_burn_seconds_per_tier", 8, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue REACTOR_RANGE_BASE = BUILDER
            .comment("Blocks the reactor's effects reach at tier 0 (like a beacon: base + per tier x tier)")
            .defineInRange("upgrade_reactor_effect_range_base", 10, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue REACTOR_RANGE_PER_TIER = BUILDER
            .comment("Extra blocks of effect range per tier")
            .defineInRange("upgrade_reactor_effect_range_per_tier", 10, 0, Integer.MAX_VALUE);

    static {
        BUILDER.pop();
        BUILDER.comment("Pedestal tiers 1-6. Tier 0 (the plain pedestal) uses the [pedestal] section's values.").push("tiers");
    }

    // ---- Pedestal tiers: index = tier (0 = the plain pedestal, from the [pedestal] section; see PedestalTier) ----
    // Values: ticks taken off pedestal_ticksToTransfer; link transfer rates (items, mB, FE, levels); item stacks,
    // items per stack slot, fluid tanks, mB per tank, FE, levels; link and work card range; upgrade rows (each row
    // takes its own upgrade, tool, work card and filter, and all the rows' upgrades work at once).

    public static final List<TierValues> TIERS = List.of(
            TierValues.base(),
            TierValues.define(1, "copper", 5, 8, 8000, 10000, 5, 2, 96, 1, 32000, 100000, 50, 16, 1),
            TierValues.define(2, "iron", 10, 16, 16000, 20000, 10, 4, 128, 1, 64000, 200000, 100, 32, 1),
            TierValues.define(3, "gold", 15, 32, 32000, 50000, 15, 8, 196, 1, 128000, 500000, 150, 48, 1),
            TierValues.define(4, "diamond", 20, 64, 64000, 100000, 20, 12, 256, 2, 256000, 1000000, 200, 64, 2),
            TierValues.define(5, "netherite", 30, 128, 128000, 500000, 30, 16, 512, 3, 512000, 20000000, 500, 96, 3),
            TierValues.define(6, "netherstar", 40, 256, 256000, 1000000, 50, 20, 1024, 4, 1024000, 100000000, 1000, 128, 4));

    static {
        BUILDER.pop();
        BUILDER.comment("Upgrade tiers 1-6. Tier 0 (a plain upgrade) uses each upgrade's own base values from [upgrades].").push("upgrade_tiers");
    }

    // ---- Upgrade tiers: index = tier (0 = a plain upgrade: no ticks taken off, the upgrade's own base rates; see
    // UpgradeTier). Values: ticks taken off pedestal_ticksToTransfer between operations; transfer rates per operation
    // (items, mB, FE, levels); buckets the pump takes from an endless source per operation. ----

    public static final List<UpgradeTierValues> UPGRADE_TIERS = List.of(
            UpgradeTierValues.base(),
            UpgradeTierValues.define(1, "copper", 5, 8, 8000, 10000, 5, 2),
            UpgradeTierValues.define(2, "iron", 10, 16, 16000, 20000, 10, 4),
            UpgradeTierValues.define(3, "gold", 20, 32, 32000, 50000, 15, 8),
            UpgradeTierValues.define(4, "diamond", 30, 64, 64000, 100000, 20, 16),
            UpgradeTierValues.define(5, "netherite", 40, 128, 128000, 500000, 30, 32),
            UpgradeTierValues.define(6, "netherstar", 40, 256, 256000, 1000000, 50, 64));

    static {
        BUILDER.pop();
        BUILDER.comment("Server performance: how hard upgrades that work on many blocks at once may work").push("performance");
    }

    // ---- Performance (UpgradeWork) ----

    public static final ModConfigSpec.IntValue MAX_WORK = BUILDER
            .comment("Most blocks (or items on the ground) the fertilizer, harvester and magnet upgrades work on per operation at super speed.",
                    "Bigger areas take turns: the next operation goes on where this one stopped. Lower it if big farms slow the server down.")
            .defineInRange("max_work_per_operation", 2048, 1, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue RESCAN_TICKS = BUILDER
            .comment("At super speed, the fertilizer and harvester remember which positions hold something they work on, and look over the whole area again once in this many ticks.",
                    "Newly planted crops are noticed within this time")
            .defineInRange("rescan_ticks", 20, 1, 1200);
    public static final ModConfigSpec.IntValue IDLE_TICKS = BUILDER
            .comment("Fertilizers, harvesters and magnets that find nothing to do check less and less often, down to once in this many ticks (0: never slow down)")
            .defineInRange("idle_ticks", 10, 0, 1200);
    public static final ModConfigSpec.BooleanValue WORK_PARTICLES = BUILDER
            .comment("Pedestals show coloured dust where their upgrades work (only sent to players within 32 blocks of it)")
            .define("work_particles", true);
    public static final ModConfigSpec.BooleanValue HARVESTER_COLLECTS = BUILDER
            .comment("The harvester puts what it harvests straight into its own pedestal; only what doesn't fit drops on the ground.",
                    "false: everything drops on the ground, for a magnet or hopper to pick up")
            .define("harvester_collects_drops", true);

    static {
        BUILDER.pop();
        BUILDER.comment("Blood sacrifices: the sacrifice upgrade's blood mode takes them from mobs, the blood sacrifice reactor burns them.",
                "How rare each mob is, and which drops it asks for (and in which order), are in the pedestals:blood_sacrifice data map, for datapacks.",
                "A sacrifice makes: (its energy) x (rarity + drops + offering + cost level + variety + bloodlust, added up) x wear").push("blood_sacrifice");
    }

    // ---- Blood sacrifices: making them (sacrifice upgrade, blood mode) ----

    public static final ModConfigSpec.DoubleValue BLOOD_HEARTS = BUILDER
            .comment("Hearts a sacrifice takes from the mob. A mob that couldn't give this much again dies with it.")
            .defineInRange("hearts_per_sacrifice", 1.0, 0.5, 1000);
    public static final ModConfigSpec.IntValue BLOOD_ENERGY_PER_HEART = BUILDER
            .comment("Energy each heart is worth, before the multipliers")
            .defineInRange("energy_per_heart", 1000, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue BLOOD_KILL_BONUS = BUILDER
            .comment("Energy added (before the multipliers) when the sacrifice killed the mob")
            .defineInRange("kill_bonus_energy", 5000, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.DoubleValue BLOOD_DEFAULT_RARITY = BUILDER
            .comment("Rarity multiplier of mobs the pedestals:blood_sacrifice data map gives none")
            .defineInRange("default_rarity", 1.0, 0, 1000000);
    public static final ModConfigSpec.DoubleValue BLOOD_DROP_BONUS = BUILDER
            .comment("Added to the multiplier for each different item the mob can drop (0.1: a witch, with 7, adds 0.7)")
            .defineInRange("multiplier_per_drop", 0.1, 0, 1000000);
    public static final ModConfigSpec.DoubleValue BLOOD_EXACT_OFFERING = BUILDER
            .comment("Added to the multiplier when the pedestal held exactly the drops the sacrifice needed and nothing else (mobs with more than one possible drop only)")
            .defineInRange("exact_offering_multiplier", 2.0, 0, 1000000);
    public static final ModConfigSpec.DoubleValue BLOOD_PURE_OFFERING = BUILDER
            .comment("Added instead when it held only that drop, but more of it than needed")
            .defineInRange("pure_offering_multiplier", 1.5, 0, 1000000);
    public static final ModConfigSpec.DoubleValue BLOOD_LEVEL_BONUS = BUILDER
            .comment("Added to the multiplier for each sacrifice the same mob already gave (each also raises the cost, see experience_increase and item_increase): keeping a mob alive pays off")
            .defineInRange("multiplier_per_cost_level", 0.5, 0, 1000000);
    public static final ModConfigSpec.IntValue BLOOD_DEFAULT_EXPERIENCE = BUILDER
            .comment("Experience points a sacrifice costs for mobs that give none when killed (others cost what they're worth)")
            .defineInRange("experience_if_mob_has_none", 22, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue BLOOD_EXPERIENCE_INCREASE = BUILDER
            .comment("Extra experience points for each sacrifice the same mob already gave")
            .defineInRange("experience_increase", 1, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue BLOOD_ITEM_INCREASE = BUILDER
            .comment("Extra drops for each sacrifice the same mob already gave (drops that don't stack always stay at one)")
            .defineInRange("item_increase", 1, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.IntValue BLOOD_KILL_DELAY = BUILDER
            .comment("Seconds a mob that already gave a sacrifice is left alive while the pedestal can't pay for the next one; then it's killed for nothing and the cost starts over with the next mob (0: at once)")
            .defineInRange("kill_delay_seconds", 10, 0, 86400);
    public static final ModConfigSpec.BooleanValue BLOOD_TAMED = BUILDER
            .comment("Tamed mobs (with an owner) can be sacrificed too")
            .define("sacrifice_tamed_mobs", false);
    public static final ModConfigSpec.BooleanValue BLOOD_MOB_FILTER = BUILDER
            .comment("The block under the pedestal limits which mobs are sacrificed, like for the attacker and fan (diamond block: monsters, stone: bats...; blocks without a mob filter recipe allow all)")
            .define("use_mob_filter_block", true);

    // ---- Blood sacrifices: burning them (blood sacrifice reactor) ----

    public static final ModConfigSpec.DoubleValue BLOOD_VARIETY = BUILDER
            .comment("Added to the multiplier for each different mob among the recently burned ones, after the first")
            .defineInRange("variety_multiplier", 0.5, 0, 1000000);
    public static final ModConfigSpec.IntValue BLOOD_WEAR = BUILDER
            .comment("Percent less energy each time the same mob is burned again (it's back to full once the mob drops out of the recent ones)")
            .defineInRange("wear_percent", 5, 0, 100);
    public static final ModConfigSpec.IntValue BLOOD_WEAR_MINIMUM = BUILDER
            .comment("However often the same mob is burned, it still makes at least this percent")
            .defineInRange("wear_minimum_percent", 10, 0, 100);
    public static final ModConfigSpec.IntValue BLOOD_RECENT = BUILDER
            .comment("How many of the last burned sacrifices count as recent (10: taking turns between 11 different mobs never wears any of them)")
            .defineInRange("recent_count", 10, 1, 1000);
    public static final ModConfigSpec.IntValue BLOOD_BURN_TICKS = BUILDER
            .comment("Ticks a sacrifice burns in a tier 0 reactor (higher upgrade tiers take off twice their ticks_reduced)")
            .defineInRange("burn_ticks", 100, 1, Integer.MAX_VALUE);

    // Bloodlust: what a reactor gains by burning one sacrifice after the other without stopping

    public static final ModConfigSpec.DoubleValue BLOODLUST_BONUS = BUILDER
            .comment("Added to the multiplier for every sacrifice the reactor burned in a row without stopping")
            .defineInRange("bloodlust_multiplier", 0.05, 0, 1000000);
    public static final ModConfigSpec.DoubleValue BLOODLUST_MAXIMUM = BUILDER
            .comment("The most that can add up to")
            .defineInRange("bloodlust_multiplier_maximum", 2.0, 0, 1000000);
    public static final ModConfigSpec.IntValue BLOODLUST_TICKS = BUILDER
            .comment("Ticks every sacrifice in a row takes off the time the next ones burn")
            .defineInRange("bloodlust_ticks_off", 1, 0, Integer.MAX_VALUE);
    public static final ModConfigSpec.DoubleValue BLOODLUST_SPEED = BUILDER
            .comment("How fast that can get, times the normal speed (2: half the time)")
            .defineInRange("bloodlust_maximum_speed", 2.0, 1, 1000000);
    public static final ModConfigSpec.IntValue BLOODLUST_LOSS = BUILDER
            .comment("Once the reactor stops (no sacrifice, or no room for its energy), it loses this many sacrifices' worth of both each time it would have burned one (2: twice as fast as it gained them)")
            .defineInRange("bloodlust_loss", 2, 0, Integer.MAX_VALUE);

    static {
        BUILDER.pop();
    }

    static final ModConfigSpec SPEC = BUILDER.build();

    // ---- Groups of values (records: see AmountResource) ----

    // Base rates for an upgrade that moves every transport type. Add-on types use their default upgrade rate.
    public record TransferRates(ModConfigSpec.IntValue items, ModConfigSpec.IntValue fluids,
                                ModConfigSpec.IntValue energy, ModConfigSpec.IntValue experience)
    {
        static TransferRates define(String upgrade, int items, int fluids, int energy, int experience)
        {
            String prefix = "upgrade_" + upgrade + "_base_";
            return new TransferRates(
                    BUILDER.comment("Items per operation [" + upgrade + "]").defineInRange(prefix + "item_rate", items, 0, Integer.MAX_VALUE),
                    BUILDER.comment("Fluid (mB) per operation [" + upgrade + "]").defineInRange(prefix + "fluid_rate", fluids, 0, Integer.MAX_VALUE),
                    BUILDER.comment("Energy per operation [" + upgrade + "]").defineInRange(prefix + "energy_rate", energy, 0, Integer.MAX_VALUE),
                    BUILDER.comment("Experience points per operation [" + upgrade + "]").defineInRange(prefix + "exp_rate", experience, 0, Integer.MAX_VALUE));
        }

        // The base rate for a type (before its capacity modifier)
        public int get(TransportType<?> type, BasePedestalBlockEntity pedestal)
        {
            if (type == TransportTypes.ITEMS.get()) return items.getAsInt();
            if (type == TransportTypes.FLUIDS.get()) return fluids.getAsInt();
            if (type == TransportTypes.ENERGY.get()) return energy.getAsInt();
            if (type == TransportTypes.EXPERIENCE.get()) return experience.getAsInt();
            return PedestalTransportRules.of(type).defaultUpgradeRate(pedestal);
        }
    }

    // One pedestal tier's numbers. IntSupplier: anything with getAsInt() (a config value, or a lambda like () -> 0).
    // Tier 0 is made from the [pedestal] section's values; tiers 1-6 get their own subsection under [tiers].
    // Experience values are in levels; PedestalTransportRules turns them into points.
    public record TierValues(IntSupplier ticksReduced,
                             IntSupplier itemRate, IntSupplier fluidRate, IntSupplier energyRate, IntSupplier xpRate,
                             IntSupplier itemStacks, IntSupplier itemStackCapacity, IntSupplier fluidTanks,
                             IntSupplier fluidCapacity, IntSupplier energyCapacity, IntSupplier xpCapacity,
                             IntSupplier linkRange, IntSupplier workRange, IntSupplier upgradeRows)
    {
        // The most upgrade rows a tier can be set to (the menu grows by one slot row per upgrade row)
        public static final int MAX_UPGRADE_ROWS = 6;

        // Tier 0: the plain pedestal, exactly as before the tiers (no ticks taken off; the link range and the work
        // card range are the two separate base settings)
        static TierValues base()
        {
            return new TierValues(() -> 0,
                    ITEM_TRANSFER_RATE::getAsInt, FLUID_TRANSFER_RATE::getAsInt, ENERGY_TRANSFER_RATE::getAsInt, XP_TRANSFER_RATE::getAsInt,
                    ITEM_SLOTS::getAsInt, ITEM_STACK_CAPACITY::getAsInt, FLUID_TANKS::getAsInt,
                    FLUID_STORAGE::getAsInt, ENERGY_STORAGE::getAsInt, XP_STORAGE::getAsInt,
                    LINKING_RANGE::getAsInt, SELECTION_RANGE::getAsInt, () -> 1);
        }

        // Tiers 1-6: [tiers.tier_<n>_<name>]. One range setting covers both linking and work cards.
        static TierValues define(int tier, String name, int ticksReduced,
                                 int itemRate, int fluidRate, int energyRate, int xpRate,
                                 int itemStacks, int itemStackCapacity, int fluidTanks,
                                 int fluidCapacity, int energyCapacity, int xpCapacity, int range, int upgradeRows)
        {
            String label = " [tier " + tier + ": " + name + "]";
            BUILDER.push("tier_" + tier + "_" + name);
            ModConfigSpec.IntValue speed = BUILDER.comment("Ticks taken off pedestal_ticksToTransfer (40 by default) between link transfers; never fewer than 1 tick" + label)
                    .defineInRange("ticks_reduced", ticksReduced, 0, Integer.MAX_VALUE);
            ModConfigSpec.IntValue items = BUILDER.comment("Items sent per link transfer" + label)
                    .defineInRange("item_transfer_rate", itemRate, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue fluids = BUILDER.comment("Fluid (mB) sent per link transfer" + label)
                    .defineInRange("fluid_transfer_rate", fluidRate, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue energy = BUILDER.comment("Energy sent per link transfer" + label)
                    .defineInRange("energy_transfer_rate", energyRate, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue xp = BUILDER.comment("Experience sent per link transfer, in levels (counted from level 0)" + label)
                    .defineInRange("xp_transfer_rate", xpRate, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue stacks = BUILDER.comment("Item stacks the pedestal holds" + label)
                    .defineInRange("item_stacks", itemStacks, 1, 128);
            ModConfigSpec.IntValue stackCapacity = BUILDER.comment("Items one stack slot holds, for items that normally stack to 64 (16-stackers get a quarter; unstackable items stay at 1)" + label)
                    .defineInRange("item_stack_capacity", itemStackCapacity, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue tanks = BUILDER.comment("Fluid tanks, each holding one fluid" + label)
                    .defineInRange("fluid_tanks", fluidTanks, 1, 16);
            ModConfigSpec.IntValue fluidStorage = BUILDER.comment("Fluid one tank holds, in mB" + label)
                    .defineInRange("fluid_capacity", fluidCapacity, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue energyStorage = BUILDER.comment("Energy the pedestal holds" + label)
                    .defineInRange("energy_capacity", energyCapacity, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue xpStorage = BUILDER.comment("Experience the pedestal holds, in levels" + label)
                    .defineInRange("xp_capacity", xpCapacity, 1, 21000);
            ModConfigSpec.IntValue rangeValue = BUILDER.comment("How far (in blocks, on each axis) the pedestal links, and how far work card positions may be (upgrade range modifiers add to it)" + label)
                    .defineInRange("range", range, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue rows = BUILDER.comment("Upgrade rows: each row takes an upgrade, a tool, a work card and a filter, and every row's upgrade works at the same time. A row without a work card or filter uses the first row's that has one" + label)
                    .defineInRange("upgrade_rows", upgradeRows, 1, MAX_UPGRADE_ROWS);
            BUILDER.pop();
            return new TierValues(speed::getAsInt, items::getAsInt, fluids::getAsInt, energy::getAsInt, xp::getAsInt,
                    stacks::getAsInt, stackCapacity::getAsInt, tanks::getAsInt,
                    fluidStorage::getAsInt, energyStorage::getAsInt, xpStorage::getAsInt,
                    rangeValue::getAsInt, rangeValue::getAsInt, rows::getAsInt);
        }
    }

    // One upgrade tier's numbers. Tier 0's rates are 0, meaning "the upgrade's own base rate" (ItemUpgradeBase#getRate).
    // Experience is in levels.
    public record UpgradeTierValues(IntSupplier ticksReduced, IntSupplier itemRate, IntSupplier fluidRate,
                                    IntSupplier energyRate, IntSupplier xpRate, IntSupplier pumpInfiniteBuckets)
    {
        static UpgradeTierValues base()
        {
            return new UpgradeTierValues(() -> 0, () -> 0, () -> 0, () -> 0, () -> 0, PUMP_INFINITE_BUCKETS::getAsInt);
        }

        // [upgrade_tiers.tier_<n>_<name>]
        static UpgradeTierValues define(int tier, String name, int ticksReduced, int itemRate, int fluidRate, int energyRate, int xpRate, int pumpBuckets)
        {
            String label = " [upgrade tier " + tier + ": " + name + "]";
            BUILDER.push("tier_" + tier + "_" + name);
            ModConfigSpec.IntValue speed = BUILDER.comment("Ticks taken off pedestal_ticksToTransfer (40 by default) between operations; never fewer than 1 tick" + label)
                    .defineInRange("ticks_reduced", ticksReduced, 0, Integer.MAX_VALUE);
            ModConfigSpec.IntValue items = BUILDER.comment("Items moved per operation (block capacity is this / upgrade_block_capacity_divisor)" + label)
                    .defineInRange("item_transfer_rate", itemRate, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue fluids = BUILDER.comment("Fluid (mB) moved per operation" + label)
                    .defineInRange("fluid_transfer_rate", fluidRate, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue energy = BUILDER.comment("Energy moved per operation" + label)
                    .defineInRange("energy_transfer_rate", energyRate, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue xp = BUILDER.comment("Experience moved per operation, in levels (counted from level 0)" + label)
                    .defineInRange("xp_transfer_rate", xpRate, 1, Integer.MAX_VALUE);
            ModConfigSpec.IntValue buckets = BUILDER.comment("Buckets the pump takes from an endless source per operation (upgrade_pump_infinite_sources)" + label)
                    .defineInRange("pump_infinite_buckets", pumpBuckets, 1, Integer.MAX_VALUE);
            BUILDER.pop();
            return new UpgradeTierValues(speed::getAsInt, items::getAsInt, fluids::getAsInt, energy::getAsInt, xp::getAsInt, buckets::getAsInt);
        }
    }

    public record ToolRules(ModConfigSpec.BooleanValue require, ModConfigSpec.BooleanValue damage)
    {
        static ToolRules define(String key, String name)
        {
            return new ToolRules(
                    BUILDER.comment(name + " only works with a tool inserted").define(key + "_requires_tools", false),
                    BUILDER.comment(name + " wears down the inserted tool").define(key + "_damages_tools", false));
        }
    }

    // cost = (base + selected * (distance or 1)) * multiplier, for energy and experience separately.
    // selected only counts when "selected_allowed" is on; distance is from the pedestal to the work position.
    public record FuelCost(ModConfigSpec.IntValue energy, ModConfigSpec.BooleanValue energyDistance, ModConfigSpec.DoubleValue energyMultiplier,
                           ModConfigSpec.IntValue experience, ModConfigSpec.BooleanValue experienceDistance, ModConfigSpec.DoubleValue experienceMultiplier,
                           ModConfigSpec.BooleanValue selectedAllowed, ModConfigSpec.DoubleValue selectedMultiplier)
    {
        static FuelCost define(String key, String name, int energy, boolean energyDistance)
        {
            String prefix = "upgrade_" + key + "_";
            return new FuelCost(
                    BUILDER.comment("Base energy cost per operation [" + name + "]").defineInRange(prefix + "base_energy_cost", energy, 0, Integer.MAX_VALUE),
                    BUILDER.comment("Distance to the work counts towards the energy cost (needs selected_allowed) [" + name + "]").define(prefix + "energy_distance_multiplier", energyDistance),
                    BUILDER.comment("Energy cost multiplier [" + name + "]").defineInRange(prefix + "energy_multiplier", 1.0D, 0.0D, Integer.MAX_VALUE),
                    BUILDER.comment("Base experience cost per operation [" + name + "]").defineInRange(prefix + "base_xp_cost", 0, 0, Integer.MAX_VALUE),
                    BUILDER.comment("Distance to the work counts towards the experience cost (needs selected_allowed) [" + name + "]").define(prefix + "xp_distance_multiplier", true),
                    BUILDER.comment("Experience cost multiplier [" + name + "]").defineInRange(prefix + "xp_multiplier", 1.0D, 0.0D, Integer.MAX_VALUE),
                    BUILDER.comment("Add a cost for how far the work is from the pedestal [" + name + "]").define(prefix + "selected_allowed", false),
                    BUILDER.comment("Cost per block of distance [" + name + "]").defineInRange(prefix + "selected_multiplier", 1.0D, 0.0D, Integer.MAX_VALUE));
        }

        // Costs nothing at any distance (so upgrades can skip checking for every block)
        public boolean isFree()
        {
            return energy.getAsInt() <= 0 && experience.getAsInt() <= 0;
        }

        public int energyCost(int distance)
        {
            return cost(energy.getAsInt(), energyDistance.getAsBoolean(), energyMultiplier.getAsDouble(), distance);
        }

        public int experienceCost(int distance)
        {
            return cost(experience.getAsInt(), experienceDistance.getAsBoolean(), experienceMultiplier.getAsDouble(), distance);
        }

        private int cost(int base, boolean useDistance, double multiplier, int distance)
        {
            if (base <= 0) return 0; // as in 1.20: no base cost means the upgrade doesn't use this fuel at all
            double selected = selectedAllowed.getAsBoolean() ? selectedMultiplier.getAsDouble() * (useDistance ? distance : 1) : 0;
            return (int) Math.round((base + selected) * multiplier);
        }
    }
}
