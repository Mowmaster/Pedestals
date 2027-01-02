package com.mowmaster.pedestals.ClientSide;

import com.mowmaster.pedestals.Blocks.Pedestal.BasePedestalBlockEntity;
import com.mowmaster.pedestals.PedestalReferences;
import com.mowmaster.mowlib.MowLibReferences;
import com.mowmaster.mowlib.client.HudAnchor;
import com.mowmaster.mowlib.client.MowLibClientConfig;
import com.mowmaster.mowlib.client.reading.ReadingHud;
import com.mowmaster.mowlib.reading.ReadingContext;
import com.mowmaster.mowlib.reading.ReadingLabel;
import com.mowmaster.mowlib.reading.ReadingPaper;
import com.mowmaster.mowlib.reading.ReadingPapers;
import com.mowmaster.mowlib.reading.ReadingRegistry;
import com.mowmaster.mowlib.reading.ReadingSight;
import com.mowmaster.mowlib.transport.TransportStorage;
import com.mowmaster.mowlib.transport.TransportType;
import com.mowmaster.mowlib.transport.TransportTypes;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.transfer.resource.Resource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// The label at the top of the screen while looking at a pedestal, instead of MowLib's own (ReadingHud): the pedestal's
// icon and name, every upgrade in it as an icon on one line, then what its other storages hold (empty tanks left out).
// MowLib's label can't show several icons on a line, so this draws its own, on the same paper and where MowLib's client
// config puts it, and only when MowLib would show one (the player can read, F1 not pressed, the label switched on).
// MowLib's compact mode keeps MowLib's label: just the icon and name.
// Everything shown comes from the client's copy of the pedestal, so the server isn't asked.
@EventBusSubscriber(modid = PedestalReferences.MODID, value = Dist.CLIENT)
public final class PedestalHud
{
    private PedestalHud() {}

