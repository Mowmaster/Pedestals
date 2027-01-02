package com.mowmaster.pedestals.Items.Upgrades.Pedestal;

import com.mowmaster.mowlib.ghost.GhostItem;
import com.mowmaster.mowlib.transport.AmountResource;
import com.mowmaster.mowlib.transport.ExperienceTransportType;
import com.mowmaster.mowlib.transport.TransportStorage;
import com.mowmaster.mowlib.transport.TransportTypes;
import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.pedestals.Blood.BledMob;
import com.mowmaster.pedestals.Blood.BloodEffects;
import com.mowmaster.pedestals.Blood.BloodLetting;
import com.mowmaster.pedestals.Blood.BloodSacrifice;
import com.mowmaster.pedestals.Blood.MobSacrifices;
import com.mowmaster.pedestals.Config;
import com.mowmaster.pedestals.Items.BloodSacrificeItem;
import com.mowmaster.pedestals.Items.ItemRegistry;
import com.mowmaster.pedestals.Items.Storage.StoragePacketItem;
import com.mowmaster.pedestals.Menus.PedestalPart;
import com.mowmaster.pedestals.PedestalAttachments;
import com.mowmaster.pedestals.PedestalStats;
import com.mowmaster.pedestals.PedestalTags;
import com.mowmaster.pedestals.api.upgrade.UpgradeProblem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

// The sacrifice upgrade's blood mode: makes blood sacrifices, for the blood sacrifice reactor, from the mobs in an area
// work card's area. It bleeds one mob at a time (the glowing one) until that mob is dead, then takes the next. The block
// under the pedestal can limit which mobs, as for the attacker (EntityTargets); when it stands on a container, the block
// under that one.
//
// Each sacrifice takes, at most one per operation and only while the pedestal holds none:
//  - blood: hearts_per_sacrifice hearts of the mob. A mob that couldn't give that much again dies with it, and so does
//    one that drops nothing. Killing it makes the sacrifice powered up (kill_bonus_energy more). Mobs killed here drop
//    nothing.
//  - experience from this pedestal: what the mob is worth, plus one point for every sacrifice it gave before.
//  - drops of that mob: one of its possible drops, picked at random in advance, plus one more for every sacrifice it
//    gave before (drops that don't stack: always one). The comparator shows which: 1 for the first of the mob's drops,
//    up to 15 (the order is in the pedestals:blood_sacrifice data map, or the loot table's; JEI's Blood Sacrifices page
//    lists it). They come from this pedestal's own slots, then from the container it stands on: a chest, or another
//    pedestal (which suppliers can be linked to).
// When it can't pay for a mob's next sacrifice, that mob is killed for nothing after kill_delay_seconds, which starts the
// cost over. A mob that hasn't given any yet isn't touched: the pedestal waits for what it needs.
//
// The sacrifice's multipliers are set when it's made:
//  - the mob's rarity, and 0.1 per possible drop;
//  - the offering: 2 if the pedestal held exactly the drops needed and nothing else, 1.5 if it held more, but only of
//    that drop (none for mobs with a single possible drop, where that's no challenge, or with drops from the container);
//  - the cost level: 0.5 for every sacrifice the mob gave before this one, so healing it to keep it alive pays off.
final class BloodSacrificing
{
    private BloodSacrificing() {}

    private static final String TARGET = "blood_target";    // the mob's UUID
    private static final String DROP = "blood_drop";        // which of its drops the next sacrifice takes (0 = the first)
    private static final String UNPAID = "blood_unpaid";    // for how many ticks of work the next one couldn't be paid for
    // How long a mob that couldn't be hurt (another mod protects it) is left alone by every sacrifice pedestal
    private static final int PROTECTED_TICKS = 600;

    // What the next sacrifice takes: a drop (null if the mob has none) and how many of it, and experience points
    private record Cost(@Nullable Ingredient drop, int count, int experience) {}

