package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.util.Sight;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Over three blocks tall, on two legs near the player and on four while it is far away. Digs and climbs like the Ripper, and
 * jumps from very far away to the place where the player is standing. Whoever steps aside in time is not hit.
 */
public class MaulerEntity extends RipperEntity {
    private static final EntityDataAccessor<Boolean> UPRIGHT = SynchedEntityData.defineId(MaulerEntity.class, EntityDataSerializers.BOOLEAN);
    /** Stands up at this distance from the player, and goes down again a little farther away, so that it does not flicker. */
    private static final double STAND_UP_AT = 30;
    private static final double GO_DOWN_AT = 34;

    private static final double RUN_SPEED = 0.62;
    private static final double CLIMB_SPEED = 0.42;
    private static final int STEP_TICKS = 6;

    private static final double LEAP_MIN = 8;
    private static final double LEAP_MAX = 34;
    private static final double LEAP_MAX_UP = 12;
    /** Blocks per tick through the air. */
    private static final double LEAP_SPEED = 1.35;
    private static final int LEAP_MIN_TICKS = 11;
    private static final double LEAP_GRAVITY = 0.08;
    /** The crouch before the jump is the warning. */
    private static final int WINDUP_TICKS = 13;
    /** After a miss it slides on and turns around. It never stands still. */
    private static final int SLIDE_TICKS = 6;
    private static final double SLIDE_SPEED = 0.45;
    private static final int LEAP_COOLDOWN = 70;
    private static final int LEAP_RETRY = 15;
    private static final int GAP_LOOK_AHEAD = 3;
    private static final int GAP_DEPTH = 4;

    private int leapCooldown = 6;
    private int leapTicks;
    private Vec3 leapVelocity = Vec3.ZERO;

    private float upright = 1;
    private float uprightOld = 1;

