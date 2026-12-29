package dev.danya.behindtheglass.util;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;

/** Finds dark places in a cave from which a monster can walk to the player. */
public final class CaveSpots {
    /** From this depth on, monsters come through the cave and not from the surface. */
    public static final int DEEP = 10;
    private static final int MAX_CELLS = 6000;
    /** Longer ways are more than the path finding of a monster can follow. */
    private static final int MAX_STEPS = 56;
    private static final int MAX_LIGHT = 7;
    private static final int MAX_DROP = 3;

    public static boolean isDeep(Level level, BlockPos pos) {
        return depth(level, pos) >= DEEP;
    }

    /** From the heightmap and not from the sky light, which updates late. */
    private static int depth(Level level, BlockPos pos) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) - pos.getY();
    }

    /** Walks backwards from the player, so every step has to work in the direction towards the player. */
    public static List<BlockPos> find(Level level, BlockPos from, double min, double max) {
        List<BlockPos> spots = new ArrayList<>();
        BlockPos start = from;
        // The player may be jumping or on a ladder.
        for (int i = 0; i < 4 && !isStandable(level, start); i++) start = start.below();
        if (!isStandable(level, start)) return spots;
        Long2IntOpenHashMap steps = new Long2IntOpenHashMap();
        Queue<BlockPos> queue = new ArrayDeque<>();
        steps.put(start.asLong(), 0);
        queue.add(start);
        while (!queue.isEmpty() && steps.size() < MAX_CELLS) {
            BlockPos cell = queue.remove();
            int step = steps.get(cell.asLong());
            double distance = Math.sqrt(cell.distSqr(from));
            if (distance >= min && isDarkAndDry(level, cell)) spots.add(cell);
            if (step >= MAX_STEPS) continue;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int dy = -1; dy <= MAX_DROP; dy++) {
                    BlockPos next = cell.relative(side).above(dy);
                    if (next.distSqr(from) > max * max || !level.isLoaded(next) || steps.containsKey(next.asLong())) continue;
                    if (!isStandable(level, next) || !hasHeadroom(level, cell, next, dy)) continue;
                    steps.put(next.asLong(), step + 1);
                    queue.add(next);
                }
            }
        }
        return spots;
    }

    /** Over the lower of the two cells there must be room for the body on the upper one. */
    private static boolean hasHeadroom(Level level, BlockPos cell, BlockPos next, int dy) {
        BlockPos lower = dy < 0 ? next : cell;
        for (int up = 2; up < 2 + Math.abs(dy); up++) {
            if (!isFree(level, lower.above(up))) return false;
        }
        return true;
    }

    private static boolean isFree(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && !level.getFluidState(pos).is(FluidTags.LAVA);
    }

    private static boolean isStandable(Level level, BlockPos feet) {
        return isFree(level, feet) && isFree(level, feet.above()) && !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty();
    }

    private static boolean isDarkAndDry(Level level, BlockPos feet) {
        return level.getFluidState(feet).isEmpty() && level.getBrightness(LightLayer.BLOCK, feet) <= MAX_LIGHT && depth(level, feet) > 0;
    }

    private CaveSpots() {}
}
