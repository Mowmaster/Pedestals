package com.mowmaster.ironpedestals.ClientSide;

import com.mowmaster.ironpedestals.Blocks.Pedestal.PedestalSounds;
import com.mowmaster.ironpedestals.IronPedestalReferences;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

// Drops the block breaking and bone meal sounds of pedestals with their sounds off (see PedestalSounds). NeoForge's
// PlaySoundEvent is fired for every sound about to play on this client; setting its sound to null plays nothing.
@EventBusSubscriber(modid = IronPedestalReferences.MODID, value = Dist.CLIENT)
public final class PedestalQuietBlocks
{
    private PedestalQuietBlocks() {}

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event)
    {
        SoundInstance sound = event.getSound();
        if (sound == null || sound.getSource() != SoundSource.BLOCKS) return;
        if (PedestalSounds.takeQuiet(BlockPos.containing(sound.getX(), sound.getY(), sound.getZ()))) event.setSound(null);
    }
}