    private static final Identifier LAYER = Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "pedestal_hud");
    private static final Identifier LABEL = MowLibReferences.id("reading_label");
    private static final int INK = 0xFF3B2A1A;
    private static final int PADDING = 5;
    private static final int ICON = 16;
    private static final int ICON_STEP = 17;
    private static final int LINE_HEIGHT = 9;

    // ---- Keeping MowLib's label away ----

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event)
    {
        ReadingRegistry.addBlockReader(PedestalHud::readPaper);
        ReadingRegistry.addCompactReader(PedestalHud::readCompact);
    }

    // A block with a paper never gets MowLib's label, and a paper without lines isn't drawn. A held item's paper (a
    // paged item...) normally gives way to a looked-at block's, so it's passed on here.
    private static @Nullable ReadingPaper readPaper(ReadingContext context)
    {
        if (!(context.blockEntity() instanceof BasePedestalBlockEntity)) return null;
        for (InteractionHand hand : InteractionHand.values())
        {
            ItemStack held = context.player().getItemInHand(hand);
            if (ReadingHud.showsHeld(context.player(), held)) return ReadingPapers.item(held, context.level(), context.player());
        }
        return ReadingPaper.of(List.of());
    }

    private static @Nullable ReadingLabel readCompact(ReadingContext context)
    {
        if (!(context.blockEntity() instanceof BasePedestalBlockEntity)) return null;
        return ReadingLabel.of(new ItemStack(context.state().getBlock()), context.state().getBlock().getName());
    }

    // ---- Drawing ----

    @SubscribeEvent
    public static void registerLayer(RegisterGuiLayersEvent event)
    {
        // A GUI layer: drawn every frame over the world, here just under the chat (like MowLib's)
        event.registerBelow(VanillaGuiLayers.CHAT, LAYER, PedestalHud::render);
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker)
    {
        Minecraft minecraft = Minecraft.getInstance();
        // F1. Stonecutter: before 26.2 that was the hideGui option
        //? if >=26.2 {
        if (minecraft.gui.hud.isHidden()) return;
        //?} else {
        /*if (minecraft.options.hideGui) return;
        *///?}
        if (minecraft.player == null || minecraft.level == null) return;
        if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        if (!(minecraft.level.getBlockEntity(hit.getBlockPos()) instanceof BasePedestalBlockEntity pedestal)) return;
        if (ReadingHud.isCompact() || !MowLibClientConfig.LABEL_ENABLED.get() || !ReadingSight.canRead(minecraft.player)) return;

        List<ItemStack> upgrades = new ArrayList<>();
        for (int row = 0; row < pedestal.getUpgradeRowCount(); row++)
        {
            if (!pedestal.getUpgrade(row).isEmpty()) upgrades.add(pedestal.getUpgrade(row));
        }
        List<FormattedCharSequence> lines = new ArrayList<>();
        // What the upgrades say they're doing (the blood reactor's bloodlust)
        for (int row = 0; row < pedestal.getUpgradeRowCount(); row++)
        {
            Component status = pedestal.getUpgradeStatus(row);
            if (status != null) lines.add(ReadingHud.ink(status).getVisualOrderText());
        }
        if (MowLibClientConfig.LABEL_AMOUNTS.get())
        {
            for (TransportType<?> type : TransportTypes.REGISTRY)
            {
                if (type != TransportTypes.ITEMS.get()) addStored(pedestal, type, lines);
            }
        }
        draw(graphics, minecraft.font, new ItemStack(pedestal.getBlockState().getBlock()), pedestal.getBlockState().getBlock().getName(), upgrades, lines);
    }

    // "Water: 1000 mB / 32000 mB" for each tank (or other storage) with something in it.
    // A generic helper so the storage's resource and the type agree on R.
    private static <R extends Resource> void addStored(BasePedestalBlockEntity pedestal, TransportType<R> type, List<FormattedCharSequence> lines)
    {
        TransportStorage<R> storage = pedestal.getStorage(type);
        if (storage == null) return;
        for (int index = 0; index < storage.size(); index++)
        {
            long amount = storage.getAmountAsLong(index);
            if (amount <= 0) continue;
            R resource = storage.getResource(index);
            // ink: MowLib's, darkens colours too pale to read on paper
            lines.add(ReadingHud.ink(type.describeStored(resource, amount, storage.getCapacityAsLong(index, resource))).getVisualOrderText());
        }
    }

    private static void draw(GuiGraphicsExtractor graphics, Font font, ItemStack icon, Component blockName, List<ItemStack> upgrades, List<FormattedCharSequence> lines)
    {
        FormattedCharSequence name = ReadingHud.ink(blockName).getVisualOrderText();
        int width = Math.max(ICON + 4 + font.width(name), upgrades.size() * ICON_STEP - 1);
        for (FormattedCharSequence line : lines) width = Math.max(width, font.width(line));
        width += 2 * PADDING;
        int height = 2 * PADDING + ICON + (upgrades.isEmpty() ? 0 : ICON_STEP) + (lines.isEmpty() ? 0 : 1 + lines.size() * LINE_HEIGHT);

        int screenWidth = graphics.guiWidth(), screenHeight = graphics.guiHeight();
        HudAnchor anchor = MowLibClientConfig.LABEL_ANCHOR.get();
        int left = HudAnchor.keepOnScreen(anchor.x(screenWidth, width) + MowLibClientConfig.LABEL_X.get(), width, screenWidth);
        int top = HudAnchor.keepOnScreen(anchor.y(screenHeight, height) + MowLibClientConfig.LABEL_Y.get(), height, screenHeight);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, LABEL, left, top, width, height);

        int x = left + PADDING;
        int y = top + PADDING;
        graphics.item(icon, x, y);
        // false: no drop shadow (ink has none)
        graphics.text(font, name, x + ICON + 4, y + 4, INK, false);
        y += ICON;
        if (!upgrades.isEmpty())
        {
            y += ICON_STEP - ICON;
            for (int index = 0; index < upgrades.size(); index++) graphics.item(upgrades.get(index), x + index * ICON_STEP, y);
            y += ICON;
        }
        y += 1;
        for (FormattedCharSequence line : lines)
        {
            graphics.text(font, line, x, y, INK, false);
            y += LINE_HEIGHT;
        }
    }
}
