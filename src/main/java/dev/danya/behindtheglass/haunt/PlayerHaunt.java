package dev.danya.behindtheglass.haunt;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.home.HomeCandidate;
import dev.danya.behindtheglass.home.HomeLayout;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** Everything the monsters know about one player. */
public class PlayerHaunt {
    /** A finished house counts as so many blocks closer than a corner with some chests. */
    private static final double NOT_A_HOUSE = 20;

    public final List<HomeCandidate> candidates = new ArrayList<>();
    /** Nights spent with a known home. Decides the phase. */
    public int nights;
    public long lastDay = -1;
    /** Usual time of going to bed (0..24000), or -1. */
    public float bedtime = -1;
    /** Set by the debug command, -1 = automatic. */
    public int forcedPhase = -1;

    // Not saved.
    @Nullable public HomeLayout layout;
    /** True when the last scan failed, so {@link #layout} is an older memory of the house. */
    public boolean scanFailed;
    /** Whose layout that is. Not saved. */
    @Nullable HomeCandidate scanned;
    /** How often the player was seen in the house of a friend. Not saved. */
    public int visits;
    /** Shows the scan to this player, see {@link HouseDebug}. */
    public boolean debug;
    public long nextScan;
    /** Where the player was building since the last check, see HomeFinder. */
    public final ArrayDeque<BlockPos> buildSpots = new ArrayDeque<>();
    @Nullable public ResourceLocation buildDimension;
    /** Game time of the last placed or broken block, or -1 if there is nothing to check. */
    public long lastBuild = -1;
    public long nextEvent = -1;
    public long lastBedtimeVisitDay = -1;
    public boolean sleepRolled;
    /** The player does not want their voice to be used. */
    public boolean voiceOff;
    /** Has got the map from the first diary. */
    public boolean mapGiven;
    /** Seconds in a place of the story. Not saved. */
    int placeTime;
    /** Seconds until something comes in the closed mine. Not saved. */
    int mineTime = -1;
    @Nullable public HauntEvent lastEvent;
    private final Map<BlockPos, Long> recentUses = new HashMap<>();

    /** Phase 0 = home unknown, 1 = signs, 2 = watching, 3 = knocking, 4 = attacks. */
    public int phase() {
        if (this.forcedPhase >= 0) return this.forcedPhase;
        if (this.home() == null) return 0;
        return Math.min(4, 1 + this.nights / HauntConfig.NIGHTS_PER_PHASE.get());
    }

    /** After an attack there is a quieter stretch, so the next one is not routine. */
    public void calmDown() {
        this.nights = Math.min(this.nights, 2 * HauntConfig.NIGHTS_PER_PHASE.get());
    }

    @Nullable
    public HomeCandidate home() {
        return this.candidates.stream().filter(HomeCandidate::isHome).max(Comparator.comparingDouble(c -> c.score)).orElse(null);
    }

    /** The home the player is at right now. That can be another one than the oldest and most used. */
    @Nullable
    public HomeCandidate homeNear(ServerPlayer player, double range) {
        return this.candidates.stream()
                .filter(c -> c.isHome() && c.dimension.equals(player.level().dimension().location()) && c.center.closerThan(player.blockPosition(), range))
                .min(Comparator.comparingDouble(c -> Math.sqrt(c.center.distSqr(player.blockPosition())) + (c.house ? 0 : NOT_A_HOUSE))).orElse(null);
    }

    /** For showing it: the home the player is at, otherwise the most used one. */
    @Nullable
    public HomeCandidate homeFor(ServerPlayer player) {
        HomeCandidate near = this.homeNear(player, 64);
        return near != null ? near : this.home();
    }

    @Nullable
    public HomeCandidate candidateAt(ServerPlayer player, BlockPos pos, boolean create) {
        ResourceLocation dimension = player.level().dimension().location();
        HomeCandidate best = null;
        for (HomeCandidate candidate : this.candidates) {
            if (candidate.matches(dimension, pos) && (best == null || candidate.center.distSqr(pos) < best.center.distSqr(pos))) best = candidate;
        }
        if (best == null && create) {
            if (this.candidates.size() >= 12) {
                this.candidates.remove(this.candidates.stream().min(Comparator.comparingDouble(c -> c.score)).orElseThrow());
            }
            best = new HomeCandidate(dimension, pos.immutable());
            this.candidates.add(best);
        }
        return best;
    }

    /** Clicking the same chest again and again should not make it a home. */
    public boolean countUse(BlockPos pos, long time) {
        this.recentUses.values().removeIf(t -> time - t > 1200);
        return this.recentUses.putIfAbsent(pos.immutable(), time) == null;
    }

    public void learnBedtime(long timeOfDay) {
        this.bedtime = this.bedtime < 0 ? timeOfDay : this.bedtime * 0.6F + timeOfDay * 0.4F;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("nights", this.nights);
        tag.putLong("lastDay", this.lastDay);
        tag.putFloat("bedtime", this.bedtime);
        tag.putInt("forcedPhase", this.forcedPhase);
        tag.putBoolean("voiceOff", this.voiceOff);
        tag.putBoolean("mapGiven", this.mapGiven);
        ListTag list = new ListTag();
        this.candidates.forEach(c -> list.add(c.save()));
        tag.put("homes", list);
        return tag;
    }

    public static PlayerHaunt load(CompoundTag tag) {
        PlayerHaunt haunt = new PlayerHaunt();
        haunt.nights = tag.getInt("nights");
        haunt.lastDay = tag.getLong("lastDay");
        haunt.bedtime = tag.getFloat("bedtime");
        haunt.forcedPhase = tag.getInt("forcedPhase");
        haunt.voiceOff = tag.getBoolean("voiceOff");
        haunt.mapGiven = tag.getBoolean("mapGiven");
        ListTag list = tag.getList("homes", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) haunt.candidates.add(HomeCandidate.load(list.getCompound(i)));
        return haunt;
    }
}
