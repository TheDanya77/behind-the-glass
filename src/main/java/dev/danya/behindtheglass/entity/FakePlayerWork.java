package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.haunt.HauntDirector;
import dev.danya.behindtheglass.home.HomeLayout;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

/** What the False Friend does all day: fells trees, digs, builds, walks around. Everything a player does, and nothing that has a purpose. */
final class FakePlayerWork {
    private static final int HIT_TICKS = 5;
    private static final int HITS_PER_BLOCK = 8;
    private static final int PLACE_TICKS = 13;
    private static final int TREE_HEIGHT = 4;
    private static final int MAX_PLACED = 12;
    private static final int WALK_TICKS = 160;
    /** As fast as a player who does not sprint. */
    private static final double WALK_SPEED = 0.78;
    /** Not too close, or it would change because it ran into somebody. */
    private static final double KEEP_AWAY = 14;
    private static final double STAY_NEAR = 32;
    private static final double REACH = 4.5;
    private static final int HOME_MARGIN = 6;

    private final MimicEntity mimic;
    private final ServerLevel level;
    /** Blocks to break, the next one first. */
    private final Deque<BlockPos> breaking = new ArrayDeque<>();
    private final Deque<BlockPos> placing = new ArrayDeque<>();
    /** The tool of the friend, while there is a block in the hand. */
    @Nullable private ItemStack tool;
    @Nullable private BlockPos cracked;
    private int hits;
    private int pause = 30;
    private int walking;
    private int wood;
    private int earth;
    private int placed;

    FakePlayerWork(MimicEntity mimic, @Nullable BlockPos trunk) {
        this.mimic = mimic;
        this.level = (ServerLevel) mimic.level();
        if (trunk != null) this.addTree(trunk);
    }

    /** One tick. The victim decides where it may go. */
    void tick(ServerPlayer victim) {
        if (this.walking > 0) {
            this.walking--;
            if (!this.mimic.getNavigation().isDone() && this.walking > 0) return;
            this.stopWalking();
            this.pause = 8 + this.mimic.getRandom().nextInt(25);
        }
        BlockPos block = !this.breaking.isEmpty() ? this.breaking.getFirst() : this.placing.peekFirst();
        if (block != null) this.face(Vec3.atCenterOf(block));
        if (--this.pause > 0) return;
        if (!this.breaking.isEmpty()) this.hit(this.breaking.getFirst(), victim);
        else if (!this.placing.isEmpty()) this.place(this.placing.removeFirst(), victim);
        else this.choose(victim);
    }

    /** Somebody comes. Everything stops in the middle of the movement. */
    void interrupt() {
        this.stopWalking();
        this.crack(null, -1);
        this.hits = 0;
    }

    /** Before it is gone, or no longer looks like a player. */
    void end() {
        this.interrupt();
        this.breaking.clear();
        this.placing.clear();
    }

    boolean isWalking() {
        return this.walking > 0;
    }

    // ------------------------------------------------------------------ what next

