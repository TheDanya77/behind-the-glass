package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.haunt.Noises;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Has no eyes. It knows only where the last noise was: goes there, listens, and wanders on. Whoever is louder is more
 * interesting, so a friend can draw it away. Silent players are safe as long as it does not walk into them.
 */
public class ListenerEntity extends HauntEntity {
    /** For so long after a noise it knows where that player is. Then it only remembers the place. */
    private static final int FRESH_TICKS = 50;
    /** It stops and turns its ears before it runs. That is the moment to be quiet. */
    private static final int STARTLE_TICKS = 14;
    /** After so much silence it is startled again. */
    private static final int CALM_TICKS = 100;
    private static final int LISTEN_MIN = 60;
    private static final int LISTEN_SPREAD = 60;
    /** A noise that is this much louder than what is needed to reach its ears makes it run. */
    private static final double RUN_STRENGTH = 7;
    private static final float WALK_SPEED = 0.6F;
    private static final double TOUCH = 0.3;
    /** Not much, so that a friend who shouts can still draw it away. */
    private static final double TOUCH_RANGE = 10;
    private static final double PAIN_RANGE = 96;
    private static final double ARRIVED = 1.8;
    private static final int GIVE_UP_WALK_TICKS = 240;
    /** Without a single noise it loses interest and is gone. */
    private static final int BORED_TICKS = 1100;
    private static final int MAX_LIFE = 5200;
    /** Not straight to somebody it has not heard, only roughly their way. */
    private static final float DRIFT_TO_PLAYER = 0.55F;

    @Nullable private Vec3 place;
    /** Who made the last noise. Null for something that was thrown. */
    @Nullable private UUID maker;
    private double strength;
    private int noiseAge = FRESH_TICKS + 1;
    private int silence;
    private int startled;
    private int walkTicks;
    private int listenTicks = LISTEN_MIN;
    private int nextClick = 20;
    private boolean runs;
    private float turnTo;

