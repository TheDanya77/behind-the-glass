package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.haunt.HauntDirector;
import dev.danya.behindtheglass.home.DoorSpot;
import dev.danya.behindtheglass.home.HomeLayout;
import dev.danya.behindtheglass.home.HomeScanner;
import dev.danya.behindtheglass.home.WindowSpot;
import dev.danya.behindtheglass.net.ScarePayload;
import dev.danya.behindtheglass.util.CaveSpots;
import dev.danya.behindtheglass.util.Sight;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Shared behaviour: watching, vanishing, breaking in, jumpscares. A state machine instead of vanilla goals. */
public abstract class HauntEntity extends Monster {
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(HauntEntity.class, EntityDataSerializers.INT);
    /** Height of the thing it looks through, above its feet. */
    private static final EntityDataAccessor<Float> LOOK_HEIGHT = SynchedEntityData.defineId(HauntEntity.class, EntityDataSerializers.FLOAT);
    /** How it is arriving right now, see Arrival.pack(). 0 when it is there. */
    private static final EntityDataAccessor<Integer> ARRIVAL = SynchedEntityData.defineId(HauntEntity.class, EntityDataSerializers.INT);
    private static final byte EVENT_ATTACK = 4;
    private static final int WINDOW_ARRIVAL_TICKS = 45;
    private static final int FLY_TICKS = 50;
    /** Never the same twice. */
    private static final int ARRIVAL_SPREAD = 20;
    /** A ceiling or a treetop higher than this is too far to fall, and one lower than that is not worth it. */
    private static final int MAX_CEILING = 16;
    protected static final int MIN_CEILING = 4;
    /** The first steps are almost silent, otherwise they would tell exactly when it appeared. */
    private static final int STEPS_FADE_TICKS = 70;
    private static final float FIRST_STEPS = 0.12F;
    private static final int DEAD_TICKS = 116;
    /** When most of them hit the ground, and when they begin to turn to dust. */
    public static final int DEAD_FALL_TICK = 42;
    private static final int DEAD_CRUMBLE_TICK = 76;
    private static final int DEAD_EYES_TICK = 26;
    private static final int SCARE_TICKS = 24;
    private static final int MAX_HUNT_TICKS = 2400;
    /** Where to look for a low ceiling, in blocks in front of the feet. The upper body leans far ahead and needs time to go down. */
    private static final double[] CEILING_CHECKS = {-0.5, 0, 0.8, 1.6};

    /** It swims when the water reaches this part of its height. Below that it wades. */
    private static final double SWIM_DEPTH = 0.55;
    /** After this long against an obstacle it tries another way for a while. */
    private static final int SWIM_BLOCKED_TICKS = 12;
    private static final int SWIM_DETOUR_TICKS = 40;
    /** How long it stays after somebody who hit it. Every hit starts this again. */
    private static final int ANGRY_TICKS = 200;
    /** Two attackers: the first one keeps its attention for this long after a hit, so it does not turn back and forth. */
    private static final int KEEP_ATTACKER_TICKS = 40;
    /** How many hits it takes to draw it off from far away. */
    private static final int FAR_HITS = 3;
    /** Choosing between players: one health point counts as much as this many blocks. */
    private static final double HEALTH_COST = 0.6;
    /** No way to the target for this long, and it takes a friend it can walk to. */
    private static final int UNREACHABLE_TICKS = 60;
    /** This long on one spot without hitting anybody, and it tries something else. */
    private static final int STUCK_AFTER = 100;
    private static final double STUCK_RADIUS = 1.5;
    /** After so many attempts in a row it gives up and leaves. */
    private static final int MAX_ATTEMPTS = 5;
    /** Attempts are forgotten after this long without getting stuck again. */
    private static final int FORGET_ATTEMPTS_TICKS = 400;
    /** How long it leaves a player alone whom it could not reach, if there is somebody else. */
    private static final int AVOID_TICKS = 300;
    private static final int DETOUR_TICKS = 80;

    /** In the morning it walks this far to the north, or a shorter way if nobody looks any more. */
    private static final double LEAVE_DISTANCE = 48;
    private static final Vec3 NORTH = new Vec3(0, 0, -1);
    /** Two seconds of looking it in the face, and not from so close that it could just as well bite. */
    private static final int EYE_CONTACT_TICKS = 40;
    private static final double EYE_CONTACT_MIN = 5;
    private static final double EYE_CONTACT_MAX = 48;
    private static final double LEAVE_UNSEEN_DISTANCE = 24;
    private static final double LEAVE_SPEED = 0.8;
    private static final int LEAVE_TICKS = 600;
    /** No step further north for this long: there is a wall, so it disappears right there. */
    private static final int LEAVE_BLOCKED_TICKS = 80;

    @Nullable protected UUID victimId;
    /** The player who hit it last, and for how long that still matters more than the victim. */
    @Nullable private UUID attackerId;
    private int angryTicks;
    /** Whom it was after in the last tick. */
    @Nullable private UUID targetId;
    @Nullable private ServerPlayer targetPlayer;
    /** Who died in this hunt. */
    private final Set<UUID> killed = new HashSet<>();
    @Nullable private UUID farShooter;
    private int farHits;
    protected int actionTicks;
    protected int life;
    protected int staredAt;
    protected int patience;
    protected boolean noticed;
    @Nullable protected WindowSpot window;

    private int huntTicks;
    private int lostTicks;
    private int stuckTicks;
    private int attackCooldown;
    private boolean scared;
    @Nullable private BlockPos entryStand;
    @Nullable private WindowSpot entryWindow;
    @Nullable private DoorSpot entryDoor;
    private int entryTicks;
    @Nullable private List<Vec3> squeeze;
    /** Where it was when it last got somewhere, and for how long it has been there. */
    private Vec3 anchor = Vec3.ZERO;
    private int anchorTicks;
    private int attempts;
    private int sinceAttempt;
    /** Whom it could not reach, and until which tick it tries others first. */
    private final Map<UUID, Integer> avoided = new HashMap<>();
    private int detourTicks;
    private Vec3 detour = Vec3.ZERO;
    /** Windows and doors that did not work. */
    private final Set<BlockPos> badEntries = new HashSet<>();
    private Vec3 leaveFrom = Vec3.ZERO;
    /** Where it goes when it leaves. The morning drives all of them north. */
    private Vec3 leaveWay = NORTH;
    private double farthest;
    private boolean boldByDay;
    /** Ticks of eye contact, and whether it has already decided what to do about it. */
    private int eyeContact;
    private boolean undaunted;
    private int leaveBlocked;

    /** Since it was killed. Not deathTime, which would paint the whole body red. */
    private int deadTicks;
    private int arriveTicks;
    private int sinceArrival = STEPS_FADE_TICKS;

    // Client: where the model is drawn while it arrives.
    private int arriving;
    private float arriveOffset;
    private float arriveOffsetOld;
    private float arrivePose;
    private float arrivePoseOld;
    private float arriveCrouch;
    private float arriveCrouchOld;

    // Client animation state: every action fades in and out.
    private final float[] blend = new float[Action.ALL.length];
    private final float[] blendOld = new float[Action.ALL.length];
    private int clientAction = -1;
    public int attackAnim;
    private boolean swimming;
    private int swimBlocked;
    private int swimDetour;
    private float swim;
    private float swimOld;
    private float hunch;
    private float hunchOld;

