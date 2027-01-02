package com.mowmaster.pedestals;

import com.mojang.logging.LogUtils;
import com.mowmaster.pedestals.Blocks.BlockRegistry;
import com.mowmaster.pedestals.Blocks.libBlockEntityRegistry;
import com.mowmaster.pedestals.Blood.BloodEffects;
import com.mowmaster.pedestals.Items.ItemRegistry;
import com.mowmaster.pedestals.Items.PedestalDataComponents;
import com.mowmaster.pedestals.QOLHandler.CreativeTabRegistry;
import com.mowmaster.pedestals.Menus.PedestalMenus;
import com.mowmaster.pedestals.Recipes.PedestalRecipes;
import com.mowmaster.pedestals.Transport.PedestalTransportRules;
import com.mowmaster.pedestals.Transport.PedestalTransportTypeAliases;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(PedestalReferences.MODID)
public class Pedestals {
    public static final Logger LOGGER = LogUtils.getLogger();

    // FML passes the mod event bus and container in automatically
    public Pedestals(IEventBus modEventBus, ModContainer modContainer) {
        // Each DeferredRegister has to be hooked to the mod bus, or nothing in it gets registered
        // The transport types themselves are MowLib's (it registers them); this only adds their old ids
        PedestalTransportTypeAliases.register(modEventBus);
        PedestalDataComponents.register(modEventBus);
        // Blocks before items: loading BlockRegistry adds the pedestals' items to ItemRegistry's register, and those need
        // their old ids too (LegacyIds)
        BlockRegistry.register(modEventBus);
        ItemRegistry.register(modEventBus);
        libBlockEntityRegistry.register(modEventBus);
        CreativeTabRegistry.register(modEventBus);
        PedestalRecipes.register(modEventBus);
        PedestalMenus.register(modEventBus);
        PedestalStats.register(modEventBus);
        PedestalAttachments.register(modEventBus);
        BloodEffects.register(modEventBus);

        // Pedestals' numbers for MowLib's types (rates and capacities per tier), once every registry is done
        modEventBus.addListener(FMLCommonSetupEvent.class, event -> PedestalTransportRules.registerBuiltIn());

        modContainer.registerConfig(ModConfig.Type.LOCAL, Config.SPEC);
    }
}