    static void work(ServerLevel level, BasePedestalBlockEntity pedestal, int operationTicks)
    {
        CompoundTag data = pedestal.getUpgradeData();
        Mob mob = target(level, pedestal, data);
        if (mob == null)
        {
            stop(level, pedestal);
            return;
        }
        MobSacrifices.Info info = MobSacrifices.of(level, mob.getType());
        long now = level.getGameTime();

        // It's this pedestal's, and glows, until a bit after the next operation
        int hold = operationTicks + 40;
        BledMob bled = mob.getData(PedestalAttachments.BLED_MOB).heldBy(pedestal.getBlockPos(), now + hold);
        if (bled.experience() < 0) bled = bled.worth(experienceOf(level, mob, info));
        mob.setData(PedestalAttachments.BLED_MOB, bled);
        // (effect, ticks, level, ambient, particles, icon): only the outline, no swirls
        mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, hold, 0, true, false, false));

        Cost cost = showNext(level, pedestal, data, info, bled);
        if (holdsSacrifice(pedestal))
        {
            // One at a time: the next one waits until this one is taken
            paid(pedestal, data);
            return;
        }
        float taken = healthTaken();
        float offering = offering(pedestal, info, cost);
        // Checked with a stand-in first, as hurting the mob can't be undone
        if (!pay(level, pedestal, cost, sacrifice(mob, info, bled, offering, false), false))
        {
            unpaid(level, pedestal, data, mob, bled, now, operationTicks);
            return;
        }
        paid(pedestal, data);

        boolean last = info.drops().isEmpty() || mob.getHealth() - taken < taken;
        if (!BloodLetting.bleed(level, mob, last ? 0 : mob.getHealth() - taken))
        {
            leave(level, pedestal, data, mob, bled, now);
            return;
        }
        boolean killed = !mob.isAlive();
        pay(level, pedestal, cost, sacrifice(mob, info, bled, offering, killed), true);
        BloodEffects.bleed(level, pedestal, mob, true, killed);
        if (killed)
        {
            PedestalStats.count(pedestal.getFakePlayer(level), PedestalStats.MOBS_KILLED);
            stop(level, pedestal);
            return;
        }
        // The same mob's next one costs more. Show what it needs right away, so there's time to bring it.
        bled = bled.oneMore();
        mob.setData(PedestalAttachments.BLED_MOB, bled);
        data.remove(DROP);
        showNext(level, pedestal, data, info, bled);
    }

    // The comparator: 1 for the first of the mob's drops, up to 15 (0 = no mob, one without drops, or the 16th drop on)
    static int signal(BasePedestalBlockEntity pedestal)
    {
        int drop = pedestal.getUpgradeData().getIntOr(DROP, -1);
        return drop >= 0 && drop < 15 ? drop + 1 : 0;
    }

    // What stops it right now, for the menu's red "!" (asked once a second)
    static void findProblems(ServerLevel level, BasePedestalBlockEntity pedestal, Consumer<UpgradeProblem> problems)
    {
        CompoundTag data = pedestal.getUpgradeData();
        UUID current = data.read(TARGET, UUIDUtil.CODEC).orElse(null);
        Mob mob = current != null && level.getEntity(current) instanceof Mob found ? found : null;
        BledMob bled = mob == null ? null : mob.getExistingDataOrNull(PedestalAttachments.BLED_MOB);
        if (bled == null)
        {
            // There are mobs it could use, but the block under the pedestal leaves them all out: that's easily
            // overlooked (plain stone only picks bats)
            Optional<AABB> area = pedestal.getWorkArea();
            if (area.isEmpty()) return;
            List<Mob> usable = level.getEntitiesOfClass(Mob.class, area.get(), each -> canUse(level, pedestal, each, any -> true));
            if (!usable.isEmpty() && usable.stream().noneMatch(filter(level, pedestal)))
            {
                problems.accept(UpgradeProblem.of(PedestalPart.UPGRADE, "blood_filtered", level.getBlockState(filterPos(level, pedestal)).getBlock().getName()));
            }
            return;
        }
        if (holdsSacrifice(pedestal)) return; // waiting for the reactor, not for anything here
        MobSacrifices.Info info = MobSacrifices.of(level, mob.getType());
        Cost cost = cost(level, info, bled, data.getIntOr(DROP, -1));
        int drops = cost.count() - available(level, pedestal, cost);
        int points = cost.experience() - experience(pedestal).getAmountAsInt(0);
        if (drops > 0) problems.accept(UpgradeProblem.of(PedestalPart.UPGRADE, "blood_no_drops", drops, display(level, cost.drop()).getHoverName()));
        if (points > 0) problems.accept(UpgradeProblem.of(PedestalPart.UPGRADE, "blood_no_experience", points));
        if (drops <= 0 && points <= 0 && !pay(level, pedestal, cost, new ItemStack(ItemRegistry.BLOOD_SACRIFICE.get()), false))
        {
            problems.accept(UpgradeProblem.of(PedestalPart.UPGRADE, "blood_no_room"));
        }
    }

    // ---- The mob ----

    // The mob being bled, as long as it can still be used and stays in the area; else the next one: grown ones first,
    // then the nearest
    private static @Nullable Mob target(ServerLevel level, BasePedestalBlockEntity pedestal, CompoundTag data)
    {
        Optional<AABB> area = pedestal.getWorkArea();
        if (area.isEmpty()) return null;
        Predicate<Entity> filter = filter(level, pedestal);
        UUID current = data.read(TARGET, UUIDUtil.CODEC).orElse(null);
        // "instanceof Mob mob &&": mob can be used in the rest of the condition
        if (current != null && level.getEntity(current) instanceof Mob mob && mob.getBoundingBox().intersects(area.get())
                && canUse(level, pedestal, mob, filter)) return mob;

        Vec3 centre = Vec3.atCenterOf(pedestal.getBlockPos());
        // false sorts before true, so babies come last; the distance decides between the others
        Mob next = level.getEntitiesOfClass(Mob.class, area.get(), mob -> canUse(level, pedestal, mob, filter)).stream()
                .min(Comparator.comparing(Mob::isBaby).thenComparingDouble(mob -> mob.distanceToSqr(centre))).orElse(null);
        if (next == null && current == null) return null;
        forget(level, pedestal, data);
        if (next != null) data.store(TARGET, UUIDUtil.CODEC, next.getUUID());
        return next;
    }

    // The mob filter block under the pedestal (if the config has them count here)
    private static Predicate<Entity> filter(ServerLevel level, BasePedestalBlockEntity pedestal)
    {
        return Config.BLOOD_MOB_FILTER.getAsBoolean() ? EntityTargets.forBlock(level, filterPos(level, pedestal)) : any -> true;
    }

    // Right under the pedestal, or under the container it stands on
    private static BlockPos filterPos(ServerLevel level, BasePedestalBlockEntity pedestal)
    {
        BlockPos below = pedestal.getPosBelow();
        return supply(level, pedestal) == null ? below : below.relative(pedestal.getFacing().getOpposite());
    }

    private static boolean canUse(ServerLevel level, BasePedestalBlockEntity pedestal, Mob mob, Predicate<Entity> filter)
    {
        if (!mob.isAlive() || mob.getHealth() < healthTaken() || mob.isInvulnerableTo(level, BloodLetting.source(level))) return false;
        EntityType<?> type = mob.getType();
        if (type.builtInRegistryHolder().is(PedestalTags.CANNOT_BE_SACRIFICED)) return false;
        // OwnableEntity: pets, horses... (an owner = tamed)
        if (!Config.BLOOD_TAMED.getAsBoolean() && mob instanceof OwnableEntity pet && pet.getOwnerReference() != null) return false;
        // getExistingDataOrNull: getData would give every mob looked at an attachment of its own
        BledMob bled = mob.getExistingDataOrNull(PedestalAttachments.BLED_MOB);
        if (bled != null && bled.isHeldByAnother(pedestal.getBlockPos(), level.getGameTime())) return false;
        return filter.test(mob);
    }

    // What the mob is worth in experience points when killed
    private static int experienceOf(ServerLevel level, Mob mob, MobSacrifices.Info info)
    {
        if (info.experience().isPresent()) return info.experience().get();
        int worth = mob.getExperienceReward(level, null);
        return worth > 0 ? worth : Config.BLOOD_DEFAULT_EXPERIENCE.getAsInt();
    }

    // Half hearts are points of health
    private static float healthTaken()
    {
        return (float) (Config.BLOOD_HEARTS.getAsDouble() * 2);
    }

    // Can't pay for the next sacrifice: a mob that already gave some is killed once that has lasted long enough (time
    // the pedestal spends paused by redstone, or unloaded, doesn't count)
    private static void unpaid(ServerLevel level, BasePedestalBlockEntity pedestal, CompoundTag data, Mob mob, BledMob bled, long now, int operationTicks)
    {
        if (bled.sacrifices() == 0) return;
        int waited = data.getIntOr(UNPAID, 0);
        if (waited < Config.BLOOD_KILL_DELAY.getAsInt() * 20)
        {
            data.putInt(UNPAID, waited + operationTicks);
            pedestal.upgradeDataChanged();
            return;
        }
        if (!BloodLetting.bleed(level, mob, 0))
        {
            leave(level, pedestal, data, mob, bled, now);
            return;
        }
        BloodEffects.bleed(level, pedestal, mob, false, !mob.isAlive());
        if (mob.isAlive()) return; // a totem saved it: once more next time
        PedestalStats.count(pedestal.getFakePlayer(level), PedestalStats.MOBS_KILLED);
        stop(level, pedestal);
    }

    private static void paid(BasePedestalBlockEntity pedestal, CompoundTag data)
    {
        if (!data.contains(UNPAID)) return;
        data.remove(UNPAID);
        pedestal.upgradeDataChanged();
    }

    // Something protects this mob: every sacrifice pedestal leaves it alone for a while, and the next one is used
    private static void leave(ServerLevel level, BasePedestalBlockEntity pedestal, CompoundTag data, Mob mob, BledMob bled, long now)
    {
        mob.setData(PedestalAttachments.BLED_MOB, bled.heldBy(BledMob.NOBODY, now + PROTECTED_TICKS));
        forget(level, pedestal, data);
    }

    // Done with this mob: the next one starts from nothing
    private static void forget(ServerLevel level, BasePedestalBlockEntity pedestal, CompoundTag data)
    {
        boolean signalled = signal(pedestal) > 0;
        data.remove(TARGET);
        data.remove(UNPAID);
        data.remove(DROP);
        pedestal.upgradeDataChanged();
        // Comparators only re-read their signal when told it changed
        if (signalled) level.updateNeighbourForOutputSignal(pedestal.getBlockPos(), pedestal.getBlockState().getBlock());
    }

    // ---- The cost ----

    // Picks the drop the next sacrifice takes, if that isn't done yet, and shows it: the comparator signal, and what the
    // pedestal still lacks as ghost items circling it
    private static Cost showNext(ServerLevel level, BasePedestalBlockEntity pedestal, CompoundTag data, MobSacrifices.Info info, BledMob bled)
    {
        int drop = data.getIntOr(DROP, -1);
        // (past the end: the datapacks changed, and this mob has fewer drops now)
        if (!info.drops().isEmpty() && (drop < 0 || drop >= info.drops().size()))
        {
            drop = level.getRandom().nextInt(info.drops().size());
            setDrop(level, pedestal, data, drop);
        }
        Cost cost = cost(level, info, bled, drop);
        pedestal.setGhosts(ghosts(level, pedestal, cost));
        return cost;
    }

    private static Cost cost(ServerLevel level, MobSacrifices.Info info, BledMob bled, int drop)
    {
        long earlier = bled.sacrifices();
        int experience = (int) Math.min(Integer.MAX_VALUE, bled.experience() + earlier * Config.BLOOD_EXPERIENCE_INCREASE.getAsInt());
        if (drop < 0 || drop >= info.drops().size()) return new Cost(null, 0, experience);
        Ingredient ingredient = info.drops().get(drop);
        boolean single = ItemUpgradeAnvil.isSingle(display(level, ingredient));
        int count = single ? 1 : (int) Math.min(Integer.MAX_VALUE, 1 + earlier * Config.BLOOD_ITEM_INCREASE.getAsInt());
        return new Cost(ingredient, count, experience);
    }

    private static void setDrop(ServerLevel level, BasePedestalBlockEntity pedestal, CompoundTag data, int drop)
    {
        data.putInt(DROP, drop);
        pedestal.upgradeDataChanged();
        level.updateNeighbourForOutputSignal(pedestal.getBlockPos(), pedestal.getBlockState().getBlock());
    }

    // No mob to bleed: no ghosts, no signal
    private static void stop(ServerLevel level, BasePedestalBlockEntity pedestal)
    {
        pedestal.setGhosts(List.of());
        CompoundTag data = pedestal.getUpgradeData();
        if (data.contains(TARGET) || data.contains(DROP)) forget(level, pedestal, data);
    }

    // What the pedestal stands on, if that holds items: a chest, a barrel, another pedestal... (null if it doesn't)
    private static @Nullable ResourceHandler<ItemResource> supply(ServerLevel level, BasePedestalBlockEntity pedestal)
    {
        return level.getCapability(Capabilities.Item.BLOCK, pedestal.getPosBelow(), pedestal.getFacing());
    }

    // Takes the cost out of the pedestal (drops it lacks: out of what it stands on) and puts the sacrifice in, all or
    // nothing. commit = false only checks it.
    private static boolean pay(ServerLevel level, BasePedestalBlockEntity pedestal, Cost cost, ItemStack sacrifice, boolean commit)
    {
        TransportStorage<ItemResource> items = pedestal.getItemStorage();
        try (Transaction transaction = Transaction.openRoot())
        {
            int left = cost.count();
            for (ItemStack stack : cost.drop() == null ? List.<ItemStack>of() : pedestal.getItemStacks())
            {
                if (left <= 0) break;
                if (cost.drop().test(stack)) left -= items.extract(ItemResource.of(stack), Math.min(left, stack.getCount()), transaction);
            }
            ItemResource supplied = ItemResource.EMPTY;
            ResourceHandler<ItemResource> supply = left > 0 ? supply(level, pedestal) : null;
            for (int slot = 0; supply != null && left > 0 && slot < supply.size(); slot++)
            {
                ItemResource resource = supply.getResource(slot);
                if (resource.isEmpty() || !cost.drop().test(resource.toStack(1))) continue;
                int taken = supply.extract(slot, resource, left, transaction);
                if (taken > 0) supplied = resource;
                left -= taken;
            }
            if (left > 0) return false;
            if (cost.experience() > 0 && experience(pedestal).extract(ExperienceTransportType.EXPERIENCE, cost.experience(), transaction) != cost.experience()) return false;
            if (ResourceHandlerUtil.insertStacking(items, ItemResource.of(sacrifice), 1, transaction) != 1) return false;
            if (!commit) return true;
            transaction.commit();
            if (!supplied.isEmpty() && pedestal.canSpawnParticles())
            {
                TransportTypes.ITEMS.get().sendTransferParticles(level, Vec3.atCenterOf(pedestal.getPosBelow()), Vec3.atCenterOf(pedestal.getPosAbove()), supplied);
            }
            return true;
        }
    }

    // How many of the drops it needs the pedestal has, together with what it stands on (it stops counting at enough)
    private static int available(ServerLevel level, BasePedestalBlockEntity pedestal, Cost cost)
    {
        if (cost.drop() == null) return 0;
        long total = 0;
        for (ItemStack stack : pedestal.getItemStacks())
        {
            if (cost.drop().test(stack)) total += stack.getCount();
        }
        ResourceHandler<ItemResource> supply = total < cost.count() ? supply(level, pedestal) : null;
        for (int slot = 0; supply != null && total < cost.count() && slot < supply.size(); slot++)
        {
            ItemResource resource = supply.getResource(slot);
            if (!resource.isEmpty() && cost.drop().test(resource.toStack(1))) total += supply.getAmountAsLong(slot);
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    // What's missing for the next sacrifice, as ghost items circling the pedestal
    private static List<GhostItem> ghosts(ServerLevel level, BasePedestalBlockEntity pedestal, Cost cost)
    {
        List<GhostItem> ghosts = new ArrayList<>();
        int drops = cost.count() - available(level, pedestal, cost);
        if (cost.drop() != null && drops > 0)
        {
            ghosts.add(new GhostItem(Optional.empty(), display(level, cost.drop()), Component.literal("x" + drops), Optional.empty()));
        }
        int points = cost.experience() - experience(pedestal).getAmountAsInt(0);
        if (points > 0)
        {
            StoragePacketItem packet = StoragePacketItem.forType(TransportTypes.EXPERIENCE.get());
            ghosts.add(new GhostItem(Optional.empty(), new ItemStack(packet != null ? packet : Items.EXPERIENCE_BOTTLE),
                    TransportTypes.EXPERIENCE.get().getName(), Optional.of(Component.literal(points + " XP"))));
        }
        return ghosts;
    }

    // ---- The sacrifice ----

    private static ItemStack sacrifice(Mob mob, MobSacrifices.Info info, BledMob bled, float offering, boolean killed)
    {
        float level = (float) (bled.sacrifices() * Config.BLOOD_LEVEL_BONUS.getAsDouble());
        return BloodSacrificeItem.create(new BloodSacrifice(EntityType.getKey(mob.getType()), BloodSacrifice.baseEnergy(killed), killed, info.rarity(), info.dropBonus(), offering, level));
    }

    // Only what's on the pedestal itself counts: with drops from the container under it there's no bonus
    private static float offering(BasePedestalBlockEntity pedestal, MobSacrifices.Info info, Cost cost)
    {
        if (cost.drop() == null || info.drops().size() <= 1) return 0;
        long held = 0;
        for (ItemStack stack : pedestal.getItemStacks())
        {
            if (!cost.drop().test(stack)) return 0;
            held += stack.getCount();
        }
        if (held < cost.count()) return 0;
        return (float) (held == cost.count() ? Config.BLOOD_EXACT_OFFERING.getAsDouble() : Config.BLOOD_PURE_OFFERING.getAsDouble());
    }

    // ---- Small helpers ----

    private static boolean holdsSacrifice(BasePedestalBlockEntity pedestal)
    {
        return pedestal.getItemStacks().stream().anyMatch(stack -> stack.getItem() instanceof BloodSacrificeItem);
    }

    private static TransportStorage<AmountResource> experience(BasePedestalBlockEntity pedestal)
    {
        return pedestal.getStorage(TransportTypes.EXPERIENCE.get());
    }

    // One item standing for the ingredient (the first it takes)
    private static ItemStack display(ServerLevel level, Ingredient ingredient)
    {
        ItemStack stack = ingredient.display().resolveForFirstStack(SlotDisplayContext.fromLevel(level));
        return stack.isEmpty() ? new ItemStack(Items.BARRIER) : stack.copyWithCount(1);
    }
}
