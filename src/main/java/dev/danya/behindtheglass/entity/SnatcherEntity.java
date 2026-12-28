package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.util.Sight;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Fights on foot at first. After some hits, when it is hurt or when it cannot reach somebody, it opens its wings, swoops down,
 * carries the player up and lets go. Almost dead, it flies away for good.
 */
public class SnatcherEntity extends HauntEntity implements Grip.Holder {
    private static final EntityDataAccessor<Boolean> AIRBORNE = SynchedEntityData.defineId(SnatcherEntity.class, EntityDataSerializers.BOOLEAN);

    /** Ticks for one beat of the wings, the same as in the recording. */
    public static final int BEAT_TICKS = 12;
    /** The wings open before the swoop. This is the warning. */
    private static final int WINDUP_TICKS = 18;
    private static final double SWOOP_SPEED = 0.62;
    /** How fast it can change direction. Low enough that a step to the side helps. */
    private static final double SWOOP_TURN = 0.16;
    private static final int SWOOP_TICKS = 70;
    private static final double SWOOP_RANGE = 22;
    /** Farther from the player than its nearest point by this much: it flew past. */
    private static final double SWOOP_MISSED = 2.5;

    /** A fall from here costs 17 of 20 health: hardly anybody dies who was unhurt. */
    private static final double CARRY_HEIGHT = 20;
    private static final int MIN_CARRY_HEIGHT = 8;
    private static final double CLIMB_SPEED = 0.34;
    private static final int CLIMB_MAX_TICKS = 140;
    private static final int HOVER_TICKS = 10;
    /** The feet of the player are this far below its own. */
    private static final double HANG = 1.5;

    private static final float FLIGHT_CHANCE = 0.3F;
    private static final int FLIGHT_COOLDOWN = 260;
    private static final int MISS_COOLDOWN = 80;
    private static final float STRUGGLE_DAMAGE = 10;
    private static final float SLIP_PRESSES = 9;
    /** Those who slip out alone still fall, only not from the full height. */
    private static final int SLIP_SLOW_FALL = 40;
    private static final int SAVED_SLOW_FALL = 300;

    private static final float WEAK = 0.5F;
    private static final float ALMOST_DEAD = 0.2F;
    private static final double GLIDE_DOWN = 0.32;
    private static final double GLIDE_SPEED = 0.3;
    private static final double FLEE_SPEED = 0.6;
    private static final double FLEE_UP = 0.3;
    private static final int FLEE_TICKS = 220;
    private static final int FLEE_UNSEEN_TICKS = 60;
    private static final int FLEE_BLOCKED_TICKS = 40;

    private static final int STEP_TICKS = 6;

    private final Grip grip = new Grip();
    private boolean wantsToFly;
    private int flightCooldown;
    private double closest;
    private double carryFrom;
    private double carryHeight;
    private int hover;
    private float struggle;
    private boolean lettingGo;
    private Vec3 fleeTo = Vec3.ZERO;
    private int fleeBlocked;

    // Client
    private float wings;
    private float wingsOld;
    private int beat;

