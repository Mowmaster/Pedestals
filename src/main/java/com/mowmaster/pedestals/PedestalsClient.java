package com.mowmaster.pedestals;

import com.mowmaster.pedestals.Blocks.libBlockEntityRegistry;
import com.mowmaster.pedestals.Blood.BloodEffects;
import com.mowmaster.pedestals.ClientSide.BasePedestalBlockEntityRenderer;
import com.mowmaster.pedestals.ClientSide.BloodGlyphParticle;
import com.mowmaster.pedestals.ClientSide.PedestalScreen;
import com.mowmaster.pedestals.ClientSide.PedestalUpgradeTint;
import com.mowmaster.pedestals.ClientSide.UpgradeTierTint;
import com.mowmaster.pedestals.Menus.PedestalMenus;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = PedestalReferences.MODID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = PedestalReferences.MODID, value = Dist.CLIENT)
public class PedestalsClient {
    public PedestalsClient(ModContainer container) {
        // Allows NeoForge to create a config screen for this mod's configs (Mods screen > Pedestals > Config)
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    // Pedestal tints: MowLibClient registers one tint source per region for every IColorableBlock (pedestals included)
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event)
    {
        event.registerBlockEntityRenderer(libBlockEntityRegistry.PEDESTAL.get(), BasePedestalBlockEntityRenderer::new);
    }

    // The class that moves each of our particles (the textures are in assets/pedestals/particles/<name>.json)
    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event)
    {
        event.registerSpriteSet(BloodEffects.GLYPH.get(), BloodGlyphParticle.Provider::new);
    }

    // Which screen opens for which menu type (the menu itself is registered in PedestalMenus)
    @SubscribeEvent
    public static void registerMenuScreens(RegisterMenuScreensEvent event)
    {
        event.register(PedestalMenus.PEDESTAL.get(), PedestalScreen::new);
    }

    // "pedestals:upgrade_tier": an upgrade's item model tinted by its tier
    @SubscribeEvent
    public static void registerItemTintSources(RegisterColorHandlersEvent.ItemTintSources event)
    {
        event.register(Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "upgrade_tier"), UpgradeTierTint.MAP_CODEC);
        event.register(Identifier.fromNamespaceAndPath(PedestalReferences.MODID, "pedestal_upgrade"), PedestalUpgradeTint.MAP_CODEC);
    }
}
