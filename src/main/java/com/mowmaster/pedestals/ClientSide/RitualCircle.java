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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

// What a running blood sacrifice reactor looks like: a ring of glyphs turning on the ground around it, three blocks
// across, and an eye over it that looks at the pedestal whose sacrifice is next (until there is one: at the last). Both
// flare up when a sacrifice is consumed and throb with the heartbeat. The higher the reactor's bloodlust, the faster the
// heart beats and the circle turns. Once the reactor has cooled down (its bloodlust is back to 0) it all fades away.
// Part of the pedestal's renderer, in its two steps: extract works out what to show from the block entity, submit draws
// it. The times, the bloodlust and what the eye looks at come with the block entity's data
// (ItemUpgradeBloodReactor.Ritual).
public final class RitualCircle
{
    private RitualCircle() {}

    private static final Identifier CIRCLE = Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "textures/misc/blood_circle.png");
    // The eye's lids and rays, and the eyeball in the middle of them
    private static final Identifier SIGIL = Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "textures/misc/blood_sigil.png");
    private static final Identifier EYE = Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "textures/misc/blood_eye.png");
    private static final float FLARE_TICKS = 20;
    // Half the width of each, in blocks (16 pixels to the block, like any block)
    private static final float CIRCLE_RADIUS = 1.5f;
    private static final float SIGIL_RADIUS = 0.5f;
    private static final float EYE_RADIUS = 0.25f;
    private static final float EYE_HEIGHT = 1.55f;          // the middle of the eye, over the block the pedestal stands on
    private static final float TURN_TICKS = 5;              // how long the eye takes to turn to something else; then it holds still
    // Degrees the circle turns each tick, without bloodlust and at its maximum
    private static final float SPIN_LEAST = 0.5f;
    private static final float SPIN_MOST = 5f;

    // One side of the eyeball: which way it faces, its right and its up as seen from outside, its part of the texture
    // (0 = the iris, 1 = the sides, 2 = the back), and how bright it is (like the sides of a block)
    private record Side(Vector3fc normal, Vector3fc right, Vector3fc up, int tile, float shade) {}
    // The eye looks along +z
    private static final List<Side> EYEBALL = List.of(
            new Side(new Vector3f(0, 0, 1), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), 0, 1f),
            new Side(new Vector3f(0, 0, -1), new Vector3f(-1, 0, 0), new Vector3f(0, 1, 0), 2, 0.8f),
            new Side(new Vector3f(1, 0, 0), new Vector3f(0, 0, -1), new Vector3f(0, 1, 0), 1, 0.75f),
            new Side(new Vector3f(-1, 0, 0), new Vector3f(0, 0, 1), new Vector3f(0, 1, 0), 1, 0.75f),
            new Side(new Vector3f(0, 1, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, -1), 1, 0.95f),
            new Side(new Vector3f(0, -1, 0), new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), 1, 0.55f));

    // What moves from frame to frame: how far the circle turned, and where the eye looks (degrees), what at, and where it
    // turned to that from and how long ago. Kept for each pedestal that showed a circle; a WeakHashMap forgets the ones
    // the game no longer uses by itself. Render thread only.
    private static final class Motion
    {
        float circle;
        float yaw;
        float pitch;
        @Nullable BlockPos gaze;
        float fromYaw;
        float fromPitch;
        float turned;
        double time = Double.NaN;   // when it was last moved (NaN = never)
    }
    private static final Map<BasePedestalBlockEntity, Motion> MOTIONS = new WeakHashMap<>();

    // What to draw this frame: how strong (0 = nothing), how far the flare is (0 to 1), and the motion at this moment
    public static final class State
    {
        float strength;
        float flare;
        float circle;
        float yaw;
        float pitch;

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
        return ritual != null && ritual.end() > level.getGameTime() - ItemUpgradeBloodReactor.FADE_OUT_TICKS;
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
        float fade = Math.clamp(Math.min(sinceStart / ItemUpgradeBloodReactor.FADE_IN_TICKS, 1 - sinceEnd / ItemUpgradeBloodReactor.FADE_OUT_TICKS), 0f, 1f);
        if (fade <= 0) return;

        state.flare = Math.clamp(1 - sinceFlare / FLARE_TICKS, 0f, 1f);
        // Seconds since the last heartbeat, counted the way the reactor does (frac: the part after the decimal point)
        float beat = Mth.frac(ritual.beatPhase() + (now - ritual.beatFrom() + part) / ritual.beatTicks()) * ritual.beatTicks() / 20f;
        float throb = Math.max(thump(beat), 0.7f * thump(beat - 0.3f));
        state.strength = fade * Math.min(1, 0.5f + 0.2f * ritual.heat() + 0.3f * throb + 0.6f * state.flare);

        move(state, pedestal, ritual, now, part);
    }

    // One thump of the heart: up at once, then down over a third of a second (seconds since it; before it: nothing)
    private static float thump(float seconds)
    {
        return seconds < 0 ? 0 : Math.max(0, 1 - seconds * 3);
    }

    // Moves the circle and the eye on by the time since the last frame
    private static void move(State state, BasePedestalBlockEntity pedestal, ItemUpgradeBloodReactor.Ritual ritual, long now, float part)
    {
        Motion motion = MOTIONS.computeIfAbsent(pedestal, unknown -> new Motion());
        double time = now + (double) part;
        float passed = Double.isNaN(motion.time) ? 0 : (float) Math.clamp(time - motion.time, 0, 20);
        motion.time = time;
        motion.circle = (motion.circle + passed * Mth.lerp(ritual.heat(), SPIN_LEAST, SPIN_MOST)) % 360;

        if (ritual.gaze() != null)
        {
            // From the eye to what lies on that pedestal. atan2 turns a direction into an angle.
            Vec3 eye = Vec3.atCenterOf(pedestal.getBlockPos()).add(pedestal.getFacing().getUnitVec3().scale(EYE_HEIGHT - 0.5));
            Vec3 look = Vec3.atCenterOf(ritual.gaze()).add(0, 0.5, 0).subtract(eye);
            float yaw = (float) Math.toDegrees(Math.atan2(look.x, look.z));
            float pitch = (float) Math.toDegrees(Math.atan2(-look.y, Math.sqrt(look.x * look.x + look.z * look.z)));
            if (!ritual.gaze().equals(motion.gaze))
            {
                // Something new to look at: it starts to turn there (the very first time it already does)
                motion.turned = motion.gaze == null ? TURN_TICKS : 0;
                motion.gaze = ritual.gaze();
                motion.fromYaw = motion.yaw;
                motion.fromPitch = motion.pitch;
            }
            motion.turned = Math.min(TURN_TICKS, motion.turned + passed);
            // smoothstep: starts and stops gently. wrapDegrees: the short way round.
            float turn = (float) Mth.smoothstep(motion.turned / TURN_TICKS);
            motion.yaw = motion.fromYaw + Mth.wrapDegrees(yaw - motion.fromYaw) * turn;
            motion.pitch = Mth.lerp(turn, motion.fromPitch, pitch);
        }
        state.circle = motion.circle;
        state.yaw = motion.yaw;
        state.pitch = motion.pitch;
    }

    // The circle. poseStack: at the block's corner, turned the way the pedestal faces, so "the ground" is what it stands on.
    public static void submitCircle(State state, PoseStack poseStack, SubmitNodeCollector collector)
    {
        if (state.isEmpty()) return;
        // ARGB.white(alpha): the texture's own colours, this see-through
        int color = ARGB.white(Math.min(1, state.strength));
        poseStack.pushPose();
        poseStack.translate(0.5f, 0.02f, 0.5f);
        poseStack.rotate(Axis.YP.rotationDegrees(state.circle));
        // Drawn like a beacon's beam: see-through, and always bright
        collector.submitCustomGeometry(poseStack, RenderTypes.beaconBeam(CIRCLE, true), (pose, buffer) ->
        {
            square(pose, buffer, new Vector3f(), new Vector3f(1, 0, 0), new Vector3f(0, 0, -1), CIRCLE_RADIUS, 0, 1, color);
            square(pose, buffer, new Vector3f(), new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), CIRCLE_RADIUS, 0, 1, color);
        });
        poseStack.popPose();
    }

    // The eye. poseStack: at the block's corner, not turned, as the eye looks in world directions.
    public static void submitEye(State state, Direction facing, PoseStack poseStack, SubmitNodeCollector collector)
    {
        if (state.isEmpty()) return;
        // It opens wide and comes down onto the pedestal as the sacrifice is consumed
        float height = EYE_HEIGHT - 0.5f + 0.35f * state.flare;
        float size = 1 + 0.4f * state.flare;
        float alpha = Math.min(1, state.strength + 0.3f);
        int lids = ARGB.white(Math.min(1, state.strength));
        poseStack.pushPose();
        poseStack.translate(0.5f + facing.getStepX() * height, 0.5f + facing.getStepY() * height, 0.5f + facing.getStepZ() * height);
        poseStack.rotate(Axis.YP.rotationDegrees(state.yaw));
        poseStack.rotate(Axis.XP.rotationDegrees(state.pitch));
        poseStack.scale(size, size, size);
        // The lids stand upright through the middle of the eyeball, seen from the front and from behind
        collector.submitCustomGeometry(poseStack, RenderTypes.beaconBeam(SIGIL, true), (pose, buffer) ->
        {
            square(pose, buffer, new Vector3f(), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), SIGIL_RADIUS, 0, 1, lids);
            square(pose, buffer, new Vector3f(), new Vector3f(-1, 0, 0), new Vector3f(0, 1, 0), SIGIL_RADIUS, 0, 1, lids);
        });
        // Only the sides facing the camera are drawn (the others would be seen from their inside), so it looks solid
        collector.submitCustomGeometry(poseStack, RenderTypes.beaconBeam(EYE, true), (pose, buffer) ->
        {
            for (Side side : EYEBALL)
            {
                int color = ARGB.colorFromFloat(alpha, side.shade(), side.shade(), side.shade());
                square(pose, buffer, new Vector3f(side.normal()).mul(EYE_RADIUS), side.right(), side.up(), EYE_RADIUS, side.tile() / 3f, (side.tile() + 1) / 3f, color);
            }
        });
        poseStack.popPose();
    }

    // A square around centre, 2 x radius wide, seen from the side where right is to the right and up is up (the corners
    // go anticlockwise from there; from the other side it's invisible). u0 to u1: the part of the texture it shows.
    private static void square(PoseStack.Pose pose, VertexConsumer buffer, Vector3fc centre, Vector3fc right, Vector3fc up, float radius, float u0, float u1, int color)
    {
        corner(pose, buffer, centre, right, up, -radius, radius, u0, 0, color);
        corner(pose, buffer, centre, right, up, -radius, -radius, u0, 1, color);
        corner(pose, buffer, centre, right, up, radius, -radius, u1, 1, color);
        corner(pose, buffer, centre, right, up, radius, radius, u1, 0, color);
    }

    private static void corner(PoseStack.Pose pose, VertexConsumer buffer, Vector3fc centre, Vector3fc right, Vector3fc up, float x, float y, float u, float v, int color)
    {
        buffer.addVertex(pose, centre.x() + right.x() * x + up.x() * y, centre.y() + right.y() * x + up.y() * y, centre.z() + right.z() * x + up.z() * y)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(pose, 0, 1, 0);
    }
}
