package com.mowmaster.pedestals;

import com.mowmaster.pedestals.Blood.BledMob;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// NeoForge data attachments (they replace 1.20's capabilities for storing things on entities, chunks...): extra data
// this mod hangs on something it didn't make. Read with entity.getData(TYPE), which gives the default when there's none
// yet, and changed with entity.setData(TYPE, value). serialize(codec): saved with the entity; not sent to clients.
public class PedestalAttachments
{
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, PedestalReferences.MODID);

    // On a mob that's being sacrificed
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<BledMob>> BLED_MOB = ATTACHMENTS.register("bled_mob",
            () -> AttachmentType.builder(() -> BledMob.FRESH).serialize(BledMob.CODEC).build());

    public static void register(IEventBus eventBus)
    {
        ATTACHMENTS.register(eventBus);
    }
}
