package com.mowmaster.ironpedestals.ClientSide;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mowmaster.ironpedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.ironpedestals.IronPedestalReferences;
import com.mowmaster.ironpedestals.Items.Tools.LinkingToolItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.ArrayList;
import java.util.List;

// The edge of a pedestal's work range, shown while the player holds a linking tool with that pedestal saved and
// stands close to the edge (or just past it). The work range is a cube of blocks around the pedestal
// (BasePedestalBlockEntity#getWorkRange); work card positions outside it are skipped. For each wall of that cube near
// the player, the blocks just inside it, around where the player is, get an outline: the last blocks a work card
// can use on that side. Air isn't outlined (only blocks you could select are).
//
// Same two steps as PedestalOutlines: ExtractLevelRenderStateEvent works out the outlines (the level can be read
// there), SubmitCustomGeometryEvent draws them.
@EventBusSubscriber(modid = IronPedestalReferences.MODID, value = Dist.CLIENT)
public final class PedestalRangeEdge
{
    private PedestalRangeEdge() {}

    // Show a wall when the player's block is this many blocks or fewer from it (inside or outside the range)
    private static final int NEAR = 3;
    // How far along the wall (each way from the player) the edge blocks are outlined
    private static final int RADIUS = 5;
    private static final int COLOR = 0xFFFFAA00;
    private static final float LINE_WIDTH = 2.0f;
    private static final ContextKey<List<Edge>> EDGES = new ContextKey<>(Identifier.fromNamespaceAndPath(IronPedestalReferences.MODID, "range_edges"));

    private record Edge(BlockPos pos, VoxelShape shape) {}

    // ---- Step 1: what to draw ----

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event)
    {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        ItemStack tool = player.getMainHandItem().getItem() instanceof LinkingToolItem ? player.getMainHandItem() : player.getOffhandItem();
        BlockPos saved = LinkingToolItem.getSelected(tool);
        if (saved == null) return;
        ClientLevel level = event.getLevel();
        if (!(level.getBlockEntity(saved) instanceof BasePedestalBlockEntity pedestal)) return;

        // With several upgrade rows, the one that reaches furthest
        int range = pedestal.getLargestWorkRange();
        BlockPos at = player.blockPosition();
        List<Edge> edges = new ArrayList<>();
        // Direction.values(): the six sides; each one's wall is range blocks from the pedestal along its axis
        for (Direction side : Direction.values())
        {
            Direction.Axis axis = side.getAxis();
            int wall = saved.get(axis) + side.getAxisDirection().getStep() * range;
            // How far the player is from that wall's layer of blocks (negative = past it, out of range)
            int distance = (wall - at.get(axis)) * side.getAxisDirection().getStep();
            if (Math.abs(distance) > NEAR || !nearWall(saved, range, at, axis)) continue;
            addWall(level, saved, range, at, axis, wall, edges);
        }
        if (!edges.isEmpty()) event.getRenderState().setRenderData(EDGES, edges);
    }

    // The player is in front of the wall, not off to one side of the cube: on the other two axes within the range
    // (plus NEAR, so the corner of the cube still shows when standing just past it)
    private static boolean nearWall(BlockPos centre, int range, BlockPos at, Direction.Axis wallAxis)
    {
        for (Direction.Axis axis : Direction.Axis.values())
        {
            if (axis != wallAxis && Math.abs(at.get(axis) - centre.get(axis)) > range + NEAR) return false;
        }
        return true;
    }

    // The blocks of the wall's layer within RADIUS of the player on the other two axes, clamped to the cube
    private static void addWall(ClientLevel level, BlockPos centre, int range, BlockPos at, Direction.Axis wallAxis, int wall, List<Edge> edges)
    {
        // The two axes along the wall (e.g. Y and Z for an X wall)
        Direction.Axis first = wallAxis == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
        Direction.Axis second = wallAxis == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
        int firstLow = Math.max(centre.get(first) - range, at.get(first) - RADIUS);
        int firstHigh = Math.min(centre.get(first) + range, at.get(first) + RADIUS);
        int secondLow = Math.max(centre.get(second) - range, at.get(second) - RADIUS);
        int secondHigh = Math.min(centre.get(second) + range, at.get(second) + RADIUS);
        // MutableBlockPos: one position object changed in place, instead of a new BlockPos per block checked
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // x, y, z by axis (Axis.ordinal(): X = 0, Y = 1, Z = 2)
        int[] xyz = new int[3];
        xyz[wallAxis.ordinal()] = wall;
        for (int a = firstLow; a <= firstHigh; a++)
        {
            for (int b = secondLow; b <= secondHigh; b++)
            {
                xyz[first.ordinal()] = a;
                xyz[second.ordinal()] = b;
                pos.set(xyz[0], xyz[1], xyz[2]);
                if (!level.isLoaded(pos)) continue;
                BlockState state = level.getBlockState(pos);
                if (state.isAir()) continue;
                VoxelShape shape = state.getShape(level, pos);
                edges.add(new Edge(pos.immutable(), shape.isEmpty() ? Shapes.block() : shape));
            }
        }
    }

    // ---- Step 2: hand the lines to the renderer ----

    @SubscribeEvent
    public static void submit(SubmitCustomGeometryEvent event)
    {
        List<Edge> edges = event.getLevelRenderState().getRenderData(EDGES);
        if (edges == null || edges.isEmpty()) return;
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        PoseStack poseStack = event.getPoseStack();
        for (Edge edge : edges)
        {
            poseStack.pushPose();
            poseStack.translate(edge.pos().getX() - camera.x, edge.pos().getY() - camera.y, edge.pos().getZ() - camera.z);
            // Stonecutter: shape outlines became a render feature in 26.2 (see PedestalOutlines)
            //? if >=26.2 {
            event.getSubmitNodeCollector().submitShapeOutline(poseStack, edge.shape(), RenderTypes.lines(), COLOR, LINE_WIDTH, false);
            //?} else {
            /*com.mojang.blaze3d.vertex.VertexConsumer lines = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource().getBuffer(RenderTypes.lines());
            net.minecraft.client.renderer.ShapeRenderer.renderShape(poseStack, lines, edge.shape(), 0, 0, 0, COLOR, LINE_WIDTH);
            *///?}
            poseStack.popPose();
        }
    }
}
