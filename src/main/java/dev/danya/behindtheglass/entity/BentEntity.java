package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.util.Sight;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Runs on its hands and feet with its belly up. Very fast in a straight line, bad at corners:
 * sidestep the charge and it hits the wall. Climbs in through windows on any floor.
 */
public class BentEntity extends HauntEntity {
    private static final int WINDUP_TICKS = 18;
    private static final int MAX_CHARGE_TICKS = 50;
    private static final int STUN_TICKS = 40;
    /** One step sound is a whole round of four hands. */
    private static final int STEP_TICKS = 7;
    private static final int CHARGE_STEP_TICKS = 4;

    private int chargeCooldown = 30;
    private float chargeYaw;

    public BentEntity(EntityType<? extends BentEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.376)
                .add(Attributes.ATTACK_DAMAGE, 6).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1).add(Attributes.STEP_HEIGHT, 1.1);
    }

    @Override
    protected Arrival chooseArrival(int ceiling) {
        return dropOrClimb(ceiling);
    }

    @Override
    protected int climbTicks() {
        return 45;
    }

    @Override
    protected float buriedDepth() {
        return 3F;
    }

    @Override
    protected void tickHunt() {
        if (this.chargeCooldown > 0) this.chargeCooldown--;
        switch (this.getAction()) {
            case WINDUP -> this.tickWindup();
            case CHARGE -> this.tickCharge();
            case STUNNED -> {
                this.stopMoving();
                if (this.actionTicks > STUN_TICKS) {
                    this.chargeCooldown = 50;
                    this.setAction(Action.HUNT);
                }
            }
            default -> {
                ServerPlayer target = this.findTarget();
                if (target != null && this.chargeCooldown <= 0 && this.onGround()) {
                    double distance = this.distanceTo(target);
                    if (distance > 5 && distance < 24 && Math.abs(target.getY() - this.getY()) < 2.5
                            && Sight.clear(this.level(), this.getEyePosition(), target.getEyePosition())) {
                        this.setAction(Action.WINDUP);
                        this.playSound(ModRegistry.SCREECH.get(), 2.0F, 0.95F + this.random.nextFloat() * 0.1F);
                        return;
                    }
                }
                super.tickHunt();
                if (this.tickCount % STEP_TICKS == 0 && !this.isAfloat() && this.getDeltaMovement().horizontalDistanceSqr() > 0.004) {
                    this.playSound(ModRegistry.BENT_STEP.get(), this.stepVolume(1.8F), 0.88F + this.random.nextFloat() * 0.2F);
                }
            }
        }
    }

    private void tickWindup() {
        this.stopMoving();
        ServerPlayer target = this.findTarget();
        if (target == null) {
            this.setAction(Action.HUNT);
            return;
        }
        this.face(target.getEyePosition(), 25);
        if (this.actionTicks >= WINDUP_TICKS) {
            this.chargeYaw = this.getYRot();
            this.setAction(Action.CHARGE);
        }
    }

    private void tickCharge() {
        this.getNavigation().stop();
        ServerPlayer target = this.findTarget();
        if (target != null) {
            Vec3 delta = target.position().subtract(this.position());
            float wanted = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90;
            this.chargeYaw = Mth.approachDegrees(this.chargeYaw, wanted, 2.2F);
        }
        this.setYRot(this.chargeYaw);
        this.setYBodyRot(this.chargeYaw);
        this.setYHeadRot(this.chargeYaw);
        Vec3 direction = Vec3.directionFromRotation(0, this.chargeYaw);
        double speed = Math.min(1.1, 0.36 + this.actionTicks * 0.06);
        this.smashGlass(direction);
        this.setDeltaMovement(direction.x * speed, this.getDeltaMovement().y, direction.z * speed);
        if (this.actionTicks % CHARGE_STEP_TICKS == 0) this.playSound(ModRegistry.BENT_STEP.get(), this.stepVolume(2.5F), 1.1F + this.random.nextFloat() * 0.15F);

        if (target != null && this.getBoundingBox().inflate(0.72, 0.4, 0.72).intersects(target.getBoundingBox())) {
            this.strike(target, 30);
            target.knockback(1.1, -direction.x, -direction.z);
            target.hurtMarked = true;
            this.chargeCooldown = 70;
            this.setAction(Action.HUNT);
        } else if (this.horizontalCollision && this.actionTicks > 4) {
            this.playSound(ModRegistry.KNOCK_HARD.get(), 1.4F, 0.7F);
            this.setAction(Action.STUNNED);
        } else if (this.actionTicks > MAX_CHARGE_TICKS) {
            this.chargeCooldown = 50;
            this.setAction(Action.HUNT);
        }
    }

    private void smashGlass(Vec3 direction) {
        if (!this.mayBreakGlass()) return;
        for (int i = 1; i <= 2; i++) {
            BlockPos ahead = BlockPos.containing(this.position().add(direction.scale(i * 0.8)).add(0, 0.5, 0));
            for (BlockPos pos : new BlockPos[] {ahead, ahead.above()}) {
                if (isBreakableGlass(this.level().getBlockState(pos))) this.level().destroyBlock(pos, false, this);
            }
        }
    }

    @Override
    protected boolean climbsAway() {
        return this.window != null;
    }

    @Override
    protected float keepAway() {
        return this.window != null ? 1.5F : 12;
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
    protected float shyness() {
        return 0.35F;
    }

    @Override
    protected double scareDistance() {
        return 1.45;
    }

    @Override
    public Vec3 facePosition() {
        return this.getAction() == Action.CLING ? this.faceAt(0.4, this.getLookHeight()) : this.faceAt(1.2, 0.3);
    }

    @Override
    protected float huntSpeed() {
        return 1.1F;
    }

    @Override
    protected double swimSpeed() {
        return 0.3;
    }

    @Override
    protected SoundEvent scareSound() {
        return ModRegistry.SCARE_BENT.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // tickHunt() plays all four hands at once.
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModRegistry.SCREECH.get();
    }
}
