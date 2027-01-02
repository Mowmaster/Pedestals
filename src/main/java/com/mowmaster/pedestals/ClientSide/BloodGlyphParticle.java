package com.mowmaster.pedestals.ClientSide;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

// The blood reactor's glyph: starts on the ritual circle, winds its way up and round the pedestal, and is drawn into it
// at the end. Spawned at the middle of the pedestal's bottom; the "velocity" it's given is used as the direction and
// distance it starts at. Glows in the dark and fades in and out.
public class BloodGlyphParticle extends SingleQuadParticle
{
    private static final double LEAST_RADIUS = 0.8;
    private static final double MOST_RADIUS = 1.4;
    private static final double TOP = 1.15;          // how far up it goes, in blocks

    private final double centreX;
    private final double bottomY;
    private final double centreZ;
    private final double radius;
    private final double angle;
    private final double turn;                       // how far it goes round in its life, in radians (negative = the other way)
    private final float alpha;

    protected BloodGlyphParticle(ClientLevel level, double x, double y, double z, double offsetX, double offsetZ, TextureAtlasSprite sprite)
    {
        super(level, x, y, z, sprite);
        this.centreX = x;
        this.bottomY = y;
        this.centreZ = z;
        this.radius = Math.clamp(Math.sqrt(offsetX * offsetX + offsetZ * offsetZ), LEAST_RADIUS, MOST_RADIUS);
        this.angle = Math.atan2(offsetZ, offsetX);
        this.turn = Math.PI * (1.2 + random.nextFloat() * 0.8);
        this.alpha = 0.75F + random.nextFloat() * 0.25F;
        this.quadSize = 0.11F + random.nextFloat() * 0.05F;
        this.lifetime = 36 + random.nextInt(18);
        this.hasPhysics = false;
        place(0);
        // No sliding in from the spawn point on its first frame
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        setAlpha(0);
    }

    @Override
    public void tick()
    {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime)
        {
            remove();
            return;
        }
        place((float) age / lifetime);
    }

    // Where it is at this point of its life (0 to 1): round and up at a steady pace, inwards mostly at the end (cubed)
    private void place(float life)
    {
        double at = angle + turn * life;
        double out = radius * (1 - life * life * life);
        setPos(centreX + Math.cos(at) * out, bottomY + 0.1 + (TOP - 0.1) * Mth.smoothstep(life), centreZ + Math.sin(at) * out);
        // In over the first sixth, out over the last
        setAlpha(alpha * Math.clamp(Math.min(life, 1 - life) * 6, 0F, 1F));
    }

    // TRANSLUCENT: drawn see-through, so it can fade
    @Override
    public Layer getLayer()
    {
        return Layer.TRANSLUCENT;
    }

    @Override
    protected int getLightCoords(float partialTick)
    {
        return LightCoordsUtil.FULL_BRIGHT;
    }

    // Makes one for each that the server asks for; sprites are the textures listed in particles/blood_glyph.json
    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType>
    {
        @Override
        public Particle createParticle(SimpleParticleType options, ClientLevel level, double x, double y, double z,
                                       double xSpeed, double ySpeed, double zSpeed, RandomSource random)
        {
            return new BloodGlyphParticle(level, x, y, z, xSpeed, zSpeed, sprites.get(random));
        }
    }
}
