package dev.danya.behindtheglass.home;

import dev.danya.behindtheglass.haunt.HauntData;
import dev.danya.behindtheglass.haunt.PlayerHaunt;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Notices a finished house: when the player stops building for a moment, it looks at what they built. */
public final class HomeFinder {
    /** Long enough to fetch the next stack from a chest, short enough to feel immediate. */
    private static final int QUIET_TICKS = 200;
    private static final int MAX_SPOTS = 32;
    /** One scan can visit thousands of cells. */
    private static final int MAX_SCANS = 6;
    private static final double NEAR_HOME = 32;
    private static final float HOUSE_SCORE = 60;
    /** A house with a bed must win against a shed that was built earlier. */
    private static final float BED_HOUSE_SCORE = 80;

    private record Found(BlockPos seed, HomeLayout layout) {}

    /** Remembers a place worth checking. The check waits until the player is done. */
    static void touched(ServerPlayer player, PlayerHaunt haunt, BlockPos pos) {
        ResourceLocation dimension = player.level().dimension().location();
        if (!dimension.equals(haunt.buildDimension)) haunt.buildSpots.clear();
        haunt.buildDimension = dimension;
        BlockState state = player.level().getBlockState(pos);
        haunt.buildSpots.remove(pos);
        // Doors and beds are the best places to start from, so they are never pushed out by plain blocks.
        if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof BedBlock) haunt.buildSpots.addFirst(pos.immutable());
        else haunt.buildSpots.addLast(pos.immutable());
        if (haunt.buildSpots.size() > MAX_SPOTS) {
            // Forget the oldest plain block, or the oldest door if there is nothing else.
            BlockPos oldest = haunt.buildSpots.stream().filter(p -> !isKeySpot(player, p)).findFirst().orElse(haunt.buildSpots.peekLast());
            haunt.buildSpots.remove(oldest);
        }
        haunt.lastBuild = player.level().getGameTime();
    }

    /** Breaking blocks only matters while building or at home. Otherwise it is mining. */
    static void broke(ServerPlayer player, PlayerHaunt haunt) {
        if (!haunt.buildSpots.isEmpty() || haunt.homeNear(player, NEAR_HOME) != null) haunt.lastBuild = player.level().getGameTime();
    }

    private static boolean isKeySpot(ServerPlayer player, BlockPos pos) {
        BlockState state = player.level().getBlockState(pos);
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof BedBlock;
    }

    /** Returns null while there is nothing to check, otherwise how finished the building is. */
    @Nullable
    public static HomeLayout.Readiness tick(ServerPlayer player, PlayerHaunt haunt) {
        long now = player.level().getGameTime();
        if (haunt.lastBuild < 0 || now - haunt.lastBuild < QUIET_TICKS) return null;
        haunt.lastBuild = -1;
        // Whatever happens below, the known house may have changed too.
        haunt.nextScan = now;
        List<BlockPos> spots = List.copyOf(haunt.buildSpots);
        haunt.buildSpots.clear();
        if (spots.isEmpty() || !player.level().dimension().location().equals(haunt.buildDimension)) return null;
        return check(player, haunt, spots);
    }

    /** Somebody else built it, and this player lives there too. */
    static boolean settle(ServerPlayer player, PlayerHaunt haunt) {
        return check(player, haunt, List.of()) == HomeLayout.Readiness.READY;
    }

    private static HomeLayout.Readiness check(ServerPlayer player, PlayerHaunt haunt, List<BlockPos> spots) {
        ServerLevel level = player.serverLevel();
        List<BlockPos> seeds = new ArrayList<>();
        seeds.add(player.blockPosition());
        for (BlockPos spot : spots) {
            seeds.add(spot);
            for (Direction dir : Direction.values()) seeds.add(spot.relative(dir));
        }

        HomeLayout.Readiness best = HomeLayout.Readiness.NOT_CLOSED;
        Found house = null;
        List<HomeLayout> scanned = new ArrayList<>();
        for (BlockPos seed : seeds) {
            if (scanned.size() >= MAX_SCANS) break;
            if (scanned.stream().anyMatch(l -> l.interior().contains(seed.asLong())) || !HomeScanner.isIndoors(level, seed)) continue;
            HomeLayout layout = HomeScanner.scan(level, seed);
            if (layout == null) continue;
            scanned.add(layout);
            HomeLayout.Readiness readiness = layout.readiness();
            if (readiness.compareTo(best) > 0) best = readiness;
            if (readiness == HomeLayout.Readiness.READY && (house == null || layout.quality() > house.layout.quality())) house = new Found(seed, layout);
        }
        if (house != null) moveIn(player, haunt, house);
        return best;
    }

    private static void moveIn(ServerPlayer player, PlayerHaunt haunt, Found house) {
        ServerLevel level = player.serverLevel();
        HomeCandidate home = haunt.candidateAt(player, house.seed, true);
        if (home.house && home.lastInside != null && !house.layout.contains(home.lastInside)) {
            // Another house is already known right here. A new shed in the garden must not replace it.
            HomeLayout known = HomeScanner.scan(level, home.lastInside);
            if (known != null && known.readiness() == HomeLayout.Readiness.READY && known.quality() >= house.layout.quality()) return;
        }
        BlockPos floor = HomeScanner.floorBelow(level, house.seed);
        home.center = house.layout.contains(floor) ? floor.immutable() : house.seed.immutable();
        home.lastInside = home.center;
        home.house = true;
        home.hasBed |= house.layout.bed();
        home.score = Math.max(home.score, house.layout.bed() ? BED_HOUSE_SCORE : HOUSE_SCORE);
        HauntData.get(player.server).setDirty();
    }

    private HomeFinder() {}
}
