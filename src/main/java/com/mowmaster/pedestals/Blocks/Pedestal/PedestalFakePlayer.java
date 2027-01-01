package com.mowmaster.pedestals.Blocks.Pedestal;

import com.mojang.authlib.GameProfile;
import com.mowmaster.mowlib.util.MowLibFakePlayer;
import com.mowmaster.mowlib.util.MowLibOwner;
import com.mowmaster.pedestals.PedestalStats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

// The "player" a pedestal's upgrades act as when they break, place, use or attack: MowLib's fake player (held tool
// attributes, full-strength attacks) with the upgrade owner's id and name, so protection mods treat it like them.
//
// What it does must not count as something the owner did: NeoForge's FakePlayer already leaves out statistics and
// advancements, and this leaves out kill scoreboards too (awardKillScore). Pedestal work has statistics of its own
// (PedestalStats).
// Other mods may still go by the id or name to give their own rewards. With upgrades_act_as_owner off in the config,
// pedestals act as "[Pedestals]" instead, and nobody can be given credit by mistake.
public class PedestalFakePlayer extends MowLibFakePlayer
{
    // Used when the upgrade has no owner (e.g. put in by another mod's machine). The id comes from the name, so it's
    // the same UUID as before the move to MowLib and claims made for it still match.
    private static final GameProfile DEFAULT_PROFILE = MowLibFakePlayer.profile("[Pedestals]");

    private final @Nullable MowLibOwner owner;
    private final boolean actsAsOwner;
    // Only made when needed: see ownerLookup
    private @Nullable Player ownerLookup;

    public PedestalFakePlayer(ServerLevel level, @Nullable MowLibOwner owner, boolean actsAsOwner)
    {
        super(level, actsAsOwner ? owner : null, DEFAULT_PROFILE);
        this.owner = owner;
        this.actsAsOwner = actsAsOwner;
    }

    // Who put the upgrade in, whoever this acts as (null: nobody)
    public @Nullable MowLibOwner getOwner()
    {
        return owner;
    }

    public boolean actsAsOwner()
    {
        return actsAsOwner;
    }

    // A player with the owner's id, for finding an offline owner's saved statistics
    public Player ownerLookup()
    {
        if (actsAsOwner || owner == null) return this;
        if (ownerLookup == null) ownerLookup = new MowLibFakePlayer(level(), owner, DEFAULT_PROFILE);
        return ownerLookup;
    }

    // Vanilla calls this for a kill: it would add to the kill scoreboards (totalKillCount, playerKillCount, team kills)
    // under this player's name, which is the owner's. So super isn't called; the kill counts as a pedestal's instead.
    @Override
    public void awardKillScore(Entity victim, DamageSource killingBlow)
    {
        if (victim != this) PedestalStats.count(this, PedestalStats.MOBS_KILLED);
    }

    // Statistics aren't counted for fake players; breeding is passed on to the pedestal one, as vanilla only reports
    // it here (when the baby is born, a while after the breeder fed the parents)
    @Override
    public void awardStat(Stat<?> stat, int amount)
    {
        if (stat.equals(Stats.CUSTOM.get(Stats.ANIMALS_BRED))) PedestalStats.count(this, PedestalStats.ANIMALS_BRED);
    }
}
