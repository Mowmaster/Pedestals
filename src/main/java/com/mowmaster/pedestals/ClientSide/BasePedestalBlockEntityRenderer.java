package com.mowmaster.pedestals.ClientSide;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mowmaster.mowlib.client.GhostItemRenderer;
import com.mowmaster.mowlib.guide.client.GuideContext;
import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlock;
import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;


// Draws what's on the pedestal, whichever way the pedestal faces:
//  - the stored item spinning on top
//  - the upgrade as a small "coin" on each of the pillar's four sides
//  - the tool lying flat on the top
//  - the circle around a burning blood sacrifice reactor, and the eye over it (RitualCircle)
//  - the upgrade's ghost items (missing inputs): pulsing items with the amount needed above them, over the input
//    pedestals they belong on, or circling this pedestal (drawn by MowLib's GhostItemRenderer)
// 26.x renderers work in two steps (see CrystalBlocks' chest renderer): extractRenderState copies what's needed
// out of the block entity, then submit draws from that copy only.
// Not ported yet from 1.20: several items orbiting, range boxes, render augments, the client render options.
public class BasePedestalBlockEntityRenderer implements BlockEntityRenderer<BasePedestalBlockEntity, BasePedestalBlockEntityRenderer.State>
{
    // Where the coins sit, from 1.20: just outside each face of the pillar (pixels 5 to 11), halfway up it,
    // each turned to face outwards. {x, z, degrees about Y}
    private static final float[][] COIN_SPOTS = {
            {0.5f, 0.3125f, 0f},
            {0.3125f, 0.5f, 90f},
            {0.5f, 0.6875f, 180f},
            {0.6875f, 0.5f, 270f}};
    private static final float COIN_Y = 0.475f;

    private final ItemModelResolver itemModelResolver;
    private final GhostItemRenderer ghostRenderer;

    public BasePedestalBlockEntityRenderer(BlockEntityRendererProvider.Context context)
    {
        this.itemModelResolver = context.itemModelResolver();
        this.ghostRenderer = new GhostItemRenderer(context.itemModelResolver(), context.font());
    }

    @Override
    public State createRenderState()
    {
        return new State();
    }

    @Override
    public void extractRenderState(BasePedestalBlockEntity pedestal, State state, float partialTick, Vec3 cameraPos,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay crumblingOverlay)
    {
        BlockEntityRenderer.super.extractRenderState(pedestal, state, partialTick, cameraPos, crumblingOverlay);
        state.facing = pedestal.getBlockState().getValue(BasePedestalBlock.FACING);
        // 2 degrees a tick, the same speed as 1.20. GuideContext.ticks is the game time (+ partialTick, smooth between
        // ticks), or in a MowLib guide scene (no level there) the scene's time, so the item spins there too.
        state.spin = (GuideContext.ticks(pedestal.getLevel(), partialTick) % 180) * 2f;

        // The last number is a seed for items whose model picks randomly; the position keeps it steady per pedestal
        int seed = (int) pedestal.getBlockPos().asLong();
        // The particle & render augment can hide the item, and the upgrade with the tool
        ItemStack stack = pedestal.rendersItem() ? pedestal.getItemInPedestal() : ItemStack.EMPTY;
        itemModelResolver.updateForTopItem(state.item, stack, ItemDisplayContext.GROUND, pedestal.getLevel(), null, seed);
        // FIXED is the item frame look: flat, full size, no bobbing. 1.20 used it for both of these too.
        // With several upgrade rows, the first row that has an upgrade is shown (its upgrade and tool).
        int row = shownRow(pedestal);
        itemModelResolver.updateForTopItem(state.upgrade, pedestal.rendersUpgrade() ? pedestal.getUpgrade(row) : ItemStack.EMPTY, ItemDisplayContext.FIXED, pedestal.getLevel(), null, seed);
        // Only the inserted tool, not the upgrade's default one (1.20 showed the default too)
        itemModelResolver.updateForTopItem(state.tool, pedestal.rendersUpgrade() ? pedestal.getTool(row) : ItemStack.EMPTY, ItemDisplayContext.FIXED, pedestal.getLevel(), null, seed);

        RitualCircle.extract(state.ritual, pedestal, partialTick);
        ghostRenderer.extract(state.ghosts, pedestal.getAllGhosts(), pedestal.getLevel(), pedestal.getBlockPos(), seed);
    }

