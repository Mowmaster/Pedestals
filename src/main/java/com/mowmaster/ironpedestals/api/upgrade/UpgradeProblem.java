package com.mowmaster.ironpedestals.api.upgrade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mowmaster.ironpedestals.IronPedestalReferences;
import com.mowmaster.ironpedestals.Menus.PedestalPart;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

import java.util.Locale;

// Why an upgrade can't work right now: which of its row's slots it's about (the menu puts a red "!" on that slot) and
// what to tell the player. Upgrades list them in IPedestalUpgrade#findProblems (checked once a second) or report them
// while working with BasePedestalBlockEntity#reportProblem.
// A record compares its fields with equals, and Component has a real equals (same text and arguments), so the
// pedestal can tell when the list really changed and only then sends it to clients.
public record UpgradeProblem(PedestalPart part, Component message)
{
    // The part by its enum name ("WORK_CARD"); an unknown name (a part removed later) reads as the upgrade slot
    private static final Codec<PedestalPart> PART_CODEC = Codec.STRING.xmap(UpgradeProblem::partNamed, part -> part.name());

    public static final Codec<UpgradeProblem> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            PART_CODEC.fieldOf("part").forGetter(UpgradeProblem::part),
            ComponentSerialization.CODEC.fieldOf("message").forGetter(UpgradeProblem::message))
            .apply(instance, UpgradeProblem::new));

    // ironpedestals.problem.<key>, with its arguments
    public static UpgradeProblem of(PedestalPart part, String key, Object... args)
    {
        return new UpgradeProblem(part, Component.translatable(IronPedestalReferences.MODID + ".problem." + key, args));
    }

    private static PedestalPart partNamed(String name)
    {
        for (PedestalPart part : PedestalPart.values())
        {
            if (part.name().equals(name.toUpperCase(Locale.ROOT))) return part;
        }
        return PedestalPart.UPGRADE;
    }
}
