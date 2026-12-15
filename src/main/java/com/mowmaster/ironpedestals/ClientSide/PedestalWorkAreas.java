package com.mowmaster.ironpedestals.ClientSide;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mowmaster.ironpedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.ironpedestals.IronPedestalReferences;
import com.mowmaster.mowlib.items.workcards.WorkCardItem;
import com.mowmaster.mowlib.workcard.IWorkCard;
import com.mowmaster.mowlib.workcard.WorkCardType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Outlines of what an upgrade row's work card selects, switched on per row from the pedestal screen (the small box
// right of each row's slots). Client only; nothing is saved or sent. An area card shows its box, a locations (or
// pedestals) card a box round each block. Positions the row's upgrade can't reach (further than its work range)
// are outlined in red, so it's easy to see why something isn't being worked. The outline goes away by itself once
// the pedestal is broken.
// Drawn in the same two steps as PedestalOutlines (see there): ExtractLevelRenderStateEvent works out the boxes,
// SubmitCustomGeometryEvent hands them to the renderer.
@EventBusSubscriber(modid = IronPedestalReferences.MODID, value = Dist.CLIENT)
public final class PedestalWorkAreas
{
    private PedestalWorkAreas() {}

    // One colour per upgrade row (0xAARRGGBB, opaque), and red for out of range
    private static final int[] COLORS = {0xFF55FFFF, 0xFFFFDD33, 0xFF55FF55, 0xFFFF55FF, 0xFF5599FF, 0xFFFF9933};
    public static final int OUT_OF_RANGE = 0xFFFF3333;
    private static final float LINE_WIDTH = 2.5f;
    // A locations card can hold many blocks; more than this aren't outlined (it would only slow the game down)
    private static final int MAX_BOXES = 256;
    // Grown a little so the lines don't flicker against the blocks' own faces
    private static final double GROW = 0.005;
    private static final ContextKey<List<Box>> BOXES = new ContextKey<>(Identifier.fromNamespaceAndPath(IronPedestalReferences.MODID, "work_areas"));

    // Shown rows, per dimension
    private static final Map<ResourceKey<Level>, Set<Shown>> SHOWN = new LinkedHashMap<>();

    private record Shown(BlockPos pedestal, int row) {}

    // One box to draw: where (in world coordinates) and its colour
    private record Box(AABB box, int color) {}

    public static int colorFor(int row)
    {
        return COLORS[Math.floorMod(row, COLORS.length)];
    }

    public static boolean isShown(ResourceKey<Level> dimension, BlockPos pedestal, int row)
    {
        Set<Shown> shown = SHOWN.get(dimension);
        return shown != null && shown.contains(new Shown(pedestal, row));
    }

    // Turns one row's outline on or off; returns whether it's on now
    public static boolean toggle(ResourceKey<Level> dimension, BlockPos pedestal, int row)
    {
        Set<Shown> shown = SHOWN.computeIfAbsent(dimension, key -> new LinkedHashSet<>());
        Shown entry = new Shown(pedestal.immutable(), row);
        if (shown.remove(entry)) return false;
        shown.add(entry);
        return true;
    }

    // ---- Step 1: what to draw ----

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event)
    {
        ClientLevel level = event.getLevel();
        Set<Shown> shown = SHOWN.get(level.dimension());
        // The render state is kept from frame to frame, render data included: with nothing shown, hand it an empty
        // list, or the last boxes would stay on screen after the last toggle is switched off
        if (shown == null || shown.isEmpty())
        {
            event.getRenderState().setRenderData(BOXES, List.of());
            return;
        }
        // A broken pedestal loses its outlines (only checked while its chunk is loaded)
        shown.removeIf(entry -> level.isLoaded(entry.pedestal()) && !(level.getBlockEntity(entry.pedestal()) instanceof BasePedestalBlockEntity));
        List<Box> boxes = new ArrayList<>();
        for (Shown entry : shown)
        {
            if (level.getBlockEntity(entry.pedestal()) instanceof BasePedestalBlockEntity pedestal) addBoxes(pedestal, entry.row(), boxes);
        }
        event.getRenderState().setRenderData(BOXES, boxes);
    }

    // The row's work card (its own, or the first row's it uses), read in that row so the range is its upgrade's
    private static void addBoxes(BasePedestalBlockEntity pedestal, int row, List<Box> boxes)
    {
        ItemStack card = pedestal.inRow(row, pedestal::getWorkCard);
        if (!(card.getItem() instanceof IWorkCard workCard)) return;
        int range = pedestal.inRow(row, pedestal::getWorkRange);
        int color = colorFor(row);
        List<BlockPos> stored = WorkCardItem.getStoredPositions(card);
        if (workCard.getWorkCardType() == WorkCardType.AREA && stored.size() >= 2)
        {
            boolean inRange = pedestal.isInRange(stored.get(0), range) && pedestal.isInRange(stored.get(1), range);
            boxes.add(new Box(AABB.encapsulatingFullBlocks(stored.get(0), stored.get(1)), inRange ? color : OUT_OF_RANGE));
            return;
        }
        // Locations, or an area with only its first corner set
        for (int index = 0; index < stored.size() && index < MAX_BOXES; index++)
        {
            BlockPos pos = stored.get(index);
            boxes.add(new Box(new AABB(pos), pedestal.isInRange(pos, range) ? color : OUT_OF_RANGE));
        }
    }

    // ---- Step 2: hand the lines to the renderer ----

    @SubscribeEvent
    public static void submit(SubmitCustomGeometryEvent event)
    {
        List<Box> boxes = event.getLevelRenderState().getRenderData(BOXES);
        if (boxes == null || boxes.isEmpty()) return;
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        PoseStack poseStack = event.getPoseStack();
        for (Box box : boxes)
        {
            AABB grown = box.box().inflate(GROW);
            // The shape starts at 0,0,0 and the pose stack moves it to the box's corner (relative to the camera).
            // Shapes.create takes any size (Shapes.box only up to one block).
            VoxelShape shape = Shapes.create(0, 0, 0, grown.getXsize(), grown.getYsize(), grown.getZsize());
            poseStack.pushPose();
            poseStack.translate(grown.minX - camera.x, grown.minY - camera.y, grown.minZ - camera.z);
            // Stonecutter: see PedestalOutlines
            //? if >=26.2 {
            event.getSubmitNodeCollector().submitShapeOutline(poseStack, shape, RenderTypes.lines(), box.color(), LINE_WIDTH, false);
            //?} else {
            /*com.mojang.blaze3d.vertex.VertexConsumer lines = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource().getBuffer(RenderTypes.lines());
            net.minecraft.client.renderer.ShapeRenderer.renderShape(poseStack, lines, shape, 0, 0, 0, box.color(), LINE_WIDTH);
            *///?}
            poseStack.popPose();
        }
    }
}
