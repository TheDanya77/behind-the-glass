package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.ModRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/**
 * Walls do not count for this one. It takes the way on foot if that is short, otherwise it goes in a straight line:
 * through blocks, up walls and along ceilings, from where it drops on the player.
 */
public class RipperEntity extends HauntEntity {
    /** The side it holds on to: DOWN is the floor, UP the ceiling, anything else a wall. */
    private static final EntityDataAccessor<Direction> SURFACE = SynchedEntityData.defineId(RipperEntity.class, EntityDataSerializers.DIRECTION);

    /** Blocks per tick. A little slower than a sprint, so that running away works. */
    private static final double CRAWL_SPEED = 0.26;
    private static final double CLIMB_SPEED = 0.24;
    private static final double LEAP_SPEED = 0.5;
    private static final int LEAP_HEIGHT = 7;
    /** Ticks to break a block: a base, and more for hard ones. Stone takes 6 ticks, obsidian the maximum. */
    private static final float DIG_BASE = 4;
    private static final float DIG_PER_HARDNESS = 1.5F;
    private static final int DIG_MAX = 40;
    /** A way on foot this much longer than the straight line is not worth it. */
    private static final double MAX_DETOUR = 1.6;
    private static final int AMBUSH_COOLDOWN = 100;
    private static final int GIVE_UP_TICKS = 600;
    private static final int STUCK_TICKS = 8;
    /** Ticks between two step sounds. */
    private static final int STEP_TICKS = 3;

    private final List<BlockPos> digging = new ArrayList<>();
    private int digTicks;
    private int digNeeded;
    private int refusedTicks;
    private boolean walking;
    private int directTicks;
    private boolean ambush;
    private int ambushCooldown = 10;
    private int airTicks;
    private int stillTicks;
    private int noProgressTicks;
    private double closest = Double.MAX_VALUE;
    /** Position at the last step sound. */
    private Vec3 lastPos = Vec3.ZERO;
    private Vec3 previousPos = Vec3.ZERO;

    private float wall;
    private float wallOld;
    private float ceiling;
    private float ceilingOld;

