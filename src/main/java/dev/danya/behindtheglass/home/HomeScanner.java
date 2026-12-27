package dev.danya.behindtheglass.home;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

/**
 * Finds out what is "inside" with a flood fill that starts next to the player and stops at walls, glass, doors and open sky.
 * Windows are then the glass blocks (or holes) with a room on one side and the outdoors on the other.
 */
public final class HomeScanner {
    private static final int MAX_CELLS = 6000;
    private static final int RADIUS = 24;
    private static final int HEIGHT = 16;

    /** Why a scan cannot start at a position. */
    public enum SeedProblem { UNLOADED, OPEN_SKY, IN_WALL }

    private record Face(BlockPos pane, Direction out, boolean glass) {}

    public static boolean isGlass(BlockState state) {
        return state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES) || state.getBlock() instanceof IronBarsBlock;
    }

    /** Unlike canSeeSky(), a glass roof is a roof here, and there is no waiting for the light to update. */
    static boolean seesSky(Level level, BlockPos pos) {
        return level.dimensionType().hasSkyLight() && level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY();
    }

    /** True if a room could be here: not in a wall, not under open sky and not just below the eaves. */
    static boolean isIndoors(ServerLevel level, BlockPos pos) {
        return seedProblem(level, pos) == null && !isOpenAir(level, pos);
    }

    private static boolean isWall(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir()) return false;
        if (isGlass(state)) return true;
        var block = state.getBlock();
        // Roofs are usually made of stairs and slabs, which are not full cubes.
        return block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock
                || block instanceof StairBlock || block instanceof SlabBlock || state.isCollisionShapeFullBlock(level, pos);
    }

    /** Open sky above, or at most two steps away. Without the second part the search would leak out under the eaves. */
    private static boolean isOpenAir(ServerLevel level, BlockPos pos) {
        if (seesSky(level, pos)) return true;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos step = pos;
            for (int i = 0; i < 2; i++) {
                step = step.relative(dir);
                if (!level.isLoaded(step) || isWall(level, step, level.getBlockState(step))) break;
                if (seesSky(level, step)) return true;
            }
        }
        return false;
    }

    private static boolean isFree(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    /** Null if a scan can start here. */
    @Nullable
    public static SeedProblem seedProblem(ServerLevel level, BlockPos seed) {
        if (!level.isLoaded(seed)) return SeedProblem.UNLOADED;
        if (seesSky(level, seed)) return SeedProblem.OPEN_SKY;
        return isWall(level, seed, level.getBlockState(seed)) ? SeedProblem.IN_WALL : null;
    }

    @Nullable
    public static HomeLayout scan(ServerLevel level, BlockPos seed) {
        if (seedProblem(level, seed) != null) return null;

        Set<Long> interior = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        List<Face> faces = new ArrayList<>();
        Map<BlockPos, Direction> doorSides = new LinkedHashMap<>();
        List<BlockPos> roof = new ArrayList<>();
        interior.add(seed.asLong());
        queue.add(seed);
        boolean complete = true;
        boolean bed = false;
        boolean container = false;

        while (!queue.isEmpty() || enterNextRoom(level, seed, doorSides, interior, queue)) {
            BlockPos cell = queue.poll();
            for (Direction dir : Direction.values()) {
                BlockPos next = cell.relative(dir);
                if (interior.contains(next.asLong())) continue;
                if (!inRange(seed, next) || !level.isLoaded(next)) {
                    complete = false;
                    continue;
                }
                BlockState state = level.getBlockState(next);
                boolean horizontal = dir.getAxis().isHorizontal();
                if (state.getBlock() instanceof BedBlock) bed = true;
                if (state.hasBlockEntity() && level.getBlockEntity(next) instanceof Container) container = true;
                if (isWall(level, next, state)) {
                    if (horizontal && isGlass(state)) faces.add(new Face(next, dir, true));
                    if (horizontal && state.getBlock() instanceof DoorBlock) {
                        BlockPos lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? next : next.below();
                        doorSides.putIfAbsent(lower, dir);
                    }
                    if (dir == Direction.UP && roof.size() < 256 && seesSky(level, next.above())) roof.add(next);
                } else if (isOpenAir(level, next)) {
                    // This is a hole in the wall, not another room.
                    if (horizontal) faces.add(new Face(cell, dir, false));
                } else if (interior.size() < MAX_CELLS) {
                    interior.add(next.asLong());
                    queue.add(next);
                } else {
                    complete = false;
                }
            }
        }

        Map<BlockPos, MissedSpot.Reason> missed = new LinkedHashMap<>();
        List<DoorSpot> doors = new ArrayList<>();
        doorSides.forEach((pos, dir) -> {
            BlockPos outside = pos.relative(dir);
            if (interior.contains(outside.asLong()) || !isOutdoors(level, outside, dir)) {
                missed.put(pos, interior.contains(outside.asLong()) ? MissedSpot.Reason.ROOM_BEHIND : MissedSpot.Reason.COVERED);
                return;
            }
            BlockPos stand = findGround(level, outside, dir, interior, 2);
            if (stand == null) missed.put(pos, MissedSpot.Reason.NO_GROUND);
            else doors.add(new DoorSpot(pos, dir, stand, pos.relative(dir.getOpposite())));
        });
        List<WindowSpot> windows = groupWindows(level, faces, interior, missed);
        // A corner pane can fail on one side and still be a window on the other.
        for (WindowSpot window : windows) window.panes().forEach(missed::remove);
        List<MissedSpot> missedSpots = new ArrayList<>();
        missed.forEach((pos, reason) -> missedSpots.add(new MissedSpot(pos, reason)));
        return new HomeLayout(interior, windows, doors, roof, missedSpots, bed, container, complete);
    }

    private static boolean inRange(BlockPos seed, BlockPos pos) {
        return Math.abs(pos.getX() - seed.getX()) <= RADIUS && Math.abs(pos.getZ() - seed.getZ()) <= RADIUS && Math.abs(pos.getY() - seed.getY()) <= HEIGHT;
    }

    /** Doors stop the search, so it continues behind every door that does not lead outdoors. */
    private static boolean enterNextRoom(ServerLevel level, BlockPos seed, Map<BlockPos, Direction> doorSides, Set<Long> interior, ArrayDeque<BlockPos> queue) {
        if (interior.size() >= MAX_CELLS) return false;
        for (Map.Entry<BlockPos, Direction> door : doorSides.entrySet()) {
            BlockPos behind = door.getKey().relative(door.getValue());
            if (interior.contains(behind.asLong()) || !inRange(seed, behind) || !level.isLoaded(behind)) continue;
            if (!isIndoors(level, behind) || isOutdoors(level, behind, door.getValue())) continue;
            interior.add(behind.asLong());
            queue.add(behind);
            return true;
        }
        return false;
    }

    private static List<WindowSpot> groupWindows(ServerLevel level, List<Face> faces, Set<Long> interior,
                                                 Map<BlockPos, MissedSpot.Reason> missed) {
        List<Face> open = new ArrayList<>();
        for (Face face : faces) {
            BlockPos outside = face.pane.relative(face.out);
            MissedSpot.Reason reason = null;
            if (interior.contains(outside.asLong())) reason = MissedSpot.Reason.ROOM_BEHIND;
            else if (isWall(level, outside, level.getBlockState(outside))) reason = MissedSpot.Reason.BLOCKED;
            else if (!isOutdoors(level, outside, face.out)) reason = MissedSpot.Reason.COVERED;
            if (reason == null) open.add(face);
            else if (face.glass) missed.putIfAbsent(face.pane, reason);
        }

        List<WindowSpot> windows = new ArrayList<>();
        Set<Face> used = new HashSet<>();
        for (Face first : open) {
            if (!used.add(first)) continue;
            List<BlockPos> panes = new ArrayList<>();
            ArrayDeque<Face> queue = new ArrayDeque<>(List.of(first));
            while (!queue.isEmpty()) {
                Face face = queue.poll();
                panes.add(face.pane);
                for (Face other : open) {
                    if (other.out == first.out && other.glass == first.glass && face.pane.distManhattan(other.pane) == 1 && used.add(other)) queue.add(other);
                }
            }
            int minY = panes.stream().mapToInt(BlockPos::getY).min().orElseThrow();
            double midX = panes.stream().mapToInt(BlockPos::getX).average().orElseThrow();
            double midZ = panes.stream().mapToInt(BlockPos::getZ).average().orElseThrow();
            BlockPos center = panes.stream().filter(p -> p.getY() == minY)
                    .min(Comparator.comparingDouble(p -> Math.abs(p.getX() - midX) + Math.abs(p.getZ() - midZ))).orElseThrow();
            BlockPos inside = first.glass ? center.relative(first.out.getOpposite()) : center;
            windows.add(new WindowSpot(List.copyOf(panes), center, first.out, inside,
                    findGround(level, center.relative(first.out), first.out, interior, 14), first.glass));
        }
        return windows;
    }

    /** Eaves and balconies hide the sky right next to a wall, so look a few blocks further out. */
    private static boolean isOutdoors(ServerLevel level, BlockPos start, Direction out) {
        BlockPos pos = start;
        for (int i = 0; i < 5; i++) {
            if (!level.isLoaded(pos) || isWall(level, pos, level.getBlockState(pos))) return false;
            if (seesSky(level, pos)) return true;
            pos = pos.relative(out);
        }
        return false;
    }

    /** First spot next to the wall with solid ground and two blocks of free space. */
    @Nullable
    private static BlockPos findGround(ServerLevel level, BlockPos start, Direction out, Set<Long> interior, int maxDrop) {
        for (int distance = 0; distance < 2; distance++) {
            BlockPos column = start.relative(out, distance);
            for (int down = -1; down <= maxDrop; down++) {
                BlockPos pos = column.below(down);
                if (interior.contains(pos.asLong()) || !isFree(level, pos) || !isFree(level, pos.above())) continue;
                if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) return pos.immutable();
            }
        }
        return null;
    }

    /** Floor of the room under (or at) the given cell. */
    public static BlockPos floorBelow(ServerLevel level, BlockPos pos) {
        BlockPos cell = pos;
        for (int i = 0; i < 8; i++) {
            BlockPos below = cell.below();
            if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return cell;
            cell = below;
        }
        return pos;
    }

    private HomeScanner() {}
}
