package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.home.DoorSpot;
import dev.danya.behindtheglass.util.Sight;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

/** Comes to the door you use most and knocks. If you do not open, it usually leaves. Its ribs open like doors. */
public class KnockerEntity extends HauntEntity {
    private static final int[] KNOCKS = {30, 170, 300};

    @Nullable private DoorSpot door;
    private boolean breakIn;
    private int slams;
    private int slamCooldown;

    public KnockerEntity(EntityType<? extends KnockerEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 11).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    public void setDoor(DoorSpot door, boolean breakIn) {
        this.door = door;
        this.breakIn = breakIn;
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
        for (int i = 0; i < KNOCKS.length; i++) {
            if (this.life != KNOCKS[i]) continue;
            this.level().broadcastEntityEvent(this, (byte) 4);
            this.level().playSound(null, center.x, center.y, center.z, (i < 2 ? ModRegistry.KNOCK_SOFT : ModRegistry.KNOCK_HARD).get(), SoundSource.HOSTILE, 1.4F + i * 0.4F, 1.0F - i * 0.06F);
        }
        if (this.life > 400) {
            if (this.breakIn) this.startHunt();
            else this.vanish();
        }
    }

    @Override
    protected void tickHunt() {
        if (this.slamCooldown > 0) this.slamCooldown--;
        super.tickHunt();
        if (this.tickCount % 70 == 0) this.playSound(ModRegistry.GROWL.get(), 1.2F, 0.9F + this.random.nextFloat() * 0.2F);
    }

    /** Three slams, then there is no door. */
    @Override
    protected void handleDoor(BlockPos pos) {
        BlockState state = this.level().getBlockState(pos);
        if (!(state.getBlock() instanceof DoorBlock block) || block.isOpen(state) || !DoorBlock.isWoodenDoor(state)) return;
        if (!HauntConfig.BREAK_DOORS.get() || !EventHooks.canEntityGrief(this.level(), this)) {
            super.handleDoor(pos);
            return;
        }
        if (this.slamCooldown > 0) return;
        this.slamCooldown = 22;
        this.level().broadcastEntityEvent(this, (byte) 4);
        this.playSound(ModRegistry.KNOCK_HARD.get(), 2.0F, 0.8F);
        if (++this.slams >= 3) {
            this.slams = 0;
            this.level().destroyBlock(pos, true, this);
        }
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
}