    protected HauntEntity(EntityType<? extends HauntEntity> type, Level level) {
        super(type, level);
        this.xpReward = 20;
        this.patience = 12 + this.random.nextInt(45);
        // Water is no reason to walk around.
        this.setPathfindingMalus(PathType.WATER, 0);
        this.setPathfindingMalus(PathType.WATER_BORDER, 0);
        // Vanilla monsters do not step on rails, so a single one would be a wall.
        this.setPathfindingMalus(PathType.UNPASSABLE_RAIL, 0);
        if (this.getNavigation() instanceof GroundPathNavigation ground) ground.setCanOpenDoors(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, Action.HUNT.ordinal());
        builder.define(LOOK_HEIGHT, 2.4F);
        builder.define(ARRIVAL, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this) {
            // It pushes up to the surface all the time, so nothing could dive.
            @Override
            public boolean canUse() {
                return !HauntEntity.this.swimming && super.canUse();
            }
        });
    }

    protected abstract float huntSpeed();

    protected abstract SoundEvent scareSound();

    /** Distance from the player's feet to its own feet at which the face ends up half a block from the camera. */
    protected abstract double scareDistance();

    /** Where the face of the model really is: well in front of the hitbox. Used to tell whether somebody looks at it. */
    public abstract Vec3 facePosition();

    /** Where the camera of the victim turns in a jumpscare. */
    public Vec3 scareFocus() {
        return this.position().add(0, 1.6, 0);
    }

    protected Vec3 faceAt(double forward, double up) {
        return this.position().add(Vec3.directionFromRotation(0, this.getYRot()).scale(forward)).add(0, up, 0);
    }

    // ------------------------------------------------------------------ state

    public Action getAction() {
        return Action.ALL[Mth.clamp(this.entityData.get(ACTION), 0, Action.ALL.length - 1)];
    }

    public void setAction(Action action) {
        if (this.getAction() == action) return;
        this.entityData.set(ACTION, action.ordinal());
        this.actionTicks = 0;
    }

    public float getLookHeight() {
        return this.entityData.get(LOOK_HEIGHT);
    }

    public void setVictim(Player player) {
        this.victimId = player.getUUID();
        this.targetId = null;
    }

    public void setWindow(WindowSpot window, boolean attackAfter) {
        this.window = window;
        int top = window.panes().stream().mapToInt(BlockPos::getY).max().orElse(window.center().getY());
        this.entityData.set(LOOK_HEIGHT, (float) Mth.clamp((window.center().getY() + top + 1) / 2.0 - this.getY(), 0.5, 2.9));
    }

    public boolean isHunting() {
        return this.getAction().isHunting();
    }

    public int getActionTicks() {
        return this.actionTicks;
    }

    @Nullable
    protected ServerPlayer victim() {
        return this.livingPlayer(this.victimId);
    }

    @Nullable
    protected ServerPlayer livingPlayer(@Nullable UUID id) {
        return this.level() instanceof ServerLevel level && id != null
                && level.getPlayerByUUID(id) instanceof ServerPlayer player && player.isAlive() ? player : null;
    }

    private boolean canReach(@Nullable ServerPlayer player, double range) {
        return player != null && canHunt(player) && this.distanceToSqr(player) < range * range;
    }

    /** How far it follows somebody it is after. */
    protected double followRange() {
        return 64;
    }

    /** How far it looks for somebody else when the victim is gone. */
    protected double searchRange() {
        return 32;
    }

    /** In the middle of something that is aimed at one player. A hit from somebody else has to wait. */
    private boolean isCommitted() {
        return this.getAction() == Action.SCARE || this.getAction() == Action.CHARGE || this.getAction() == Action.GRAB;
    }

    protected static boolean canHunt(Player player) {
        return player.isAlive() && !player.isCreative() && !player.isSpectator();
    }

    /**
     * It stays with one player. Only a hit, a target it cannot get to, or the target's death or escape makes it choose again.
     * As long as it only watches, everything is about the victim.
     */
    @Nullable
    protected ServerPlayer findTarget() {
        ServerPlayer current = this.livingPlayer(this.targetId);
        if (this.isCommitted() && this.isPrey(current, this.followRange())) return current;
        ServerPlayer attacker = this.angryTicks > 0 ? this.livingPlayer(this.attackerId) : null;
        if (this.isWorthIt(attacker, this.followRange())) return attacker;
        if (this.isHunting() && this.isWorthIt(current, this.followRange())) return current;
        ServerPlayer victim = this.victim();
        if ((!this.isHunting() || this.targetId == null) && this.isWorthIt(victim, this.followRange())) return victim;
        ServerPlayer best = this.bestTarget(false);
        if (best != null) return best;
        if (this.isWorthIt(victim, this.followRange())) return victim;
        // Nobody else is left, so back to one it could not reach.
        for (Player player : this.level().players()) {
            if (this.avoided.containsKey(player.getUUID()) && player instanceof ServerPlayer avoided && this.isPrey(avoided, this.followRange())
                    && (best == null || this.distanceToSqr(avoided) < this.distanceToSqr(best))) best = avoided;
        }
        return best;
    }

    /** Close and weak is best. */
    @Nullable
    private ServerPlayer bestTarget(boolean onFoot) {
        ServerPlayer best = null;
        double bestCost = Double.MAX_VALUE;
        for (Player player : this.level().players()) {
            if (!(player instanceof ServerPlayer candidate) || this.isSafe(candidate) || !this.isWorthIt(candidate, this.searchRange())) continue;
            double cost = this.distanceTo(candidate) + candidate.getHealth() * HEALTH_COST;
            if (cost >= bestCost) continue;
            if (onFoot) {
                Path path = this.getNavigation().createPath(candidate, 0);
                if (path == null || !path.canReach()) continue;
            }
            best = candidate;
            bestCost = cost;
        }
        return best;
    }

    /** Somebody it knows it cannot get, so it does not even choose them. */
    protected boolean isSafe(ServerPlayer player) {
        return false;
    }

    /** Whoever died in this hunt has had enough, unless they come back and hit it. */
    protected boolean isPrey(@Nullable ServerPlayer player, double range) {
        return this.canReach(player, range) && !this.killed.contains(player.getUUID());
    }

    private boolean isWorthIt(@Nullable ServerPlayer player, double range) {
        return this.isPrey(player, range) && !this.avoided.containsKey(player.getUUID());
    }

    private void provoke(ServerPlayer player) {
        if (!canHunt(player)) return;
        UUID id = player.getUUID();
        boolean busy = this.angryTicks > ANGRY_TICKS - KEEP_ATTACKER_TICKS && this.isWorthIt(this.livingPlayer(this.attackerId), this.followRange());
        if (busy && !id.equals(this.attackerId)) return;
        ServerPlayer target = this.findTarget();
        double near = this.searchRange() / 2;
        // Somebody far away from the fight has to try harder to draw it off.
        if (target != null && target != player && this.distanceTo(player) > near && target.distanceTo(player) > near) {
            if (!id.equals(this.farShooter)) this.farHits = 0;
            this.farShooter = id;
            if (++this.farHits < FAR_HITS) return;
        }
        this.farHits = 0;
        this.killed.remove(id);
        this.attackerId = id;
        this.angryTicks = ANGRY_TICKS;
    }

    private void updateTarget() {
        if (this.angryTicks > 0) this.angryTicks--;
        this.avoided.values().removeIf(until -> until <= this.tickCount);
        if (this.isHunting()) this.rememberDead();
        ServerPlayer target = this.findTarget();
        this.targetPlayer = target;
        if (target == null || target.getUUID().equals(this.targetId)) return;
        boolean changed = this.targetId != null;
        this.targetId = target.getUUID();
        if (changed && this.isHunting()) this.onTargetChanged();
    }

    private void rememberDead() {
        // After a quick respawn there is already another player object with the same id.
        if (this.targetPlayer != null && this.targetPlayer.isDeadOrDying()) this.onPlayerDied(this.targetPlayer.getUUID());
        for (Player player : this.level().players()) {
            if (player.isDeadOrDying() && this.distanceTo(player) < this.followRange()) this.onPlayerDied(player.getUUID());
        }
    }

    /** Called in every tick until they respawn. */
    protected void onPlayerDied(UUID id) {
        this.killed.add(id);
    }

    /** Drops everything that was planned for the player it was after before. */
    protected void onTargetChanged() {
        this.forgetEntry();
        this.badEntries.clear();
        this.stuckTicks = 0;
        this.detourTicks = 0;
        this.madeProgress();
        this.getNavigation().stop();
        // Looks for a new path in this tick.
        if (this.getAction() == Action.HUNT) this.actionTicks = 0;
    }

    // ------------------------------------------------------------------ arriving

    /** Which way this one comes when it hunts. The ceiling is in blocks above its feet, -1 if there is none near. */
    protected Arrival chooseArrival(int ceiling) {
        return Arrival.GROUND;
    }

    /** From below the ground to its full height, in ticks. */
    protected int climbTicks() {
        return 50;
    }

    /** Deep enough that nothing of it sticks out, not even its raised hands. */
    protected float buriedDepth() {
        return 4.2F;
    }

    protected static Arrival dropOrClimb(int ceiling) {
        return ceiling >= MIN_CEILING ? Arrival.DROP : Arrival.GROUND;
    }

    /** Call this when it is in its place and knows what it is going to do there. */
    public void startArrival() {
        int ceiling = this.ceilingAbove();
        Arrival kind = switch (this.getAction()) {
            case GLASS -> Arrival.SILL;
            case CLING -> Arrival.WALL;
            default -> this.chooseArrival(ceiling);
        };
        int ticks = switch (kind) {
            case NONE -> 0;
            case GROUND -> this.climbTicks() + this.random.nextInt(ARRIVAL_SPREAD);
            case DROP -> Arrival.HANG_TICKS + Arrival.fallTicks(ceiling) + Arrival.LAND_TICKS;
            case FLY -> FLY_TICKS;
            case SILL, WALL -> WINDOW_ARRIVAL_TICKS + this.random.nextInt(ARRIVAL_SPREAD);
        };
        this.arriveTicks = 0;
        this.sinceArrival = 0;
        this.entityData.set(ARRIVAL, kind.pack(Math.max(0, ceiling), ticks));
    }

    private int ceilingAbove() {
        BlockPos feet = BlockPos.containing(this.position().add(0, 0.2, 0));
        for (int i = 2; i <= MAX_CEILING; i++) {
            if (!this.level().getBlockState(feet.above(i)).getCollisionShape(this.level(), feet.above(i)).isEmpty()) return i;
        }
        return -1;
    }

    public Arrival getArrival() {
        return Arrival.kind(this.entityData.get(ARRIVAL));
    }

    protected boolean isArriving() {
        return this.getArrival() != Arrival.NONE;
    }

    /** It is really there now. */
    protected void onArrived() {}

    /** Also when it has to go before it was there. */
    protected void endArrival() {
        this.entityData.set(ARRIVAL, 0);
    }

    protected void tickArrival() {
        this.stopMoving();
        int packed = this.entityData.get(ARRIVAL);
        int time = ++this.arriveTicks;
        ServerPlayer victim = this.victim();
        if (victim != null && this.getAction() == Action.HUNT) this.face(victim.getEyePosition(), 5);
        this.arrivalEffects(Arrival.kind(packed), Arrival.height(packed), time, Arrival.ticks(packed));
        if (time < Arrival.ticks(packed)) return;
        this.endArrival();
        this.madeProgress();
        this.onArrived();
    }

    /** Starts quietly and swells. What comes to a door or a window should not be heard from the bed. */
    private void arrivalEffects(Arrival kind, int height, int time, int ticks) {
        float progress = (float) time / ticks;
        float loud = this.getAction() == Action.HUNT ? 1 : 0.25F;
        switch (kind) {
            case GROUND -> {
                if (progress > 0.9F) return;
                if (time % 6 == 1) this.crumble(0, 0.6F + 1.6F * progress, loud, 10);
                // The second heave, when the body comes.
                if (time == (int) (ticks * 0.58F)) {
                    this.crumble(0, 2.4F, loud, 40);
                    this.playSound(ModRegistry.BONE_CRACK.get(), 1.6F * loud, 0.6F);
                }
            }
            case DROP -> {
                if (time == 2 || time == 11) this.crumble(height, 0.9F, loud, 12);
                if (time == Arrival.HANG_TICKS + Arrival.fallTicks(height)) {
                    this.crumble(0, 2.2F, loud, 30);
                    this.playSound(ModRegistry.BONE_CRACK.get(), 1.8F * loud, 0.75F);
                }
            }
            case WALL -> {
                if (time == ticks / 3) this.playSound(ModRegistry.SCRATCH.get(), 0.35F, 0.7F);
            }
            default -> {}
        }
    }

    /** Pieces of the block it comes out of, and their sound. Nothing is broken. */
    private void crumble(int height, float volume, float loud, int pieces) {
        if (!(this.level() instanceof ServerLevel level)) return;
        BlockPos pos = BlockPos.containing(this.position().add(0, height > 0 ? height + 0.2 : -0.5, 0));
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) state = Blocks.DIRT.defaultBlockState();
        SoundType sound = state.getSoundType(level, pos, this);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), this.getX(), this.getY() + (height > 0 ? height - 0.1 : 0.15), this.getZ(), pieces, 0.45, 0.08, 0.45, 0.08);
        level.playSound(null, this.getX(), this.getY() + height, this.getZ(), sound.getBreakSound(), SoundSource.HOSTILE, volume * loud, 0.55F + this.random.nextFloat() * 0.15F);
    }

    /** The volume of a step: it swells during the first seconds. */
    protected float stepVolume(float volume) {
        return volume * Mth.lerp(Math.min(1, (float) this.sinceArrival / STEPS_FADE_TICKS), FIRST_STEPS, 1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!ARRIVAL.equals(key) || !this.level().isClientSide() || !this.isArriving()) return;
        // Before the first frame, otherwise it would flash up in its place.
        this.arriving = this.entityData.get(ARRIVAL);
        this.arriveTicks = 0;
        this.arriveOffset = this.arriveOffsetOld = Arrival.offset(this.arriving, 0, this.buriedDepth());
        this.arrivePose = this.arrivePoseOld = Arrival.pose(this.arriving, 0);
        this.arriveCrouch = this.arriveCrouchOld = 0;
    }

    private void animateArrival() {
        this.arriveOffsetOld = this.arriveOffset;
        this.arrivePoseOld = this.arrivePose;
        this.arriveCrouchOld = this.arriveCrouch;
        if (this.arriving == 0) return;
        this.arriveTicks++;
        boolean ended = !this.isArriving();
        this.arriveOffset = ended ? Mth.approach(this.arriveOffset, 0, 0.5F) : Arrival.offset(this.arriving, this.arriveTicks, this.buriedDepth());
        this.arrivePose = ended ? Mth.approach(this.arrivePose, 0, 0.2F) : Arrival.pose(this.arriving, this.arriveTicks);
        this.arriveCrouch = ended ? Mth.approach(this.arriveCrouch, 0, 0.2F) : Arrival.crouch(this.arriving, this.arriveTicks);
        if (ended && this.arriveOffset == 0 && this.arrivePose == 0 && this.arriveCrouch == 0) this.arriving = 0;
    }

    /** Blocks the model is drawn above its real place, or below it. */
    public float arrivalOffset(float partialTick) {
        return Mth.lerp(partialTick, this.arriveOffsetOld, this.arriveOffset);
    }

    /** 0..1: digging itself out of the ground. */
    public float climbing(float partialTick) {
        return Arrival.kind(this.arriving) == Arrival.GROUND ? Mth.lerp(partialTick, this.arrivePoseOld, this.arrivePose) : 0;
    }

    /** 0..1: hanging from a ceiling or falling. */
    public float dropping(float partialTick) {
        return Arrival.kind(this.arriving) == Arrival.DROP ? Mth.lerp(partialTick, this.arrivePoseOld, this.arrivePose) : 0;
    }

    /** 0..1: down on the ground after a fall. */
    public float landing(float partialTick) {
        return Mth.lerp(partialTick, this.arriveCrouchOld, this.arriveCrouch);
    }

    /** 0..1, for sounds that belong to the picture. */
    protected float arrivalProgress() {
        return this.isArriving() ? Mth.clamp((float) this.arriveTicks / Math.max(1, Arrival.ticks(this.entityData.get(ARRIVAL))), 0, 1) : 1;
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        if (reason == MobSpawnType.SPAWN_EGG) this.startArrival();
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) this.tickAnimation();
    }

    private void tickAnimation() {
        int action = this.getAction().ordinal();
        if (action != this.clientAction) {
            this.clientAction = action;
            this.actionTicks = 0;
        }
        this.actionTicks++;
        this.animateArrival();
        if (this.attackAnim > 0) this.attackAnim--;
        for (int i = 0; i < this.blend.length; i++) {
            this.blendOld[i] = this.blend[i];
            boolean fast = i == Action.VANISH.ordinal() || i == Action.SCARE.ordinal() || i == Action.CHARGE.ordinal();
            this.blend[i] = Mth.approach(this.blend[i], i == action ? 1 : 0, fast ? 0.34F : 0.12F);
        }
        this.swimOld = this.swim;
        this.swim = Mth.approach(this.swim, this.isAfloat() ? 1 : 0, 0.1F);
        this.hunchOld = this.hunch;
        this.hunch = Mth.approach(this.hunch, this.underLowCeiling() ? 1 : 0, 0.12F);
    }

    /** True under a low ceiling and already in front of a doorway, so that it ducks before the frame and not inside it. */
    protected boolean underLowCeiling() {
        Vec3 forward = Vec3.directionFromRotation(0, this.yBodyRot);
        for (double distance : CEILING_CHECKS) {
            BlockPos head = BlockPos.containing(this.position().add(forward.scale(distance)).add(0, 1.3, 0));
            // A wall is not a doorway, and nothing behind it matters.
            if (distance > 0 && !this.isPassable(head)) return false;
            if (this.isPassable(head) && !this.isPassable(head.above())) return true;
        }
        return false;
    }

    private boolean isPassable(BlockPos pos) {
        BlockState state = this.level().getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock) return this.walksThroughDoors() || state.getValue(DoorBlock.OPEN);
        return state.getCollisionShape(this.level(), pos).isEmpty();
    }

    /** False if it stops in front of a closed door, so there is no reason to duck yet. */
    protected boolean walksThroughDoors() {
        return true;
    }

    /** 0..1: how much of this action's pose should be visible now. */
    public float blend(Action action, float partialTick) {
        int i = action.ordinal();
        float value = Mth.lerp(partialTick, this.blendOld[i], this.blend[i]);
        return value * value * (3 - 2 * value);
    }

    /** 1 when there is a low ceiling or a doorway, so the model has to stoop. */
    public float hunch(float partialTick) {
        return Mth.lerp(partialTick, this.hunchOld, this.hunch);
    }

    /** 0..1: how far the model has turned into its swimming pose. */
    public float swim(float partialTick) {
        return Mth.lerp(partialTick, this.swimOld, this.swim);
    }

    /** In water that is too deep to wade: up to its chest, or with more water under its feet. */
    public boolean isAfloat() {
        return this.isInWater() && (this.getFluidHeight(FluidTags.WATER) > this.getBbHeight() * SWIM_DEPTH
                || (!this.onGround() && this.level().getFluidState(this.blockPosition().below()).is(FluidTags.WATER)));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (this.getAction() != Action.HUNT || !this.isInWater()) this.swimming = false;
        if (this.isArriving()) {
            this.tickArrival();
            return;
        }
        if (this.sinceArrival < STEPS_FADE_TICKS) this.sinceArrival++;
        this.life++;
        this.actionTicks++;
        if (this.attackCooldown > 0) this.attackCooldown--;
        // Deep in a cave there is no morning. It leaves when it follows somebody up to the daylight.
        if (this.level().isDay() && !this.boldByDay && !this.level().dimensionType().hasFixedTime() && this.victimId != null
                && this.life > 60 && this.mayLeave() && !CaveSpots.isDeep(this.level(), this.blockPosition())) {
            this.leave();
        }
        this.updateTarget();
        this.checkStuck();
        this.stareDown();
        switch (this.getAction()) {
            case VANISH -> this.tickVanish();
            case LEAVE -> this.tickLeave();
            case DIE -> this.tickDying();
            case SQUEEZE -> this.tickSqueeze();
            case SCARE -> this.tickScare();
            case STAND, GLASS, CLING, KNOCK -> this.tickWatch();
            default -> this.tickHunt();
        }
    }

    protected void stopMoving() {
        this.getNavigation().stop();
        Vec3 motion = this.getDeltaMovement();
        this.setDeltaMovement(0, this.isNoGravity() || this.isAfloat() ? 0 : motion.y, 0);
    }

    protected void face(Vec3 point, float maxTurn) {
        Vec3 delta = point.subtract(this.getEyePosition());
        float yaw = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90;
        float pitch = (float) -(Mth.atan2(delta.y, delta.horizontalDistance()) * Mth.RAD_TO_DEG);
        this.setYRot(Mth.approachDegrees(this.getYRot(), yaw, maxTurn));
        this.setYHeadRot(Mth.approachDegrees(this.getYHeadRot(), yaw, maxTurn * 1.5F));
        this.setYBodyRot(this.getYRot());
        this.setXRot(Mth.approachDegrees(this.getXRot(), pitch, maxTurn));
        // Without a look target the vanilla look control would reset the pitch later in this tick.
        this.getLookControl().setLookAt(point.x, point.y, point.z, maxTurn * 1.5F, maxTurn);
    }

    // ------------------------------------------------------------------ watching

    /** Default watcher: stare back, disappear when noticed. */
    protected void tickWatch() {
        this.stopMoving();
        ServerPlayer victim = this.victim();
        if (victim == null) {
            this.vanish();
            return;
        }
        this.face(victim.getEyePosition(), 6);
        if (Sight.canSee(victim, this, Sight.STARING)) this.staredAt++;
        if (this.staredAt == 3 && !this.noticed) {
            this.noticed = true;
            HauntDirector.whisperTo(victim, ModRegistry.STINGER.get(), victim.getEyePosition(), 0.8F, 1.0F);
        }
        if (this.staredAt > this.patience || this.distanceTo(victim) < this.keepAway() || this.life > this.maxWatchTicks()) this.vanish();
    }

    /** Part of a group: stays a little longer, so that there is time to count them. */
    public void linger() {
        this.patience = 45 + this.random.nextInt(50);
    }

    protected float keepAway() {
        return 12;
    }

    protected int maxWatchTicks() {
        return 1200;
    }

    /** Leaves. If somebody is looking, it slips out of view first; otherwise it is simply not there any more. */
    public void vanish() {
        if (this.getAction() == Action.VANISH || this.isDeadOrDying()) return;
        this.endArrival();
        if (!Sight.observed(this, Sight.ON_SCREEN)) {
            this.discard();
            return;
        }
        this.setAction(Action.VANISH);
        this.level().playSound(null, this.getX(), this.getY() + 1, this.getZ(), ModRegistry.VANISH.get(), SoundSource.HOSTILE, 0.8F, 1.0F);
    }

    protected void tickVanish() {
        this.stopMoving();
        this.noPhysics = true;
        this.setNoGravity(true);
        // Up the wall for things that hang there, down below the sill for the others.
        this.setPos(this.getX(), this.getY() + (this.climbsAway() ? 0.45 : -0.3), this.getZ());
        if (this.actionTicks > 9) this.discard();
    }

    /** Not in the middle of a jump, a window or a jumpscare. */
    protected boolean mayLeave() {
        return switch (this.getAction()) {
            case SCARE, SQUEEZE, CHARGE, VANISH, LEAVE, DIE -> false;
            default -> true;
        };
    }

    /** For a place where somebody comes at noon, too. Such a visitor only watches. */
    public void stayByDay() {
        this.boldByDay = true;
    }

    /** How likely it is that this one gives up a hunt when somebody holds its gaze. */
    protected float shyness() {
        return 0;
    }

    /** They fear their own eyes, and see them in yours. One chance per hunt. */
    private void stareDown() {
        if (this.undaunted || this.victimId == null || this.angryTicks > 0 || this.shyness() <= 0) return;
        if (this.getAction() != Action.HUNT && this.getAction() != Action.FROZEN) return;
        ServerPlayer target = this.findTarget();
        boolean contact = target != null && this.distanceTo(target) > EYE_CONTACT_MIN && Sight.canSeePoint(target, this.facePosition(), Sight.STARING, EYE_CONTACT_MAX);
        this.eyeContact = contact ? this.eyeContact + 1 : Math.max(0, this.eyeContact - 2);
        if (this.eyeContact < EYE_CONTACT_TICKS) return;
        this.undaunted = true;
        if (this.random.nextFloat() >= this.shyness()) return;
        this.playSound(ModRegistry.BONE_CRACK.get(), 1.6F, 0.6F);
        this.leaveWay = this.position().subtract(target.position()).multiply(1, 0, 1).normalize();
        this.leave();
    }

    /** The night is over. Drops everything and goes. */
    protected void leave() {
        this.endArrival();
        this.forgetEntry();
        this.getNavigation().stop();
        this.noPhysics = false;
        this.setNoGravity(false);
        this.leaveFrom = this.position();
        this.farthest = 0;
        this.leaveBlocked = 0;
        this.setAction(Action.LEAVE);
    }

    private void tickLeave() {
        double gone = this.position().subtract(this.leaveFrom).dot(this.leaveWay);
        if (gone > this.farthest + 0.1) {
            this.farthest = gone;
            this.leaveBlocked = 0;
        } else {
            this.leaveBlocked++;
        }
        if (gone > LEAVE_DISTANCE || this.leaveBlocked > LEAVE_BLOCKED_TICKS || this.actionTicks > LEAVE_TICKS
                || gone > LEAVE_UNSEEN_DISTANCE && !Sight.observed(this, Sight.ON_SCREEN)) {
            if (this.level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.2, this.getZ(), 40, 0.4, 0.8, 0.4, 0.02);
            this.vanish();
            return;
        }
        if (this.isAfloat()) {
            this.getNavigation().stop();
            this.setDeltaMovement(this.leaveWay.x * this.swimSpeed(), this.horizontalCollision ? 0.35 : this.getDeltaMovement().y, this.leaveWay.z * this.swimSpeed());
            this.setYRot(Mth.approachDegrees(this.getYRot(), (float) (Mth.atan2(this.leaveWay.z, this.leaveWay.x) * Mth.RAD_TO_DEG) - 90, 15));
            this.setYBodyRot(this.getYRot());
            return;
        }
        if (this.actionTicks % 10 == 1) {
            // Along the line it started on, so that it comes back to it behind an obstacle.
            Vec3 ahead = this.leaveFrom.add(this.leaveWay.scale(gone + 14));
            BlockPos goal = BlockPos.containing(ahead.x, this.getY(), ahead.z);
            // Over the hills. In a house or a cave it stays on its own level.
            if (this.level().canSeeSky(this.blockPosition().above()) && this.level().hasChunkAt(goal)) goal = this.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, goal);
            this.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, LEAVE_SPEED);
        }
        if (this.getNavigation().isDone()) this.getMoveControl().setWantedPosition(this.getX() + this.leaveWay.x * 2, this.getY(), this.getZ() + this.leaveWay.z * 2, LEAVE_SPEED);
        for (double ahead : new double[] {0, 0.9}) this.openDoor(BlockPos.containing(this.position().add(Vec3.directionFromRotation(0, this.getYRot()).scale(ahead)).add(0, 0.2, 0)));
    }

    // ------------------------------------------------------------------ dying

    @Override
    public void die(DamageSource source) {
        super.die(source);
        // Another mod may have saved it.
        if (this.dead && !this.level().isClientSide()) this.collapse();
    }

    /** Lets go of everything. The model does the rest. */
    protected void collapse() {
        this.endArrival();
        this.getNavigation().stop();
        this.noPhysics = false;
        this.setNoGravity(false);
        this.setAction(Action.DIE);
    }

    /** Only for the Gallows, which can also die without being killed. */
    protected void tickDying() {
        this.discard();
    }

    /** Runs on both sides, instead of the AI. */
    @Override
    protected void tickDeath() {
        this.deadTicks++;
        if (this.level().isClientSide()) {
            this.deathEffects();
            return;
        }
        if (this.deadTicks == DEAD_FALL_TICK) this.playSound(ModRegistry.GALLOWS_STEP.get(), 0.8F, 1.5F);
        if (this.deadTicks == DEAD_CRUMBLE_TICK) this.playSound(ModRegistry.VANISH.get(), 1.0F, 0.6F);
        if (this.deadTicks >= DEAD_TICKS) this.remove(RemovalReason.KILLED);
    }

    private void deathEffects() {
        if (this.deadTicks == DEAD_FALL_TICK && this.onGround()) {
            BlockState ground = this.level().getBlockState(this.getBlockPosBelowThatAffectsMyMovement());
            for (int i = 0; i < 30 && !ground.isAir(); i++) {
                double angle = this.random.nextDouble() * Math.PI * 2;
                this.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), this.getX() + Math.cos(angle), this.getY() + 0.1, this.getZ() + Math.sin(angle), Math.cos(angle) * 0.15, 0.15, Math.sin(angle) * 0.15);
            }
        }
        if (this.deadTicks < DEAD_CRUMBLE_TICK) return;
        for (int i = 0; i < 3; i++) {
            this.level().addParticle(i == 0 ? ParticleTypes.SMOKE : ParticleTypes.ASH, this.getX() + this.random.nextGaussian() * 0.8, this.getY() + 0.1 + this.random.nextDouble() * 0.7,
                    this.getZ() + this.random.nextGaussian() * 0.8, 0, 0.04, 0);
        }
    }

    /** Client: ticks since it started to die, or 0. */
    public float dying(float partialTick) {
        return this.deadTicks == 0 ? 0 : this.deadTicks - 1 + partialTick;
    }

    /** Client: 0 whole, 1 completely turned to dust. */
    public float crumbled(float partialTick) {
        return Mth.clamp((this.dying(partialTick) - DEAD_CRUMBLE_TICK) / (DEAD_TICKS - DEAD_CRUMBLE_TICK - 6), 0, 1);
    }

    /** False when the light in its eyes has gone out. It flickers first. */
    public boolean hasGlowingEyes() {
        return this.deadTicks < DEAD_EYES_TICK - 12 || this.deadTicks < DEAD_EYES_TICK && this.deadTicks % 5 < 3;
    }

    /** Nobody should have to hit a corpse out of the way. */
    @Override
    public boolean isPickable() {
        return super.isPickable() && !this.isDeadOrDying();
    }

    /** Dying they sound like themselves, only much deeper. */
    @Override
    public float getVoicePitch() {
        return this.isDeadOrDying() ? 0.6F + this.random.nextFloat() * 0.06F : super.getVoicePitch();
    }

    protected boolean climbsAway() {
        return false;
    }

    // ------------------------------------------------------------------ hunting

    public void startHunt() {
        this.noPhysics = false;
        this.setNoGravity(false);
        this.setAction(Action.HUNT);
    }

    protected void tickHunt() {
        ServerPlayer target = this.findTarget();
        if (target == null && this.victimId == null) {
            // Placed with a spawn egg in creative mode: stand there and look.
            this.stopMoving();
            Player nearest = this.level().getNearestPlayer(this, 32);
            if (nearest != null) this.face(nearest.getEyePosition(), 8);
            return;
        }
        this.huntTicks++;
        if (target == null || this.huntTicks > MAX_HUNT_TICKS) {
            this.stopMoving();
            if (target != null || ++this.lostTicks > 60) this.vanish();
            return;
        }
        this.lostTicks = 0;
        this.getLookControl().setLookAt(target, 40, 40);
        boolean sees = Sight.clear(this.level(), this.getEyePosition(), target.getEyePosition());
        if (!this.scared && sees && this.distanceTo(target) < 4 && Math.abs(target.getY() - this.getY()) < 2) {
            this.startScare(target);
            return;
        }
        if (this.detourTicks > 0 && !this.isAfloat()) {
            this.detourTicks--;
            // The path is gone when the Tenant was looked at on the way. That is not the end of it.
            if (this.getNavigation().isDone() && (this.position().distanceToSqr(this.detour) < 2 * 2
                    || !this.getNavigation().moveTo(this.detour.x, this.detour.y, this.detour.z, this.huntSpeed()))) this.detourTicks = 0;
            this.clearWay(target);
        } else if (!this.swimTo(target)) {
            this.pursue(target, sees);
        }
        if (this.attackCooldown <= 0 && sees && this.isWithinMeleeAttackRange(target)) this.strike(target, 18);
    }

    /** Straight through the water, also down to a diver. False if it is not swimming now. */
    protected boolean swimTo(ServerPlayer target) {
        if (this.swimDetour > 0) this.swimDetour--;
        this.swimming = this.isAfloat() && this.swimDetour <= 0;
        if (!this.swimming) return false;
        this.getNavigation().stop();
        Vec3 delta = target.position().subtract(this.position());
        double flat = delta.horizontalDistance();
        double speed = this.swimSpeed();
        double up;
        if (this.horizontalCollision) {
            // Out of the water at the shore, or up along an obstacle.
            up = 0.35;
            if (++this.swimBlocked > SWIM_BLOCKED_TICKS) {
                this.swimBlocked = 0;
                this.swimDetour = SWIM_DETOUR_TICKS;
            }
        } else {
            this.swimBlocked = Math.max(0, this.swimBlocked - 1);
            // Somebody in a boat or on the shore: stay at the surface, with the back out of the water.
            double surface = (this.getFluidHeight(FluidTags.WATER) - this.getBbHeight() * SWIM_DEPTH) * 0.4;
            up = Mth.clamp(isInWater(target) ? delta.y : surface, -speed, speed);
        }
        Vec3 move = flat < 0.05 ? Vec3.ZERO : new Vec3(delta.x / flat, 0, delta.z / flat).scale(Math.min(flat, speed));
        this.setDeltaMovement(move.x, up, move.z);
        if (flat > 0.3) {
            float yaw = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90;
            this.setYRot(Mth.approachDegrees(this.getYRot(), yaw, 25));
            this.setYBodyRot(this.getYRot());
        }
        return true;
    }

    /** Feet in the water. The flag of the player itself is one tick old. */
    protected static boolean isInWater(Player player) {
        return player.level().getFluidState(player.blockPosition()).is(FluidTags.WATER);
    }

    /** Blocks per tick. A swimming player makes about 0.11, sprinting 0.28. */
    protected double swimSpeed() {
        return 0.24;
    }

    // ------------------------------------------------------------------ being stuck

    protected void madeProgress() {
        this.anchor = this.position();
        this.anchorTicks = 0;
    }

    /** Only plain hunting counts. Beating on a door, digging or being looked at takes time on one spot. */
    private void checkStuck() {
        if (this.attempts > 0 && ++this.sinceAttempt > FORGET_ATTEMPTS_TICKS) this.attempts = 0;
        if (this.getAction() != Action.HUNT) return;
        ServerPlayer target = this.findTarget();
        if (target == null || this.position().distanceToSqr(this.anchor) > STUCK_RADIUS * STUCK_RADIUS) {
            this.madeProgress();
            return;
        }
        if (++this.anchorTicks < STUCK_AFTER) return;
        this.madeProgress();
        this.sinceAttempt = 0;
        if (++this.attempts >= MAX_ATTEMPTS) this.vanish();
        else this.changeTactic(target, this.attempts);
    }

    /** Another player if there is one, otherwise in turns another way and another place. */
    protected void changeTactic(ServerPlayer target, int attempt) {
        if (this.entryStand != null) this.badEntries.add(this.entryStand);
        this.forgetEntry();
        this.getNavigation().stop();
        // Every second time only, so that it does not run back and forth between two players it cannot reach.
        if (attempt % 2 == 1 ? this.changeTarget(target) : this.relocate(target)) return;
        if (!this.startDetour()) this.relocate(target);
    }

    /** False if there is nobody else to hunt. */
    protected boolean changeTarget(ServerPlayer from) {
        this.avoided.put(from.getUUID(), this.tickCount + AVOID_TICKS);
        ServerPlayer other = this.findTarget();
        if (other != null && other != from) return true;
        this.avoided.remove(from.getUUID());
        return false;
    }

    /** The target is somewhere it cannot get to, but a friend is not. */
    protected boolean takeOther(ServerPlayer from, boolean onFoot) {
        this.avoided.put(from.getUUID(), this.tickCount + AVOID_TICKS);
        ServerPlayer other = this.bestTarget(onFoot);
        if (other == null) {
            this.avoided.remove(from.getUUID());
            return false;
        }
        this.targetId = other.getUUID();
        this.targetPlayer = other;
        this.onTargetChanged();
        return true;
    }

    /** False if it has another way to get to somebody who is out of reach on foot. */
    protected boolean needsPath(ServerPlayer target) {
        return true;
    }

    /** Walks somewhere else first, and starts again from there. */
    private boolean startDetour() {
        for (int i = 0; i < 24; i++) {
            Vec3 spot = DefaultRandomPos.getPos(this, 14, 7);
            if (spot == null || spot.distanceToSqr(this.position()) < 4 * 4) continue;
            Path path = this.getNavigation().createPath(BlockPos.containing(spot), 0);
            if (path == null || !path.canReach()) continue;
            this.getNavigation().moveTo(path, this.huntSpeed());
            this.detour = spot;
            this.detourTicks = DETOUR_TICKS;
            return true;
        }
        return false;
    }

    /** Turns up on another side of the player. Never while somebody could see it leave or arrive. */
    private boolean relocate(ServerPlayer target) {
        if (Sight.observed(this, Sight.ON_SCREEN)) return false;
        if (this.getType() != ModRegistry.MAULER.get() && CaveSpots.isDeep(this.level(), target.blockPosition())) {
            List<BlockPos> cave = CaveSpots.find(this.level(), target.blockPosition(), 12, 22);
            for (int i = 0; i < 20 && !cave.isEmpty(); i++) {
                Vec3 spot = Vec3.atBottomCenterOf(cave.remove(this.random.nextInt(cave.size())));
                if (this.mayTurnUpAt(spot)) return this.turnUpAt(spot);
            }
        }
        for (int i = 0; i < 20; i++) {
            Vec3 way = Vec3.directionFromRotation(0, this.random.nextFloat() * 360).scale(12 + this.random.nextDouble() * 10);
            BlockPos column = BlockPos.containing(target.position().add(way));
            if (!this.level().hasChunkAt(column)) continue;
            BlockPos ground = this.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            Vec3 spot = Vec3.atBottomCenterOf(ground);
            if (Math.abs(ground.getY() - target.getY()) > 12 || !this.level().getFluidState(ground.below()).isEmpty() || !this.mayTurnUpAt(spot)) continue;
            return this.turnUpAt(spot);
        }
        return false;
    }

    private boolean mayTurnUpAt(Vec3 spot) {
        return spot.distanceToSqr(this.position()) >= 8 * 8 && this.level().noCollision(this, this.getBoundingBox().move(spot.subtract(this.position())))
                && !Sight.spotObserved(this.level(), spot);
    }

    private boolean turnUpAt(Vec3 spot) {
        this.moveTo(spot.x, spot.y, spot.z, this.getYRot(), 0);
        this.madeProgress();
        this.startArrival();
        return true;
    }

    /** One tick of getting closer. */
    protected void pursue(ServerPlayer target, boolean sees) {
        // At once after a stop, otherwise it hesitates. The first tick of an action is number 1.
        if (this.tickCount % 8 == 0 || this.actionTicks <= 1) this.chase(target);
        // Paths end one block early next to beds, slabs and corners. Do not stand there and wait.
        // The same at the shore, when the player is in the water.
        if (sees && this.getNavigation().isDone() && (this.distanceTo(target) < 6 || isInWater(target))) {
            this.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), this.huntSpeed());
        }
        this.clearWay(target);
    }

    protected boolean hasScared() {
        return this.scared;
    }

    protected void strike(ServerPlayer target, int cooldown) {
        this.attackCooldown = cooldown;
        this.attempts = 0;
        this.madeProgress();
        this.level().broadcastEntityEvent(this, EVENT_ATTACK);
        this.playSound(ModRegistry.BONE_CRACK.get(), 1.0F, 0.8F + this.random.nextFloat() * 0.3F);
        target.hurt(this.damageSources().mobAttack(this), (float) (this.getAttributeValue(Attributes.ATTACK_DAMAGE) * HauntConfig.DAMAGE.get()));
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_ATTACK) this.attackAnim = 10;
        else super.handleEntityEvent(id);
    }

    private void chase(ServerPlayer target) {
        Path path = this.getNavigation().createPath(target, 0);
        if (path != null && path.canReach()) {
            this.forgetEntry();
            this.stuckTicks = 0;
            this.getNavigation().moveTo(path, this.huntSpeed());
            return;
        }
        // No way on foot: the player is behind walls. This is what the house scan is for.
        HomeLayout layout = this.layoutAround(target);
        if (layout != null && layout.contains(target.blockPosition()) && !layout.contains(this.blockPosition())) {
            if (this.entryStand == null) this.chooseEntry(layout);
            if (this.entryStand != null) {
                this.approachEntry(target);
                return;
            }
        }
        if (path != null) this.getNavigation().moveTo(path, this.huntSpeed());
        this.stuckTicks += 8;
        // A path that only ends early because the way is long does not count.
        boolean atEnd = path == null || path.getEndNode() == null || path.getEndNode().asVec3().distanceToSqr(this.position()) < 3 * 3;
        if (atEnd && this.stuckTicks > UNREACHABLE_TICKS && this.stuckTicks % 40 == 0 && this.needsPath(target) && this.takeOther(target, true)) return;
        if (this.stuckTicks > 500) this.vanish();
    }

    /** The house of the target, or the house of the victim if the target is a guest there. */
    @Nullable
    private HomeLayout layoutAround(ServerPlayer target) {
        if (this.level().getServer() == null) return null;
        HomeLayout own = HauntDirector.layoutFor(this.level().getServer(), target.getUUID());
        if (own != null && own.contains(target.blockPosition())) return own;
        return HauntDirector.layoutFor(this.level().getServer(), this.victimId);
    }

    private void forgetEntry() {
        this.entryStand = null;
        this.entryWindow = null;
        this.entryDoor = null;
        this.entryTicks = 0;
    }

    protected boolean mayBreakGlass() {
        return HauntConfig.BREAK_GLASS.get() && EventHooks.canEntityGrief(this.level(), this);
    }

    /** The scan counts iron bars as windows, but nothing gets in there. */
    protected boolean canEnter(WindowSpot spot) {
        BlockState state = this.level().getBlockState(spot.center());
        return state.getCollisionShape(this.level(), spot.center()).isEmpty() || (this.mayBreakGlass() && isBreakableGlass(state));
    }

    private void chooseEntry(HomeLayout layout) {
        double best = Double.MAX_VALUE;
        for (WindowSpot spot : layout.windows()) {
            if (this.badEntries.contains(spot.stand())) continue;
            if (spot.stand() == null || !this.canEnter(spot) || spot.drop() > this.maxClimb()) continue;
            double distance = spot.stand().distSqr(this.blockPosition());
            if (distance < best) {
                best = distance;
                this.entryWindow = spot;
                this.entryDoor = null;
                this.entryStand = spot.stand();
            }
        }
        for (DoorSpot spot : layout.doors()) {
            if (this.badEntries.contains(spot.stand())) continue;
            if (!DoorBlock.isWoodenDoor(this.level().getBlockState(spot.pos()))) continue;
            double distance = spot.stand().distSqr(this.blockPosition());
            if (distance < best) {
                best = distance;
                this.entryWindow = null;
                this.entryDoor = spot;
                this.entryStand = spot.stand();
            }
        }
        // Everything failed once. Maybe something has changed.
        if (this.entryStand == null) this.badEntries.clear();
    }

    /** How high a window may be above the ground for it to climb in. */
    protected int maxClimb() {
        return 3;
    }

    private void approachEntry(ServerPlayer target) {
        this.entryTicks += 8;
        Vec3 stand = Vec3.atBottomCenterOf(this.entryStand);
        if (this.position().distanceTo(stand) > 1.8) {
            this.getNavigation().moveTo(stand.x, stand.y, stand.z, this.huntSpeed());
            // The path may be blocked by a fence or a ditch. Nobody has to see how it got past.
            if (this.entryTicks > 200 && !Sight.observed(this, 0.2) && !Sight.spotObserved(this.level(), stand)) {
                this.moveTo(stand.x, stand.y, stand.z, this.getYRot(), 0);
                this.sinceArrival = 0;
                this.entryTicks = 100;
            } else if (this.entryTicks > 700) {
                this.vanish();
            }
            return;
        }
        if (this.entryDoor != null) {
            this.handleDoor(this.entryDoor.pos());
        } else if (this.entryWindow != null) {
            this.breakIn(this.entryWindow);
        }
        this.entryTicks += 8;
        if (this.entryTicks > 700) this.vanish();
    }

    /** Smashes the glass and crawls inside. */
    protected void breakIn(WindowSpot spot) {
        if (!(this.level() instanceof ServerLevel level)) return;
        if (spot.glass()) {
            if (!this.mayBreakGlass()) return;
            for (BlockPos pane : spot.panes()) {
                BlockState state = level.getBlockState(pane);
                if (pane.closerThan(spot.center(), 2.3) && isBreakableGlass(state)) level.destroyBlock(pane, false, this);
            }
            // Iron bars or something harder: this window stays shut.
            if (!level.getBlockState(spot.center()).getCollisionShape(level, spot.center()).isEmpty()) {
                this.forgetEntry();
                this.stuckTicks += 40;
                return;
            }
        }
        BlockPos floor = HomeScanner.floorBelow(level, spot.inside());
        Vec3 outside = Vec3.atBottomCenterOf(spot.outsideCell());
        this.squeeze = new ArrayList<>(List.of(new Vec3(outside.x, Math.max(outside.y, this.getY()), outside.z),
                Vec3.atBottomCenterOf(spot.center()), Vec3.atBottomCenterOf(spot.inside()), Vec3.atBottomCenterOf(floor)));
        this.setAction(Action.SQUEEZE);
        this.playSound(ModRegistry.BONE_CRACK.get(), 1.2F, 0.7F);
        this.forgetEntry();
    }

    protected static boolean isBreakableGlass(BlockState state) {
        return state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES);
    }

    private void tickSqueeze() {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.noPhysics = true;
        this.setNoGravity(true);
        if (this.squeeze == null || this.squeeze.isEmpty() || this.actionTicks > 160) {
            this.squeeze = null;
            this.startHunt();
            return;
        }
        Vec3 next = this.squeeze.getFirst();
        Vec3 delta = next.subtract(this.position());
        double step = this.squeezeSpeed();
        if (delta.length() <= step) {
            this.setPos(next);
            this.squeeze.removeFirst();
        } else {
            this.setPos(this.position().add(delta.normalize().scale(step)));
            if (delta.horizontalDistance() > 0.1) this.face(this.getEyePosition().add(delta.x, 0, delta.z), 20);
        }
        if (this.actionTicks % 9 == 0) this.playSound(ModRegistry.BONE_CRACK.get(), 0.7F, 0.7F + this.random.nextFloat() * 0.4F);
    }

    protected double squeezeSpeed() {
        return 0.12;
    }

    /** Opens doors in the way and smashes glass between it and the player. */
    protected void clearWay(ServerPlayer target) {
        if (this.tickCount % 5 != 0) return;
        Vec3 flat = this.openDoorsTowards(target.position());
        if (flat == Vec3.ZERO) return;
        if (this.distanceTo(target) < 3.5 && this.mayBreakGlass()) {
            // Only glass in front of the player, not the window behind them.
            double reach = Math.min(0.9, target.position().subtract(this.position()).horizontalDistance());
            for (int y = 0; y <= 1; y++) {
                BlockPos ahead = BlockPos.containing(this.position().add(flat.scale(reach)).add(0, y + 0.2, 0));
                if (isBreakableGlass(this.level().getBlockState(ahead))) this.level().destroyBlock(ahead, false, this);
            }
        }
    }

    /** Opens what is on its path. Returns the way it is going, or zero. */
    protected Vec3 openDoorsTowards(Vec3 goal) {
        Vec3 direction = goal.subtract(this.position());
        Path path = this.getNavigation().getPath();
        if (path != null && !path.isDone()) direction = Vec3.atBottomCenterOf(path.getNextNodePos()).subtract(this.position());
        Vec3 flat = new Vec3(direction.x, 0, direction.z);
        if (flat.lengthSqr() < 0.001) return Vec3.ZERO;
        flat = flat.normalize();
        for (int i = 0; i <= 1; i++) {
            BlockPos feet = BlockPos.containing(this.position().add(flat.scale(i * 0.9)).add(0, 0.2, 0));
            if (this.level().getBlockState(feet).getBlock() instanceof DoorBlock) this.handleDoor(feet);
        }
        return flat;
    }

    /** Doors are opened, not broken. The Knocker is less polite. */
    protected void handleDoor(BlockPos pos) {
        this.openDoor(pos);
    }

    private void openDoor(BlockPos pos) {
        BlockState state = this.level().getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock door && DoorBlock.isWoodenDoor(state) && !door.isOpen(state)) {
            door.setOpen(this, this.level(), state, pos, true);
        }
    }

    // ------------------------------------------------------------------ jumpscare

    /** Lands right in front of the face and stays there for a second before it can hit. */
    protected void startScare(ServerPlayer target) {
        this.scared = true;
        this.madeProgress();
        this.stopMoving();
        Vec3 away = this.position().subtract(target.position());
        Vec3 flat = new Vec3(away.x, 0, away.z);
        flat = flat.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, target.getYRot()) : flat.normalize();
        for (double distance = this.scareDistance(); distance > 1.2; distance -= 0.25) {
            Vec3 spot = target.position().add(flat.scale(distance));
            if (this.level().noCollision(this, this.getBoundingBox().move(spot.subtract(this.position())))) {
                this.moveTo(spot.x, spot.y, spot.z, this.getYRot(), 0);
                break;
            }
        }
        this.face(target.getEyePosition(), 360);
        this.setAction(Action.SCARE);
        this.playSound(this.scareSound(), 1.6F, 1.0F);
        PacketDistributor.sendToPlayer(target, new ScarePayload(this.getId(), SCARE_TICKS));
    }

    private void tickScare() {
        this.stopMoving();
        ServerPlayer target = this.findTarget();
        if (target != null) this.face(target.getEyePosition(), 40);
        if (this.actionTicks >= SCARE_TICKS) {
            this.attackCooldown = 14;
            this.startHunt();
        }
    }

    // ------------------------------------------------------------------ vanilla behaviour that does not fit

    /** Vanilla still turns the body of a corpse towards its head. */
    @Override
    protected float tickHeadTurn(float yRot, float animStep) {
        return this.isDeadOrDying() ? animStep : super.tickHeadTurn(yRot, animStep);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // A sweeping sword also hits corpses. Without this the corpse would count as a watcher and vanish.
        if (this.isDeadOrDying()) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (this.level().isClientSide() || this.getAction() == Action.VANISH || this.getAction() == Action.SQUEEZE) return false;
        if (!this.isHunting()) {
            // Never let the player beat up something that only watches.
            if (source.getEntity() instanceof Player) this.vanish();
            return false;
        }
        boolean hurt = super.hurt(source, amount);
        // For an arrow this is the player who shot it.
        if (hurt && source.getEntity() instanceof ServerPlayer player) this.provoke(player);
        return hurt;
    }

    @Override
    public void checkDespawn() {
        if (this.level().getDifficulty() == Difficulty.PEACEFUL) this.discard();
    }

    /** They are never written to disk. After a restart the director starts fresh. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    /** The hitbox is narrow because of doors. The visible body is wider, so hits next to it count too. */
    @Override
    public float getPickRadius() {
        return 0.2F;
    }

    /** Rivers do not carry it away. */
    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return this.isHunting() && this.getAction() != Action.SQUEEZE;
    }

    @Override
    protected void doPush(Entity entity) {
        if (this.isPushable()) super.doPush(entity);
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModRegistry.BONE_CRACK.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModRegistry.GROWL.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(ModRegistry.FOOTSTEP.get(), this.stepVolume(0.5F), 0.9F + this.random.nextFloat() * 0.2F);
    }
}
