package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.haunt.HauntDirector;
import dev.danya.behindtheglass.util.Sight;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The False Friend: looks like another player until somebody comes close. What comes out hunts like the Tenant. */
public class MimicEntity extends TenantEntity {
    private static final EntityDataAccessor<Boolean> DISGUISED = SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> FRIEND = SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    // The transformation, in ticks. The client uses the same numbers for the picture, and the sound was made for them.
    /** The head turns around in four jerks, and the body does not. */
    private static final int[] SNAPS = {2, 8, 13, 17};
    /** The arms and legs begin to grow. */
    public static final int GROW_AT = 28;
    /** The body faces the victim, so what is inside no longer sticks out behind it. */
    public static final int TURNED_AT = 41;
    /** The skin breaks. */
    public static final int SHED_AT = 44;
    public static final int TRANSFORM_TICKS = 62;

    private static final double REVEAL_DISTANCE = 6.5;
    /** Closer than this it stops working and only stands there. */
    private static final double LISTEN_DISTANCE = 12;
    private static final double SPEAK_DISTANCE = 34;
    private static final int MAX_WORDS = 3;
    private static final int WORDS_DELAY = 180;
    private static final int MAX_WAIT = 2400;
    private static final double LOST_DISTANCE = 80;
    private static final int GREETING_TICKS = 34;
    private static final int GREETING_DELAY = 14;
    private static final int RAGE = 120;

    @Nullable private FakePlayerWork work;
    private int greeting;
    private boolean sawBow;
    private int words;
    private int nextWords = 60;