    public ListenerEntity(EntityType<? extends ListenerEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 60).add(Attributes.MOVEMENT_SPEED, 0.37)
                .add(Attributes.ATTACK_DAMAGE, 8).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1).add(Attributes.STEP_HEIGHT, 1.1);
    }

    // ------------------------------------------------------------------ hearing

    /**
     * @param who null if nobody is where the noise comes from
     * @param range how far the noise carries, in blocks
     */
    public void hear(@Nullable ServerPlayer who, Vec3 pos, double range) {
        if (this.isDeadOrDying() || this.isArriving() || !this.isHunting()) return;
        if (this.getAction() == Action.SCARE || this.getAction() == Action.SQUEEZE) return;
        double heard = range - this.position().distanceTo(pos);
        if (heard <= 0 || who != null && !this.isPrey(who, this.followRange())) return;
        boolean same = who != null && who.getUUID().equals(this.maker);
        // The memory of a noise fades, so in the end every new one is more interesting.
        if (!same && this.noiseAge <= FRESH_TICKS && heard < this.strength * (1 - (double) this.noiseAge / FRESH_TICKS)) return;
        if (this.silence > CALM_TICKS) this.startle(pos);
        this.place = pos;
        this.maker = who == null ? null : who.getUUID();
        this.strength = heard;
        this.runs = this.runs && same || heard > RUN_STRENGTH;
        this.noiseAge = 0;
        this.silence = 0;
        this.walkTicks = 0;
    }

    private void startle(Vec3 pos) {
        this.startled = STARTLE_TICKS;
        this.getNavigation().stop();
        this.face(pos, 60);
        this.playSound(ModRegistry.LISTENER_HEAR.get(), 1.8F, 0.95F + this.random.nextFloat() * 0.1F);
    }

    /** It cannot know who makes the next noise, so the dead are not spared. But it has to hear them again first. */
    @Override
    protected void onPlayerDied(UUID id) {
        if (id.equals(this.maker)) this.maker = null;
    }

    /** Only somebody it has just heard. */
    @Nullable
    @Override
    protected ServerPlayer findTarget() {
        if (this.noiseAge > FRESH_TICKS) return null;
        ServerPlayer player = this.livingPlayer(this.maker);
        return this.isPrey(player, this.followRange()) ? player : null;
    }

    @Override
    protected void customServerAiStep() {
        Noises.listen(this);
        super.customServerAiStep();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && source.getEntity() instanceof ServerPlayer player) this.hear(player, player.position(), PAIN_RANGE);
        return hurt;
    }

    // ------------------------------------------------------------------ hunting

    @Override
    protected void onArrived() {
        this.listen();
    }

    @Override
    protected void tickHunt() {
        this.noiseAge++;
        this.silence++;
        // With a spawn egg it stays for good.
        if (this.victimId != null && (this.silence > BORED_TICKS || this.life > MAX_LIFE)) {
            this.vanish();
            return;
        }
        this.bump();
        if (this.startled > 0) {
            this.startled--;
            this.stopMoving();
            this.setAction(Action.LISTEN);
            if (this.place != null) this.face(this.place, 40);
            return;
        }
        if (this.findTarget() != null) {
            this.setAction(Action.HUNT);
            super.tickHunt();
        } else if (this.place != null) {
            this.setAction(Action.HUNT);
            this.walkTo(this.place);
        } else if (this.getAction() == Action.LISTEN) {
            this.tickListen();
        } else {
            this.listen();
        }
    }

    /** Whoever stands in its way is found, silent or not. */
    private void bump() {
        for (Player player : this.level().players()) {
            if (player instanceof ServerPlayer other && canHunt(other) && this.getBoundingBox().inflate(TOUCH).intersects(other.getBoundingBox())) {
                this.hear(other, other.position(), TOUCH_RANGE);
            }
        }
    }

    private void walkTo(Vec3 goal) {
        this.walkTicks++;
        if (this.position().distanceTo(goal) < ARRIVED || this.walkTicks > GIVE_UP_WALK_TICKS) {
            this.listen();
            return;
        }
        if (this.walkTicks % 10 == 1) {
            Path path = this.getNavigation().createPath(BlockPos.containing(goal), 1);
            if (path == null || path.getNodeCount() == 0) {
                this.listen();
                return;
            }
            this.getNavigation().moveTo(path, this.runs ? this.huntSpeed() : WALK_SPEED);
        } else if (this.getNavigation().isDone()) {
            // A wall in between. It listens at the wall.
            this.listen();
            return;
        }
        this.openDoorsTowards(goal);
    }

    private void listen() {
        this.place = null;
        this.runs = false;
        this.getNavigation().stop();
        this.listenTicks = LISTEN_MIN + this.random.nextInt(LISTEN_SPREAD);
        this.nextClick = 8 + this.random.nextInt(15);
        this.turnTo = this.getYRot();
        this.setAction(Action.LISTEN);
    }

    private void tickListen() {
        this.stopMoving();
        if (--this.nextClick <= 0) {
            this.nextClick = 35 + this.random.nextInt(35);
            this.turnTo = this.getYRot() + (this.random.nextFloat() - 0.5F) * 220;
            this.playSound(ModRegistry.LISTENER_CLICK.get(), 1.5F, 0.92F + this.random.nextFloat() * 0.16F);
        }
        this.face(this.getEyePosition().add(Vec3.directionFromRotation(0, this.turnTo).scale(4)), 5);
        if (this.actionTicks < this.listenTicks) return;
        this.place = this.wander();
        this.walkTicks = 0;
        if (this.place == null) this.listen();
        else this.setAction(Action.HUNT);
    }

    @Nullable
    private Vec3 wander() {
        Player nearest = null;
        for (Player player : this.level().players()) {
            if (canHunt(player) && this.distanceTo(player) < this.followRange() && (nearest == null || this.distanceTo(player) < this.distanceTo(nearest))) nearest = player;
        }
        Vec3 spot = null;
        if (nearest != null && this.random.nextFloat() < DRIFT_TO_PLAYER) spot = DefaultRandomPos.getPosTowards(this, 10, 5, nearest.position(), Math.PI / 2);
        for (int i = 0; i < 8 && spot == null; i++) spot = DefaultRandomPos.getPos(this, 10, 5);
        return spot;
    }

    // ------------------------------------------------------------------ what is special about it

    @Override
    protected int climbTicks() {
        return 58;
    }

    @Override
    protected float buriedDepth() {
        return 4.4F;
    }

    @Override
    protected double scareDistance() {
        return 1.9;
    }

    @Override
    public Vec3 facePosition() {
        return this.underLowCeiling() ? this.faceAt(1.2, 1.5) : this.faceAt(1.0, 2.4);
    }

    @Override
    protected float huntSpeed() {
        return 1.0F;
    }

    @Override
    protected SoundEvent scareSound() {
        return ModRegistry.SCARE_LISTENER.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModRegistry.LISTENER_HEAR.get();
    }

    /** Quiet, because it wants to hear something. */
    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(ModRegistry.LISTENER_STEP.get(), this.stepVolume(this.runs ? 1.3F : 0.6F), 0.92F + this.random.nextFloat() * 0.16F);
    }
}
