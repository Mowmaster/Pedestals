package com.mowmaster.ironpedestals.Items.Upgrades.Pedestal;

import com.mowmaster.mowlib.transport.TransportType;
import com.mowmaster.mowlib.transport.TransportTypes;
import com.mowmaster.mowlib.workcard.WorkCardType;
import com.mowmaster.ironpedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.ironpedestals.Blocks.Pedestal.UpgradeWork;
import com.mowmaster.ironpedestals.Config;
import com.mowmaster.ironpedestals.Items.Upgrades.ItemUpgradeBase;
import com.mowmaster.ironpedestals.Items.Upgrades.UpgradeModifiers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.transfer.resource.Resource;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.Optional;

// Pulls things lying in the work card's area into the pedestal, for every enabled transport type: items, xp orbs and
// bottles o' enchanting, fluid and energy out of items (buckets, batteries), and whatever add-on types absorb.
// One entity per operation, or all of them (up to performance.max_work_per_operation) with the super speed modifier.
public class ItemUpgradeMagnet extends ItemUpgradeBase
{
    public ItemUpgradeMagnet(Properties properties)
    {
        super(properties, UpgradeModifiers.SPEED, UpgradeModifiers.SUPER_SPEED, "upgradexpcapacity", "upgradeenergycapacity");
    }

    @Override
    public boolean usesTransportModes()
    {
        return true;
    }

    @Override
    public WorkCardType getWorkCardType(ItemStack upgrade)
    {
        return WorkCardType.AREA;
    }

    @Override
    protected @Nullable Config.FuelCost getFuelCost()
    {
        return Config.MAGNET_FUEL;
    }

    @Override
    protected void upgradeAction(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        // Nothing to pick up lately: look less often (UpgradeWork)
        UpgradeWork work = pedestal.getWork();
        if (work.resting()) return;
        Optional<AABB> area = pedestal.getWorkArea();
        if (area.isEmpty()) return;
        boolean superSpeed = hasModifier(upgrade, UpgradeModifiers.SUPER_SPEED);

        // Worked out once, not for every entity
        List<TransportType<?>> types = getTransportTypes(upgrade);
        boolean free = isFuelFree();
        int left = superSpeed ? Config.MAX_WORK.getAsInt() : 1;
        boolean worked = false;

        // Anything that isn't alive: item entities, xp orbs, and add-on types' entities
        for (Entity entity : level.getEntities((Entity) null, area.get(), entity -> entity.isAlive() && !(entity instanceof LivingEntity)))
        {
            if (!entity.isAlive()) continue; // merged into one picked up just now
            int distance = free ? 0 : distance(pedestal.getBlockPos(), entity.blockPosition());
            if (!free && !useFuel(pedestal, distance, true)) return;
            boolean taken = false;
            for (TransportType<?> type : types)
            {
                if (!entity.isAlive()) break; // a type took all of it
                taken |= absorb(level, pedestal, upgrade, type, entity);
            }
            if (taken)
            {
                worked = true;
                if (!free) useFuel(pedestal, distance, false);
                pedestal.spawnParticles(level, entity.getX(), entity.getY() + 0.25, entity.getZ(), 0xB4B400);
                if (--left <= 0) break;
            }
        }
        work.finished(worked, getOperationTicks(upgrade));
    }

    private <R extends Resource> boolean absorb(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade,
                                                TransportType<R> type, Entity entity)
    {
        // Items and experience: as much as fits (1.20 had no limit); other types: the import upgrade's rate
        boolean unlimited = type == TransportTypes.ITEMS.get() || type == TransportTypes.EXPERIENCE.get();
        int amount = unlimited ? Integer.MAX_VALUE : getRate(upgrade, type, Config.IMPORT_RATES.get(type, pedestal));
        return type.absorbEntity(level, entity, pedestal.getStorage(type), amount);
    }

    // With the collision augment: also pulls from what touches the pedestal (see ItemUpgradeBase#pullFromTouching)
    @Override
    public void onCollide(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade, List<Entity> touching)
    {
        pullFromTouching(level, pedestal, upgrade, touching);
    }
}