    // The first upgrade row with an upgrade in it (0 if none has)
    private static int shownRow(BasePedestalBlockEntity pedestal)
    {
        for (int row = 0; row < pedestal.getUpgradeRowCount(); row++)
        {
            if (!pedestal.getUpgrade(row).isEmpty()) return row;
        }
        return 0;
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera)
    {
        if (state.item.isEmpty() && state.upgrade.isEmpty() && state.tool.isEmpty() && state.ritual.isEmpty() && state.ghosts.isEmpty()) return;

        poseStack.pushPose();
        // Turn the whole block so "up" points the way the pedestal faces (getRotation turns UP onto that direction).
        // Everything below is then placed as if the pedestal stood on the ground.
        poseStack.translate(0.5f, 0.5f, 0.5f);
        poseStack.rotate(state.facing.getRotation());
        poseStack.translate(-0.5f, -0.5f, -0.5f);

        if (!state.item.isEmpty())
        {
            poseStack.pushPose();
            // Just above the top (which is at y 12), three quarters size, spinning
            poseStack.translate(0.5f, 1.0f, 0.5f);
            poseStack.scale(0.75f, 0.75f, 0.75f);
            poseStack.rotate(Axis.YP.rotationDegrees(state.spin));
            state.item.submit(poseStack, submitNodeCollector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }

        if (!state.upgrade.isEmpty())
        {
            for (float[] spot : COIN_SPOTS)
            {
                poseStack.pushPose();
                poseStack.translate(spot[0], COIN_Y, spot[1]);
                poseStack.scale(0.1875f, 0.1875f, 0.1875f);
                poseStack.rotate(Axis.YP.rotationDegrees(spot[2]));
                state.upgrade.submit(poseStack, submitNodeCollector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
                poseStack.popPose();
            }
        }

        if (!state.tool.isEmpty())
        {
            poseStack.pushPose();
            // Lying flat on the top face (y 12), half size, pointing along X
            poseStack.translate(0.5f, 0.75f, 0.5f);
            poseStack.scale(0.5f, 0.5f, 0.5f);
            poseStack.rotate(Axis.YP.rotationDegrees(90f));
            poseStack.rotate(Axis.XP.rotationDegrees(90f));
            state.tool.submit(poseStack, submitNodeCollector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }

        RitualCircle.submitCircle(state.ritual, poseStack, submitNodeCollector);

        poseStack.popPose();

        // The eye looks at a pedestal somewhere in the world, so it isn't turned with this one either
        RitualCircle.submitEye(state.ritual, state.facing, poseStack, submitNodeCollector);

        // Ghosts are drawn in world directions (not turned with the pedestal), so they can face the camera
        ghostRenderer.submit(state.ghosts, state.facing, state.spin, poseStack, submitNodeCollector, camera);
    }

    // Normally just this block and the space above it; with ghosts, out to every pedestal they float over, and with a
    // burning blood sacrifice reactor, around its circle and the eye over it.
    // (A NeoForge addition: renderers are skipped when this box is off screen.)
    @Override
    public AABB getRenderBoundingBox(BasePedestalBlockEntity pedestal)
    {
        AABB box = GhostItemRenderer.boundingBox(pedestal.getBlockPos(), pedestal.getAllGhosts());
        return RitualCircle.isShowing(pedestal) ? box.minmax(new AABB(pedestal.getBlockPos()).inflate(2)) : box;
    }

    public static class State extends BlockEntityRenderState
    {
        final ItemStackRenderState item = new ItemStackRenderState();
        final ItemStackRenderState upgrade = new ItemStackRenderState();
        final ItemStackRenderState tool = new ItemStackRenderState();
        Direction facing = Direction.UP;
        float spin;
        final RitualCircle.State ritual = new RitualCircle.State();
        final GhostItemRenderer.Ghosts ghosts = new GhostItemRenderer.Ghosts();
    }
}
