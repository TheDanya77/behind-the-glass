package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.BehindTheGlass;
import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.item.GlassWardBlock;
import dev.danya.behindtheglass.net.ScarePayload;
import dev.danya.behindtheglass.util.Sight;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Fifty blocks tall. It does not use navigation or collisions: the body glides over the land, and six feet are planted
 * in the world one after the other. Both sides run the same code for feet and tentacle, only the targets are synced.
 */
public class GallowsEntity extends HauntEntity implements Grip.Holder {
    public static final int LEGS = 6;
    /** Hips, in blocks above the ground and from the middle. */
    public static final double HIP_HEIGHT = 31;
    public static final double HIP_RADIUS = 3;
    public static final double THIGH = 19;
    public static final double SHIN = 21;
    /** Length of the spike below the ankle. */
    public static final double FOOT = 3;
    public static final double MOUTH_HEIGHT = 33;

    /** Around the body, starting at the front. Nothing right in front of the mouth. */
    private static final float[] LEG_ANGLES = {38, 90, 142, -142, -90, -38};
    private static final int[] LEG_ORDER = {0, 3, 1, 5, 2, 4};
    private static final double FOOT_RADIUS = 14;
    private static final int STEP_GAP = 4;
    private static final int SWING_TICKS = 12;
    private static final double SWING_HEIGHT = 7;

    /** Blocks per tick. Just above sprinting (0.28), but it stands still while it reaches for somebody. */
    private static final double WALK_SPEED = 0.3;
    private static final double LEAVE_SPEED = 0.45;
    private static final double GRAB_RANGE = 17;
    private static final double STOP_RANGE = 10;
    private static final int GRAB_TICKS = 26;
    /** From here on the tentacle no longer follows, so a jump to the side still helps. */
    private static final int GRAB_LOCK = 16;
    private static final double GRAB_RADIUS = 2.3;
    private static final int LIFT_TICKS = 50;
    private static final int EAT_TICKS = 40;
    private static final int SWALLOW_TICK = 14;
    private static final int BITE_TICK = 28;
    private static final int MISS_COOLDOWN = 25;
    private static final float EAT_DAMAGE = 200;
    private static final float STOMP_DAMAGE = 9;
    /** Damage that makes it drop somebody. One player with a good sword barely makes it, two do. */
    private static final float STRUGGLE_DAMAGE = 40;
    /** Presses of the sneak key to slip out. There are almost four seconds until the bite. */
    private static final float SLIP_PRESSES = 11;
    /** Under this much earth and stone nobody can be reached. */
    private static final int MAX_COVER = 6;
    private static final int GIVE_UP_TICKS = 600;
    private static final double ROAM_DISTANCE = 28;
    private static final int ROAM_TICKS = 100;
    private static final int MAX_TICKS = 2400;
    /** Every so often it looks for wards. */
    private static final int WARD_LOOK_TICKS = 10;
    /** How long it walks around a ward before it takes somebody else, and before it gives up. */
    private static final int WARD_CHANGE_TICKS = 100;
    private static final int WARD_GIVE_UP_TICKS = 600;
    private static final double SIGHT = 200;
    private static final double SEARCH_RANGE = 80;
    private static final int STARE_PATIENCE = 90;
    /** Cosine of the angle to the corner of the screen, with the highest field of view and some room for its width. */
    private static final double WIDE_SCREEN = 0.2;
    private static final int DEBRIS_PER_STEP = 6;

    /** Buried this deep, not even the longest tentacle sticks out. */
    private static final double RISE_DEPTH = 56;
    /** The feet wait close together and far below, then break through one after the other. */
    private static final double BURIED_FEET = 32;
    private static final double BURIED_RADIUS = 5;
    /** So many legs have to stand before it can pull itself up. */
    private static final int RISE_LEGS = 4;
    /** How far the first heave gets it, and how much of the time that takes. */
    private static final double FIRST_HEAVE = 0.42;

    /** Dying: screams at the sky, the legs give way, it hits the ground and crumbles. */
    private static final int BUCKLE_TICK = 50;
    private static final int COLLAPSE_TICK = 70;
    public static final int IMPACT_TICK = 92;
    private static final int CRUMBLE_TICK = 115;
    private static final int DIE_TICKS = 200;
    private static final int EYES_OUT_TICK = 84;
    /** How far the body sinks, in blocks: first a jolt, then until it lies on the ground. */
    private static final double BUCKLE_DROP = 5;
    private static final double DIE_DROP = 28;

    /** Where the grabbing tentacle starts, and how many boxes there are along it. */
    private static final double REACH_START_HEIGHT = 28.75;
    private static final double REACH_START_AHEAD = 3;
    private static final int REACH_BOXES = 9;
    /** Wider than the tentacle itself, because it sways. */
    private static final float TENTACLE_BOX = 2.4F;

    private static final ResourceKey<DamageType> EATEN = ResourceKey.create(Registries.DAMAGE_TYPE, BehindTheGlass.id("eaten"));
    private static final float UNSET = -10000;
    @SuppressWarnings("unchecked")
    private static final EntityDataAccessor<Vector3f>[] FEET = new EntityDataAccessor[LEGS];
    private static final EntityDataAccessor<Vector3f> GRAB_POINT;

    static {
        for (int i = 0; i < LEGS; i++) FEET[i] = SynchedEntityData.defineId(GallowsEntity.class, EntityDataSerializers.VECTOR3);
        GRAB_POINT = SynchedEntityData.defineId(GallowsEntity.class, EntityDataSerializers.VECTOR3);
    }

    /** Boxes that can be hit: the body, the end of the tentacle, the six feet, the rest of the tentacle, and those on the head. */
    private final Part[] parts;
    private final Part body;
    private final Part tentacle;

    private final Vec3[] footFrom = new Vec3[LEGS];
    private final Vec3[] footGoal = new Vec3[LEGS];
    private final Vec3[] foot = new Vec3[LEGS];
    private final Vec3[] footOld = new Vec3[LEGS];
    private final int[] footTicks = new int[LEGS];

    @Nullable private Vec3 tip;
    @Nullable private Vec3 tipOld;
    private Vec3 tipStart = Vec3.ZERO;
    private Action tipAction = Action.HUNT;
    private int tipTicks;
    private float coil;
    private float coilOld;
    private float jaw;
    private float jawOld;
    /** Client: how much the ground shakes right now, 0..1. */
    private float tremor;

    private Vec3 motion = Vec3.ZERO;
    private int stepClock;
    private int hunted;
    /** Wards around it, and those that have already cracked because of it. They hold as long as it is here. */
    private List<BlockPos> wards = List.of();
    private final Set<BlockPos> cracked = new HashSet<>();
    private int warded;
    /** Which way it walks around an obstacle. */
    private final int side = this.random.nextBoolean() ? 1 : -1;
    private int lost;
    private int buried;
    private Vec3 roam = Vec3.ZERO;
    private int roamTicks;
    private int stared;
    private int cooldown = 20;
    private float struggle;
    private boolean releasing;
    private final Grip grip = new Grip();
    private int dyingTicks;
    private int rising;
    private final int[] breakOut = new int[LEGS];
    private int heaveFrom;
    private int heaveTicks;
    private double riseGround;
    private boolean uprooted;
    /** Height of its feet when it started to die. */
    private double dyingFrom;

