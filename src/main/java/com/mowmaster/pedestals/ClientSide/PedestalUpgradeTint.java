package com.mowmaster.pedestals.ClientSide;

import com.mojang.serialization.MapCodec;
import com.mowmaster.pedestals.Blocks.Pedestal.PedestalTier;
import com.mowmaster.pedestals.Items.PedestalUpgrades.PedestalUpgradeItem;
import com.mowmaster.pedestals.Items.PedestalUpgrades.TierSpan;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

// The pedestal on a pedestal upgrade's icon: the colour of the tier it goes up to (items/pedestal_upgrade.json and
// items/pedestal_tier_upgrade*.json: {"type": "pedestals:pedestal_upgrade"}); stone grey for the plain one.
// Registered in PedestalsClient.
public record PedestalUpgradeTint() implements ItemTintSource
{
    public static final MapCodec<PedestalUpgradeTint> MAP_CODEC = MapCodec.unit(new PedestalUpgradeTint());
    private static final int PLAIN = 0xFFAAAAAA;

    @Override
    public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity)
    {
        TierSpan span = PedestalUpgradeItem.spanOf(stack);
        return span == null ? PLAIN : 0xFF000000 | PedestalTier.values()[span.to()].color();
    }

    @Override
    public MapCodec<PedestalUpgradeTint> type()
    {
        return MAP_CODEC;
    }
}
