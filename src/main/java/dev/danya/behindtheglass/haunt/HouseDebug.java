package dev.danya.behindtheglass.haunt;

import dev.danya.behindtheglass.home.DoorSpot;
import dev.danya.behindtheglass.home.HomeCandidate;
import dev.danya.behindtheglass.home.HomeLayout;
import dev.danya.behindtheglass.home.HomeScanner;
import dev.danya.behindtheglass.home.MissedSpot;
import dev.danya.behindtheglass.home.WindowSpot;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/** Shows one player how the monsters see the house, and why they ignore a window or door. */
final class HouseDebug {
    private static final String KEY = "commands.behindtheglass.debug.";
    /** Builders want to see changes soon, but a scan is too heavy for every tick. */
    private static final int RESCAN_TICKS = 100;
    private static final double INTERIOR_RANGE = 10;
    private static final double LOOK_RANGE = 32;

    private static final ParticleOptions TENANT = dust(0.1F, 1.0F, 0.1F, 1.3F);
    private static final ParticleOptions BENT = dust(1.0F, 0.9F, 0.1F, 1.3F);
    private static final ParticleOptions UNUSABLE = dust(1.0F, 0.45F, 0.0F, 1.3F);
    private static final ParticleOptions DOOR = dust(0.1F, 0.4F, 1.0F, 1.3F);
    private static final ParticleOptions MISSED = dust(1.0F, 0.0F, 0.0F, 1.6F);
    private static final ParticleOptions INTERIOR = dust(0.8F, 0.8F, 0.8F, 0.5F);

    /** Which monster can come to a window. */
    private enum Use { TENANT, BENT, NONE }

    private static ParticleOptions dust(float red, float green, float blue, float size) {
        return new DustParticleOptions(new Vector3f(red, green, blue), size);
    }

    static int toggle(CommandSourceStack source, ServerPlayer player) {
        PlayerHaunt haunt = HauntDirector.haunt(player);
        haunt.debug = !haunt.debug;
        source.sendSuccess(() -> text(haunt.debug ? "on" : "off"), false);
        if (haunt.debug) report(source, player);
        return 1;
    }

    /** Called every ten ticks while the debug mode is on. */
    static void tick(ServerPlayer player, PlayerHaunt haunt, long ticks) {
        if (ticks % RESCAN_TICKS == 0) HauntDirector.rescan(player, haunt);
        Component problem = problem(player, haunt);
        HomeLayout layout = haunt.layout;
        if (layout == null || haunt.homeNear(player, 64) == null) {
            if (problem != null) player.displayClientMessage(problem, true);
            return;
        }
        draw(player, layout);
        Component looking = describeTarget(player, layout);
        if (looking == null) looking = problem;
        player.displayClientMessage(looking != null ? looking : summary(player, layout), true);
    }

    /** Tells what came out of the check after the player stopped building. */
    static void checked(ServerPlayer player, HomeLayout.Readiness readiness) {
        player.displayClientMessage(text("checked", name("ready", readiness))
                .withStyle(readiness == HomeLayout.Readiness.READY ? ChatFormatting.GREEN : ChatFormatting.YELLOW), false);
    }

    // ------------------------------------------------------------------ particles

    private static void draw(ServerPlayer player, HomeLayout layout) {
        ServerLevel level = player.serverLevel();
        BlockPos feet = player.blockPosition();
        for (long cell : layout.interior()) {
            BlockPos pos = BlockPos.of(cell);
            // Only the floor, otherwise the room is full of dots.
            if (pos.closerThan(feet, INTERIOR_RANGE) && !layout.interior().contains(pos.below().asLong())) {
                show(player, INTERIOR, Vec3.atBottomCenterOf(pos).add(0, 0.1, 0));
            }
        }
        for (WindowSpot window : layout.windows()) {
            Vec3 spot = watchSpot(level, window);
            ParticleOptions color = switch (use(level, window)) {
                case TENANT -> TENANT;
                case BENT -> BENT;
                case NONE -> UNUSABLE;
            };
            window.panes().forEach(pane -> outline(player, color, pane));
            if (spot != null) column(player, color, spot);
        }
        for (DoorSpot door : layout.doors()) {
            outline(player, DOOR, door.pos());
            outline(player, DOOR, door.pos().above());
            column(player, DOOR, Vec3.atBottomCenterOf(door.stand()));
        }
        for (MissedSpot spot : layout.missed()) {
            if (spot.suspicious()) outline(player, MISSED, spot.pos());
        }
    }

    /** The corners stick out a little, because dust inside a solid block cannot be seen. */
    private static void outline(ServerPlayer player, ParticleOptions particle, BlockPos pos) {
        for (int corner = 0; corner < 8; corner++) {
            show(player, particle, Vec3.atCenterOf(pos).add((corner & 1) == 0 ? -0.55 : 0.55, (corner & 2) == 0 ? -0.45 : 0.45, (corner & 4) == 0 ? -0.55 : 0.55));
        }
    }

    private static void column(ServerPlayer player, ParticleOptions particle, Vec3 feet) {
        for (int i = 0; i < 5; i++) show(player, particle, feet.add(0, 0.1 + i * 0.45, 0));
    }

    private static void show(ServerPlayer player, ParticleOptions particle, Vec3 pos) {
        player.serverLevel().sendParticles(player, particle, true, pos.x, pos.y, pos.z, 1, 0, 0, 0, 0);
    }

    // ------------------------------------------------------------------ what can they do here

