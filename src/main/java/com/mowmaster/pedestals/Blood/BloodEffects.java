package com.mowmaster.pedestals.Blood;

import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.pedestals.Config;
import com.mowmaster.pedestals.PedestalReferences;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// How the blood sacrifices and their reactor look and sound: the glyph particle, the sounds, and when they're used.
//   - The glyphs (blood_glyph): assets/pedestals/particles/blood_glyph.json lists the textures (one is picked at
//     random), ClientSide/BloodGlyphParticle moves them.
//   - The sounds: assets/pedestals/sounds.json builds each from vanilla's own sounds, slowed down (a lower pitch), so
//     there are no sound files to ship and resource packs can replace them. A SoundEvent is only the name of one.
//   - The circle round a burning reactor is drawn by the pedestal's renderer (ClientSide/RitualCircle).
// The pedestal's sound switch mutes the sounds (PedestalSounds); the particles follow the particle & render augment and
// the work_particles config.
public final class BloodEffects
{
    private BloodEffects() {}

    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, PedestalReferences.MODID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, PedestalReferences.MODID);

    // SimpleParticleType: a particle without settings of its own. false: hidden when the player turned particles down.
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> GLYPH = PARTICLES.register("blood_glyph", () -> new SimpleParticleType(false));

    // createVariableRangeEvent: heard 16 blocks away at volume 1, less when quieter
    public static final DeferredHolder<SoundEvent, SoundEvent> BLEED = sound("blood_sacrifice.bleed");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIE = sound("blood_sacrifice.die");
    public static final DeferredHolder<SoundEvent, SoundEvent> CONSUME = sound("blood_reactor.consume");
    public static final DeferredHolder<SoundEvent, SoundEvent> HEARTBEAT = sound("blood_reactor.heartbeat");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHISPER = sound("blood_reactor.whisper");

    private static final int BLOOD = 0x9C0A18;

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name)
    {
        return SOUNDS.register(name, SoundEvent::createVariableRangeEvent);
    }

    public static void register(IEventBus eventBus)
    {
        PARTICLES.register(eventBus);
        SOUNDS.register(eventBus);
    }

    // ---- The sacrifice pedestal ----

    // Blood streams from the mob into the pedestal. gave = it was for a sacrifice; killed = the mob died: its soul goes too.
    public static void bleed(ServerLevel level, BasePedestalBlockEntity pedestal, Mob mob, boolean gave, boolean killed)
    {
        float pitch = 0.9F + level.getRandom().nextFloat() * 0.2F;
        if (gave) level.playSound(null, mob.blockPosition(), BLEED.get(), SoundSource.BLOCKS, 0.7F, pitch);
        if (killed) level.playSound(null, mob.blockPosition(), DIE.get(), SoundSource.BLOCKS, 0.8F, pitch);
        if (!shows(pedestal)) return;
        Vec3 from = new Vec3(mob.getX(), mob.getY(0.6), mob.getZ());
        double spread = mob.getBbWidth() * 0.25;
        // sendParticles: what, where, how many, how far apart on each axis, speed. One small packet for all of them, to
        // players within 32 blocks.
        if (gave) level.sendParticles(new TrailParticleOption(topOf(pedestal), BLOOD, 24), from.x, from.y, from.z, 14, spread, mob.getBbHeight() * 0.15, spread, 0);
        if (killed) level.sendParticles(ParticleTypes.SOUL, from.x, from.y, from.z, 5, spread, 0.2, spread, 0.03);
    }

    // ---- The reactor ----

    // A sacrifice starts to burn: it's drawn in from its pedestal, and glyphs close in on the reactor. ticks: how long it
    // will burn; a fast reactor makes less of a show of each. chant: with the sound (that one only plays it now and then).
    public static void consume(ServerLevel level, BasePedestalBlockEntity reactor, BasePedestalBlockEntity source, int ticks, boolean chant)
    {
        if (chant) level.playSound(null, reactor.getBlockPos(), CONSUME.get(), SoundSource.BLOCKS, 0.8F, 1);
        if (!shows(reactor)) return;
        Vec3 from = topOf(source);
        level.sendParticles(new TrailParticleOption(topOf(reactor), BLOOD, 30), from.x, from.y, from.z, Math.clamp(ticks / 4, 6, 16), 0.15, 0.15, 0.15, 0);
        glyphs(level, reactor, Math.clamp(ticks / 6, 2, 14));
    }

    // While the ritual goes on: a thump, a few glyphs with it, and now and then something whispers
    public static void heartbeat(ServerLevel level, BasePedestalBlockEntity reactor)
    {
        level.playSound(null, reactor.getBlockPos(), HEARTBEAT.get(), SoundSource.BLOCKS, 0.6F, 1);
        if (level.getRandom().nextInt(5) == 0) level.playSound(null, reactor.getBlockPos(), WHISPER.get(), SoundSource.BLOCKS, 0.5F, 0.9F + level.getRandom().nextFloat() * 0.2F);
        glyphs(level, reactor, 3);
    }

    // The glyphs circle up from the ground around the pedestal and vanish into it (BloodGlyphParticle). The speed is how
    // far out they start: each gets a random direction from it.
    public static void glyphs(ServerLevel level, BasePedestalBlockEntity reactor, int count)
    {
        if (!shows(reactor)) return;
        BlockPos pos = reactor.getBlockPos();
        level.sendParticles(GLYPH.get(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, count, 0, 0, 0, 1);
    }

    private static boolean shows(BasePedestalBlockEntity pedestal)
    {
        return pedestal.canSpawnParticles() && Config.WORK_PARTICLES.getAsBoolean();
    }

    private static Vec3 topOf(BasePedestalBlockEntity pedestal)
    {
        return Vec3.atCenterOf(pedestal.getBlockPos()).add(pedestal.getFacing().getUnitVec3().scale(0.5));
    }
}