    private void choose(ServerPlayer victim) {
        if (this.tool != null) {
            this.mimic.setItemSlot(EquipmentSlot.MAINHAND, this.tool);
            this.tool = null;
        }
        RandomSource random = this.mimic.getRandom();
        this.pause = 10 + random.nextInt(30);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos trunk = this.mimic.blockPosition().relative(side);
            // Where it may not fell the tree it only pretends, and goes on after a while.
            if (HauntDirector.isTrunk(this.level, trunk) && (this.mayChange(trunk, victim) || random.nextFloat() < 0.6F)) {
                this.addTree(trunk);
                return;
            }
        }
        float roll = random.nextFloat();
        if (this.wood + this.earth >= 3 && roll < 0.45F && this.planWall(victim)) return;
        if (roll > 0.7F && this.planHole(victim)) return;
        this.walk(victim);
    }

    /** From the bottom up, like everybody does it. */
    private void addTree(BlockPos trunk) {
        BlockPos.MutableBlockPos pos = trunk.mutable();
        while (this.level.getBlockState(pos.below()).is(BlockTags.LOGS)) pos.move(Direction.DOWN);
        for (int i = 0; i < TREE_HEIGHT && this.level.getBlockState(pos).is(BlockTags.LOGS); i++) {
            this.breaking.add(pos.immutable());
            pos.move(Direction.UP);
        }
    }

    /** Two blocks ahead and one of them deeper. */
    private boolean planHole(ServerPlayer victim) {
        BlockPos ground = this.mimic.blockPosition().below();
        for (Direction side : this.sides()) {
            List<BlockPos> hole = List.of(ground.relative(side), ground.relative(side, 2), ground.relative(side, 2).below());
            if (!hole.stream().allMatch(pos -> isGround(this.level.getBlockState(pos)) && this.mayChange(pos, victim))) continue;
            if (!this.level.getBlockState(hole.get(0).above()).canBeReplaced() || !this.level.getBlockState(hole.get(1).above()).canBeReplaced()) continue;
            this.breaking.addAll(hole);
            return true;
        }
        return false;
    }

    /** Three wide and two high, or as much as it has blocks for. A house nobody will ever live in. */
    private boolean planWall(ServerPlayer victim) {
        int blocks = Math.min(this.wood * 2 + this.earth, Math.min(6, MAX_PLACED - this.placed));
        if (blocks < 3) return false;
        for (Direction side : this.sides()) {
            BlockPos middle = this.mimic.blockPosition().relative(side, 2);
            List<BlockPos> wall = new ArrayList<>();
            for (int y = 0; y < 2; y++) for (int x = -1; x <= 1; x++) wall.add(middle.relative(side.getClockWise(), x).above(y));
            if (!wall.stream().allMatch(pos -> this.level.getBlockState(pos).canBeReplaced() && this.level.getFluidState(pos).isEmpty() && this.mayChange(pos, victim))) continue;
            if (!wall.subList(0, 3).stream().allMatch(pos -> isGround(this.level.getBlockState(pos.below())))) continue;
            this.placing.addAll(wall.subList(0, blocks));
            return true;
        }
        return false;
    }

    private List<Direction> sides() {
        List<Direction> sides = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
        Collections.shuffle(sides, new java.util.Random(this.mimic.getRandom().nextLong()));
        return sides;
    }

    /** To the next tree if there is one, otherwise anywhere. */
    private void walk(ServerPlayer victim) {
        RandomSource random = this.mimic.getRandom();
        Vec3 best = null;
        for (int i = 0; i < 40; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = 4 + random.nextDouble() * 9;
            BlockPos column = BlockPos.containing(this.mimic.getX() + Math.cos(angle) * distance, this.mimic.getY(), this.mimic.getZ() + Math.sin(angle) * distance);
            if (!this.level.isLoaded(column)) continue;
            BlockPos ground = this.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            Vec3 pos = Vec3.atBottomCenterOf(ground);
            double away = pos.distanceTo(victim.position());
            if (Math.abs(ground.getY() - this.mimic.getY()) > 4 || away < KEEP_AWAY || away > STAY_NEAR || !this.level.getFluidState(ground.below()).isEmpty()) continue;
            boolean tree = Direction.Plane.HORIZONTAL.stream().anyMatch(side -> HauntDirector.isTrunk(this.level, ground.relative(side)));
            if (best == null || tree) best = pos;
            if (tree) break;
        }
        if (best == null) return;
        Path path = this.mimic.getNavigation().createPath(best.x, best.y, best.z, 0);
        if (path != null && path.canReach() && this.mimic.getNavigation().moveTo(path, WALK_SPEED)) this.walking = WALK_TICKS;
    }

    private void stopWalking() {
        if (this.walking > 0) this.mimic.getNavigation().stop();
        this.walking = 0;
    }

    // ------------------------------------------------------------------ blocks

    private void hit(BlockPos pos, ServerPlayer victim) {
        BlockState state = this.level.getBlockState(pos);
        if (state.isAir() || this.mimic.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > REACH + 0.5) {
            this.crack(null, -1);
            this.hits = 0;
            this.breaking.removeFirst();
            return;
        }
        this.pause = HIT_TICKS;
        this.mimic.swing(InteractionHand.MAIN_HAND);
        SoundType sound = state.getSoundType(this.level, pos, this.mimic);
        Vec3 center = Vec3.atCenterOf(pos);
        if (++this.hits < HITS_PER_BLOCK) {
            this.crack(pos, this.hits * 10 / HITS_PER_BLOCK);
            this.level.playSound(null, center.x, center.y, center.z, sound.getHitSound(), SoundSource.BLOCKS, 1.8F, sound.getPitch() * 0.5F);
            return;
        }
        this.hits = 0;
        this.crack(null, -1);
        this.breaking.removeFirst();
        this.pause = 6 + this.mimic.getRandom().nextInt(6);
        if (state.is(BlockTags.LOGS)) this.wood++;
        else this.earth++;
        // Without permission it only makes the sound.
        if (this.mayChange(pos, victim)) this.level.destroyBlock(pos, false, this.mimic);
        else this.level.playSound(null, center.x, center.y, center.z, sound.getBreakSound(), SoundSource.BLOCKS, 1.8F, sound.getPitch() * 0.8F);
    }

    private void place(BlockPos pos, ServerPlayer victim) {
        this.pause = PLACE_TICKS + this.mimic.getRandom().nextInt(5);
        Block block = this.wood > 0 ? Blocks.OAK_PLANKS : Blocks.DIRT;
        if (this.tool == null) this.tool = this.mimic.getMainHandItem().copy();
        this.mimic.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(block));
        BlockState state = block.defaultBlockState();
        if (!this.mayChange(pos, victim) || !this.level.getBlockState(pos).canBeReplaced() || !this.level.getEntities(null, new AABB(pos)).isEmpty()) return;
        this.mimic.swing(InteractionHand.MAIN_HAND);
        this.level.setBlockAndUpdate(pos, state);
        this.placed++;
        SoundType sound = state.getSoundType(this.level, pos, this.mimic);
        this.level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, 1.4F, sound.getPitch() * 0.8F);
        if (this.placing.isEmpty()) this.wood = this.earth = 0;
    }

    private void crack(@Nullable BlockPos pos, int stage) {
        if (this.cracked != null && !this.cracked.equals(pos)) this.level.destroyBlockProgress(this.mimic.getId(), this.cracked, -1);
        if (pos != null) this.level.destroyBlockProgress(this.mimic.getId(), pos, stage);
        this.cracked = pos;
    }

    private void face(Vec3 to) {
        Vec3 delta = to.subtract(this.mimic.getEyePosition());
        this.mimic.setYRot(Mth.approachDegrees(this.mimic.getYRot(), (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90, 14));
        this.mimic.getLookControl().setLookAt(to.x, to.y, to.z, 20, 20);
    }

    private static boolean isGround(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD);
    }

    /** Only out in the open. It must not dig up somebody's house or garden. */
    private boolean mayChange(BlockPos pos, ServerPlayer victim) {
        if (!HauntConfig.DIG_BLOCKS.get() || !EventHooks.canEntityGrief(this.level, this.mimic)) return false;
        HomeLayout home = HauntDirector.layoutFor(victim.server, victim.getUUID());
        if (home == null) return true;
        for (Direction side : Direction.Plane.HORIZONTAL) for (int i = 0; i <= HOME_MARGIN; i++) for (int y = -1; y <= 1; y++) if (home.contains(pos.relative(side, i).above(y))) return false;
        return true;
    }
}