    public SnatcherEntity(EntityType<? extends SnatcherEntity> type, Level level) {
        super(type, level);
        this.xpReward = 30;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 60).add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.ATTACK_DAMAGE, 6).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.4);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(AIRBORNE, false);
    }

    @Override
    public void tick() {
        super.tick();
        // The game skips this for a player who holds the sneak key.
        this.getPassengers().forEach(this::positionRider);
        if (!this.level().isClientSide()) return;
        this.wingsOld = this.wings;
        boolean open = this.entityData.get(AIRBORNE) || this.getAction() == Action.WINDUP || this.getAction() == Action.SCARE;
        this.wings = Mth.approach(this.wings, open ? 1 : 0, open ? 0.16F : 0.07F);
        if (!this.entityData.get(AIRBORNE)) {
            this.beat = 0;
        } else if (this.beat++ % BEAT_TICKS == 0) {
            // Played here and not on the server, so that it fits to the picture.
            this.level().playLocalSound(this.getX(), this.getY() + 2, this.getZ(), ModRegistry.WING.get(), SoundSource.HOSTILE, 3.5F, 0.94F + this.random.nextFloat() * 0.12F, false);
        }
    }

    /** 0 folded on the back, 1 open. */
    public float wings(float partialTick) {
        return Mth.lerp(partialTick, this.wingsOld, this.wings);
    }

    /** Ticks since the wings started to beat, or 0. */
    public float beat(float partialTick) {
        return this.beat == 0 ? 0 : this.beat - 1 + partialTick;
    }

    public boolean isHolding() {
        return this.getAction() == Action.LIFT;
    }

    private void setAirborne(boolean airborne) {
        this.entityData.set(AIRBORNE, airborne);
        this.setNoGravity(airborne);
    }

    // ------------------------------------------------------------------ hunting

    @Override
    protected void tickHunt() {
        if (this.flightCooldown > 0) this.flightCooldown--;
        switch (this.getAction()) {
            case WINDUP -> this.tickWindup();
            case CHARGE -> this.tickSwoop();
            case LIFT -> this.tickLift();
            case FLEE -> this.tickFlee();
            default -> {
                if (this.entityData.get(AIRBORNE)) {
                    this.glide();
                    return;
                }
                ServerPlayer target = this.wantsToFly && this.flightCooldown <= 0 && this.hasScared() && this.onGround() ? this.findTarget() : null;
                if (target != null && this.distanceTo(target) < SWOOP_RANGE && this.canCarry(target)
                        && Sight.clear(this.level(), this.getEyePosition(), target.getEyePosition())) {
                    this.takeOff();
                    return;
                }
                super.tickHunt();
                if (this.tickCount % STEP_TICKS == 0 && !this.isAfloat() && this.getDeltaMovement().horizontalDistanceSqr() > 0.004) {
                    this.playSound(ModRegistry.SKITTER.get(), 1.6F, 0.7F + this.random.nextFloat() * 0.15F);
                }
            }
        }
    }

    /** Down to the ground on open wings, already on the way to the player. */
    private void glide() {
        this.getNavigation().stop();
        if (this.onGround() || this.isInWater()) {
            this.setAirborne(false);
            return;
        }
        ServerPlayer target = this.findTarget();
        Vec3 way = target == null ? Vec3.ZERO : target.position().subtract(this.position()).multiply(1, 0, 1);
        way = way.length() < 1.5 ? Vec3.ZERO : way.normalize().scale(GLIDE_SPEED);
        this.setDeltaMovement(this.getDeltaMovement().lerp(new Vec3(way.x, -GLIDE_DOWN, way.z), 0.2));
        this.turn(way);
    }

    private void turn(Vec3 way) {
        if (way.horizontalDistanceSqr() < 0.001) return;
        this.setYRot(Mth.approachDegrees(this.getYRot(), (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90, 18));
        this.setYBodyRot(this.getYRot());
        this.setYHeadRot(this.getYRot());
    }

    @Override
    protected void strike(ServerPlayer target, int cooldown) {
        super.strike(target, cooldown);
        if (this.random.nextFloat() < FLIGHT_CHANCE) this.wantsToFly = true;
    }

    /** On a pillar, behind a ditch, on a roof: that is what the wings are for. */
    @Override
    protected void changeTactic(ServerPlayer target, int attempt) {
        if (this.distanceTo(target) < SWOOP_RANGE * 1.5 && this.canCarry(target) && this.freeAbove(this.position()) >= MIN_CARRY_HEIGHT) this.takeOff();
        else super.changeTactic(target, attempt);
    }

    // ------------------------------------------------------------------ flying

    /** Free blocks above, up to a little more than it needs. */
    private int freeAbove(Vec3 feet) {
        BlockPos pos = BlockPos.containing(feet).above(2);
        int free = 0;
        while (free < CARRY_HEIGHT + 4 && this.level().getBlockState(pos.above(free)).getCollisionShape(this.level(), pos.above(free)).isEmpty()) free++;
        return free;
    }

    private boolean canCarry(ServerPlayer target) {
        return !target.isPassenger() && this.freeAbove(target.position()) >= MIN_CARRY_HEIGHT + 3;
    }

    private void takeOff() {
        this.wantsToFly = false;
        this.getNavigation().stop();
        this.setAction(Action.WINDUP);
        this.playSound(ModRegistry.SNATCHER_CALL.get(), 3.0F, 0.95F + this.random.nextFloat() * 0.1F);
    }

    private void tickWindup() {
        ServerPlayer target = this.findTarget();
        this.stopMoving();
        if (target != null) this.face(target.getEyePosition(), 25);
        if (this.actionTicks < WINDUP_TICKS) return;
        if (target == null || !this.canCarry(target)) {
            this.setAction(Action.HUNT);
            return;
        }
        this.setAirborne(true);
        this.closest = Double.MAX_VALUE;
        this.setDeltaMovement(0, 0.3, 0);
        this.setAction(Action.CHARGE);
    }

    private void tickSwoop() {
        this.getNavigation().stop();
        ServerPlayer target = this.findTarget();
        double distance = target == null ? 0 : this.distanceTo(target);
        this.closest = Math.min(this.closest, distance);
        if (target == null || this.actionTicks > SWOOP_TICKS || this.closest < 3 && distance > this.closest + SWOOP_MISSED) {
            this.flightCooldown = MISS_COOLDOWN;
            this.wantsToFly = true;
            this.setAction(Action.HUNT);
            return;
        }
        Vec3 way = target.position().add(0, 0.7, 0).subtract(this.position()).normalize().scale(SWOOP_SPEED);
        Vec3 motion = this.getDeltaMovement().lerp(way, SWOOP_TURN);
        // Over walls and up pillars.
        if (this.horizontalCollision) motion = new Vec3(motion.x, 0.45, motion.z);
        this.setDeltaMovement(motion);
        this.turn(motion);
        if (this.getBoundingBox().inflate(0.6, 0.5, 0.6).intersects(target.getBoundingBox())) this.snatch(target);
    }

    private void snatch(ServerPlayer target) {
        if (target.isSleeping()) target.stopSleepInBed(true, true);
        Vec3 above = target.position().add(0, HANG, 0);
        if (!this.canCarry(target) || !this.level().noCollision(this, this.getBoundingBox().move(above.subtract(this.position()))) || !target.startRiding(this, true)) {
            // No room: at least it hits.
            this.strike(target, 25);
            this.flightCooldown = MISS_COOLDOWN;
            this.setAction(Action.HUNT);
            return;
        }
        this.setPos(above);
        this.carryFrom = this.getY();
        this.carryHeight = Math.min(CARRY_HEIGHT, this.freeAbove(this.position()) - 2);
        this.hover = 0;
        this.struggle = 0;
        this.grip.start();
        this.setDeltaMovement(Vec3.ZERO);
        this.setAction(Action.LIFT);
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(), ModRegistry.SNATCHER_CALL.get(), SoundSource.HOSTILE, 3, 1.2F);
    }

    private void tickLift() {
        this.getNavigation().stop();
        if (!(this.getFirstPassenger() instanceof ServerPlayer player) || !player.isAlive() || !canHunt(player)) {
            this.finishFlight(0, FLIGHT_COOLDOWN);
            return;
        }
        player.resetFallDistance();
        if (this.grip.slips(player, this.random, SLIP_PRESSES, "message.behindtheglass.snatched")) {
            this.finishFlight(SLIP_SLOW_FALL, FLIGHT_COOLDOWN);
            return;
        }
        boolean top = this.getY() - this.carryFrom >= this.carryHeight || this.verticalCollision && !this.verticalCollisionBelow || this.actionTicks > CLIMB_MAX_TICKS;
        if (!top) {
            Vec3 forward = Vec3.directionFromRotation(0, this.getYRot()).scale(0.05);
            this.setDeltaMovement(forward.x, CLIMB_SPEED * Math.min(1, (this.actionTicks + 4) / 24.0), forward.z);
            return;
        }
        // One moment to look down.
        this.setDeltaMovement(this.getDeltaMovement().scale(0.6));
        if (++this.hover < HOVER_TICKS) return;
        this.playSound(ModRegistry.SNATCHER_CALL.get(), 3.0F, 0.8F);
        this.finishFlight(0, FLIGHT_COOLDOWN);
    }

    private void finishFlight(int slowFall, int cooldown) {
        this.release(slowFall);
        this.flightCooldown = cooldown;
        this.setAction(Action.HUNT);
    }

    /** Opens its claws. Without slow falling this is the attack. */
    private void release(int slowFall) {
        if (this.level().isClientSide() || !this.isVehicle()) return;
        this.lettingGo = true;
        for (Entity passenger : this.getPassengers()) {
            passenger.stopRiding();
            passenger.resetFallDistance();
            if (slowFall > 0 && passenger instanceof LivingEntity living && living.isAlive()) living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, slowFall));
        }
        this.lettingGo = false;
    }

    @Override
    public boolean isLettingGo() {
        return this.lettingGo;
    }

    @Override
    public void letGo() {
        this.release(SAVED_SLOW_FALL);
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        if (this.hasPassenger(passenger)) move.accept(passenger, this.getX(), this.getY() - HANG, this.getZ());
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return passenger.position();
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public boolean showVehicleHealth() {
        return false;
    }

    /** The one it carries can hit it. */
    @Override
    public boolean canRiderInteract() {
        return true;
    }

    // ------------------------------------------------------------------ getting hurt and leaving

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float before = this.getHealth();
        boolean hurt = super.hurt(source, amount);
        if (!hurt || this.level().isClientSide() || !this.isAlive() || !this.isHunting() || this.getAction() == Action.FLEE) return hurt;
        float now = this.getHealth();
        if (now <= this.getMaxHealth() * ALMOST_DEAD) {
            Entity attacker = source.getEntity();
            Vec3 away = attacker == null || attacker.distanceToSqr(this) < 0.01 ? Vec3.ZERO : this.position().subtract(attacker.position()).multiply(1, 0, 1);
            // Roughly away from whoever did it.
            float turn = (this.random.nextFloat() - 0.5F) * 2;
            this.flyAway(away.lengthSqr() < 0.5 ? Vec3.directionFromRotation(0, this.random.nextFloat() * 360) : away.normalize().yRot(turn));
            return true;
        }
        if (before > this.getMaxHealth() * WEAK && now <= this.getMaxHealth() * WEAK) {
            this.wantsToFly = true;
            this.flightCooldown = 0;
        }
        if (this.isHolding()) {
            this.struggle += before - now;
            if (this.struggle >= STRUGGLE_DAMAGE) this.finishFlight(SAVED_SLOW_FALL, FLIGHT_COOLDOWN);
        }
        return true;
    }

    private void flyAway(Vec3 direction) {
        this.release(SAVED_SLOW_FALL);
        this.getNavigation().stop();
        this.fleeTo = direction;
        this.fleeBlocked = 0;
        this.setAirborne(true);
        this.setAction(Action.FLEE);
        this.playSound(ModRegistry.SNATCHER_CALL.get(), 4.0F, 1.1F);
    }

    private void tickFlee() {
        this.getNavigation().stop();
        boolean ceiling = this.verticalCollision && !this.verticalCollisionBelow;
        this.fleeBlocked = ceiling || this.horizontalCollision ? this.fleeBlocked + 1 : Math.max(0, this.fleeBlocked - 1);
        if (this.fleeBlocked > FLEE_BLOCKED_TICKS) {
            this.vanish();
            return;
        }
        if (this.actionTicks > FLEE_TICKS || this.actionTicks > FLEE_UNSEEN_TICKS && !Sight.observed(this, Sight.ON_SCREEN)) {
            this.discard();
            return;
        }
        double up = this.horizontalCollision ? 0.5 : FLEE_UP;
        this.setDeltaMovement(this.getDeltaMovement().lerp(new Vec3(this.fleeTo.x * FLEE_SPEED, up, this.fleeTo.z * FLEE_SPEED), 0.12));
        this.turn(this.fleeTo);
    }

    @Override
    protected boolean mayLeave() {
        return this.getAction() != Action.FLEE && super.mayLeave();
    }

    /** To the north like the others, but through the air if there is a sky. */
    @Override
    protected void leave() {
        this.release(SAVED_SLOW_FALL);
        if (this.freeAbove(this.position()) >= MIN_CARRY_HEIGHT) {
            this.flyAway(new Vec3(0, 0, -1));
        } else {
            this.setAirborne(false);
            super.leave();
        }
    }

    @Override
    public void vanish() {
        this.release(SAVED_SLOW_FALL);
        super.vanish();
    }

    @Override
    public void die(DamageSource source) {
        this.release(SAVED_SLOW_FALL);
        if (!this.level().isClientSide()) this.setAirborne(false);
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        this.release(SAVED_SLOW_FALL);
        super.remove(reason);
    }

    // ------------------------------------------------------------------ numbers

    @Override
    protected double scareDistance() {
        return 1.55;
    }

    @Override
    public Vec3 facePosition() {
        return this.faceAt(0.9, this.underLowCeiling() ? 1.25 : 1.6);
    }

    @Override
    protected float huntSpeed() {
        return 1.0F;
    }

    @Override
    protected double swimSpeed() {
        return 0.26;
    }

    @Override
    public float getPickRadius() {
        return 0.4F;
    }

    @Nullable
    @Override
    protected SoundEvent scareSound() {
        return ModRegistry.SCARE_SNATCHER.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // tickHunt() plays all six legs at once.
    }
}
