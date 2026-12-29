package dev.danya.behindtheglass.util;

import dev.danya.behindtheglass.entity.HauntEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Line-of-sight tests that see through glass. Vanilla hasLineOfSight() treats a window as a wall. */
public final class Sight {
    /** Cosine of the angle at which something is roughly on screen. */
    public static final double ON_SCREEN = 0.45;
    /** Cosine of the angle at which the player is clearly looking right at it. */
    public static final double STARING = 0.965;

    /** The Gallows starts further away than anything else. */
    private static final double SPAWN_RANGE = 110;

    private static boolean blocks(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;
        if (state.getBlock() instanceof LeavesBlock) return true;
        if (state.getBlock() instanceof DoorBlock) return !state.getValue(DoorBlock.OPEN);
        if (state.getBlock() instanceof TrapDoorBlock) return !state.getValue(TrapDoorBlock.OPEN);
        return state.canOcclude() && state.isCollisionShapeFullBlock(level, pos);
    }

    public static boolean clear(Level level, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        int steps = Math.max(1, (int) Math.ceil(delta.length() / 0.2));
        BlockPos last = null;
        for (int i = 0; i <= steps; i++) {
            BlockPos pos = BlockPos.containing(from.add(delta.scale((double) i / steps)));
            if (pos.equals(last)) continue;
            last = pos;
            if (blocks(level, pos)) return false;
        }
        return true;
    }

    public static boolean canSeePoint(Player player, Vec3 point, double minDot, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 delta = point.subtract(eye);
        double distance = delta.length();
        if (distance > range) return false;
        if (distance > 0.01 && player.getViewVector(1.0F).dot(delta.scale(1 / distance)) < minDot) return false;
        return clear(player.level(), eye, point);
    }

    /** True if any part of the entity is on the player's screen. */
    public static boolean canSee(Player player, Entity entity, double minDot) {
        if (player.isSleeping() || player.isSpectator()) return false;
        if (entity instanceof HauntEntity monster && canSeePoint(player, monster.facePosition(), minDot, 72)) return true;
        double height = entity.getBbHeight();
        return canSeePoint(player, entity.position().add(0, height * 0.92, 0), minDot, 72)
                || canSeePoint(player, entity.position().add(0, height * 0.45, 0), minDot, 72);
    }

    public static boolean observed(Entity entity, double minDot) {
        for (Player player : entity.level().players()) {
            if (canSee(player, entity, minDot)) return true;
        }
        return false;
    }

    /** True if some player would notice an entity popping into existence here. */
    public static boolean spotObserved(Level level, Vec3 feet) {
        return spotObserver(level, feet, null) != null;
    }

    /** Who would notice it. With a player given, the others do not count. */
    @Nullable
    public static Player spotObserver(Level level, Vec3 feet, @Nullable Player only) {
        for (Player player : level.players()) {
            if (only != null && player != only) continue;
            if (player.isSleeping() || player.isSpectator()) continue;
            if (canSeePoint(player, feet.add(0, 1.7, 0), 0.25, SPAWN_RANGE) || canSeePoint(player, feet.add(0, 0.4, 0), 0.25, SPAWN_RANGE)) return player;
        }
        return null;
    }

    private Sight() {}
}
