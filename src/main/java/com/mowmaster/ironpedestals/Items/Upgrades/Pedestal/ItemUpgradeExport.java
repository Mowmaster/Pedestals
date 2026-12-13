package com.mowmaster.ironpedestals.Items.Upgrades.Pedestal;

import com.mowmaster.mowlib.transport.TransportType;
import com.mowmaster.mowlib.workcard.WorkCardType;
import com.mowmaster.ironpedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.ironpedestals.Config;
import com.mowmaster.ironpedestals.Items.Upgrades.ItemUpgradeBase;
import com.mowmaster.ironpedestals.Items.Upgrades.UpgradeModifiers;
import com.mowmaster.ironpedestals.api.upgrade.UpgradeProblem;
import com.mowmaster.ironpedestals.Menus.PedestalPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.Nullable;
import java.util.function.Consumer;

// Pushes from the pedestal into the block below, for every enabled transport type. Same modifiers as the import upgrade.
public class ItemUpgradeExport extends ItemUpgradeBase
{
    public ItemUpgradeExport(Properties properties)
    {
        super(properties, UpgradeModifiers.SPEED, UpgradeModifiers.ANY_CAPACITY, UpgradeModifiers.ENTITY_CONTAINERS, UpgradeModifiers.REMOTE_STORAGE);
    }

    @Override
    public boolean usesTransportModes()
    {
        return true;
    }

    @Override
    public @Nullable WorkCardType getWorkCardType(ItemStack upgrade)
    {
        return hasModifier(upgrade, UpgradeModifiers.REMOTE_STORAGE) ? WorkCardType.LOCATIONS : null;
    }

    // Remote storage works with at most 8 locations (more and it does nothing)
    @Override
    public void findProblems(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade, Consumer<UpgradeProblem> problems)
    {
        super.findProblems(level, pedestal, upgrade, problems);
        if (hasModifier(upgrade, UpgradeModifiers.REMOTE_STORAGE) && pedestal.getWorkPositions().size() > ItemUpgradeImport.MAX_REMOTE_LOCATIONS)
        {
            problems.accept(UpgradeProblem.of(PedestalPart.WORK_CARD, "too_many_locations", ItemUpgradeImport.MAX_REMOTE_LOCATIONS));
        }
    }

    @Override
    protected void upgradeAction(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade)
    {
        boolean entities = hasModifier(upgrade, UpgradeModifiers.ENTITY_CONTAINERS);
        for (BlockPos target : ItemUpgradeImport.getTargets(pedestal, upgrade, this))
        {
            // Pedestals are skipped (1.20 behaviour), the other locations still get their turn
            if (level.getBlockEntity(target) instanceof BasePedestalBlockEntity) continue;
            boolean moved = false;
            for (TransportType<?> type : getTransportTypes(upgrade))
            {
                moved |= exportType(level, pedestal, upgrade, type, target, pedestal.getFacing(), entities);
            }
            if (moved) break;
        }
    }

    private <R extends Resource> boolean exportType(ServerLevel level, BasePedestalBlockEntity pedestal, ItemStack upgrade,
                                                    TransportType<R> type, BlockPos target, Direction side, boolean entities)
    {
        ResourceHandler<R> to = findHandler(level, target, side, type, entities);
        if (to == null || pedestal.getStorage(type).isEmpty()) return false;
        int rate = getRate(upgrade, type, Config.EXPORT_RATES.get(type, pedestal));
        try (Transaction transaction = Transaction.openRoot())
        {
            if (type.transfer(pedestal.getStorage(type), to, rate, transaction) <= 0) return false;
            transaction.commit();
            transferParticles(level, pedestal, type, pedestal.getBlockPos(), target, null);
            return true;
        }
    }
}