    public RipperEntity(EntityType<? extends RipperEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 50).add(Attributes.MOVEMENT_SPEED, 0.345)
                .add(Attributes.ATTACK_DAMAGE, 7).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SURFACE, Direction.DOWN);
    }

    public Direction getSurface() {
        return this.entityData.get(SURFACE);
    }

    private void hold(Direction surface) {
        this.entityData.set(SURFACE, surface);
        this.setNoGravity(surface != Direction.DOWN);
    }

    private void letGo() {
        this.ambush = false;
        this.airTicks = 0;
        this.hold(Direction.DOWN);
    }

    @Override
    protected void collapse() {
        this.stopDigging();
        this.letGo();
        super.collapse();
    }

    // ------------------------------------------------------------------ client animation

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) return;
        Direction surface = this.getSurface();
        this.wallOld = this.wall;
        this.ceilingOld = this.ceiling;
        this.wall = Mth.approach(this.wall, surface.getAxis().isHorizontal() ? 1 : 0, 0.2F);
        this.ceiling = Mth.approach(this.ceiling, surface == Direction.UP ? 1 : 0, 0.2F);
    }

    /** 0..1: how far the model is turned up against a wall. */
    public float onWall(float partialTick) {
        return Mth.lerp(partialTick, this.wallOld, this.wall);
    }

    /** 0..1: how far the model is turned upside down. */
    public float onCeiling(float partialTick) {
        return Mth.lerp(partialTick, this.ceilingOld, this.ceiling);
    }

    /** Climbing moves the legs too. */
    @Override
    public void calculateEntityAnimation(boolean includeHeight) {
        super.calculateEntityAnimation(true);
    }

    /** It never stoops. For this one the pose means: legs folded, because there is a wall on both sides. */
    @Override
    protected boolean underLowCeiling() {
        Vec3 side = Vec3.directionFromRotation(0, this.yBodyRot + 90);
        for (int k = -1; k <= 1; k += 2) {
            if (!this.isSolid(BlockPos.containing(this.position().add(side.scale(k * 0.8)).add(0, 0.5, 0)))) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ hunting

    protected boolean isSolid(BlockPos pos) {
        return !this.level().getBlockState(pos).getCollisionShape(this.level(), pos).isEmpty();
    }

    private boolean mayDig() {
        return this.refusedTicks <= 0 && HauntConfig.DIG_BLOCKS.get() && EventHooks.canEntityGrief(this.level(), this);
    }

    private boolean isDiggable(BlockPos pos) {
        return this.level().getBlockState(pos).getDestroySpeed(this.level(), pos) >= 0;
    }

    @Override
    protected Arrival chooseArrival(int ceiling) {
        return dropOrClimb(ceiling);
    }

    @Override
    protected int climbTicks() {
        return 28;
    }

    @Override
    protected float buriedDepth() {
        return 3F;
    }

    /** It may have been on a wall before. */
    @Override
    public void startArrival() {
        this.stopDigging();
        this.letGo();
        super.startArrival();
    }

    @Override
    protected void tickHunt() {
        if (this.refusedTicks > 0) this.refusedTicks--;
        if (this.ambushCooldown > 0) this.ambushCooldown--;
        if (this.directTicks > 0) this.directTicks--;
        if (this.findTarget() == null) this.stopDigging();
        super.tickHunt();
        if (this.getAction() == Action.HUNT && this.tickCount % this.stepTicks() == 0 && !this.isAfloat() && this.position().distanceToSqr(this.lastPos) > 0.09) {
            boolean floor = this.getSurface() == Direction.DOWN;
            this.playMovingSound(floor);
        }
        if (this.tickCount % this.stepTicks() == 0) this.lastPos = this.position();
        if (this.tickCount % 110 == 0) this.playSound(this.callSound(), this.callVolume(), 0.9F + this.random.nextFloat() * 0.2F);
    }

    @Override
    protected void onTargetChanged() {
        this.stopDigging();
        this.closest = Double.MAX_VALUE;
        this.noProgressTicks = 0;
        this.directTicks = 0;
        super.onTargetChanged();
    }

    @Override
    protected boolean swimTo(ServerPlayer target) {
        // In the middle of a wall or a tunnel, water does not matter.
        if (!this.digging.isEmpty() || this.getSurface() != Direction.DOWN || !super.swimTo(target)) return false;
        this.walking = false;
        this.stillTicks = 0;
        return true;
    }

    protected int stepTicks() {
        return STEP_TICKS;
    }

    protected void playMovingSound(boolean floor) {
        this.playSound(ModRegistry.RIPPER_STEP.get(), this.stepVolume(1.8F), (floor ? 0.9F : 1.15F) + this.random.nextFloat() * 0.2F);
        if (!floor && this.tickCount % (STEP_TICKS * 2) == 0) this.playSound(ModRegistry.SKITTER.get(), this.stepVolume(1.4F), 1.0F);
    }

    protected float callVolume() {
        return 1.8F;
    }

    protected SoundEvent callSound() {
        return ModRegistry.RIPPER_CALL.get();
    }

    /** Blocks per tick in a straight line. */
    protected double crawlSpeed() {
        return CRAWL_SPEED;
    }

    protected double climbSpeed() {
        return CLIMB_SPEED;
    }

    /** More blocks to take out together with the ones in the way. On the ground the hole is at least as high as a door. */
    protected void widen(List<BlockPos> blocks, Direction ahead) {
        this.addDiggable(blocks, this.blockPosition().relative(ahead).above());
    }

    protected void addDiggable(List<BlockPos> blocks, BlockPos pos) {
        if (!blocks.contains(pos) && this.isSolid(pos) && this.isDiggable(pos)) blocks.add(pos);
    }

    @Override
    protected void pursue(ServerPlayer target, boolean sees) {
        if (!this.mayDig()) {
            // No griefing: it has to use windows and doors like the others.
            this.stopDigging();
            this.letGo();
            super.pursue(target, sees);
            return;
        }
        double distance = this.distanceTo(target);
        if (distance < this.closest - 0.5) {
            this.closest = distance;
            this.noProgressTicks = 0;
        } else if (++this.noProgressTicks > GIVE_UP_TICKS) {
            this.vanish();
            return;
        }
        if (this.noProgressTicks % 100 == 99) this.closest = distance;
        if (!this.digging.isEmpty()) {
            this.tickDig();
            return;
        }
        Vec3 delta = target.position().subtract(this.position());
        // xo, yo, zo are already equal to the position here, so it needs its own memory.
        this.stillTicks = this.position().distanceToSqr(this.previousPos) < 0.001 ? this.stillTicks + 1 : 0;
        this.previousPos = this.position();
        // Standing next to the player and hitting is not being stuck.
        if (this.stillTicks > STUCK_TICKS && !(sees && distance < 2.5)) {
            this.unstick();
            return;
        }
        if (this.getSurface() == Direction.DOWN && this.onGround()) {
            if (sees && this.ambushCooldown <= 0 && this.canAmbush(target, delta)) {
                this.ambushCooldown = AMBUSH_COOLDOWN;
                this.ambush = true;
                this.walking = false;
                this.airTicks = 0;
                this.getNavigation().stop();
                this.hold(Direction.UP);
                this.playSound(ModRegistry.BONE_CRACK.get(), 1.5F, 0.6F);
            } else if (this.directTicks <= 0 && (this.tickCount % 8 == 0 || this.actionTicks <= 1)) {
                this.walking = this.walk(target, delta.length());
            }
        }
        if (this.walking) {
            if (sees && this.getNavigation().isDone() && (distance < 6 || isInWater(target))) {
                this.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), this.huntSpeed());
            }
            this.clearWay(target);
            return;
        }
        this.getNavigation().stop();
        if (this.ambush) this.tickAmbush(delta);
        else this.crawl(delta);
    }

    private boolean walk(ServerPlayer target, double straight) {
        Path path = this.getNavigation().createPath(target, 0);
        return path != null && path.canReach() && path.getNodeCount() < straight * MAX_DETOUR + 4 && this.getNavigation().moveTo(path, this.huntSpeed());
    }

    /** Straight towards the target. */
    private void crawl(Vec3 delta) {
        double flat = delta.horizontalDistance();
        Direction ahead = Math.abs(delta.x) > Math.abs(delta.z) ? (delta.x > 0 ? Direction.EAST : Direction.WEST) : (delta.z > 0 ? Direction.SOUTH : Direction.NORTH);
        List<BlockPos> wall = this.solidAhead(ahead);
        boolean climbing = this.getSurface() != Direction.DOWN;
        boolean stuckAtWall = !wall.isEmpty() && !wall.stream().allMatch(this::isDiggable);
        boolean wantsUp = delta.y > (climbing ? 0.02 : 1.2) && (!wall.isEmpty() || flat < 1.2 || this.getSurface() == Direction.UP);
        if (wantsUp || stuckAtWall) this.climb(ahead, wall, delta, flat);
        else if (delta.y < -1.2 && flat < 1) this.digDown();
        else this.advance(ahead, wall, delta, flat);
    }

    private void advance(Direction ahead, List<BlockPos> wall, Vec3 delta, double flat) {
        if (!wall.isEmpty() && (this.horizontalCollision || this.getSurface() != Direction.DOWN)) {
            if (this.getSurface() == Direction.DOWN) this.widen(wall, ahead);
            this.dig(wall);
            return;
        }
        if (this.getSurface() != Direction.DOWN) this.letGo();
        double y = this.getDeltaMovement().y;
        Vec3 move = flat < 0.05 ? Vec3.ZERO : new Vec3(delta.x / flat, 0, delta.z / flat).scale(Math.min(flat, this.crawlSpeed()));
        if (this.horizontalCollision) {
            // Caught on a corner: along one axis, in the middle of the tunnel.
            Vec3 center = Vec3.atBottomCenterOf(this.blockPosition()).subtract(this.position());
            move = Vec3.atLowerCornerOf(ahead.getNormal()).scale(this.crawlSpeed()).add(ahead.getAxis() == Direction.Axis.X ? 0 : center.x * 0.5, 0, ahead.getAxis() == Direction.Axis.Z ? 0 : center.z * 0.5);
        }
        this.setDeltaMovement(move.x, y, move.z);
        this.turn(move);
    }

    private void climb(Direction ahead, List<BlockPos> wall, Vec3 delta, double flat) {
        List<BlockPos> above = this.solidIn(this.getBoundingBox().move(0, 0.15, 0));
        if (!above.isEmpty()) {
            if (wall.isEmpty() && flat > 1.2) {
                // Hanging from the ceiling, not below the player yet.
                this.hold(Direction.UP);
                this.setDeltaMovement(delta.x / flat * this.crawlSpeed(), 0.1, delta.z / flat * this.crawlSpeed());
                this.turn(delta);
                return;
            }
            Vec3 center = this.toCenter();
            if (center.horizontalDistance() > 0.15 && above.size() > 1) {
                if (this.getSurface() == Direction.DOWN) this.hold(ahead);
                this.setDeltaMovement(center.x * 0.5, 0, center.z * 0.5);
                return;
            }
            if (this.getSurface() == Direction.DOWN) this.hold(Direction.UP);
            this.dig(above);
            return;
        }
        if (!wall.isEmpty()) {
            this.airTicks = 0;
            this.hold(ahead);
            Vec3 push = Vec3.atLowerCornerOf(ahead.getNormal()).scale(0.1);
            this.setDeltaMovement(push.x, this.climbSpeed(), push.z);
            this.turn(push);
            return;
        }
        // Nothing to hold on to: a leap to the ceiling, or through the hole that it has just made.
        boolean support = !this.solidIn(this.getBoundingBox().inflate(0.4, 0, 0.4)).isEmpty();
        if (support && this.getSurface() != Direction.DOWN) {
            this.airTicks = 0;
            this.setDeltaMovement(0, this.climbSpeed(), 0);
        } else if (this.getSurface() == Direction.UP && ++this.airTicks < 16) {
            this.setDeltaMovement(0, LEAP_SPEED, 0);
        } else if (this.onGround() && this.ceilingAbove(this.position()) > 0) {
            this.airTicks = 0;
            this.hold(Direction.UP);
        } else {
            this.letGo();
            if (flat > 0.05) this.setDeltaMovement(delta.x / flat * Math.min(flat, this.crawlSpeed()), this.getDeltaMovement().y, delta.z / flat * Math.min(flat, this.crawlSpeed()));
        }
    }

    private void digDown() {
        if (this.getSurface() != Direction.DOWN) this.letGo();
        if (!this.onGround()) return;
        Vec3 center = this.toCenter();
        if (center.horizontalDistance() > 0.15) {
            this.setDeltaMovement(center.x * 0.5, this.getDeltaMovement().y, center.z * 0.5);
            return;
        }
        List<BlockPos> below = this.solidIn(this.getBoundingBox().move(0, -0.15, 0));
        if (below.isEmpty()) return;
        if (below.stream().allMatch(this::isDiggable)) this.dig(below);
        else this.directTicks = 0;
    }

    private Vec3 toCenter() {
        return Vec3.atBottomCenterOf(this.blockPosition()).subtract(this.position()).multiply(1, 0, 1);
    }

    /** Distance to the ceiling, or 0 if there is none that it could reach. */
    private int ceilingAbove(Vec3 from) {
        BlockPos pos = BlockPos.containing(from);
        for (int i = 2; i <= LEAP_HEIGHT; i++) {
            if (this.isSolid(pos.above(i))) return i;
        }
        return 0;
    }

    private boolean canAmbush(ServerPlayer target, Vec3 delta) {
        double flat = delta.horizontalDistance();
        return flat > 5 && flat < 16 && Math.abs(delta.y) < 1.5 && this.ceilingAbove(this.position()) > this.getBbHeight() + 1.1 && this.ceilingAbove(target.position()) > 2;
    }

    /** Along the ceiling until it is above the player. Then it lets go. */
    private void tickAmbush(Vec3 delta) {
        double flat = delta.horizontalDistance();
        boolean touching = !this.solidIn(this.getBoundingBox().move(0, 0.2, 0)).isEmpty();
        this.airTicks = touching ? 0 : this.airTicks + 1;
        if (flat < 0.9 || this.airTicks > 16 || (touching && this.horizontalCollision)) {
            this.letGo();
            return;
        }
        double speed = touching ? this.crawlSpeed() : 0.1;
        this.setDeltaMovement(delta.x / flat * speed, touching ? 0.1 : LEAP_SPEED, delta.z / flat * speed);
        this.turn(delta);
    }

    protected void turn(Vec3 direction) {
        if (direction.horizontalDistanceSqr() < 0.0001) return;
        float yaw = (float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90;
        this.setYRot(Mth.approachDegrees(this.getYRot(), yaw, 30));
        this.setYBodyRot(this.getYRot());
    }

    /** Solid blocks right in front of the hitbox. */
    private List<BlockPos> solidAhead(Direction direction) {
        List<BlockPos> result = new ArrayList<>();
        BlockPos next = this.blockPosition().relative(direction);
        for (int y = Mth.floor(this.getY() + 1.0E-4); y <= Mth.floor(this.getY() + this.getBbHeight() - 0.01); y++) {
            BlockPos pos = next.atY(y);
            if (this.isSolid(pos)) result.add(pos);
        }
        return result;
    }

    private List<BlockPos> solidIn(AABB box) {
        List<BlockPos> result = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            for (AABB part : this.level().getBlockState(pos).getCollisionShape(this.level(), pos).toAabbs()) {
                if (part.move(pos).intersects(box)) {
                    result.add(pos.immutable());
                    break;
                }
            }
        }
        return result;
    }

    /** By now it has tried to dig. */
    @Override
    protected void changeTactic(ServerPlayer target, int attempt) {
        this.stopDigging();
        this.letGo();
        this.closest = Double.MAX_VALUE;
        super.changeTactic(target, attempt);
    }

    /** Fences, sand that fell on it, odd shapes: it breaks whatever touches it, except the floor. */
    private void unstick() {
        this.stillTicks = 0;
        this.walking = false;
        this.directTicks = 60;
        List<BlockPos> around = this.solidIn(this.getBoundingBox().inflate(0.35, 0, 0.35).expandTowards(0, 0.3, 0));
        around.removeIf(pos -> !this.isDiggable(pos));
        if (around.isEmpty()) this.letGo();
        else this.dig(around);
    }

    // ------------------------------------------------------------------ digging

    private void dig(List<BlockPos> blocks) {
        this.stopDigging();
        float needed = 0;
        for (BlockPos pos : blocks) {
            this.digging.add(pos.immutable());
            needed = Math.max(needed, DIG_BASE + this.level().getBlockState(pos).getDestroySpeed(this.level(), pos) * DIG_PER_HARDNESS);
        }
        this.digNeeded = (int) Math.min(needed, DIG_MAX);
        this.setAction(Action.DIG);
    }

    private void tickDig() {
        this.stopMoving();
        this.stillTicks = 0;
        // Digging is progress too, otherwise obsidian would look like being stuck.
        if (this.noProgressTicks > 0) this.noProgressTicks--;
        BlockPos first = this.digging.getFirst();
        this.turn(Vec3.atCenterOf(first).subtract(this.position()));
        this.digTicks++;
        BlockState state = this.level().getBlockState(first);
        if (this.digTicks % 3 == 1) {
            SoundType sound = state.getSoundType(this.level(), first, this);
            this.level().playSound(null, first, sound.getHitSound(), SoundSource.HOSTILE, 2.0F, 0.6F + this.random.nextFloat() * 0.2F);
        }
        if (this.digTicks < this.digNeeded) {
            this.level().destroyBlockProgress(this.getId(), first, this.digTicks * 9 / this.digNeeded);
            return;
        }
        for (BlockPos pos : this.digging) {
            BlockState block = this.level().getBlockState(pos);
            if (block.isAir() || !this.isDiggable(pos)) continue;
            // Another mod protects this place: stop digging here for a while.
            if (!EventHooks.onEntityDestroyBlock(this, pos, block)) this.refusedTicks = 200;
            else this.level().destroyBlock(pos, true, this);
        }
        this.stopDigging();
    }

    private void stopDigging() {
        if (!this.digging.isEmpty()) this.level().destroyBlockProgress(this.getId(), this.digging.getFirst(), -1);
        this.digging.clear();
        this.digTicks = 0;
        if (this.getAction() == Action.DIG) this.setAction(Action.HUNT);
    }

    /** A door is just another block. */
    @Override
    protected void handleDoor(BlockPos pos) {
        if (!this.mayDig()) super.handleDoor(pos);
        else if (this.digging.isEmpty() && this.isSolid(pos) && this.isDiggable(pos)) this.dig(List.of(pos));
    }

    @Override
    protected void startScare(ServerPlayer target) {
        this.stopDigging();
        this.letGo();
        this.walking = false;
        super.startScare(target);
    }

    @Override
    protected void leave() {
        this.stopDigging();
        this.letGo();
        super.leave();
    }

    @Override
    public void vanish() {
        if (this.level() instanceof ServerLevel) this.stopDigging();
        super.vanish();
    }

    /** Cracks would stay if it was removed in the middle of digging. */
    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide()) this.stopDigging();
        super.remove(reason);
    }

    /** Sand and gravel fall into its tunnels. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && source.getEntity() == null && source.is(DamageTypes.IN_WALL)) return false;
        return super.hurt(source, amount);
    }

    @Override
    protected boolean climbsAway() {
        return this.getSurface() != Direction.DOWN;
    }

    @Override
    protected int maxClimb() {
        return 14;
    }

    @Override
    protected double squeezeSpeed() {
        return 0.26;
    }

    @Override
    protected double scareDistance() {
        return 1.45;
    }

    @Override
    public Vec3 facePosition() {
        if (this.getSurface().getAxis().isHorizontal()) return this.faceAt(0.1, 1.5);
        return this.faceAt(1.0, 0.5);
    }

    @Override
    protected float huntSpeed() {
        return 1.0F;
    }

    @Override
    protected double swimSpeed() {
        return 0.27;
    }

    @Override
    protected SoundEvent scareSound() {
        return ModRegistry.SCARE_RIPPER.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // tickHunt() plays the steps, because on walls and ceilings vanilla plays none.
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModRegistry.RIPPER_CALL.get();
    }
}
