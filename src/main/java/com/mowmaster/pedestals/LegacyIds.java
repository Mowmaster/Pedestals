package com.mowmaster.pedestals;

import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Before its release this mod was called "ironpedestals". Worlds played with those versions still have that in their
// saves, so every id gets an alias: ironpedestals:<name> loads as pedestals:<name>.
// (Config files aren't ids: rename config/ironpedestals-*.toml to pedestals-*.toml to keep settings.)
public final class LegacyIds
{
    private LegacyIds() {}

    public static final String OLD_MODID = "ironpedestals";

    public static Identifier old(String path)
    {
        return Identifier.fromNamespaceAndPath(OLD_MODID, path);
    }

    // Both names this mod has had for something that now lives somewhere else (MowLib)
    public static <T> void moved(DeferredRegister<T> register, String path, Identifier now)
    {
        register.addAlias(Identifier.fromNamespaceAndPath(PedestalReferences.MODID, path), now);
        register.addAlias(old(path), now);
    }

    // Everything in a register, under its old name. Call it once all of its entries are added, before registering it.
    public static <T> void aliasAll(DeferredRegister<T> register)
    {
        for (DeferredHolder<T, ? extends T> entry : register.getEntries()) register.addAlias(old(entry.getId().getPath()), entry.getId());
    }
}