    public MaulerEntity(EntityType<? extends MaulerEntity> type, Level level) {
        super(type, level);
        this.xpReward = 40;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 90).add(Attributes.MOVEMENT_SPEED, 0.53)
                .add(Attributes.ATTACK_DAMAGE, 8).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.9);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(UPRIGHT, true);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) return;
        this.uprightOld = this.upright;
        this.upright = Mth.approach(this.upright, this.entityData.get(UPRIGHT) ? 1 : 0, 0.1F);
    }

    public boolean isUpright() {
        return this.entityData.get(UPRIGHT);
    }

    /** 0..1: how far it has stood up. */
    public float upright(float partialTick) {
        return Mth.lerp(partialTick, this.uprightOld, this.upright);
    }

    private void choosePosture() {
        ServerPlayer target = this.findTarget();
        if (target != null) this.entityData.set(UPRIGHT, this.distanceTo(target) < (this.isUpright() ? GO_DOWN_AT : STAND_UP_AT));
    }

    @Override
    protected Arrival chooseArrival(int ceiling) {
        return Arrival.GROUND;
    }

    @Override
    protected int climbTicks() {
        return 48;
    }

    @Override
    protected float buriedDepth() {
        return 5.4F;
    }

    /** Now everybody may know. */
    @Override
    protected void onArrived() {
        this.playSound(ModRegistry.MAULER_HOWL.get(), 8.0F, 1.0F);
    }

    @Override
    protected void tickHunt() {
        this.choosePosture();
        if (this.leapCooldown > 0) this.leapCooldown--;
        switch (this.getAction()) {
            case WINDUP -> this.tickWindup();
            case CHARGE -> this.tickLeap();
            case STUNNED -> this.tickSlide();
            default -> {
                // It jumps over ravines instead of falling into them.
                if (this.leapCooldown > 0 && this.gapAhead()) this.leapCooldown = 0;
                ServerPlayer target = this.leapCooldown > 0 || !this.onGround() || this.getSurface() != Direction.DOWN || this.getAction() != Action.HUNT ? null : this.findTarget();
                if (target != null && this.planLeap(target)) {
                    this.getNavigation().stop();
                    this.setAction(Action.WINDUP);
                    this.playSound(ModRegistry.MAULER_GROWL.get(), 5.0F, 0.95F + this.random.nextFloat() * 0.1F);
                    return;
                }
                if (this.leapCooldown <= 0) this.leapCooldown = LEAP_RETRY;
                super.tickHunt();
            }
        }
    }

    private boolean gapAhead() {
        ServerPlayer target = this.onGround() ? this.findTarget() : null;
        if (target == null) return false;
        Vec3 delta = target.position().subtract(this.position()).multiply(1, 0, 1);
        if (delta.length() < LEAP_MIN) return false;
        for (int i = 1; i <= GAP_LOOK_AHEAD; i++) {
            BlockPos feet = BlockPos.containing(this.position().add(delta.normalize().scale(i)));
            boolean floor = false;
            for (int down = 0; down <= GAP_DEPTH && !floor; down++) floor = this.isSolid(feet.below(down));
            if (!floor) return true;
        }
        return false;
    }

    /** Aims at the place where the player is now. False if it is too near, too far or something is in the way. */
    private boolean planLeap(ServerPlayer target) {
        Vec3 delta = target.position().subtract(this.position());
        double flat = delta.horizontalDistance();
        if (flat < LEAP_MIN || flat > LEAP_MAX || delta.y > LEAP_MAX_UP) return false;
        if (!Sight.clear(this.level(), this.getEyePosition(), target.getEyePosition())) return false;
        int time = Math.max(LEAP_MIN_TICKS, Mth.ceil(flat / LEAP_SPEED));
        Vec3 velocity = new Vec3(delta.x / time, delta.y / time + LEAP_GRAVITY * time / 2, delta.z / time);
        AABB box = this.getBoundingBox().deflate(0.05);
        for (int i = 1; i < time; i++) {
            if (!this.level().noCollision(this, box.move(velocity.x * i, velocity.y * i - LEAP_GRAVITY * i * i / 2, velocity.z * i))) return false;
        }
        this.leapVelocity = velocity;
        this.leapTicks = time;
        return true;
    }

    private void tickWindup() {
        this.stopMoving();
        ServerPlayer target = this.findTarget();
        if (target != null) this.face(target.getEyePosition(), 30);
        if (this.actionTicks < WINDUP_TICKS) return;
        if (target == null || !this.planLeap(target)) {
            this.leapCooldown = LEAP_RETRY;
            this.setAction(Action.HUNT);
            return;
        }
        this.setAction(Action.CHARGE);
        this.setNoGravity(true);
        this.playSound(ModRegistry.MAULER_STEP.get(), 5.0F, 0.75F);
    }

    private void tickLeap() {
        this.getNavigation().stop();
        ServerPlayer target = this.findTarget();
        double time = this.actionTicks - 0.5;
        // Set every tick, because air drag would make it land too early.
        this.setDeltaMovement(this.leapVelocity.x, this.leapVelocity.y - LEAP_GRAVITY * time, this.leapVelocity.z);
        this.turn(this.leapVelocity);
        if (target != null && this.getBoundingBox().inflate(0.9, 0.5, 0.9).intersects(target.getBoundingBox())) {
            this.land();
            this.setAction(Action.HUNT);
            if (this.hasScared()) {
                this.strike(target, 25);
                target.knockback(1.3, -this.leapVelocity.x, -this.leapVelocity.z);
                target.hurtMarked = true;
            }
            // Otherwise the jumpscare starts by itself, because it is right in front of the player.
            return;
        }
        if (this.actionTicks > 2 && this.isAfloat()) {
            this.land();
            this.setAction(Action.HUNT);
            return;
        }
        boolean landed = this.actionTicks > 2 && this.verticalCollisionBelow;
        if (!landed && this.actionTicks <= this.leapTicks + 12 && !(this.horizontalCollision && this.actionTicks > 2)) return;
        this.land();
        boolean near = target != null && this.distanceTo(target) < 4 && !this.hasScared();
        this.setAction(landed && !near ? Action.STUNNED : Action.HUNT);
    }

    private void tickSlide() {
        ServerPlayer target = this.findTarget();
        if (target != null) this.face(target.getEyePosition(), 45);
        double speed = SLIDE_SPEED * (1 - (double) this.actionTicks / (SLIDE_TICKS + 2));
        this.setDeltaMovement(this.leapVelocity.x * speed, this.getDeltaMovement().y, this.leapVelocity.z * speed);
        if (this.actionTicks >= SLIDE_TICKS) this.setAction(Action.HUNT);
    }

    private void land() {
        this.leapCooldown = LEAP_COOLDOWN;
        this.setNoGravity(false);
        this.stopMoving();
        this.playSound(ModRegistry.MAULER_STEP.get(), 6.0F, 0.65F);
    }

    @Override
    protected void startScare(ServerPlayer target) {
        this.leapCooldown = LEAP_COOLDOWN;
        super.startScare(target);
    }

    // ------------------------------------------------------------------ what is different from the Ripper

    /** Its holes in walls are three blocks wide and high. */
    @Override
    protected void widen(List<BlockPos> blocks, Direction ahead) {
        BlockPos center = this.blockPosition().relative(ahead);
        for (int side = -1; side <= 1; side++) {
            for (int y = 0; y <= 2; y++) this.addDiggable(blocks, center.relative(ahead.getClockWise(), side).above(y));
        }
    }

    @Override
    protected double crawlSpeed() {
        return RUN_SPEED;
    }

    @Override
    protected double climbSpeed() {
        return CLIMB_SPEED;
    }

    @Override
    protected int stepTicks() {
        return STEP_TICKS;
    }

    @Override
    protected void playMovingSound(boolean floor) {
        this.playSound(ModRegistry.MAULER_STEP.get(), this.stepVolume(5.0F), 0.92F + this.random.nextFloat() * 0.2F);
    }

    @Override
    protected float callVolume() {
        return 4.0F;
    }

    @Override
    protected SoundEvent callSound() {
        return ModRegistry.MAULER_GROWL.get();
    }

    /** On all fours under anything that is lower than its ears. */
    @Override
    protected boolean underLowCeiling() {
        Vec3 forward = Vec3.directionFromRotation(0, this.yBodyRot);
        for (double distance : new double[] {-0.5, 0, 0.8, 1.6}) {
            BlockPos feet = BlockPos.containing(this.position().add(forward.scale(distance)).add(0, 0.1, 0));
            if (this.isSolid(feet.above(2)) || this.isSolid(feet.above(3))) return true;
        }
        return false;
    }

    @Override
    public float getPickRadius() {
        return 0.5F;
    }

    @Override
    protected double scareDistance() {
        return 1.7;
    }

    @Override
    public Vec3 facePosition() {
        if (this.getSurface().getAxis().isHorizontal()) return this.faceAt(0.1, 2.0);
        if (this.getAction() == Action.SCARE || !this.isUpright() || this.underLowCeiling()) return this.faceAt(1.4, 1.5);
        return this.getAction() == Action.STAND ? this.faceAt(0.9, 2.6) : this.faceAt(1.3, 2.2);
    }

    @Override
    protected double swimSpeed() {
        return 0.42;
    }

    @Override
    protected SoundEvent scareSound() {
        return ModRegistry.SCARE_MAULER.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModRegistry.MAULER_HOWL.get();
    }
}
