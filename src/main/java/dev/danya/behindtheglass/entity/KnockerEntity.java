package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.home.DoorSpot;
import dev.danya.behindtheglass.util.Sight;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

/** Comes to the door you use most and knocks. If you do not open, it usually leaves. Its ribs open like doors. */
public class KnockerEntity extends HauntEntity {
    private static final int[] KNOCKS = {30, 170, 300};
    private static final int LEAVE_AFTER = 400;
    /** When it is going to come in anyway, it does not wait as long. */
    private static final int[] BREAK_IN_KNOCKS = {20, 75, 130};
    private static final int BREAK_IN_AFTER = 165;
    /** From its feet to the door when the fist just touches it. Closer, and the head sticks through the wood. */
    private static final double ARM_REACH = 1.55;
    private static final int SLAMS = 3;
    private static final int SLAM_TICKS = 18;
    /** The fist lands in the middle of the swing, see KnockerModel. */
    private static final int IMPACT_TICK = 5;
    private static final int LINE_UP_TICKS = 40;
    /** It ducks while the pieces are still falling. */
    private static final int AFTER_BREAK_TICKS = 9;

    @Nullable private DoorSpot door;
    private boolean breakIn;
    @Nullable private BlockPos slamDoor;
    private boolean linedUp;
    private int lineUpTicks;
    private int slamTicks;
    private int slams;
    private int pause;

    public KnockerEntity(EntityType<? extends KnockerEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.MOVEMENT_SPEED, 0.35)
                .add(Attributes.ATTACK_DAMAGE, 11).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    public void setDoor(DoorSpot door, boolean breakIn) {
        this.door = door;
        this.breakIn = breakIn;
    }

    @Override
    protected int climbTicks() {
        return 55;
    }

    @Override
    protected float buriedDepth() {
        return 4.4F;
    }

    @Override
    protected void tickWatch() {
        if (this.door == null || this.getAction() != Action.KNOCK) {
            super.tickWatch();
            return;
        }
        this.stopMoving();
        ServerPlayer victim = this.victim();
        if (victim == null) {
            this.vanish();
            return;
        }
        Vec3 center = Vec3.atCenterOf(this.door.pos());
        this.face(center.add(0, 0.8, 0), 20);
        BlockState state = this.level().getBlockState(this.door.pos());
        boolean open = !(state.getBlock() instanceof DoorBlock block) || block.isOpen(state);
        if (open || (this.distanceTo(victim) < 4 && Sight.clear(this.level(), this.getEyePosition(), victim.getEyePosition()))) {
            // You opened.
            ServerPlayer target = this.findTarget();
            if (target != null && this.distanceTo(target) < 7) this.startScare(target);
            else if (target != null) this.startHunt();
            else this.vanish();
            return;
        }
        int[] knocks = this.breakIn ? BREAK_IN_KNOCKS : KNOCKS;
        for (int i = 0; i < knocks.length; i++) {
            if (this.life != knocks[i]) continue;
            this.level().broadcastEntityEvent(this, (byte) 4);
            this.level().playSound(null, center.x, center.y, center.z, (i < 2 ? ModRegistry.KNOCK_SOFT : ModRegistry.KNOCK_HARD).get(), SoundSource.HOSTILE, 1.4F + i * 0.4F, 1.0F - i * 0.06F);
        }
        if (this.life > (this.breakIn ? BREAK_IN_AFTER : LEAVE_AFTER)) {
            if (this.breakIn) this.startHunt();
            else this.vanish();
        }
    }

    @Override
    protected void tickHunt() {
        if (this.pause > 0) {
            this.pause--;
            this.stopMoving();
            return;
        }
        if (this.slamDoor == null) this.slamDoor = this.closedDoorAhead();
        if (this.slamDoor != null) {
            this.tickSlam();
            return;
        }
        super.tickHunt();
        if (this.tickCount % 70 == 0) this.playSound(ModRegistry.GROWL.get(), 1.2F, 0.9F + this.random.nextFloat() * 0.2F);
    }

    private boolean mayBreakDoors() {
        return HauntConfig.BREAK_DOORS.get() && EventHooks.canEntityGrief(this.level(), this);
    }

    private boolean isClosedWoodenDoor(BlockPos pos) {
        BlockState state = this.level().getBlockState(pos);
        return state.getBlock() instanceof DoorBlock block && !block.isOpen(state) && DoorBlock.isWoodenDoor(state);
    }

    @Override
    protected boolean walksThroughDoors() {
        return !this.mayBreakDoors();
    }

    @Override
    protected void handleDoor(BlockPos pos) {
        if (!this.mayBreakDoors()) super.handleDoor(pos);
        else if (this.slamDoor == null && this.isClosedWoodenDoor(pos)) this.slamDoor = pos.immutable();
    }