    public GallowsEntity(EntityType<? extends GallowsEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
        this.setNoGravity(true);
        this.xpReward = 200;
        this.parts = new Part[2 + LEGS + REACH_BOXES + GallowsShape.TENTACLES.length];
        this.parts[0] = this.body = new Part(this, 10, 10);
        this.parts[1] = this.tentacle = new Part(this, 1.4F, 2.6F);
        for (int i = 0; i < LEGS; i++) this.parts[2 + i] = new Part(this, 2.6F, 9);
        for (int i = 2 + LEGS; i < this.parts.length; i++) this.parts[i] = new Part(this, TENTACLE_BOX, TENTACLE_BOX);
        // Parts need the ids right after ours, on both sides.
        this.setId(ENTITY_COUNTER.getAndAdd(this.parts.length + 1) + 1);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 300).add(Attributes.ATTACK_DAMAGE, 10).add(Attributes.ARMOR, 6)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        for (EntityDataAccessor<Vector3f> accessor : FEET) builder.define(accessor, new Vector3f(0, UNSET, 0));
        builder.define(GRAB_POINT, new Vector3f());
    }

    @Override
    protected void registerGoals() {}

    @Override
    public void setId(int id) {
        super.setId(id);
        if (this.parts == null) return;
        for (int i = 0; i < this.parts.length; i++) this.parts[i].setId(id + i + 1);
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return this.parts;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        // The model, the feet and the mouth all have to agree about where the front is.
        this.yBodyRot = this.yHeadRot = this.getYRot();
        this.yBodyRotO = this.yHeadRotO = this.yRotO;
        this.tickFeet();
        this.tickTip();
        // The game skips this for a player who holds the sneak key.
        this.getPassengers().forEach(this::positionRider);
        this.placeParts();
        this.tremor *= 0.86F;
        if (this.level().isClientSide() && this.getAction() == Action.DIE) this.dyingEffects();
        if (this.level().isClientSide() && this.getAction() == Action.RISE) this.risingEffects();
    }

    private void placeParts() {
        Vec3 mouth = this.ahead(0, MOUTH_HEIGHT);
        this.body.place(mouth.subtract(0, 5, 0));
        // Around the whole victim, so that they can hit it too, wherever they look.
        if (this.tip != null) this.tentacle.place(this.tip.subtract(0, 1.2, 0));
        for (int i = 0; i < LEGS; i++) if (this.foot[i] != null) this.parts[2 + i].place(this.foot[i]);
        Vec3 half = new Vec3(0, TENTACLE_BOX / 2, 0);
        for (int i = 0; i < REACH_BOXES; i++) this.parts[2 + LEGS + i].place(this.reachPoint((i + 0.5) / REACH_BOXES).subtract(half));
        double sin = Math.sin(this.getYRot() * Mth.DEG_TO_RAD);
        double cos = Math.cos(this.getYRot() * Mth.DEG_TO_RAD);
        for (int i = 0; i < GallowsShape.TENTACLES.length; i++) {
            double[] point = GallowsShape.TENTACLES[i];
            this.parts[2 + LEGS + REACH_BOXES + i].place(this.position().add(point[0] * cos - point[2] * sin, point[1], point[0] * sin + point[2] * cos).subtract(half));
        }
    }

    /** The same curve as in the model, from under the mouth to the tip. */
    private Vec3 reachPoint(double t) {
        Vec3 from = this.ahead(REACH_START_AHEAD, REACH_START_HEIGHT);
        Vec3 to = this.tip == null ? from : this.tip;
        double sag = Math.min(7.5, to.distanceTo(from) * 0.35);
        Vec3 middle = from.lerp(to, 0.5).add(0, 1 - this.coil * 4, 0).add(this.forward().scale(sag + this.coil * 4));
        return from.lerp(middle, t).lerp(middle.lerp(to, t), t);
    }

    private Vec3 forward() {
        return Vec3.directionFromRotation(0, this.getYRot());
    }

    private Vec3 ahead(double distance, double up) {
        return this.position().add(this.forward().scale(distance)).add(0, up, 0);
    }

    @Override
    public Vec3 facePosition() {
        return this.ahead(5, MOUTH_HEIGHT);
    }

    @Override
    public Vec3 scareFocus() {
        return this.facePosition();
    }

    /** Moves only through walk(). */
    @Override
    public void travel(Vec3 input) {}

    private void turnTo(Vec3 point, float step) {
        Vec3 delta = point.subtract(this.position());
        if (delta.horizontalDistanceSqr() < 1) return;
        float yaw = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90;
        this.setYRot(Mth.approachDegrees(this.getYRot(), yaw, step));
    }

    private void walk(Vec3 direction, double speed) {
        Vec3 flat = new Vec3(direction.x, 0, direction.z);
        Vec3 wanted = flat.lengthSqr() < 0.01 ? Vec3.ZERO : flat.normalize().scale(speed);
        this.motion = this.keepOut(this.motion.lerp(wanted, 0.12), wanted);
        Vec3 next = this.position().add(this.motion);
        if (!this.level().hasChunkAt(BlockPos.containing(next))) {
            this.motion = Vec3.ZERO;
            next = this.position();
        }
        this.setPos(next.x, this.getY(), next.z);
    }

    // ------------------------------------------------------------------ wards

    private void lookForWards() {
        if (this.tickCount % WARD_LOOK_TICKS != 1 || !(this.level() instanceof ServerLevel level)) return;
        this.cracked.removeIf(pos -> level.isLoaded(pos) && !(level.getBlockState(pos).getBlock() instanceof GlassWardBlock));
        Set<BlockPos> found = new HashSet<>(GlassWardBlock.near(level, this.blockPosition(), GlassWardBlock.KEEPS_AWAY * 2));
        found.addAll(this.cracked);
        this.wards = List.copyOf(found);
    }

    /** The ward that covers this place, if there is one. */
    @Nullable
    private BlockPos wardOver(Vec3 pos) {
        for (BlockPos ward : this.wards) if (GlassWardBlock.flatDistance(ward, pos) < GlassWardBlock.PROTECTS) return ward;
        return null;
    }

    /** It glides along the border instead of crossing it. If it is inside already, it has to get out. */
    private Vec3 keepOut(Vec3 motion, Vec3 wanted) {
        for (BlockPos ward : this.wards) {
            Vec3 out = this.position().subtract(Vec3.atCenterOf(ward)).multiply(1, 0, 1);
            double distance = out.length();
            if (distance > GlassWardBlock.KEEPS_AWAY) {
                if (GlassWardBlock.flatDistance(ward, this.position().add(motion)) > GlassWardBlock.KEEPS_AWAY) continue;
            }
            out = distance < 0.1 ? this.forward() : out.scale(1 / distance);
            if (this.level() instanceof ServerLevel level && this.isHunting() && this.cracked.add(ward)) {
                GlassWardBlock.crack(level, ward);
                this.playSound(ModRegistry.GALLOWS_CALL.get(), 8, 1.15F);
            }
            motion = motion.subtract(out.scale(Math.min(0, motion.dot(out))));
            double speed = wanted.length();
            if (motion.length() < speed * 0.6) {
                Vec3 along = new Vec3(-out.z, 0, out.x);
                double way = motion.dot(along);
                motion = motion.add(along.scale((Math.abs(way) > 0.03 ? Math.signum(way) : this.side) * speed * 0.12));
            }
            if (distance < GlassWardBlock.KEEPS_AWAY - 0.5) motion = motion.add(out.scale(0.06));
        }
        return motion;
    }

    @Override
    protected boolean isSafe(ServerPlayer player) {
        return this.wardOver(player.position()) != null;
    }

    /** Around the border, always looking at whoever is inside. */
    private void circle(ServerPlayer target, BlockPos ward) {
        this.turnTo(target.position(), 2.5F);
        Vec3 out = this.position().subtract(Vec3.atCenterOf(ward)).multiply(1, 0, 1);
        if (out.length() > GlassWardBlock.KEEPS_AWAY + 3) {
            this.walk(out.scale(-1), WALK_SPEED);
            return;
        }
        // A little inwards, so that it stays at the border.
        this.walk(new Vec3(-out.z, 0, out.x).scale(this.side).subtract(out.scale(0.2)), WALK_SPEED);
        this.madeProgress();
        if (++this.warded > WARD_GIVE_UP_TICKS) {
            this.playSound(ModRegistry.GALLOWS_CALL.get(), 8, 0.7F);
            this.vanish();
        } else if (this.warded % WARD_CHANGE_TICKS == 0) {
            this.takeOther(target, false);
        }
    }

    /** Runs every tick on the server: height above the land and which foot comes next. */
    private void carry() {
        double sum = 0;
        for (int i = 0; i < LEGS; i++) {
            if (this.footGoal[i] == null) this.setFoot(i, this.home(i, 0));
            sum += this.entityData.get(FEET[i]).y();
        }
        this.setPos(this.getX(), Mth.lerp(0.08, this.getY(), sum / LEGS), this.getZ());
        if (this.isHolding() || this.getAction() == Action.GRAB || ++this.stepClock % STEP_GAP != 0) return;
        int leg = LEG_ORDER[this.stepClock / STEP_GAP % LEGS];
        if (this.footGoal[leg] == null || this.footTicks[leg] < SWING_TICKS) return;
        Vec3 next = this.home(leg, SWING_TICKS * 1.5);
        if (next.subtract(this.footGoal[leg]).horizontalDistance() > 1.5) this.setFoot(leg, next);
    }

    private void setFoot(int leg, Vec3 pos) {
        this.entityData.set(FEET[leg], pos.toVector3f());
    }

    /** Where this foot should stand, as many ticks ahead. */
    private Vec3 home(int leg, double ticksAhead) {
        Vec3 spot = this.position().add(this.motion.scale(ticksAhead)).add(Vec3.directionFromRotation(0, this.getYRot() + LEG_ANGLES[leg]).scale(FOOT_RADIUS));
        return new Vec3(spot.x, this.groundAt(spot.x, spot.z), spot.z);
    }

    /** The land itself, below trees and houses. The lowest of a few columns, so that it does not stand on a wall. */
    private double groundAt(double x, double z) {
        double lowest = Double.MAX_VALUE;
        for (int i = 0; i < 5; i++) {
            BlockPos column = BlockPos.containing(x + (i == 1 ? 2 : i == 2 ? -2 : 0), 0, z + (i == 3 ? 2 : i == 4 ? -2 : 0));
            if (!this.level().hasChunkAt(column)) continue;
            BlockPos.MutableBlockPos pos = this.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).mutable().move(0, -1, 0);
            int top = pos.getY();
            while (pos.getY() > this.level().getMinBuildHeight() && top - pos.getY() < 40 && !this.isLand(pos)) pos.move(0, -1, 0);
            lowest = Math.min(lowest, pos.getY() + 1);
        }
        return lowest == Double.MAX_VALUE ? this.getY() : lowest;
    }

    /** Four natural blocks on top of each other. A stone roof is thinner. */
    private boolean isLand(BlockPos pos) {
        for (int i = 0; i < 4; i++) if (!isNatural(this.level().getBlockState(pos.below(i)))) return false;
        return true;
    }

    private static boolean isNatural(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) || state.is(BlockTags.SAND)
                || state.is(BlockTags.TERRACOTTA) || state.is(BlockTags.ICE) || state.is(Tags.Blocks.GRAVELS) || state.is(Tags.Blocks.SANDSTONE_BLOCKS)
                || state.is(Tags.Blocks.ORES) || state.is(Tags.Blocks.END_STONES) || state.is(Blocks.BEDROCK);
    }

    private void tickFeet() {
        for (int i = 0; i < LEGS; i++) {
            Vector3f synced = this.entityData.get(FEET[i]);
            if (synced.y() <= UNSET) continue;
            Vec3 goal = new Vec3(synced);
            if (this.footGoal[i] == null) {
                this.footGoal[i] = this.footFrom[i] = this.foot[i] = this.footOld[i] = goal;
                this.footTicks[i] = SWING_TICKS;
                continue;
            }
            this.footOld[i] = this.foot[i];
            if (!goal.equals(this.footGoal[i])) {
                this.footFrom[i] = this.foot[i];
                this.footGoal[i] = goal;
                this.footTicks[i] = 0;
            }
            if (this.footTicks[i] >= SWING_TICKS) continue;
            this.footTicks[i]++;
            double t = (double) this.footTicks[i] / SWING_TICKS;
            this.foot[i] = this.footFrom[i].lerp(goal, t * t * (3 - 2 * t)).add(0, Math.sin(t * Math.PI) * SWING_HEIGHT, 0);
            if (this.footTicks[i] == SWING_TICKS) {
                this.foot[i] = goal;
                this.land(i);
            }
        }
    }

    private void land(int leg) {
        Vec3 pos = this.foot[leg];
        if (this.level().isClientSide()) {
            this.tremor = 1;
            BlockState ground = this.level().getBlockState(BlockPos.containing(pos).below());
            if (ground.isAir()) return;
            for (int i = 0; i < 40; i++) {
                double angle = this.random.nextDouble() * Math.PI * 2;
                this.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), true, pos.x + Math.cos(angle) * 2, pos.y + 0.3, pos.z + Math.sin(angle) * 2,
                        Math.cos(angle) * 0.4, 0.3 + this.random.nextDouble() * 0.3, Math.sin(angle) * 0.4);
            }
            return;
        }
        this.level().playSound(null, pos.x, pos.y, pos.z, ModRegistry.GALLOWS_STEP.get(), SoundSource.HOSTILE, 6, 0.9F + this.random.nextFloat() * 0.2F);
        if (this.mayCrush()) this.crush(leg, pos);
        if (!this.isHunting()) return;
        for (LivingEntity entity : this.level().getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(2.6, 3, 2.6))) {
            if (entity instanceof HauntEntity || entity == this.getFirstPassenger()) continue;
            entity.hurt(this.damageSources().mobAttack(this), (float) (STOMP_DAMAGE * HauntConfig.DAMAGE.get()));
            Vec3 out = entity.position().subtract(pos);
            entity.knockback(1.2, -out.x, -out.z);
        }
    }

    // ------------------------------------------------------------------ destruction

    private boolean mayCrush() {
        return HauntConfig.DIG_BLOCKS.get() && EventHooks.canEntityGrief(this.level(), this);
    }

    /** Everything under the foot, and whatever the shin goes through: trees, walls, roofs. */
    private void crush(int leg, Vec3 pos) {
        Set<BlockPos> hit = new HashSet<>();
        for (int y = 0; y < 5; y++) collect(hit, pos.add(0, y + 0.5, 0), 3, 0.4);
        Vec3 knee = this.knee(leg);
        Set<BlockPos> shin = new HashSet<>();
        for (int i = 2; i < SHIN; i++) collect(shin, pos.lerp(knee, i / SHIN), 2.2, 2.2);
        // The slope next to it stays, only things that stand on it break.
        shin.removeIf(block -> isNatural(this.level().getBlockState(block)));
        hit.addAll(shin);
        this.smash(hit, DEBRIS_PER_STEP);
    }

    /** The same bend as in the model. */
    private Vec3 knee(int leg) {
        Vec3 side = Vec3.directionFromRotation(0, this.getYRot() + LEG_ANGLES[leg]);
        Vec3 hip = this.position().add(side.scale(HIP_RADIUS)).add(0, HIP_HEIGHT, 0);
        Vec3 delta = this.foot[leg].add(0, FOOT, 0).subtract(hip);
        double length = Math.min(delta.length(), THIGH + SHIN - 0.1);
        double polar = Math.atan2(delta.horizontalDistance(), -delta.y) + Math.acos(Mth.clamp((THIGH * THIGH + length * length - SHIN * SHIN) / (2 * THIGH * length), -1, 1));
        Vec3 flat = new Vec3(delta.x, 0, delta.z).normalize();
        return hip.add(flat.scale(Math.sin(polar) * THIGH)).add(0, -Math.cos(polar) * THIGH, 0);
    }

    private static void collect(Set<BlockPos> out, Vec3 center, double radius, double height) {
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(center.subtract(radius, height, radius)), BlockPos.containing(center.add(radius, height, radius)))) {
            Vec3 delta = Vec3.atCenterOf(pos).subtract(center);
            if (delta.horizontalDistanceSqr() <= radius * radius) out.add(pos.immutable());
        }
    }

    /** Hundreds of blocks at once: only a few of them make noise, fly away or drop. Chests always spill what is inside. */
    private void smash(Set<BlockPos> blocks, int debris) {
        if (!(this.level() instanceof ServerLevel level)) return;
        blocks.removeIf(pos -> this.wardOver(Vec3.atCenterOf(pos)) != null);
        List<Spoil> spoils = new ArrayList<>();
        int loud = 0;
        for (BlockPos pos : blocks) {
            if (!this.level().hasChunkAt(pos)) continue;
            BlockState state = this.level().getBlockState(pos);
            if (state.isAir() || state.getBlock() instanceof LiquidBlock || state.getDestroySpeed(this.level(), pos) < 0) continue;
            if (!EventHooks.onEntityDestroyBlock(this, pos, state)) continue;
            if (debris > 0 && this.random.nextInt(6) == 0 && !state.hasBlockEntity() && state.isCollisionShapeFullBlock(this.level(), pos)) {
                debris--;
                FallingBlockEntity chunk = FallingBlockEntity.fall(this.level(), pos, state);
                chunk.disableDrop();
                chunk.setDeltaMovement(this.random.nextGaussian() * 0.35, 0.4 + this.random.nextDouble() * 0.5, this.random.nextGaussian() * 0.35);
                continue;
            }
            if (this.random.nextInt(4) == 0 && !isWorthless(state)) {
                for (ItemStack drop : Block.getDrops(state, level, pos, level.getBlockEntity(pos), this, ItemStack.EMPTY)) keep(spoils, pos, drop);
            }
            if (loud++ < 8) this.level().destroyBlock(pos, false, this);
            else this.level().setBlock(pos, state.getFluidState().createLegacyBlock(), 3);
        }
        for (Spoil spoil : spoils) Block.popResource(level, spoil.pos, spoil.stack);
    }

    /** Earth, leaves and grass. Nobody misses them, and a forest is full of them. */
    private static boolean isWorthless(BlockState state) {
        return isNatural(state) || state.is(BlockTags.LEAVES) || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.FLOWERS) || state.canBeReplaced();
    }

    /** What is left of the blocks, and where the first of them was. */
    private record Spoil(BlockPos pos, ItemStack stack) {}

    /** Whole stacks. Hundreds of single items on the ground cost the server more than the monster itself. */
    private static void keep(List<Spoil> spoils, BlockPos pos, ItemStack drop) {
        for (Spoil spoil : spoils) {
            if (drop.isEmpty()) return;
            if (!ItemStack.isSameItemSameComponents(spoil.stack, drop)) continue;
            int moved = Math.min(drop.getCount(), spoil.stack.getMaxStackSize() - spoil.stack.getCount());
            spoil.stack.grow(moved);
            drop.shrink(moved);
        }
        if (!drop.isEmpty()) spoils.add(new Spoil(pos, drop));
    }

    // ------------------------------------------------------------------ tentacle

    /** Same on both sides, because it also carries the player. */
    private void tickTip() {
        Vec3 rest = this.ahead(7 + Math.sin(this.tickCount * 0.05), 19 + Math.sin(this.tickCount * 0.07) * 2);
        if (this.tip == null) this.tip = rest;
        this.tipOld = this.tip;
        Action action = this.getAction();
        if (action != this.tipAction) {
            this.tipAction = action;
            this.tipTicks = 0;
            this.tipStart = this.tip;
        }
        this.tipTicks++;
        this.coilOld = this.coil;
        this.jawOld = this.jaw;
        Vec3 mouth = this.ahead(12, MOUTH_HEIGHT);
        float open = 0.12F;
        switch (action) {
            case GRAB -> {
                double t = Mth.clamp((double) this.tipTicks / GRAB_TICKS, 0, 1);
                // Rears up first, then shoots down.
                this.tip = this.tipStart.lerp(new Vec3(this.entityData.get(GRAB_POINT)), t * t * t).add(0, Math.sin(t * Math.PI) * 6 * (1 - t), 0);
                open = 0.35F;
            }
            case LIFT -> {
                double t = Mth.clamp((this.tipTicks - 6.0) / (LIFT_TICKS - 8), 0, 1);
                t = t * t * (3 - 2 * t);
                Vec3 swing = this.ahead(20, 14).lerp(this.tipStart, 0.4);
                this.tip = this.tipStart.lerp(swing, t).lerp(swing.lerp(mouth, t), t);
                open = 0.55F;
            }
            case EAT -> {
                double t = Mth.clamp((double) (this.tipTicks - SWALLOW_TICK) / (BITE_TICK - SWALLOW_TICK), 0, 1);
                double shake = this.tipTicks < SWALLOW_TICK ? Math.sin(this.tipTicks * 1.9) * 0.25 : 0;
                this.tip = mouth.add(0, shake, 0).lerp(this.ahead(4, MOUTH_HEIGHT), t * t);
                // Shuts on the bite, then chews.
                open = this.tipTicks < BITE_TICK - 2 ? 1 : this.tipTicks % 6 < 3 ? 0.3F : 0;
            }
            default -> {
                if (action == Action.DIE) {
                    // Stiff while it screams, then the end drops to the ground.
                    open = this.tipTicks < COLLAPSE_TICK ? 1 : 0.3F;
                    if (this.tipTicks > BUCKLE_TICK && this.foot[0] != null) {
                        Vec3 ground = this.ahead(15, 0);
                        rest = new Vec3(ground.x, this.foot[0].y + 0.6, ground.z);
                    }
                }
                Vec3 delta = rest.subtract(this.tip);
                this.tip = delta.length() < 1.6 ? rest : this.tip.add(delta.normalize().scale(1.6));
            }
        }
        boolean fast = action == Action.EAT;
        this.jaw = Mth.approach(this.jaw, open, fast ? 0.2F : 0.05F);
        this.coil = Mth.approach(this.coil, action == Action.LIFT || action == Action.EAT ? 1 : 0, 0.25F);
    }

    private boolean isHolding() {
        return this.getAction() == Action.LIFT || this.getAction() == Action.EAT;
    }

    private double grabDistance(Player player) {
        return player.position().subtract(this.position()).horizontalDistance();
    }

    /** How much earth is above the player. Houses do not count, it goes straight through them if it may. */
    private boolean isCovered(ServerPlayer target) {
        boolean crush = this.mayCrush();
        int cover = 0;
        BlockPos.MutableBlockPos pos = BlockPos.containing(target.getEyePosition()).above().mutable();
        int top = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        for (; pos.getY() < top; pos.move(0, 1, 0)) {
            BlockState state = this.level().getBlockState(pos);
            if (state.getDestroySpeed(this.level(), pos) < 0) return true;
            if (crush ? isNatural(state) : !state.getCollisionShape(this.level(), pos).isEmpty()) cover++;
        }
        return cover > (crush ? MAX_COVER : 0);
    }

    private void tearOpen(Vec3 from) {
        if (!this.mayCrush()) return;
        Set<BlockPos> hit = new HashSet<>();
        Vec3 to = this.ahead(9, 24);
        double length = to.subtract(from).length();
        for (int i = 0; i < length; i++) {
            Vec3 point = from.lerp(to, i / length);
            collect(hit, point.add(0, 1, 0), 1.8, 1.2);
        }
        this.smash(hit, DEBRIS_PER_STEP);
    }

    // ------------------------------------------------------------------ hunting

    @Override
    protected double followRange() {
        return SIGHT;
    }

    @Override
    protected double searchRange() {
        return SEARCH_RANGE;
    }

    @Override
    protected void onTargetChanged() {
        super.onTargetChanged();
        this.buried = 0;
        this.roamTicks = 0;
    }

    @Override
    protected void tickHunt() {
        this.lookForWards();
        if (this.getAction() == Action.RISE) {
            // Its height does not follow its feet yet.
            this.tickRise();
            return;
        }
        this.carry();
        if (this.cooldown > 0) this.cooldown--;
        switch (this.getAction()) {
            case GRAB -> this.tickGrab();
            case LIFT -> this.tickLift();
            case EAT -> this.tickEat();
            default -> this.tickStalk();
        }
    }

    /** It has its own way, see rise(). */
    @Override
    protected Arrival chooseArrival(int ceiling) {
        return Arrival.NONE;
    }

    /** Comes out of the ground instead of appearing. Nobody has to look away for it. */
    public static boolean rise(ServerPlayer victim, Vec3 ground) {
        GallowsEntity giant = ModRegistry.GALLOWS.get().create(victim.serverLevel());
        if (giant == null) return false;
        giant.moveTo(ground.x, ground.y - RISE_DEPTH, ground.z, victim.getRandom().nextFloat() * 360, 0);
        giant.setVictim(victim);
        giant.riseGround = ground.y;
        giant.planRise();
        giant.setAction(Action.RISE);
        return victim.serverLevel().addFreshEntity(giant);
    }

    /** Never the same twice: how long the ground trembles, how fast the legs follow, and where it stops to listen. */
    private void planRise() {
        int time = 15 + this.random.nextInt(75);
        int listens = this.random.nextInt(LEGS + 2);
        for (int i = 0; i < LEGS; i++) {
            this.breakOut[LEG_ORDER[i]] = time;
            if (i == RISE_LEGS - 1) this.heaveFrom = time + 14 + this.random.nextInt(20);
            time += 7 + this.random.nextInt(17) + (i == listens ? 30 + this.random.nextInt(50) : 0);
        }
        this.heaveTicks = 70 + this.random.nextInt(60);
    }

    private void tickRise() {
        this.rising++;
        ServerPlayer target = this.findTarget();
        if (target != null && this.rising > this.heaveFrom) this.turnTo(target.position(), 1.2F);
        for (int i = 0; i < LEGS; i++) {
            if (this.rising == 1) {
                Vec3 side = Vec3.directionFromRotation(0, this.getYRot() + LEG_ANGLES[i]).scale(BURIED_RADIUS);
                this.setFoot(i, new Vec3(this.getX() + side.x, this.riseGround - BURIED_FEET, this.getZ() + side.z));
            } else if (this.rising == this.breakOut[i]) {
                this.setFoot(i, this.home(i, 0));
                this.level().playSound(null, this.getX(), this.riseGround, this.getZ(), ModRegistry.BONE_CRACK.get(), SoundSource.HOSTILE, 5, 0.5F);
            }
        }
        if (this.rising < this.heaveFrom) {
            // Something moves down there.
            if (this.rising % 23 == 5) this.level().playSound(null, this.getX(), this.riseGround, this.getZ(), ModRegistry.GALLOWS_STEP.get(), SoundSource.HOSTILE, 3.5F, 0.45F);
            return;
        }
        int time = this.rising - this.heaveFrom;
        double t = Mth.clamp((double) time / this.heaveTicks, 0, 1);
        double up = t < 0.5 ? FIRST_HEAVE * soft(t / 0.5) : FIRST_HEAVE + (1 - FIRST_HEAVE) * soft((t - 0.5) / 0.5);
        this.setPos(this.getX(), this.riseGround - RISE_DEPTH * (1 - up), this.getZ());
        if (time == 0 || time == this.heaveTicks / 2) this.level().playSound(null, this.getX(), this.riseGround, this.getZ(), ModRegistry.GALLOWS_REACH.get(), SoundSource.HOSTILE, 8, 0.5F);
        if (!this.uprooted && this.getY() + MOUTH_HEIGHT + 6 > this.riseGround) {
            this.uprooted = true;
            this.uproot();
        }
        if (t < 1 || this.footTicks[LEG_ORDER[LEGS - 1]] < SWING_TICKS || this.rising <= this.breakOut[LEG_ORDER[LEGS - 1]] + 1) return;
        this.level().playSound(null, this.getX(), this.getY() + MOUTH_HEIGHT, this.getZ(), ModRegistry.GALLOWS_CALL.get(), SoundSource.HOSTILE, 9, 0.8F);
        this.setAction(Action.HUNT);
    }

    private static double soft(double t) {
        return t * t * (3 - 2 * t);
    }

    /** The trees that stood on top of it. The ground closes behind it. */
    private void uproot() {
        if (!this.mayCrush()) return;
        Set<BlockPos> hit = new HashSet<>();
        for (int y = 0; y < 16; y++) collect(hit, new Vec3(this.getX(), this.riseGround + y + 0.5, this.getZ()), 6, 0.4);
        hit.removeIf(pos -> isNatural(this.level().getBlockState(pos)));
        this.smash(hit, DEBRIS_PER_STEP * 2);
    }

    /** Client: earth flies as long as the body is on its way through it. */
    private void risingEffects() {
        double ground = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, this.getBlockX(), this.getBlockZ());
        boolean through = this.getY() + MOUTH_HEIGHT + 6 > ground && this.getY() + 20 < ground;
        if (!through && this.actionTicks % 4 != 0) return;
        if (through) this.tremor = Math.max(this.tremor, 0.55F);
        BlockState state = this.level().getBlockState(BlockPos.containing(this.getX(), ground - 0.5, this.getZ()));
        for (int i = 0; i < (through ? 45 : 5); i++) {
            double angle = this.random.nextDouble() * Math.PI * 2;
            double radius = Math.sqrt(this.random.nextDouble()) * 6.5;
            double x = this.getX() + Math.cos(angle) * radius;
            double z = this.getZ() + Math.sin(angle) * radius;
            if (!state.isAir()) this.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), true, x, ground + 0.2, z, Math.cos(angle) * 0.3, 0.3 + this.random.nextDouble() * 0.6, Math.sin(angle) * 0.3);
            if (through && i % 9 == 0) this.level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x, ground + 0.5, z, Math.cos(angle) * 0.12, 0.05, Math.sin(angle) * 0.12);
        }
    }

    private void tickStalk() {
        ServerPlayer target = this.findTarget();
        if (target == null) {
            this.walk(Vec3.ZERO, 0);
            // A spawn egg in creative mode: it just stands there.
            if (this.victimId != null && ++this.lost > 60) this.vanish();
            return;
        }
        this.lost = 0;
        if (++this.hunted > MAX_TICKS || this.buried > GIVE_UP_TICKS) {
            this.vanish();
            return;
        }
        if (this.roamTicks > 0) {
            this.roamTicks--;
            this.turnTo(this.roam, 2.5F);
            this.walk(this.roam.subtract(this.position()), WALK_SPEED);
            return;
        }
        if (this.hunted % 160 == 40) this.playSound(ModRegistry.GALLOWS_CALL.get(), 7, 0.9F + this.random.nextFloat() * 0.15F);
        BlockPos ward = this.wardOver(target.position());
        if (ward != null) {
            this.circle(target, ward);
            return;
        }
        double distance = this.grabDistance(target);
        this.turnTo(target.position(), 2.5F);
        this.walk(distance > STOP_RANGE ? target.position().subtract(this.position()) : Vec3.ZERO, WALK_SPEED);
        if (distance > GRAB_RANGE || this.cooldown > 0) return;
        if (this.isCovered(target) || target.isPassenger() && target.getVehicle() instanceof GallowsEntity) {
            this.buried++;
            return;
        }
        this.buried = 0;
        // Missing is not being stuck.
        this.madeProgress();
        this.entityData.set(GRAB_POINT, target.position().add(0, 0.8, 0).toVector3f());
        this.setAction(Action.GRAB);
        this.level().playSound(null, target.getX(), target.getY() + 8, target.getZ(), ModRegistry.GALLOWS_REACH.get(), SoundSource.HOSTILE, 2, 1);
    }

    /** Somebody else, or it walks around the hiding place and looks again from the other side. */
    @Override
    protected void changeTactic(ServerPlayer target, int attempt) {
        if (this.changeTarget(target)) return;
        Vec3 across = target.position().subtract(this.position()).multiply(1, 0, 1);
        if (across.lengthSqr() < 1) across = this.forward();
        this.roam = target.position().add(across.normalize().yRot((this.random.nextFloat() - 0.5F) * 2).scale(ROAM_DISTANCE));
        this.roamTicks = ROAM_TICKS;
    }

    private void tickGrab() {
        this.walk(Vec3.ZERO, 0);
        ServerPlayer target = this.findTarget();
        if (target == null) {
            this.setAction(Action.HUNT);
            return;
        }
        this.turnTo(target.position(), 4);
        if (this.actionTicks < GRAB_LOCK) this.entityData.set(GRAB_POINT, target.position().add(0, 0.8, 0).toVector3f());
        if (this.actionTicks < GRAB_TICKS) return;
        Vec3 point = new Vec3(this.entityData.get(GRAB_POINT));
        this.tearOpen(point);
        if (target.position().add(0, 0.8, 0).distanceTo(point) > GRAB_RADIUS || this.isSafe(target) || target.isSleeping() && !this.wake(target) || !target.startRiding(this, true)) {
            this.cooldown = MISS_COOLDOWN;
            this.setAction(Action.HUNT);
            return;
        }
        this.struggle = 0;
        this.grip.start();
        this.motion = Vec3.ZERO;
        this.setAction(Action.LIFT);
        this.level().playSound(null, point.x, point.y, point.z, ModRegistry.GALLOWS_GRAB.get(), SoundSource.HOSTILE, 2, 1);
    }

    private boolean wake(ServerPlayer target) {
        target.stopSleepInBed(true, true);
        return true;
    }

    @Nullable
    private ServerPlayer held() {
        return this.getFirstPassenger() instanceof ServerPlayer player && player.isAlive() ? player : null;
    }

    /** False if there is nobody left in the tentacle. */
    private boolean keepHolding(@Nullable ServerPlayer player) {
        if (player != null && canHunt(player)) return true;
        this.release();
        this.cooldown = MISS_COOLDOWN;
        this.setAction(Action.HUNT);
        return false;
    }

    /** Until the last moment before the bite. */
    private boolean slipsOut(ServerPlayer player) {
        if (!this.grip.slips(player, this.random, SLIP_PRESSES, "message.behindtheglass.caught")) return false;
        this.release();
        this.cooldown = MISS_COOLDOWN;
        this.setAction(Action.HUNT);
        return true;
    }

    @Override
    public boolean isLettingGo() {
        return this.releasing;
    }

    @Override
    public void letGo() {
        this.release();
    }

    private void tickLift() {
        ServerPlayer player = this.held();
        if (!this.keepHolding(player)) return;
        player.resetFallDistance();
        if (this.slipsOut(player)) return;
        if (this.mayCrush() && this.tip != null) {
            Set<BlockPos> hit = new HashSet<>();
            collect(hit, this.tip, 1.5, 1.5);
            this.smash(hit, 0);
        }
        if (this.actionTicks < LIFT_TICKS) return;
        this.setAction(Action.EAT);
        this.level().playSound(null, player.getX(), player.getY(), player.getZ(), this.scareSound(), SoundSource.HOSTILE, 3, 1);
        PacketDistributor.sendToPlayer(player, new ScarePayload(this.getId(), BITE_TICK));
    }

    private void tickEat() {
        if (this.actionTicks >= EAT_TICKS) {
            this.release();
            this.cooldown = 60;
            this.setAction(Action.HUNT);
            return;
        }
        // After the bite it only chews.
        if (this.actionTicks > BITE_TICK) return;
        ServerPlayer player = this.held();
        if (!this.keepHolding(player)) return;
        player.resetFallDistance();
        if (this.actionTicks < BITE_TICK) {
            this.slipsOut(player);
            return;
        }
        this.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModRegistry.GALLOWS_EAT.get(), SoundSource.HOSTILE, 3, 1);
        this.heal(40);
        player.hurt(this.damageSources().source(EATEN, this), (float) (EAT_DAMAGE * HauntConfig.DAMAGE.get()));
        // A totem or a very low damage setting: it spits them out.
        this.release();
    }

    /** Lets go. From this high every fall would be deadly, so this one never is. */
    private void release() {
        if (this.level().isClientSide() || !this.isVehicle()) return;
        this.releasing = true;
        for (Entity passenger : this.getPassengers()) {
            passenger.stopRiding();
            passenger.resetFallDistance();
            Grip.save(passenger);
        }
        this.releasing = false;
    }

    // ------------------------------------------------------------------ watching and leaving

    private boolean seenBy(Player player, double minDot) {
        return !player.isSpectator() && !player.isSleeping() && Sight.canSeePoint(player, this.facePosition(), minDot, SIGHT);
    }

    /** Any part of it. Under a tree the face is hidden, but the legs are not. */
    private boolean isInView(Player player) {
        if (this.seenBy(player, WIDE_SCREEN)) return true;
        if (player.isSpectator() || player.isSleeping()) return false;
        for (double height = 3; height <= HIP_HEIGHT; height += 7) {
            if (Sight.canSeePoint(player, this.position().add(0, height, 0), WIDE_SCREEN, SIGHT)) return true;
        }
        for (int i = 0; i < LEGS; i++) {
            Vec3 ankle = new Vec3(this.entityData.get(FEET[i])).add(0, FOOT, 0);
            if (Sight.canSeePoint(player, ankle, WIDE_SCREEN, SIGHT) || Sight.canSeePoint(player, ankle.add(0, SHIN * 0.5, 0), WIDE_SCREEN, SIGHT)) return true;
        }
        return false;
    }

    /** Stands far away between the hills, higher than every tree. */
    @Override
    protected void tickWatch() {
        this.carry();
        ServerPlayer victim = this.victim();
        if (victim == null) {
            this.vanish();
            return;
        }
        this.turnTo(victim.position(), 1);
        this.walk(Vec3.ZERO, 0);
        if (this.life == 60) this.playSound(ModRegistry.GALLOWS_CALL.get(), 8, 0.85F);
        if (this.seenBy(victim, Sight.STARING)) this.stared++;
        if (this.stared > STARE_PATIENCE || this.life > this.maxWatchTicks() || this.grabDistance(victim) < 45) this.vanish();
    }

    /** Too big to disappear. It walks away until nobody looks. */
    @Override
    public void vanish() {
        if (this.getAction() == Action.VANISH || this.getAction() == Action.DIE || this.isHolding()) return;
        this.setAction(Action.VANISH);
    }

    @Override
    protected void tickVanish() {
        this.carry();
        Player nearest = this.level().getNearestPlayer(this, SIGHT);
        if (nearest != null) {
            Vec3 away = this.position().subtract(nearest.position());
            this.turnTo(this.position().add(away), 2);
            // Not where it looks: while it is still turning, that would be towards the player.
            this.walk(away, LEAVE_SPEED);
        }
        boolean stuck = this.actionTicks > 40 && this.motion.lengthSqr() < 0.001;
        if (nearest == null || stuck || this.actionTicks > 600 || this.actionTicks % 10 == 0 && this.grabDistance(nearest) > 40
                && this.level().players().stream().noneMatch(this::isInView)) this.discard();
    }

    // ------------------------------------------------------------------ passengers

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        if (!this.hasPassenger(passenger) || this.tip == null) return;
        move.accept(passenger, this.tip.x, this.tip.y - passenger.getBbHeight() * 0.5, this.tip.z);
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

    @Override
    public void remove(RemovalReason reason) {
        this.release();
        super.remove(reason);
    }

    // ------------------------------------------------------------------ damage

    @Override
    public void die(DamageSource source) {
        this.release();
        super.die(source);
    }

    @Override
    protected void collapse() {
        this.startDying();
    }

    /** The light does not wait, also not when it is eating or already walking away. */
    @Override
    protected boolean mayLeave() {
        return this.getAction() != Action.DIE && this.getAction() != Action.RISE;
    }

    /** Morning. It cannot hide, and it does not survive the light. */
    @Override
    protected void leave() {
        this.release();
        this.startDying();
    }

    private void startDying() {
        if (this.getAction() == Action.DIE) return;
        this.motion = Vec3.ZERO;
        this.dyingTicks = 0;
        this.dyingFrom = this.getY();
        this.setAction(Action.DIE);
        this.level().playSound(null, this.getX(), this.getY() + 20, this.getZ(), ModRegistry.GALLOWS_DEATH.get(), SoundSource.HOSTILE, 10, 1);
    }

    /** When it was killed, there is no AI step any more, only this. Not the red fall of other mobs. */
    @Override
    protected void tickDeath() {
        if (!this.level().isClientSide()) this.tickDying();
    }

    @Override
    protected void tickDying() {
        this.dyingTicks++;
        this.setPos(this.getX(), this.dyingFrom - dyingDrop(this.dyingTicks), this.getZ());
        if (this.dyingTicks == BUCKLE_TICK) this.creak(0.8F);
        if (this.dyingTicks == COLLAPSE_TICK) this.creak(0.6F);
        if (this.dyingTicks == IMPACT_TICK) this.level().playSound(null, this.getX(), this.dyingFrom, this.getZ(), ModRegistry.GALLOWS_STEP.get(), SoundSource.HOSTILE, 10, 0.6F);
        if (this.dyingTicks >= DIE_TICKS) this.remove(this.isDeadOrDying() ? RemovalReason.KILLED : RemovalReason.DISCARDED);
    }

    private void creak(float pitch) {
        this.level().playSound(null, this.getX(), this.dyingFrom + 10, this.getZ(), ModRegistry.BONE_CRACK.get(), SoundSource.HOSTILE, 8, pitch);
    }

    private static double dyingDrop(int ticks) {
        double buckle = Mth.clamp((ticks - BUCKLE_TICK) / 10.0, 0, 1);
        double fall = Mth.clamp((double) (ticks - COLLAPSE_TICK) / (IMPACT_TICK - COLLAPSE_TICK), 0, 1);
        return buckle * buckle * BUCKLE_DROP + fall * fall * (DIE_DROP - BUCKLE_DROP);
    }

    private void dyingEffects() {
        double ground = this.foot[0] == null ? this.getY() + DIE_DROP : this.foot[0].y;
        if (this.actionTicks == IMPACT_TICK) {
            this.tremor = 1;
            BlockState state = this.level().getBlockState(BlockPos.containing(this.getX(), ground - 0.5, this.getZ()));
            for (int i = 0; i < 160; i++) {
                double angle = this.random.nextDouble() * Math.PI * 2;
                double x = this.getX() + Math.cos(angle) * 6;
                double z = this.getZ() + Math.sin(angle) * 6;
                if (!state.isAir()) this.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), true, x, ground + 0.5, z, Math.cos(angle) * 0.7, 0.4 + this.random.nextDouble() * 0.5, Math.sin(angle) * 0.7);
                if (i % 3 == 0) this.level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x, ground + 0.5, z, Math.cos(angle) * 0.25, 0.03, Math.sin(angle) * 0.25);
            }
        }
        if (this.actionTicks < CRUMBLE_TICK) return;
        for (int i = 0; i < 14; i++) {
            double angle = this.random.nextDouble() * Math.PI * 2;
            double radius = this.random.nextDouble() * FOOT_RADIUS;
            // High above the legs, flat over the body.
            double height = this.random.nextDouble() * (6 + radius * 0.8);
            this.level().addParticle(i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.ASH, true, this.getX() + Math.cos(angle) * radius, ground + height, this.getZ() + Math.sin(angle) * radius, 0, 0.06, 0);
        }
    }

    @Override
    public float dying(float partialTick) {
        return this.getAction() == Action.DIE ? Math.max(0, this.actionTicks - 1 + partialTick) : 0;
    }

    @Override
    public float crumbled(float partialTick) {
        return Mth.clamp((this.dying(partialTick) - CRUMBLE_TICK) / (DIE_TICKS - CRUMBLE_TICK - 8), 0, 1);
    }

    /** They flicker first. */
    @Override
    public boolean hasGlowingEyes() {
        if (this.getAction() != Action.DIE) return true;
        return this.actionTicks < BUCKLE_TICK || this.actionTicks < EYES_OUT_TICK && this.actionTicks % 7 < 4;
    }

    @Nullable
    @Override
    protected SoundEvent getDeathSound() {
        return null;
    }

    private boolean hurtPart(Part part, DamageSource source, float amount) {
        if (this.level().isClientSide()) return false;
        boolean holding = this.isHolding();
        // Two friends hitting at the same time both count.
        if (holding) this.invulnerableTime = 0;
        float before = this.getHealth();
        boolean hurt = this.hurt(source, amount);
        if (!hurt || !holding || !this.isVehicle()) return hurt;
        this.struggle += before - this.getHealth();
        if (this.struggle >= STRUGGLE_DAMAGE) {
            this.release();
            this.cooldown = 80;
            this.setAction(Action.HUNT);
            this.playSound(ModRegistry.GALLOWS_CALL.get(), 6, 1.3F);
        }
        return true;
    }

    /** Only the parts can be hit. This box is somewhere on the ground below the body. */
    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAfloat() {
        return false;
    }

    @Override
    protected boolean underLowCeiling() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    // ------------------------------------------------------------------ for the model and the camera

    @Nullable
    public Vec3 foot(int leg, float partialTick) {
        return this.foot[leg] == null ? null : this.footOld[leg].lerp(this.foot[leg], partialTick);
    }

    public Vec3 tip(float partialTick) {
        return this.tip == null || this.tipOld == null ? this.ahead(7, 19) : this.tipOld.lerp(this.tip, partialTick);
    }

    public float coil(float partialTick) {
        return Mth.lerp(partialTick, this.coilOld, this.coil);
    }

    public float jaw(float partialTick) {
        return Mth.lerp(partialTick, this.jawOld, this.jaw);
    }

    public float tremor() {
        return this.tremor;
    }

    @Override
    protected float huntSpeed() {
        return 1;
    }

    @Override
    protected SoundEvent scareSound() {
        return ModRegistry.SCARE_GALLOWS.get();
    }

    @Override
    protected double scareDistance() {
        return STOP_RANGE;
    }

    private static class Part extends PartEntity<GallowsEntity> {
        private final EntityDimensions size;

        Part(GallowsEntity parent, float width, float height) {
            super(parent);
            this.size = EntityDimensions.fixed(width, height);
            this.refreshDimensions();
        }

        void place(Vec3 pos) {
            this.xo = this.xOld = this.getX();
            this.yo = this.yOld = this.getY();
            this.zo = this.zOld = this.getZ();
            this.setPos(pos);
        }

        @Override
        public EntityDimensions getDimensions(Pose pose) {
            return this.size == null ? super.getDimensions(pose) : this.size;
        }

        @Override
        public boolean isPickable() {
            return true;
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            return !this.isInvulnerableTo(source) && this.getParent().hurtPart(this, source, amount);
        }

        @Override
        public boolean is(Entity entity) {
            return this == entity || this.getParent() == entity;
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {}

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {}

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {}
    }
}
