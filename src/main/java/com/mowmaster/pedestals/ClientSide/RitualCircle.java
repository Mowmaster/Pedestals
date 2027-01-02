package com.mowmaster.pedestals.ClientSide;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mowmaster.mowlib.guide.client.GuideContext;
import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.pedestals.Items.Upgrades.Pedestal.ItemUpgradeBloodReactor;
import com.mowmaster.pedestals.PedestalReferences;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;

// The circle around a pedestal with a burning blood sacrifice reactor: a ring of glyphs turning on the ground, three
// blocks across, and a smaller sigil above the pedestal turning the other way. Both flare up when a sacrifice is
// consumed and throb with the heartbeat while it burns, then fade.
// Part of the pedestal's renderer, in its two steps: extract works out what to show from the block entity, submit draws
// it. When the circle appeared and ended comes with the block entity's data (ItemUpgradeBloodReactor.Ritual).
public final class RitualCircle
{
    private RitualCircle() {}

    private static final Identifier CIRCLE = Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "textures/misc/blood_circle.png");
    private static final Identifier SIGIL = Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "textures/misc/blood_sigil.png");
    private static final float FADE_TICKS = 12;
    private static final float FLARE_TICKS = 20;
    // Half the width of each, in blocks (the circle's texture is 48 pixels for 3 blocks: the size of any block's pixels)
    public static final float CIRCLE_RADIUS = 1.5f;
    private static final float SIGIL_RADIUS = 0.5f;
    private static final float SIGIL_HEIGHT = 1.55f;

    // What to draw this frame: how strong (0 = nothing), how far the flare is (0 to 1), and how far the circle turned
    public static final class State
    {
        float strength;
        float flare;
        float degrees;

        public boolean isEmpty()
        {
            return strength <= 0;
        }
    }

    // Whether anything of it is still to be seen (the renderer's box has to reach around it then)
    public static boolean isShowing(BasePedestalBlockEntity pedestal)
    {
        Level level = pedestal.getLevel();
        ItemUpgradeBloodReactor.Ritual ritual = level == null ? null : ItemUpgradeBloodReactor.ritual(pedestal);
        return ritual != null && ritual.end() > level.getGameTime() - FADE_TICKS;
    }

    public static void extract(State state, BasePedestalBlockEntity pedestal, float partialTick)
    {
        // The state object is used again every frame, so it always has to be set, also to "nothing"
        state.strength = 0;
        // The particle & render augment hides it along with the upgrade
        ItemUpgradeBloodReactor.Ritual ritual = pedestal.rendersUpgrade() ? ItemUpgradeBloodReactor.ritual(pedestal) : null;
        if (ritual == null) return;

        // Now: the game time in whole ticks, and the part of a tick since then. In a MowLib guide scene (no level there)
        // it's the scene's own time.
        Level level = pedestal.getLevel();
        float sceneTicks = GuideContext.ticks(null, 0);
        long now = level != null ? level.getGameTime() : (long) sceneTicks;
        float part = level != null ? partialTick : sceneTicks - now;
        // Ticks since each. Differences first: a game time is far too large for a float to keep the fractions.
        float sinceStart = now - ritual.start() + part;
        float sinceFlare = now - ritual.flare() + part;
        float sinceEnd = ritual.end() == Long.MAX_VALUE ? 0 : Math.max(0, now - ritual.end() + part);
        float fade = Math.clamp(Math.min(sinceStart, FADE_TICKS - sinceEnd) / FADE_TICKS, 0f, 1f);
        if (fade <= 0) return;

        state.flare = Math.clamp(1 - sinceFlare / FLARE_TICKS, 0f, 1f);
        // The same moment the server plays the heartbeat (BasePedestalBlockEntity#isTurn)
        float beat = (Math.floorMod(now + pedestal.getBlockPos().hashCode(), ItemUpgradeBloodReactor.HEARTBEAT) + part) / 20f;
        float throb = Math.max(thump(beat), 0.7f * thump(beat - 0.3f));
        state.strength = fade * Math.min(1, 0.55f + 0.3f * throb + 0.6f * state.flare);
        state.degrees = (Math.floorMod(now, 720) + part) * 0.5f;
    }

    // One thump of the heart: up at once, then down over a third of a second (seconds since it; before it: nothing)
    private static float thump(float seconds)
    {
        return seconds < 0 ? 0 : Math.max(0, 1 - seconds * 3);
    }

    // poseStack: at the block's corner, turned the way the pedestal faces, so "the ground" is what it stands on
    public static void submit(State state, PoseStack poseStack, SubmitNodeCollector collector)
    {
        if (state.isEmpty()) return;
        // ARGB.white(alpha): the texture's own colours, this see-through
        int color = ARGB.white(Math.min(1, state.strength));
        plate(poseStack, collector, CIRCLE, 0.02f, CIRCLE_RADIUS, state.degrees, color);
        // The sigil comes down onto the pedestal as the sacrifice is consumed
        plate(poseStack, collector, SIGIL, SIGIL_HEIGHT + 0.5f * state.flare, SIGIL_RADIUS * (1 + 0.5f * state.flare), -2 * state.degrees, color);
    }

    // A square lying flat at this height over the middle of the block, turned, and seen from above and below. Drawn
    // like a beacon's beam: see-through, and always bright.
    private static void plate(PoseStack poseStack, SubmitNodeCollector collector, Identifier texture, float height, float radius, float degrees, int color)
    {
        poseStack.pushPose();
        poseStack.translate(0.5f, height, 0.5f);
        poseStack.rotate(Axis.YP.rotationDegrees(degrees));
        collector.submitCustomGeometry(poseStack, RenderTypes.beaconBeam(texture, true), (pose, buffer) -> {
            vertex(pose, buffer, -radius, -radius, 0, 0, color);
            vertex(pose, buffer, -radius, radius, 0, 1, color);
            vertex(pose, buffer, radius, radius, 1, 1, color);
            vertex(pose, buffer, radius, -radius, 1, 0, color);
            // The underside: the corners the other way round
            vertex(pose, buffer, radius, -radius, 1, 0, color);
            vertex(pose, buffer, radius, radius, 1, 1, color);
            vertex(pose, buffer, -radius, radius, 0, 1, color);
            vertex(pose, buffer, -radius, -radius, 0, 0, color);
        });
        poseStack.popPose();
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float z, float u, float v, int color)
    {
        buffer.addVertex(pose, x, 0, z)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(pose, 0, 1, 0);
    }
}