    private static Use use(ServerLevel level, WindowSpot window) {
        if (!window.reachableFromGround()) return Use.BENT;
        return watchSpot(level, window) != null ? Use.TENANT : Use.NONE;
    }

    /** Where the monster would stand or hang, the same way the director decides it. */
    @Nullable
    private static Vec3 watchSpot(ServerLevel level, WindowSpot window) {
        if (!window.reachableFromGround()) return Vec3.atBottomCenterOf(window.outsideCell());
        return HauntDirector.leanSpot(level, window.center(), window.out(), window.stand().getY());
    }

    /** Why there is no scan, or why the scan is old. Null if everything is fine. */
    @Nullable
    private static Component problem(ServerPlayer player, PlayerHaunt haunt) {
        HomeCandidate home = haunt.homeFor(player);
        if (home == null) {
            HomeCandidate best = haunt.candidates.stream().max(Comparator.comparingDouble(c -> c.score)).orElse(null);
            if (best == null) return text("no_home").withStyle(ChatFormatting.RED);
            return text("learning", best.center.toShortString(), String.format(Locale.ROOT, "%.1f", best.score), best.neededScore()).withStyle(ChatFormatting.YELLOW);
        }
        if (haunt.homeNear(player, 64) == null) return text("far", home.center.toShortString(), home.dimension.toString()).withStyle(ChatFormatting.YELLOW);
        if (!haunt.scanFailed) return null;
        BlockPos seed = home.lastInside == null ? home.center.above() : home.lastInside;
        HomeScanner.SeedProblem reason = HomeScanner.seedProblem(player.serverLevel(), seed);
        if (reason == null) return null;
        return text(haunt.layout == null ? "scan_failed" : "scan_old", seed.toShortString(), name("seed", reason)).withStyle(ChatFormatting.RED);
    }

    private static Component summary(ServerPlayer player, HomeLayout layout) {
        long missed = layout.missed().stream().filter(MissedSpot::suspicious).count();
        return text("summary", text(layout.contains(player.blockPosition()) ? "inside" : "outside"), layout.windows().size(), layout.doors().size(), missed)
                .withStyle(missed > 0 || !layout.complete() ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
    }

    /** Explains the glass or door under the crosshair, or null if it is something else. */
    @Nullable
    private static Component describeTarget(ServerPlayer player, HomeLayout layout) {
        if (!(player.pick(LOOK_RANGE, 1.0F, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(hit.getBlockPos());
        boolean isDoor = state.getBlock() instanceof DoorBlock;
        if (!isDoor && !HomeScanner.isGlass(state)) return null;
        BlockPos pos = isDoor && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? hit.getBlockPos().below() : hit.getBlockPos();
        for (WindowSpot window : layout.windows()) {
            if (window.panes().contains(pos)) return windowLine(level, window);
        }
        for (DoorSpot door : layout.doors()) {
            if (door.pos().equals(pos)) return doorLine(player, door);
        }
        for (MissedSpot spot : layout.missed()) {
            if (spot.pos().equals(pos)) return missedLine(spot);
        }
        return text("not_reached", pos.toShortString()).withStyle(ChatFormatting.RED);
    }

    // ------------------------------------------------------------------ chat

    static int report(CommandSourceStack source, ServerPlayer player) {
        PlayerHaunt haunt = HauntDirector.haunt(player);
        HauntDirector.rescan(player, haunt);
        Component problem = problem(player, haunt);
        if (problem != null) source.sendSuccess(() -> problem, false);
        HomeLayout layout = haunt.layout;
        if (layout == null || haunt.homeNear(player, 64) == null) return 0;
        ServerLevel level = player.serverLevel();
        source.sendSuccess(() -> summary(player, layout), false);
        source.sendSuccess(() -> text("size", layout.interior().size(), layout.roof().size()), false);
        if (!layout.complete()) source.sendSuccess(() -> text("incomplete").withStyle(ChatFormatting.RED), false);
        for (WindowSpot window : layout.windows()) source.sendSuccess(() -> windowLine(level, window), false);
        for (DoorSpot door : layout.doors()) source.sendSuccess(() -> doorLine(player, door), false);
        List<MissedSpot> missed = layout.missed().stream().filter(MissedSpot::suspicious).toList();
        for (MissedSpot spot : missed) source.sendSuccess(() -> missedLine(spot), false);
        return 1;
    }

    private static Component windowLine(ServerLevel level, WindowSpot window) {
        Use use = use(level, window);
        ChatFormatting color = switch (use) {
            case TENANT -> ChatFormatting.GREEN;
            case BENT -> ChatFormatting.YELLOW;
            case NONE -> ChatFormatting.GOLD;
        };
        return text(window.glass() ? "window" : "hole", window.center().toShortString(), window.panes().size(), name("use", use)).withStyle(color);
    }

    private static Component doorLine(ServerPlayer player, DoorSpot door) {
        HomeCandidate home = HauntDirector.haunt(player).homeFor(player);
        int uses = home == null ? 0 : home.doorUses.getOrDefault(door.pos(), 0);
        return text("door", door.pos().toShortString(), uses).withStyle(ChatFormatting.BLUE);
    }

    private static Component missedLine(MissedSpot spot) {
        return text("missed", spot.pos().toShortString(), name("reason", spot.reason()))
                .withStyle(spot.suspicious() ? ChatFormatting.RED : ChatFormatting.GRAY);
    }

    private static Component name(String group, Enum<?> value) {
        return text(group + "." + value.name().toLowerCase(Locale.ROOT));
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    private HouseDebug() {}
}
