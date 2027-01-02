package com.mowmaster.pedestals.Menus;

import com.mowmaster.pedestals.Blood.BloodSacrificesPayload;
import com.mowmaster.pedestals.PedestalReferences;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Registers Pedestals' network payloads. The registrar's version must match between client and server, so bump
// it whenever a payload changes. @EventBusSubscriber finds the right bus for the event by itself (this one is on the
// mod bus).
@EventBusSubscriber(modid = PedestalReferences.MODID)
public class PedestalNetwork
{
    private static final String VERSION = "4";

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event)
    {
        PayloadRegistrar registrar = event.registrar(VERSION);
        // Client -> server
        registrar.playToServer(PedestalLinkPayload.TYPE, PedestalLinkPayload.STREAM_CODEC, PedestalLinkPayload::handle);
        // Server -> client
        registrar.playToClient(QuietBlockPayload.TYPE, QuietBlockPayload.STREAM_CODEC, QuietBlockPayload::handle);
        registrar.playToClient(WorkParticlesPayload.TYPE, WorkParticlesPayload.STREAM_CODEC, WorkParticlesPayload::handle);
        registrar.playToClient(BloodSacrificesPayload.TYPE, BloodSacrificesPayload.STREAM_CODEC, BloodSacrificesPayload::handle);
    }
}