    public MimicEntity(EntityType<? extends MimicEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DISGUISED, false);
        builder.define(FRIEND, Optional.empty());
    }

    /** Skin, name, armour and the thing in the hand, as they are right now. */
    public void disguise(ServerPlayer friend, @Nullable BlockPos trunk) {
        this.work = new FakePlayerWork(this, trunk);
        this.entityData.set(FRIEND, Optional.of(friend.getUUID()));
        this.entityData.set(DISGUISED, true);
        this.setCustomName(friend.getDisplayName().copy());
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!slot.isArmor() && slot != EquipmentSlot.MAINHAND || slot == EquipmentSlot.BODY) continue;
            this.setItemSlot(slot, friend.getItemBySlot(slot).copy());
            this.setDropChance(slot, 0);
        }
    }

    public boolean isDisguised() {
        return this.entityData.get(DISGUISED);
    }

    /** Nothing has given it away yet. */
    public boolean isPretending() {
        return this.isDisguised() && this.getAction() != Action.TRANSFORM;
    }

    /** Only for the client, and only for the radar of map mods. See MapGhosts. It is drawn all the same. */
    @Override
    public boolean isInvisible() {
        return this.level().isClientSide() && this.isPretending() || super.isInvisible();
    }

    @Nullable
    public UUID getFriend() {
        return this.entityData.get(FRIEND).orElse(null);
    }

    /** Ticks since the transformation began, 0 before it. */
    public float transformTime(float partialTick) {
        return this.getAction() == Action.TRANSFORM ? Math.max(0, this.getActionTicks() - 1 + partialTick) : 0;
    }

    // ------------------------------------------------------------------ pretending

    @Override
    protected void tickWatch() {
        if (!this.isDisguised()) {
            super.tickWatch();
            return;
        }
        ServerPlayer victim = this.victim();
        Player near = this.level().getNearestPlayer(this.getX(), this.getY(), this.getZ(), LOST_DISTANCE, player -> player instanceof Player other && canHunt(other));
        if (near instanceof ServerPlayer player && this.distanceTo(player) < REVEAL_DISTANCE && Sight.clear(this.level(), this.getEyePosition(), player.getEyePosition())) {
            this.reveal(player);
            return;
        }
        if ((victim == null || near == null || this.life > MAX_WAIT) && !Sight.observed(this, Sight.ON_SCREEN)) {
            this.discard();
            return;
        }
        if (near != null) this.greet(near);
        boolean busy = near != null && victim != null && this.greeting <= 0 && this.distanceTo(near) > LISTEN_DISTANCE && this.work != null;
        if (busy) this.work.tick(victim);
        else if (this.work != null) this.work.interrupt();
        if (near != null && victim != null) this.talk(near, victim);
        if (busy && this.work.isWalking()) {
            Vec3 way = this.getEyePosition().add(Vec3.directionFromRotation(4, this.getYRot()).scale(4));
            this.getLookControl().setLookAt(way.x, way.y, way.z, 10, 10);
            return;
        }
        this.stopMoving();
        if (busy) return;
        // It turns its back on whoever comes, and never looks at them.
        if (near != null) {
            Vec3 away = this.position().subtract(near.position());
            this.setYRot(Mth.approachDegrees(this.getYRot(), (float) (Mth.atan2(away.z, away.x) * Mth.RAD_TO_DEG) - 90, 6));
        }
        Vec3 ahead = Vec3.directionFromRotation(6, this.getYRot() + Mth.sin(this.life * 0.03F) * 9);
        Vec3 look = this.getEyePosition().add(ahead.scale(4));
        this.getLookControl().setLookAt(look.x, look.y, look.z, 4, 4);
    }

    private void talk(Player near, ServerPlayer victim) {
        if (this.distanceTo(near) < SPEAK_DISTANCE && this.words < MAX_WORDS && this.life >= this.nextWords) {
            this.nextWords = this.life + WORDS_DELAY;
            if (HauntDirector.speakAs(this.getFriend(), victim, this.getEyePosition())) this.words++;
        }
    }

    /** Two quick bows, the way players say hello. It answers, but it does not turn around. */
    private void greet(Player near) {
        if (near.isCrouching() && !this.sawBow && this.greeting <= 0 && this.distanceTo(near) < SPEAK_DISTANCE) this.greeting = GREETING_TICKS;
        this.sawBow = near.isCrouching();
        if (this.greeting > 0) this.greeting--;
        this.setPose(this.greeting > 0 && this.greeting < GREETING_TICKS - GREETING_DELAY && this.greeting / 5 % 2 == 1 ? Pose.CROUCHING : Pose.STANDING);
    }

    // ------------------------------------------------------------------ the transformation

    private void reveal(ServerPlayer player) {
        this.setVictim(player);
        this.getNavigation().stop();
        this.setPose(Pose.STANDING);
        if (this.work != null) this.work.end();
        this.setAction(Action.TRANSFORM);
        HauntDirector.haunt(player).calmDown();
        this.playSound(ModRegistry.TRANSFORM.get(), 1.8F, 1.0F);
    }

    @Override
    protected void tickHunt() {
        if (this.getAction() != Action.TRANSFORM) {
            super.tickHunt();
            return;
        }
        this.stopMoving();
        ServerPlayer target = this.findTarget();
        int time = this.getActionTicks();
        if (target != null) {
            Vec3 eye = target.getEyePosition();
            float turn = 0.01F;
            for (int snap : SNAPS) if (time == snap || time == snap + 1) turn = 24;
            if (time > SNAPS[SNAPS.length - 1]) turn = 20;
            this.getLookControl().setLookAt(eye.x, eye.y, eye.z, turn, 30);
            if (time > GROW_AT) {
                Vec3 delta = eye.subtract(this.position());
                this.setYRot(Mth.approachDegrees(this.getYRot(), (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90, 14));
            }
        }
        // The name is a lie from here on.
        if (time == GROW_AT) this.setCustomName(null);
        if (time >= SHED_AT && time < TRANSFORM_TICKS && time % 3 == 0 && this.level() instanceof ServerLevel level) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()), this.getX(), this.getY() + 1.3, this.getZ(), 14, 0.25, 0.5, 0.25, 0.05);
        }
        if (time < TRANSFORM_TICKS) return;
        this.entityData.set(DISGUISED, false);
        for (EquipmentSlot slot : EquipmentSlot.values()) this.setItemSlot(slot, ItemStack.EMPTY);
        this.enrage(RAGE);
        this.startHunt();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide() && this.work != null) this.work.end();
        super.remove(reason);
    }

    @Override
    protected boolean mayLeave() {
        return this.getAction() != Action.TRANSFORM && super.mayLeave();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide() && this.isDisguised() && this.getAction() == Action.STAND && source.getEntity() instanceof ServerPlayer player && canHunt(player)) {
            this.reveal(player);
            return false;
        }
        return super.hurt(source, amount);
    }

    // ------------------------------------------------------------------ like a player

    /** The head may turn all the way around without taking the body with it. */
    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                if (MimicEntity.this.isDisguised()) MimicEntity.this.yBodyRot = MimicEntity.this.getYRot();
                else super.clientTick();
            }
        };
    }

    @Override
    public Vec3 facePosition() {
        return this.isDisguised() ? this.faceAt(0.2, 1.6) : super.facePosition();
    }

    @Override
    protected float nextStep() {
        return this.isDisguised() ? (int) this.moveDist + 1 : super.nextStep();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        if (!this.isDisguised()) {
            super.playStepSound(pos, state);
            return;
        }
        SoundType sound = state.getSoundType(this.level(), pos, this);
        this.playSound(sound.getStepSound(), sound.getVolume() * 0.15F, sound.getPitch());
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return ModRegistry.TENANT.get().getDefaultLootTable();
    }
}
