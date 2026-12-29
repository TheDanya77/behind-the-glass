package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.haunt.HauntDirector;
import dev.danya.behindtheglass.home.HomeLayout;
import dev.danya.behindtheglass.util.Sight;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

/**
 * What the False Friend does until it changes. Everything has a purpose that a watching player understands:
 * it goes to a tree or an ore, takes all of it, picks up what fell, and comes over to say hello.
 */
final class FakePlayerWork {
    private enum Goal {
        /** Stands and looks around for a moment. */
        REST,
        /** On the way to a tree or an ore, then mining it. */
        GATHER,
        /** Picks up what it has mined. */
        COLLECT,
        /** Runs over to the victim. */
        VISIT,
        /** Stands in front of the victim and bows. */
        HELLO,
        /** Turns its back, and then it is no longer a friend. */
        TURN_AWAY
    }

    /** As fast as a player. Sprinting comes on top of it. */
    private static final double WALK_SPEED = 0.78;
    private static final double SPRINT_FROM = 9;
    private static final double REACH = 4.4;
    /** Where it likes to stand while it mines. Nobody hugs the tree. */
    private static final double WORK_DISTANCE = 2.6;
    private static final int TREE_RANGE = 22;
    private static final int ORE_RANGE = 12;
    private static final int ORE_HEIGHT = 5;
    private static final int VEIN = 8;
    /** Work this close to the victim would end in it changing at once. */
    private static final double KEEP_AWAY = 9;
    private static final int GIVE_UP_WALKING = 260;
    private static final int GIVE_UP_VISIT = 600;
    private static final int COLLECT_TICKS = 45;
    /** Close enough to look somebody in the face. */
    private static final double HELLO_DISTANCE = 4.6;
    /** Something is in the way, usually a door. It waits in front of it. */
    private static final double DOOR_DISTANCE = 12;
    private static final int HELLO_TICKS = 64;
    private static final int BOW_AT = 14;
    /** Not a step forward for this long: the door is closed. */
    private static final int BLOCKED_TICKS = 25;
    private static final int TURN_TICKS = 22;
    private static final int FIRST_VISIT = 200;
    private static final int NEXT_VISIT = 400;
    private static final double VISIT_CHANCE = 0.75;
    private static final int SWING_TICKS = 4;
    private static final int HOME_MARGIN = 6;

    private final MimicEntity mimic;
    private final ServerLevel level;
    private final Deque<BlockPos> breaking = new ArrayDeque<>();
    private final List<ItemEntity> drops = new ArrayList<>();
    /** Picked up, and given back when it changes. */
    private final List<ItemStack> loot = new ArrayList<>();
    /** Could not be reached, or was only pretended. */
    private final Set<BlockPos> ignored = new HashSet<>();
    private final ItemStack friendsItem;

    private Goal goal = Goal.REST;
    private int time;
    private int restFor = 20;
    private int untilVisit = FIRST_VISIT;
    private int glance;
    private float lookPitch;
    /** Ticks spent on the current block, and how many it takes. */
    private int progress;
    private int pause;
    @Nullable private BlockPos cracked;
    private Vec3 lastPlace = Vec3.ZERO;
    private int blocked;

    FakePlayerWork(MimicEntity mimic, @Nullable BlockPos trunk) {
        this.mimic = mimic;
        this.level = (ServerLevel) mimic.level();
        this.friendsItem = mimic.getMainHandItem().copy();
        if (trunk != null) this.start(this.trunkOf(trunk));
    }

    /** One tick. True if it wants to change now. */
    boolean tick(ServerPlayer victim) {
        this.time++;
        if (this.untilVisit > 0) this.untilVisit--;
        switch (this.goal) {
            case REST -> this.rest(victim);
            case GATHER -> this.gather(victim);
            case COLLECT -> this.collect();
            case VISIT -> this.visit(victim);
            case HELLO -> this.hello(victim);
            case TURN_AWAY -> {
                return this.turnAway(victim);
            }
        }
        return false;
    }

    /** It comes closer by itself, so being close does not give it away yet. */
    boolean isVisiting() {
        return this.goal == Goal.VISIT || this.goal == Goal.HELLO || this.goal == Goal.TURN_AWAY;
    }

    /** Before it is gone, or no longer looks like a player. */
    void end() {
        this.halt();
        this.crack(null, -1);
        this.breaking.clear();
    }