    /** Looks ahead on the path, because it has to stop before the door and not at it. */
    @Nullable
    private BlockPos closedDoorAhead() {
        Path path = this.getNavigation().getPath();
        if (path == null || path.isDone() || !this.mayBreakDoors()) return null;
        for (int i = path.getNextNodeIndex(); i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + 4); i++) {
            BlockPos pos = path.getNodePos(i);
            if (this.isClosedWoodenDoor(pos) && this.position().distanceTo(Vec3.atBottomCenterOf(pos)) < 3) return pos;
        }
        return null;
    }

    /** Where it stands so that the fist reaches the door but the head does not. */
    public static Vec3 standOff(Level level, BlockPos door, Direction side) {
        BlockState state = level.getBlockState(door);
        // The panel is at one edge of its block, and which edge depends on who built it.
        VoxelShape panel = state.getCollisionShape(level, door);
        double surface = 0.5;
        if (!panel.isEmpty()) {
            surface = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? panel.max(side.getAxis()) - 0.5 : 0.5 - panel.min(side.getAxis());
        }
        return Vec3.atBottomCenterOf(door).add(Vec3.atLowerCornerOf(side.getNormal()).scale(surface + ARM_REACH));
    }

    /** Lines up with the door, then beats on it until it breaks. */
    private void tickSlam() {
        ServerPlayer target = this.findTarget();
        if (target == null || !this.isClosedWoodenDoor(this.slamDoor)) {
            this.stopSlamming();
            return;
        }
        Vec3 center = Vec3.atBottomCenterOf(this.slamDoor);
        if (!this.linedUp) {
            Direction facing = this.level().getBlockState(this.slamDoor).getValue(DoorBlock.FACING);
            boolean front = this.position().subtract(center).dot(Vec3.atLowerCornerOf(facing.getNormal())) > 0;
            Vec3 spot = standOff(this.level(), this.slamDoor, front ? facing : facing.getOpposite());
            this.getNavigation().stop();
            this.setAction(Action.HUNT);
            // There may be a fence or a step in the way. Then the place it got to has to do.
            if (this.position().subtract(spot).horizontalDistance() < 0.25 || ++this.lineUpTicks > LINE_UP_TICKS) this.linedUp = true;
            else this.getMoveControl().setWantedPosition(spot.x, this.getY(), spot.z, this.huntSpeed());
            return;
        }
        this.stopMoving();
        this.face(center.add(0, this.getEyeHeight(), 0), 30);
        this.setAction(Action.SLAM);
        this.slamTicks++;
        if (this.slamTicks == 1) this.level().broadcastEntityEvent(this, (byte) 4);
        if (this.slamTicks == IMPACT_TICK) {
            this.level().playSound(null, center.x, center.y + 1, center.z, ModRegistry.DOOR_SLAM.get(), SoundSource.HOSTILE, 3.0F, 0.95F + this.random.nextFloat() * 0.1F);
            if (++this.slams >= SLAMS) {
                this.level().destroyBlock(this.slamDoor, true, this);
                this.playSound(ModRegistry.GROWL.get(), 2.0F, 0.8F);
                this.stopSlamming();
                this.pause = AFTER_BREAK_TICKS;
                return;
            }
            this.level().destroyBlockProgress(this.getId(), this.slamDoor, this.slams * 3);
        }
        if (this.slamTicks >= SLAM_TICKS) this.slamTicks = 0;
    }

    /** The door was in the way to somebody else. */
    @Override
    protected void onTargetChanged() {
        if (this.slamDoor != null) this.stopSlamming();
        super.onTargetChanged();
    }

    @Override
    protected void leave() {
        if (this.slamDoor != null) this.stopSlamming();
        super.leave();
    }

    private void stopSlamming() {
        if (this.slamDoor != null) this.level().destroyBlockProgress(this.getId(), this.slamDoor, -1);
        this.slamDoor = null;
        this.linedUp = false;
        this.lineUpTicks = 0;
        this.slamTicks = 0;
        this.slams = 0;
        this.setAction(Action.HUNT);
    }

    /** Cracks in the door would stay if it was removed in the middle of it. */
    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide() && this.slamDoor != null) this.level().destroyBlockProgress(this.getId(), this.slamDoor, -1);
        super.remove(reason);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(ModRegistry.FOOTSTEP.get(), this.stepVolume(2.0F), 0.75F + this.random.nextFloat() * 0.12F);
    }
    @Override
    protected void startScare(ServerPlayer target) {
        super.startScare(target);
        this.playSound(ModRegistry.RIBS_OPEN.get(), 1.5F, 1.0F);
    }

    @Override
    protected double scareDistance() {
        return 1.35;
    }

    @Override
    public Vec3 facePosition() {
        return this.faceAt(0.5, 1.7);
    }

    @Override
    protected float huntSpeed() {
        return 1.0F;
    }

    @Override
    protected SoundEvent scareSound() {
        return ModRegistry.SCARE_KNOCKER.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModRegistry.RIBS_OPEN.get();
    }
}
