package com.mowmaster.pedestals.Blood;

import com.mowmaster.pedestals.PedestalReferences;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;

// Takes blood (health) from mobs for the sacrifice upgrade, with a damage type of its own. Damage types are JSON files
// since 1.19.4 (data/pedestals/damage_type/blood_sacrifice.json); what they ignore is set with tags
// (data/minecraft/tags/damage_type/bypasses_armor.json and so on: this one ignores armor, effects, enchantments and the
// short time a mob can't be hurt again).
// A mob killed this way drops neither items nor experience.
@EventBusSubscriber(modid = PedestalReferences.MODID)
public final class BloodLetting
{
    private BloodLetting() {}

    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "blood_sacrifice"));

    // Server thread only: a mob is being bled right now
    private static boolean bleeding;

    public static DamageSource source(ServerLevel level)
    {
        return level.damageSources().source(DAMAGE);
    }

    // Hurts the mob so it has "left" health left (0 or less: it dies). false if it couldn't be hurt (another mod protects
    // it, for example), and then nothing was taken. try/finally: the flag is cleared even if something throws.
    public static boolean bleed(ServerLevel level, Mob mob, float left)
    {
        bleeding = true;
        try
        {
            if (left <= 0) mob.skipDropExperience();
            // Real damage, so there's the red flash, the mob's own hurt or death sound, and other mods notice
            DamageSource source = source(level);
            boolean hurt = mob.hurtServer(level, source, left <= 0 ? Float.MAX_VALUE : mob.getHealth() - left);
            // Some mobs answer false although they were hurt (squid, unless somebody hit them): then this was still the
            // last thing that hurt it
            if (!hurt && mob.getLastDamageSource() != source) return false;
            // Exactly that much, whatever tricks the mob has (an armadillo's shell halves damage, absorption takes it first)
            if (left > 0 && mob.isAlive()) mob.setHealth(left);
            return true;
        }
        finally
        {
            bleeding = false;
        }
    }

    // HIGHEST: before other mods add their drops to the list
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDrops(LivingDropsEvent event)
    {
        if (event.getSource().is(DAMAGE)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExperience(LivingExperienceDropEvent event)
    {
        if (bleeding) event.setCanceled(true);
    }

    // Endermen teleport away from damage nobody in particular deals, and shulkers when they're nearly dead: not out of a
    // sacrifice
    @SubscribeEvent
    public static void onTeleport(EntityTeleportEvent.EnderEntity event)
    {
        if (bleeding) event.setCanceled(true);
    }
}