    /** What it has collected belongs to the world. */
    void dropLoot() {
        for (ItemStack stack : this.loot) Block.popResource(this.level, this.mimic.blockPosition(), stack);
        this.loot.clear();
    }

    private void go(Goal next) {
        this.goal = next;
        this.time = 0;
        if (next != Goal.VISIT) this.halt();
    }

    private void halt() {
        this.mimic.getNavigation().stop();
        this.mimic.setSprinting(false);
    }

    // ------------------------------------------------------------------ what next

    private void rest(ServerPlayer victim) {
        // Looks around, mostly at the other player.
        if (this.time == 1) this.glance = this.mimic.getRandom().nextFloat() < 0.7F ? this.restFor : 0;
        if (this.glance <= 0 || !this.lookAtVictim(victim)) this.lookAhead();
        if (this.time < this.restFor) return;
        this.restFor = 12 + this.mimic.getRandom().nextInt(28);
        if (this.untilVisit <= 0 && this.mimic.getRandom().nextDouble() < VISIT_CHANCE) {
            this.go(Goal.VISIT);
            return;
        }
        List<BlockPos> blocks = this.nearestOre(victim);
        if (blocks.isEmpty()) blocks = this.nearestTree(victim);
        if (!blocks.isEmpty()) this.start(blocks);
        // Nothing to do here, so it comes over sooner.
        else if (this.untilVisit < FIRST_VISIT) this.go(Goal.VISIT);
        else this.go(Goal.REST);
    }

    private void start(List<BlockPos> blocks) {
        this.breaking.clear();
        this.breaking.addAll(blocks);
        this.progress = 0;
        this.pause = 0;
        this.go(Goal.GATHER);
    }

    // ------------------------------------------------------------------ trees and ores

