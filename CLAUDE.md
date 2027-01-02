Two Minecraft versions from one set of sources (Stonecutter, see Versions): NeoForge 26.3.0.94 (Minecraft 26.3, the main version) and NeoForge 26.1.2.122 (Minecraft 26.1.2), Java 25. Used NeoForge-26x version of Pedestals as a Basis. I'm coming from 1.20 and JDK 8. Explain new APIs and modern Java features as you use them. I copy code in myself, so give complete, clearly placed snippets.

## Project state
- Mod id and namespace `pedestals`, package `com.mowmaster.pedestals`, main class `Pedestals` (same as 1.20). Test versions before the release were called `ironpedestals`: `LegacyIds` aliases every `ironpedestals:<name>` (items, blocks, block entity, components, transport types) to `pedestals:<name>`; a new register with saved ids needs `LegacyIds.aliasAll` before it's registered. Load `BlockRegistry` before `ItemRegistry.register` (it adds the block items).
- Statistics: `PedestalStats` (custom stats `pedestals:blocks_broken`, `blocks_placed`, `mobs_killed`, `animals_bred`, given to the upgrade's owner, also offline ones). `PedestalFakePlayer` keeps pedestal work out of the owner's own statistics and kill scoreboards (`awardKillScore`, `awardStat`). `upgrades_act_as_owner = false`: pedestals act as `[Pedestals]`.
- Transport types are MowLib's (`com.mowmaster.mowlib.transport`: `TransportType`, `TransportTypes` ITEMS/FLUIDS/ENERGY/EXPERIENCE, ids `mowlib:*`). Pedestals' own numbers per type (link rate, capacity, augment bonuses, capacity modifier, upgrade rates) are in `Transport/PedestalTransportRules` (built-in rules registered in common setup; add-on types register their own, or get rate/capacity 0). The pedestal answers `TransportStorageHost#getCapacity` from those rules. `PedestalTransportTypeAliases` keeps the old `pedestals:items`... ids as aliases.
- From MowLib too: filters (`mowlib:filter_*`, filter tool), work cards (`mowlib:workcard_*`, Blank Work Card picker; `WorkCardPedestalsItem` is Pedestals' own and shows up in that picker), ghost items + `GhostItemRenderer`, `StorageInteractions` (pedestal clicks), `MowLibFakePlayer` (`PedestalFakePlayer` is a thin subclass), `MowLibBlockActions`, `MowLibXpUtils`, tinting (`IColorableBlock`, `CBTintData`; MowLibClient registers the tint sources). Old `pedestals:` ids of moved items and components are aliased in `ItemRegistry` / `PedestalDataComponents`; pedestals saved before the move load their storages from `storage/pedestals:<type>`.
- Pedestal (`Blocks/Pedestal/BasePedestalBlockEntity`, a `TransportStorageHost`, `IFilterHolder` and `IWorkCardHolder`): one storage per type, links (round robin optional), upgrade rows, augments (on/off). Dyes, Custom Dye and MowLib's Color Palette colour it with a main-hand (or offhand) right-click (`tryDyeBlock`).
- Right-click opens the menu whatever is in the main hand (items and fluids go in through the menu), except: main-hand dye / palette colours, the linking tool links, an offhand upgrade / tool / work card / filter goes into the first row with that slot free (`PedestalPart.of` + `putInFirstFree`; all full -> menu), offhand dye colours, offhand glowstone lights. Sneak + empty hands = chat summary. Left-click: MowLib's work card / filter tool in the offhand takes from the last filled row, otherwise items come out (sneak = a stack). Upgrades and tools come out through the menu (the Upgrade Tool and Tool Swapper are gone, no aliases).
- Upgrade rows (`UpgradeRow`, package-private; `Config.TierValues#upgradeRows`, `upgrade_rows` 1-6: 1 up to gold, diamond 2, netherite 3, netherstar 4): each row has an upgrade, tool, work card, filter, upgrade data, ghosts, cached work positions and its own fake player; every row's upgrade ticks. The no-argument getters (`getUpgrade()`, `getTool()`, `getWorkCard()`, `getFilter()`, `getUpgradeData()`, `getWorkPositions()`, `getFakePlayer`, `setGhosts`...) answer for the active row: `inRow(row, supplier)` / `runInRow(row, runnable)` set it while an upgrade runs (row 0 otherwise), so upgrades never deal with rows. A row without its own work card or filter uses the first row's that has one (`getWorkCard()` / `getFilter()`); tools are never shared. Row-numbered versions (`getUpgrade(row)`, `insertTool(row, stack)`, `removeFilter(row)`...) are for the menu. Row 0 saves under the old keys, others under `upgrade_row_<n>` (+ `upgrade_rows` count); rows past the tier's count drop their parts (`resizeRows`, once a second). Comparator = the first row's upgrade with a signal. Renderer shows the first row with an upgrade, ghosts of all rows (`getAllGhosts`).
- Tiers (`Blocks/Pedestal/PedestalTier`): one block per tier (`block_pedestal` = tier 0, then `block_pedestal_copper/iron/gold/diamond/netherite/netherstar`), one shared block entity type. Numbers in `Config.TIERS` (`TierValues`; tier 0 = the `[pedestal]` section, tiers 1-6 under `[tiers]`): ticks taken off link transfers, link rates, item stacks, items per stack slot (`getItemSlotLimit`, scaled for <64 stackers, unstackables stay 1), fluid tanks (`getFluidTankCount`), capacities, link + work card range (upgrades' `getWorkRange(pedestal, upgrade)` = tier range + range modifier). Storages resize on load and once a second (config changes apply live); item overflow drops, fluid overflow drops as a packet. Undyed colour = tier block's `mowlib:block_colors` entry (item JSON `dye` default holds the same colour). Recipes: 8 of the tier material around the previous tier. Tiers speed up links only, not upgrades.
- Pedestals' own storages for items and fluids (`Transport/PedestalItemStorage`, `PedestalFluidStorage`, subclasses of MowLib's): bigger stack slots (saved as `bulk_stacks` when a slot is past what an ItemStack can save) and several tanks. Other types use `type.createStorage`.
- Fluids: several tanks per pedestal; read with `findFluid(test)` / `getFluidAmount(fluid)`, never `getResource(0)`. MowLib's `FluidTransportType#dropInWorld` only sees index 0: use `PedestalFluidStorage#dropInWorld` / `#tankHolding`.
- Upgrades (`Items/Upgrades/ItemUpgradeBase`, `api/upgrade/IPedestalUpgrade`): modes pick which transport types are on (`getTransportTypes`), modifiers (speed, range, capacity per type...), work cards, fuel costs, tool rules. `onCollide` runs each operation when the collision augment is fitted (import/magnet pull, void destroys; players are never killed).
- Problems (`api/upgrade/UpgradeProblem`: part + message, `pedestals.problem.<key>`): what stops an upgrade working.
  `IPedestalUpgrade#findProblems` (called once a second in the row, from `refreshProblems`; `ItemUpgradeBase` checks
  redstone, the work card (missing if `needsWorkCard`, wrong type, empty, one corner, out of range, too big; a card the
  upgrade doesn't use), tool (required, about to break) and `needsInventoryBelow`; upgrades add their own and call
  super) plus `BasePedestalBlockEntity#reportProblem` while working (kept a few operations; `useFuel` reports missing
  energy/experience). Per row in `UpgradeRow#problems`, saved/synced as `problems` only when changed; red dust above the
  pedestal while any row has one. The menu draws a red "!" on that part's slot (a work card problem on a hidden card
  slot goes on the upgrade slot), hover = the reasons.
- Pump (`ItemUpgradePump`): area or locations card (area: `ColumnWork` columns, to-bedrock; locations: blocks in turn,
  `location` in upgrade data). Endless sources (`upgrade_pump_infinite_sources`): a card with one waterlogged block, or a
  pool of `upgrade_pump_infinite_source_size` connected sources (flood fill, rechecked every 10 s, kept in upgrade
  data) isn't emptied; each operation makes the tier's `pump_infinite_buckets` (`UpgradeTierValues`; tier 0 =
  `upgrade_pump_infinite_buckets`; 1, 2, 4... 64). Fluid tag `pedestals:pump_finite` never counts.
- Pedestal upgrades (`Items/PedestalUpgrades/PedestalUpgradeItem`, right-click a pedestal with it in either hand): `pedestal_tier_upgrade[_copper..._netherstar]` (`ItemRegistry.PEDESTAL_TIER_UPGRADES`, tier order; plain one = crafting base only) take a pedestal of the tier before up to theirs; `pedestal_upgrade` covers a run of tiers (`TierSpan` in `pedestals:tier_span`, crafted by `Recipes/PedestalUpgradeRecipe`: consecutive tiers, each once, any order). They only work on the tier they start from. `BasePedestalBlockEntity#changeTier` swaps the block; `BasePedestalBlock#shouldChangedStateKeepBlockEntity` makes Minecraft keep the block entity. Icon tint: `ClientSide/PedestalUpgradeTint`.
- Performance (`[performance]` config): `Blocks/Pedestal/UpgradeWork` (one per upgrade row, `pedestal.getWork()`, not saved) picks the positions for super speed upgrades (fertilizer, harvester): only positions with a kind of block they work on, the area reread in slices over `rescan_ticks`, at most `max_work_per_operation` per operation (the next goes on from there), and resting up to `idle_ticks` when nothing was done (magnet too). Without super speed it's one position per operation as before. Timers go through `pedestal.isTurn(ticks)` (staggered by position), never `getGameTime() % n`. `spawnParticles` collects puffs and sends one `Menus/WorkParticlesPayload` per nearby player every 5 ticks. The harvester puts drops into its own pedestal (`insertStacks`, one transaction), the rest drops. Look things up once per operation, not per position.
- Upgrade tiers (`Items/Upgrades/UpgradeTier`, `pedestals:upgrade_tier` component 0-6, absent = 0): one item per upgrade, tier in the component. `Config.UPGRADE_TIERS` (`UpgradeTierValues`, `[upgrade_tiers]`; tier 0 = each upgrade's own base rates): ticks taken off operations, item/fluid/energy/xp(levels) rates. `ItemUpgradeBase#getModifier` derives everything: speed (x `upgrade_furnace_speed_multiplier` for the furnaces via `speedMultiplier()`), super speed (tier >= `upgrade_super_speed_tier`), block capacity (tier item rate / `upgrade_block_capacity_divisor`), capacities (`getRate`: tier rate, or the upgrade's base at tier 0). Range and area = the pedestal's work range. No damage modifier (attacker uses the tool). Tier-up: `Recipes/UpgradeTierRecipe` (`pedestals:upgrade_tier`, CustomRecipe, 8 material around the previous tier, `recipe/upgrade_tiers/`). The Upgrade Base (`UpgradeBaseItem`) has tiers too (`UpgradeTier.canHaveTier`); upgrades are crafted with `Recipes/UpgradeCraftingRecipe` (`pedestals:upgrade_crafting`, shapeless JSON, CustomRecipe matched with NeoForge's `RecipeMatcher`): the result gets the tier of the base/upgrade in the grid (`recipe/upgrades/`).
- Specials (`UpgradeModifiers.SPECIALS`: entity containers, remote storage, bedrock, gentle, treasure, purified, drop chance, knowledge, mending) are stored in `upgrade_modifiers`, set to full by the Upgrade smithing template (`smithing_template_upgrade`; `Recipes/UpgradeSmithingRecipe`, `pedestals:upgrade_smithing`, `recipe/upgrade_smithing/`). Template: dungeon chests (`loot_modifiers/upgrade_template_in_dungeons.json` -> `loot_table/chests/upgrade_template`), 8 diamonds around one -> 2. The modification upgrade and `upgrademodification_global` recipes are gone.
- Upgrade visuals: models `upgrades/pedestal_upgrade` (+ `_modes`: outer ring untinted for transport-mode / reactor frames) = greyscale frame + `pedestal_upgrade_plate` (tintindex 0), `symbols/<name>` overlay (untinted colours) + `symbols_dark/<name>` (black parts stored white, tintindex 1). Item JSON tints: `pedestals:upgrade_tier` (`ClientSide/UpgradeTierTint`; `"symbol": true` = contrast colour). Tier colours: stone, copper, iron, gold, diamond, netherite blocks, purple concrete (`mowlib:block_colors`).
- 1.16 ports: XP Enchanter (work-card power blocks, power capped at 100), Recycler (XP grindstone + recycler, `pedestals:recycling` item data map, paid curse removal), XP Anvil (input pedestals, over-level and conflict recipes, ghost items with labels, pauses on a stuck craft, redstone skips it), Sacrifice upgrade + Enchantment Sacrifice Reactor (`pedestals:reactor_effects` mob-effect data map).
- Blood sacrifices (`Blood/`, config `[blood_sacrifice]`): the sacrifice upgrade has two modes (offhand right-click, `sacrifice_mob` component = blood; the work card type follows the mode). Blood mode = `Items/Upgrades/Pedestal/BloodSacrificing`: an area card; one target mob at a time (glows, held through the `bled_mob` entity attachment `BledMob` in `PedestalAttachments`, which also counts its sacrifices, so the cost belongs to the mob and dies with it). Each sacrifice = 1 heart + the mob's XP + one random drop (picked in advance = comparator signal), each +1 per earlier sacrifice, which also adds 0.5 to its multiplier (so healing the mob pays off). Drops come from the pedestal's own slots, then from what it stands on (`supply`: any item container, another pedestal included, so suppliers can be linked to that one); the offering bonus (2 / 1.5) only counts the pedestal's own slots, and the mob filter block goes under the container. A mob that can't give another heart, or drops nothing, dies with it (powered up, +5000). Can't pay: a mob that already gave is killed for nothing after `kill_delay_seconds`, a fresh one is waited on.
  Item `blood_sacrifice` (`BloodSacrifice` component: all its numbers, fixed when made). `ItemUpgradeBloodReactor`: energy x (rarity + drops + offering + level + variety + bloodlust) x wear, burned over `burn_ticks` (tier ticks x 2 off); the next one follows at once while its energy fits in the storage (one bigger than the whole storage burns once it's empty, and pauses when full); next = the mob burned longest ago, so 11 mobs in turn never wear with `recent_count` 10. Bloodlust (`blood_streak`): each sacrifice in a row +0.05 (max 2) and a tick off the burn (max double speed); stopped, it loses 2 sacrifices' worth per missed burn. The ritual (circle, eye, glyph stream, heartbeat) goes on from the first sacrifice until the bloodlust is back to 0 (`cool` sets `blood_ritual_end`), not just while something burns. The heartbeat's tempo follows the speed (`blood_beat_ticks` / `_phase` / `_from`, worked out the same on both sides). `SacrificeHistory` (recent kinds, wear) is shared with the enchantment reactor.
  Per mob: data map `pedestals:blood_sacrifice` (`MobSacrifice`: rarity, drops in signal order, experience; all optional); drops not listed there are read from the mob's loot table (`MobSacrifices`, cached until reload; listed by hand only where the table has special-kill drops). Entity tag `pedestals:cannot_be_sacrificed`. `BloodLetting` hurts with the damage type `pedestals:blood_sacrifice` (ignores armor... through `data/minecraft/tags/damage_type/`), cancels drops, XP and ender teleports. Never trust what `hurtServer` returns (squid say false).
  Looks (`BloodEffects`): particle `blood_glyph` (`ClientSide/BloodGlyphParticle`), sounds in `sounds.json` built from vanilla events, `ClientSide/RitualCircle` in the pedestal renderer: the circle (spins faster the higher the bloodlust, `blood_heat`) and the eye, which looks at the next sacrifice's pedestal and stays on the last one until there is a next (`blood_next_pos`) (from the synced `blood_*` upgrade data, game times; works in guides with the scene's time; what moves between frames is kept per block entity in `MOTIONS`).
- Augments (`Items/Augments/AugmentType`): no items any more; on/off switches on the pedestal (`EnumSet`, saved as `augment_<key>` booleans; old item-saves load as on) plus `diffuserMode` (0-6). Switched with the menu's three buttons (icons = the old item textures in `textures/item/augments/`, faded when off): `PedestalMenu#clickMenuButton` ids 0-2 toggle, `CYCLE_DIFFUSER` (right-click on the diffuser) next mode. Round robin, particle & render diffuser, collision.
- Sounds: a music disc button under the augments (`PedestalMenu.TOGGLE_SOUNDS`, `hasSounds()`, saved as `sounds_off`; on by default). `Blocks/Pedestal/PedestalSounds` runs each upgrade's tick with a flag set and cancels every server sound meanwhile (`PlayLevelSoundEvent`), so upgrades just call `playSound`. Level events (block breaking, bone meal) make their sound on the clients: `Menus/QuietBlockPayload` tells them the block first (block breaking does it by itself through `BreakBlockEvent`; call `PedestalSounds.beforeLevelEvent` before any other `levelEvent`), `ClientSide/PedestalQuietBlocks` drops it.
- Looking at a pedestal: `ClientSide/PedestalHud` draws its own label (icon + name, all upgrades on one line, non-empty storages) where MowLib's config puts the reading label. MowLib's own is kept away by a block reader that returns an empty `ReadingPaper`; in MowLib's compact mode its label shows icon + name only.
- Anvil / sacrifice recipe costs: ingredients that don't stack (`ItemUpgradeAnvil.isSingle`: tools, armor, potions) are always 1, whatever the level.
- Pedestal menu (`Menus/PedestalMenu`, `PedestalMenus.PEDESTAL` via `IMenuTypeExtension.create`; right-click opens it on the server (useItemOn returns TRY_WITH_EMPTY_HAND -> useWithoutItem) with `player.openMenu(provider, pos)`; sneak = chat summary). Slots: the pedestal's stacks (`PedestalSlots.Storage`, NeoForge `ResourceHandlerSlot` over `PedestalItemStorage::set`, pages of 27, take capped at one normal stack), the 4 parts (`PedestalPart`: upgrade, tool, work card (active only if that row's upgrade uses one or it holds one), filter) per upgrade row (one line of slots per row from `PARTS_Y`, numbered "#n" when there are several; `menu.inventoryY()` / `height()` grow with the rows) through `PedestalPartsContainer` (slot = row * 4 + part; reads/writes the block entity; only the server changes it), then player inventory. Shift-click from the player: parts first, then storage. Screen `ClientSide/PedestalScreen` (`AbstractContainerScreen`, MowLib's `reading_paper`, faded ghost items in empty part slots, augment buttons, gauges for the other storages (`PedestalMenu#gauges`: one per fluid tank, then energy, experience, add-on types; column right of the item grid, tick marks, fluid sprite + tint, hover = `describeStored`; a fluid gauge clicked with a bucket/tank on the cursor -> `clickMenuButton(FLUID_TANK + tank)` fills/empties through MowLib `cursorAccess` + `move`), link list on a second paper with outline toggles). Outlines: `ClientSide/PedestalOutlines` (client state per dimension; `ExtractLevelRenderStateEvent` -> render data, `SubmitCustomGeometryEvent` -> `submitShapeOutline` with `RenderTypes.lines()`).
- Linking (`Items/Tools/LinkingToolItem`, one tool; `tool_linkingtoolbackwards` is an alias of it; made with MowLib's Dual Handed recipe (`data/pedestals/mowlib/dual_handed_recipe/tool_linkingtool.json`: `#c:gems` offhand, stick main hand, right-click a bookshelf; all used up); a crafting remainder (`getCraftingRemainder`, kept with its data) in the pedestal recipe and the Upgrade Base recipe, 8 stone around it): right-click saves a pedestal for one link, sneak + right-click saves it for many (`pedestals:link_sticky`; again / in the air clears), right-click another pedestal links (toggle). Mode = MowLib `IActivatable` (activation key; `mowlib:activated` = Receive From: clicked sends to saved; default Send To: saved sends to clicked). A pair links one way only (`BasePedestalBlockEntity#addLink` removes the reverse; `flipLink` turns it round, both pedestals update). Only the sender stores a link; the menu lists outgoing links plus incoming ones found in `BasePedestalBlockEntity.CLIENT_LOADED` (client set of loaded pedestals, `getClientSenders`). Menu link rows: outline toggle, tint square, direction arrow (flip), coords, red X; actions go through `Menus/PedestalLinkPayload` (registered in `PedestalNetwork`). Beams: `ClientSide/PedestalBeams` while a linking tool is held (beacon-beam render type, `textures/misc/link_beam.png` chevrons sliding sender -> receiver; also saved pedestal <-> hand). Breaking a pedestal removes links to it from loaded pedestals within the largest tier link range (`removeLinksTo`, chunk scan).
- Work range (`BasePedestalBlockEntity#getWorkRange`: the active row's upgrade's range if it takes a work card, else
  the tier's; `getLargestWorkRange` over all rows). Positions out of range are a work card problem (see Problems).
  Each row has a small toggle right of its slots (`PedestalMenu.AREA_TOGGLE_X`): `ClientSide/PedestalWorkAreas` outlines
  that row's card in the world (area box / each location, row colour, red = out of range; client only). `ClientSide/PedestalRangeEdge`: with a linking tool holding a saved pedestal, blocks on the
  range's boundary walls near the player get orange outlines once the player is within 3 blocks of a wall.
- `IPedestalUpgrade#getStatus`: one short line about what an upgrade is doing (client side too, from synced upgrade data), shown on the looking-at label and in the chat summary. Used by the blood reactor ("Bloodlust: +0.65").
- Energy tooltip: `ItemUpgradeBase#appendEnergyUse` (furnaces: FE per cooking tick); FuelCost upgrades (quarry) show
  "Requires Energy: N FE per operation". The creative tab lists every upgrade at every tier.
- The mob filter block under a pedestal (`EntityTargets`) counts for the attacker, fan and blood sacrifices. Plain stone = bats only, and many building blocks are filters: a sacrifice pedestal that leaves every mob out says so (`blood_filtered`; off with `use_mob_filter_block`).
- JEI (optional; `compileOnly` API + `localRuntime` in `build.gradle`, `jei_version`/`jei_version_range` per version,
  optional dependency in `neoforge.mods.toml`). Plugin in `Compat/jei` (only JEI loads it): pages for the
  machine upgrades (material generator, bottler, unbottler, fluid converter: one class each on the shared layout in
  `MachineCategory`) and the attacker/fan mob filters, the Upgrade template recipes on the smithing page
  (`UpgradeSmithingExtension`), per-tier upgrade crafting recipes from the `UpgradeCraftingRecipe`s on the crafting
  page (shaped displays: JEI's factory only builds shaped ones), tier-ups on their own "Upgrade Tiers" page
  (`UpgradeTierCategory`: one display per upgrade per synced `UpgradeTierRecipe`, crafting table catalyst; `getIdentifier` makes bookmarks work, `registerRecipeTransferHandlers` the "+" button), upgrade
  tiers as JEI subtypes (every tier listed; JEI has no collapsible groups), a Dual Handed page (`DualHandedCategory`: every MowLib Dual Handed recipe, the Linking Tool's included, read from the client connection's synced `DualHandedRecipe.KEY` registry), a Blood Sacrifices page (`BloodSacrificeCategory`: one per mob, drops numbered as the comparator signals them; the list comes from the server in `Blood/BloodSacrificesPayload`, sent in `OnDatapackSyncEvent` before the recipes, with plain item lists instead of tags). Recipes reach the client through `Recipes/PedestalRecipeSync` (asks for our types +
  crafting + smithing) and `ClientSide/ClientRecipes` (keeps the RecipeMap).
- Transfer particles: `TransportType#sendTransferParticles` (MowLib's payload); every particle call checks `pedestal.canSpawnParticles()`.
  Upgrade effects (1.20's colours): `ItemUpgradeBase#transferParticles` (import/export, placer/filler, drain, pump) and
  `pedestal.spawnParticles` at the worked block (harvester, hive harvester, fertilizer random ticks, shearer, milker...).
- Guides (MowLib's guide system, `GUIDES.md` in MowLib: hold G over an item in any screen): JSON scenes in
  `assets/pedestals/guides/` (no code), words in `en_us.json` under `guide.pedestals.<scene path>.*`.
  `linkingtool/crafting`, `pedestal/*` (crafting, tiers, storage, upgrades, linking, coloring, augments; shown for every pedestal),
  `upgrades/<name>` (what it does) + `upgrades/<name>/crafting` per upgrade, shared `upgrades/modes`, `upgrades/tiers`,
  `template/using` (all upgrades), `template/finding`, `workcards` (also on MowLib's area/locations cards), `packets`,
  `upgrades/sacrifice_item`, `upgrades/blood_sacrifice`, `upgrades/sacrifice/blood` (the blood mode). A pedestal in a scene is a real block entity: `data` uses its save keys (`upgrade`,
  `storage: {"mowlib:items": {"stacks": [...]}}`...); a `place` step without `data` empties it. Mobs are shown as
  spawn eggs (scenes have no entities). The renderer spins the item by `GuideContext.ticks` so it turns in guides too.
- Pedestal item storage holds one unstackable item (potion) per slot, so potion costs are always 1.
- Not ported: the manifest tool, range boxes in the renderer. Tool cycling in the crafting grid is gone (only the Pedestals-only cycles are left), to be replaced by right-hand swapping; MowLib now has Dual Handed crafting (`recipes/DualHandedRecipe`) if 1.20's in-world recipes come back.

## 26.x notes
- Block entity renderers: `extractRenderState` then `submit`; items via `ItemStackRenderState`. `submitNameTag` draws 0.5 above its point, so use `submitText` with your own billboard for floating labels.
- Transfer API: `ResourceHandler`, `Transaction.openRoot()` (commit or it rolls back), `ResourceHandlerUtil`, `ItemAccess.forPlayerSlot`, `PlayerInventoryWrapper`.
- Wildcard types (`TransportType<?>`) can't be passed into two places that must agree on `R`; use a small `<R extends Resource>` helper method.
- Recipes aren't on the client unless asked: `OnDatapackSyncEvent#sendRecipes(types...)` on the server,
  `RecipesReceivedEvent#getRecipeMap()` on the client (JEI reads it at LOWEST priority).
- Data maps: `DataMapType.builder(...).build()`, registered in `RegisterDataMapTypesEvent`, read with `holder.getData(type)`.
- Payloads: record implementing `CustomPacketPayload` with a `Type` and `StreamCodec`, registered in `RegisterPayloadHandlersEvent`. Don't name a record component `type` (clashes with `type()`).
- Recipes: `RecipeMap` skips inputs whose `isEmpty()` is true; inputs with no items must return false. `getRecipeFor` gives only the first match, which the pedestal may not be able to pay for: `PedestalRecipes.matching` gives them all.
- **On 26.3 a recipe that doesn't parse (an item or fluid id that doesn't exist) stops the whole world from loading** (26.1.2 logs an error and skips it). Recipes for other mods need a `neoforge:registered` condition for every id they use; `mod_loaded` isn't enough.
- Recipe details: `SizedIngredient.NESTED_CODEC` is `{"ingredient","count"}`; `ItemStackTemplate` is `{"id","count","components"}`; `RegistryCodecs` is in `net.minecraft.core.registries.codec`.
- ItemStacks inside upgrade data: `level.registryAccess().createSerializationContext(NbtOps.INSTANCE)`.
- Comparator: block `getAnalogOutputSignal` calls the upgrade's `getComparatorSignal`; call `level.updateNeighbourForOutputSignal` when it changes.
- Player XP: `Player#totalExperience` is unreliable (levels from commands or spent on enchanting/anvils aren't counted); compute it from `experienceLevel` + `experienceProgress`. `giveExperienceLevels(0)` forces an XP bar resync.
- Particles: `TrailParticleOption(target, rgb, duration)`; `sendParticles` with count 0 uses the spread values as velocity.
- `getCraftingRemainder(ItemInstance)` returns an `ItemStackTemplate`.
- Data attachments (extra data on entities, chunks...): `AttachmentType` in `NeoForgeRegistries.ATTACHMENT_TYPES`; `getData` adds the default to what it's asked about, `getExistingDataOrNull` doesn't.
- What a loot table can give isn't readable from code: encode it with `LootTable.DIRECT_CODEC` and read the JSON (`MobSacrifices#readTable`).

## Versions (Stonecutter)
- One set of sources in `src/` builds for every version in `settings.gradle` (`26.3`, `26.1.2`). Each version is a
  Gradle subproject: `versions/<v>/` holds its `gradle.properties` (Minecraft, NeoForge, version range), its build
  output and its `run` folder. `build.gradle` runs once per version (shared folders through `rootProject.file`);
  `stonecutter.gradle` is the root project (active version, the wrapper task). Published as
  `pedestals-<minecraft version>`.
- `src/` is always written for the active version (`stonecutter.active` in `stonecutter.gradle`). Commit with 26.3
  active. Never edit that line by hand: switch with the "stonecutter" Gradle tasks ("Set active project to 26.1.2",
  "Reset active project"), which rewrite `src/` and the line together.
- Other versions build from a converted copy, made automatically: `./gradlew :26.1.2:build`, `:26.1.2:runClient`.
- **Every change must compile for both versions.** Write the 26.3 code, then give 26.1.2 its version:
  - A rename with unique text (a full class name, `Class.method(`, `Enum.VALUE`): a replacement in `build.gradle`'s
    `stonecutter { replacements.string(...) }`, `replace '<older>', '<newer>'` under the version that introduced the
    newer text. Never text that is part of other text (`Blocks.COPPER_BLOCK` is part of the 26.3 call).
  - Anything else: a version comment (`//? if >=26.3 {` ... `//?} else {` ... `//?}`; the inactive side is commented
    out; Stonecutter writes a one-line else as `//code`, which is fine). Full class names in the older code instead of
    switching imports; an import that only exists in one version goes in its own `//? if` line.
  - No datagen package here; if one is added, disable it for `<26.3` in `build.gradle` like MowLib.
  - Look up 26.1.2 APIs in NeoForge's `26.1.x` branch and the primers (`primers/26.2`, `26.3` say what changed since
    26.1; config types are in FancyModLoader: compare how each NeoForge branch registers its own). Don't guess.
- Differences handled so far (26.1.2 side in brackets):
  - Replacements: `RegistryCodecs` package + `holderSet` (26.3) [`net.minecraft.core.RegistryCodecs`,
    `homogeneousList`]; `Minecraft.getInstance().gui.setScreen(` (26.2) [`Minecraft.getInstance().setScreen(`];
    `poseStack.rotate(` (26.3) [`poseStack.mulPose(`]: write rotations as `poseStack.rotate(Axis.YP.rotationDegrees(d))`,
    not 26.3's `rotateDegrees`; `PushReaction.PUSH_PULL/POPPED/IMMOVEABLE` (26.3) [`NORMAL/DESTROY/BLOCK`];
    `ModConfig.Type.LOCAL/SYNCED` (26.3) [`COMMON/SERVER`].
  - Version comments: `PedestalOutlines` (`submitShapeOutline`, 26.2) [`ShapeRenderer.renderShape` into the line
    buffer]; `ItemUpgradeGenerator` fuel (`COOKING_FUEL` component, 26.3) [`fuel.getBurnTime(RecipeType.SMELTING,
    level.fuelValues())`]; `ItemUpgradeFertilizer` (`BonemealSource`, 26.3) [no source argument];
    `PedestalTier.copperBlock()` / `purpleConcrete()` (block collections, 26.2) [`Blocks.COPPER_BLOCK`,
    `Blocks.PURPLE_CONCRETE`]: use these helpers for those blocks.
  - `MobSacrifices` (slimes: `monster.cubemob.AbstractCubeMob`, 26.3) [`monster.Slime`]; loot table tag entries are
    `"items": "#tag"` (26.3) [`"name": "tag"`]. A data map entry for a mob that only exists in one version: give it
    `neoforge:conditions` (`neoforge:registered`), see the sulfur cube in `blood_sacrifice.json`.
  - Loot modifier JSON (`data/*/loot_modifiers/`): 26.3 takes one `"condition": {"type": ...}`, 26.1.2 a list
    `"conditions": [{"condition": ...}]`; write both keys (each version ignores the other's).
  - MowLib's list (CLAUDE.md "Versions (Stonecutter)" there) has more, e.g. `gui.screen()`, `gui.hud`, swings,
    `LightCoordsUtil.getLightCoords`.

## Ideas, not started
- Nothing open.

## MowLib (shared library)
- This mod depends on MowLib (mod id `mowlib`, package `com.mowmaster.mowlib`), bundled with Jar-in-Jar from
  mavenLocal. MowLib builds for two Minecraft versions from one set of sources (Stonecutter: 26.3 and 26.1.2) and
  publishes each under its own name, `com.mowmaster.mowlib:mowlib-26.3` / `mowlib-26.1.2` (the old
  `com.mowmaster.mowlib:mowlib` is gone). build.gradle asks for `name: "mowlib-${minecraft_version}"`, range
  `[0.0.7,1.0.0)`. Source: `Mowmaster/MowLib`, branch `NeoForge-26x`; the version this project builds against is
  the tag matching `prefer` in build.gradle (0.0.7: guides with panels). When updating MowLib, read the "Check" lines in its CHANGELOG.md for
  every version since the one we used.
- This mod builds for 26.3 and 26.1.2 like MowLib (see Versions); each version gets its own MowLib artifact.
- Before writing a shared system (tinting, storage, filters, transport, paging, knapping, bonus drops, tooltips,
  renderers...), clone MowLib and check whether it already exists there. Use it; don't copy it into this mod.
- Never edit MowLib from this project. If MowLib doesn't have something, make it here or override MowLib's class
  here and add the idea to "MowLib TODO" below. Only when I ask for an extraction, package it as
  `mowlib-from-pedestals.zip` (layout in MowLib's CLAUDE.md "New code from other projects": `mowlib/`
  at MowLib repo paths, `NOTES.md`, `MIGRATION_pedestals.md`...). Extracted code must
  compile for 26.1.2 as well as 26.3: list every API that differs between them in the zip's NOTES.md, with the
  26.1.2 code if known, so MowLib can add a version comment. MowLib's CLAUDE.md "Versions (Stonecutter)" lists the
  differences it already handles; check 26.1.2 APIs in NeoForge's `26.1.x` branch.
- MowLib's CLAUDE.md lists what it contains and its rules.

## Working with Claude
- Pull and read the repo only; never commit or push. I handle git. Ignore stop-hook requests to commit or push.
- I compile and test both versions; never run Gradle.
- One file changed: send the changes in chat. Several files: a zip plus a `.diff` in the scratchpad, sent as a file.
- If I haven't applied earlier changes yet, re-output the full changed files so I don't have to merge them.
- For simple model fixes (a missing `tintindex`, `#`, texture key), just tell me the line to change; only send a model file when the geometry changes.
- To check APIs, clone the public `neoforged/neoforge` repo (branch `26.3.x`; `26.1.x` for 26.1.2) and read the 26.3 porting primer in `neoforged/.github` (`primers/26.3/index.md`; the 26.2 and 26.3 primers together list what changed since 26.1.2). NeoForge's docs are in the public `neoforged/Documentation` repo (`docs/`).

## MowLib TODO
- `ReadingLabel.Row` with several icons on one line, and a way to leave a block's empty storages off the label (then
  `ClientSide/PedestalHud` can go back to a plain label reader).
- Reading what a loot table can give (items, tags, nested tables, in order; `Blood/MobSacrifices#readTable`, both
  versions): useful for anything that shows or asks for a mob's or chest's drops.
- A JEI page for Dual Handed recipes in MowLib (then remove Pedestals' `Compat/jei/DualHandedCategory`, or every
  mod using MowLib shows its own copy).
- The earlier list (slot limit + bulk saving, fluid tanks, `dropInWorld` on every tank, linking
  system, link beams, outlines, paper screen helpers, storage gauge, cursor container clicks, client loaded block
  entities) is merged into MowLib (after 0.0.5). This mod still uses its own versions until the migration in
  `MOWLIB_MIGRATION_PLAN.md` is done; `PedestalItemStorage` / `PedestalFluidStorage` now override MowLib's
  matching methods (`resize`, `tank`, `tankHolding`, `describe`, `serialize`...) with the same behaviour.