    private List<BlockPos> nearestTree(ServerPlayer victim) {
        List<BlockPos> bases = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -TREE_RANGE; x <= TREE_RANGE; x++) {
            for (int z = -TREE_RANGE; z <= TREE_RANGE; z++) {
                pos.set(this.mimic.getBlockX() + x, this.mimic.getBlockY(), this.mimic.getBlockZ() + z);
                if (!this.level.isLoaded(pos)) continue;
                pos.setY(this.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) - 1);
                if (!this.level.getBlockState(pos).is(BlockTags.LOGS)) continue;
                while (this.level.getBlockState(pos.below()).is(BlockTags.LOGS)) pos.move(Direction.DOWN);
                if (Math.abs(pos.getY() - this.mimic.getY()) <= 5 && HauntDirector.isTrunk(this.level, pos)) bases.add(pos.immutable());
            }
        }
        BlockPos best = this.best(bases, victim);
        return best == null ? List.of() : this.trunkOf(best);
    }

    /** Only what can be seen from outside, like for a player without cheats. */
    private List<BlockPos> nearestOre(ServerPlayer victim) {
        List<BlockPos> ores = new ArrayList<>();
        BlockPos center = this.mimic.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-ORE_RANGE, -ORE_HEIGHT, -ORE_RANGE), center.offset(ORE_RANGE, ORE_HEIGHT, ORE_RANGE))) {
            if (this.level.isLoaded(pos) && this.isOre(pos) && this.isExposed(pos)) ores.add(pos.immutable());
        }
        BlockPos best = this.best(ores, victim);
        if (best == null) return List.of();
        // The whole vein, from the outside in.
        List<BlockPos> vein = new ArrayList<>(List.of(best));
        for (int i = 0; i < vein.size() && vein.size() < VEIN; i++) {
            for (BlockPos next : BlockPos.betweenClosed(vein.get(i).offset(-1, -1, -1), vein.get(i).offset(1, 1, 1))) {
                if (vein.size() < VEIN && this.isOre(next) && !vein.contains(next)) vein.add(next.immutable());
            }
        }
        return vein;
    }

    /** Close to itself, and rather on the side of the victim, so that it slowly comes nearer. */
    @Nullable
    private BlockPos best(List<BlockPos> blocks, ServerPlayer victim) {
        blocks.removeIf(pos -> this.ignored.contains(pos) || pos.closerToCenterThan(victim.position(), KEEP_AWAY));
        blocks.sort(Comparator.comparingDouble(pos -> pos.getCenter().distanceTo(this.mimic.position()) + pos.getCenter().distanceTo(victim.position()) * 0.6));
        // Where it may not change anything it can only pretend. That is the second choice.
        for (BlockPos pos : blocks) if (this.mayChange(pos, victim)) return pos;
        return blocks.isEmpty() ? null : blocks.getFirst();
    }

    /** The block in front of the eyes first, then the one below it, then upwards. */
    private List<BlockPos> trunkOf(BlockPos log) {
        BlockPos.MutableBlockPos pos = log.mutable();
        while (this.level.getBlockState(pos.below()).is(BlockTags.LOGS)) pos.move(Direction.DOWN);
        List<BlockPos> trunk = new ArrayList<>();
        for (; trunk.size() < 7 && this.level.getBlockState(pos).is(BlockTags.LOGS); pos.move(Direction.UP)) trunk.add(pos.immutable());
        if (trunk.size() > 1) trunk.add(1, trunk.removeFirst());
        return trunk;
    }

    private boolean isOre(BlockPos pos) {
        return this.level.getBlockState(pos).is(Tags.Blocks.ORES);
    }

    private boolean isExposed(BlockPos pos) {
        for (Direction side : Direction.values()) if (side != Direction.DOWN && this.level.getBlockState(pos.relative(side)).isAir()) return true;
        return false;
    }

    private void gather(ServerPlayer victim) {
        if (this.breaking.isEmpty()) {
            this.crack(null, -1);
            this.go(this.drops.isEmpty() ? Goal.REST : Goal.COLLECT);
            return;
        }
        BlockPos pos = this.breaking.getFirst();
        BlockState state = this.level.getBlockState(pos);
        Vec3 center = Vec3.atCenterOf(pos);
        if (state.isAir()) {
            this.nextBlock();
            return;
        }
        double away = center.subtract(this.mimic.position()).horizontalDistance();
        boolean canHit = this.canHit(pos);
        // Once it has begun, it only moves when it has to.
        if (!canHit || (away > WORK_DISTANCE && this.progress == 0 && !this.mimic.getNavigation().isDone())) {
            this.walkTo(pos, victim, canHit);
            return;
        }
        if (!this.mimic.getNavigation().isDone()) this.halt();
        this.time = 0;
        this.face(center, 16);
        if (this.pause > 0) {
            this.pause--;
            return;
        }
        this.takeTool(state);
        this.mine(pos, state, victim);
    }

    private void walkTo(BlockPos pos, ServerPlayer victim, boolean canHit) {
        if (this.time > GIVE_UP_WALKING || (this.time > 2 && this.mimic.getNavigation().isDone() && !canHit)) {
            // Too high up or behind something. A player would leave it, too.
            this.ignored.add(pos);
            this.nextBlock();
            return;
        }
        if (this.mimic.getNavigation().isDone()) {
            Path path = this.mimic.getNavigation().createPath(pos, 1);
            if (path != null) this.mimic.getNavigation().moveTo(path, WALK_SPEED);
        }
        this.move(victim);
    }

    private void mine(BlockPos pos, BlockState state, ServerPlayer victim) {
        SoundType sound = state.getSoundType(this.level, pos, this.mimic);
        Vec3 center = Vec3.atCenterOf(pos);
        int needed = this.ticksFor(pos, state);
        // The arm never rests while the button is held down.
        if (this.progress % SWING_TICKS == 0) {
            this.mimic.swing(InteractionHand.MAIN_HAND);
            this.level.playSound(null, center.x, center.y, center.z, sound.getHitSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 4, sound.getPitch() * 0.5F);
        }
        if (++this.progress < needed) {
            this.crack(pos, this.progress * 10 / needed);
            return;
        }
        this.crack(null, -1);
        if (this.mayChange(pos, victim)) {
            this.level.destroyBlock(pos, true, this.mimic);
            this.drops.addAll(this.level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(0.5), item -> item.tickCount == 0));
            this.nextBlock();
        } else {
            // Without permission nothing breaks. It acts as if it gave up on this one.
            this.ignored.addAll(this.breaking);
            this.breaking.clear();
        }
    }

    private void nextBlock() {
        this.breaking.pollFirst();
        this.progress = 0;
        this.time = 0;
        this.pause = 3 + this.mimic.getRandom().nextInt(5);
    }

    /** As long as it takes a player with this tool. */
    private int ticksFor(BlockPos pos, BlockState state) {
        ItemStack tool = this.mimic.getMainHandItem();
        float speed = Math.max(1, tool.getDestroySpeed(state));
        boolean right = !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
        return Mth.clamp(Mth.ceil(state.getDestroySpeed(this.level, pos) * (right ? 30 : 100) / speed), 6, 90);
    }

    /** Nobody fells a tree with a sword. */
    private void takeTool(BlockState state) {
        if (this.mimic.getMainHandItem().getDestroySpeed(state) > 1) return;
        ItemStack tool = this.friendsItem.getDestroySpeed(state) > 1 ? this.friendsItem.copy()
                : new ItemStack(state.is(BlockTags.MINEABLE_WITH_PICKAXE) ? Items.IRON_PICKAXE : Items.IRON_AXE);
        this.mimic.setItemSlot(EquipmentSlot.MAINHAND, tool);
        this.pause = 5;
    }

    private boolean canHit(BlockPos pos) {
        Vec3 eye = this.mimic.getEyePosition();
        Vec3 center = Vec3.atCenterOf(pos);
        if (eye.distanceTo(center) > REACH) return false;
        BlockHitResult hit = this.level.clip(new ClipContext(eye, center, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, this.mimic));
        BlockState front = this.level.getBlockState(hit.getBlockPos());
        return hit.getBlockPos().equals(pos) || front.is(BlockTags.LEAVES) || front.canBeReplaced() || this.breaking.contains(hit.getBlockPos());
    }

    private void collect() {
        this.drops.removeIf(ItemEntity::isRemoved);
        if (this.drops.isEmpty()) {
            this.go(Goal.REST);
            return;
        }
        this.drops.sort(Comparator.comparingDouble(this.mimic::distanceToSqr));
        ItemEntity item = this.drops.getFirst();
        Vec3 delta = item.position().subtract(this.mimic.position());
        if (delta.horizontalDistance() < 1.4 && Math.abs(delta.y) < 2 && item.tickCount > 12) {
            this.loot.add(item.getItem().copy());
            this.mimic.take(item, item.getItem().getCount());
            item.discard();
            this.time = 0;
            return;
        }
        // Not worth climbing a tree for.
        if (this.time > COLLECT_TICKS || (this.time > 15 && Math.abs(delta.y) > 2.2)) {
            this.drops.removeFirst();
            this.time = 0;
            return;
        }
        if (this.time % 10 == 1) this.mimic.getNavigation().moveTo(item.getX(), item.getY(), item.getZ(), WALK_SPEED);
        this.steer();
        this.mimic.getLookControl().setLookAt(item.getX(), item.getY(), item.getZ(), 14, 14);
    }

    // ------------------------------------------------------------------ hello

    private void visit(ServerPlayer victim) {
        if (this.time == 1) this.mimic.setItemSlot(EquipmentSlot.MAINHAND, this.friendsItem.copy());
        double distance = this.mimic.distanceTo(victim);
        boolean sees = this.sees(victim);
        if (distance < HELLO_DISTANCE && sees) {
            this.go(Goal.HELLO);
            return;
        }
        this.blocked = this.mimic.position().distanceTo(this.lastPlace) < 0.05 ? this.blocked + 1 : 0;
        this.lastPlace = this.mimic.position();
        // There is no way to look for in the middle of a jump.
        if (this.time == 1 || this.blocked > BLOCKED_TICKS || (this.time % 10 == 0 && this.mimic.onGround())) {
            Path path = this.mimic.getNavigation().createPath(victim, 2);
            boolean end = path == null || path.getEndNode() == null || Vec3.atBottomCenterOf(path.getEndNode().asBlockPos()).distanceTo(this.mimic.position()) < 1.5;
            if (this.time > 10 && (end || this.blocked > BLOCKED_TICKS)) {
                this.blocked = 0;
                this.go(distance < DOOR_DISTANCE ? Goal.HELLO : Goal.REST);
                if (this.goal == Goal.REST) this.untilVisit = NEXT_VISIT;
                return;
            }
            if (path != null) this.mimic.getNavigation().moveTo(path, WALK_SPEED);
        }
        if (this.time > GIVE_UP_VISIT) {
            this.untilVisit = NEXT_VISIT;
            this.go(Goal.REST);
            return;
        }
        // Runs the long way, and walks the last steps.
        this.mimic.setSprinting(distance > (this.mimic.isSprinting() ? SPRINT_FROM - 2 : SPRINT_FROM));
        this.move(victim);
        if (this.mimic.isSprinting() && this.mimic.onGround() && this.time > 15 && this.mimic.getRandom().nextInt(22) == 0) this.mimic.getJumpControl().jump();
    }

    private void hello(ServerPlayer victim) {
        this.face(victim.getEyePosition(), 14);
        if (this.time == BOW_AT) this.mimic.bow();
        if (this.mimic.distanceTo(victim) > DOOR_DISTANCE + 2) this.go(Goal.VISIT);
        else if (this.time > HELLO_TICKS) this.go(Goal.TURN_AWAY);
    }

    /** Behind a closed door nothing happens, and it goes back to work. */
    private boolean turnAway(ServerPlayer victim) {
        Vec3 away = this.mimic.position().scale(2).subtract(victim.position());
        this.face(new Vec3(away.x, this.mimic.getEyeY() - 0.4, away.z), 12);
        if (this.time < TURN_TICKS) return false;
        this.untilVisit = NEXT_VISIT;
        boolean change = this.mimic.distanceTo(victim) < DOOR_DISTANCE && this.sees(victim);
        this.go(Goal.REST);
        return change;
    }

    // ------------------------------------------------------------------ moving and looking

    private void move(ServerPlayer victim) {
        this.steer();
        RandomSource random = this.mimic.getRandom();
        if (this.glance <= 0 && random.nextInt(this.goal == Goal.VISIT ? 30 : 110) == 0) this.glance = 14 + random.nextInt(20);
        if (this.glance <= 0 || !this.lookAtVictim(victim)) this.lookAhead();
    }

    /** The way goes from block to block. A player cuts the corners. */
    private void steer() {
        Path path = this.mimic.getNavigation().getPath();
        if (path == null || path.isDone() || !this.mimic.onGround()) return;
        int next = path.getNextNodeIndex();
        for (int i = Math.min(next + 7, path.getNodeCount() - 1); i > next; i--) {
            if (this.isStraight(path.getEntityPosAtNode(this.mimic, i))) {
                path.setNextNodeIndex(i);
                return;
            }
        }
    }

    /** Level ground without anything in the way, as wide as its shoulders. */
    private boolean isStraight(Vec3 to) {
        Vec3 from = this.mimic.position();
        if (Math.abs(to.y - from.y) > 0.1) return false;
        Vec3 way = to.subtract(from);
        Vec3 side = new Vec3(-way.z, 0, way.x).normalize().scale(0.36);
        int steps = Mth.ceil(way.length() * 2);
        for (int i = 1; i <= steps; i++) {
            Vec3 middle = from.add(way.scale((double) i / steps));
            for (int k = -1; k <= 1; k += 2) {
                BlockPos feet = BlockPos.containing(middle.add(side.scale(k)).add(0, 0.1, 0));
                if (!this.isFree(feet) || !this.isFree(feet.above()) || this.isFree(feet.below())) return false;
            }
        }
        return true;
    }

    private boolean isFree(BlockPos pos) {
        return this.level.getBlockState(pos).getCollisionShape(this.level, pos).isEmpty();
    }

    private boolean sees(ServerPlayer victim) {
        return Sight.clear(this.level, this.mimic.getEyePosition(), victim.getEyePosition());
    }

    private boolean lookAtVictim(ServerPlayer victim) {
        this.glance--;
        if (!this.sees(victim)) return false;
        this.mimic.getLookControl().setLookAt(victim.getX(), victim.getEyeY(), victim.getZ(), 13, 13);
        return true;
    }

    /** A little down, where the next step goes. The mouse moves in small jerks and then rests. */
    private void lookAhead() {
        if (this.mimic.getRandom().nextInt(25) == 0) this.lookPitch = 4 + this.mimic.getRandom().nextFloat() * 14;
        Vec3 ahead = this.mimic.getEyePosition().add(Vec3.directionFromRotation(this.lookPitch, this.mimic.getYRot()).scale(5));
        this.mimic.getLookControl().setLookAt(ahead.x, ahead.y, ahead.z, 12, 8);
    }

    private void face(Vec3 to, float turn) {
        Vec3 delta = to.subtract(this.mimic.getEyePosition());
        float yaw = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90;
        this.mimic.setYRot(Mth.approachDegrees(this.mimic.getYRot(), yaw, turn));
        this.mimic.getLookControl().setLookAt(to.x, to.y, to.z, turn + 6, turn);
    }

    private void crack(@Nullable BlockPos pos, int stage) {
        if (this.cracked != null && !this.cracked.equals(pos)) this.level.destroyBlockProgress(this.mimic.getId(), this.cracked, -1);
        if (pos != null) this.level.destroyBlockProgress(this.mimic.getId(), pos, stage);
        this.cracked = pos;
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
