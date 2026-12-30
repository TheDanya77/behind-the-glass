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
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.MoveControl;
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
    private static final double TOUCH_DISTANCE = 2.6;
    /** Turns like somebody with a mouse, in curves and not on the spot. Degrees per tick. */
    private static final float TURN_SPEED = 22;
    private static final double PLAYER_STEP = 0.6;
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
        this.moveControl = new MoveControl(this) {
            @Override
            protected float rotlerp(float from, float to, float max) {
                return super.rotlerp(from, to, MimicEntity.this.isDisguised() ? TURN_SPEED : max);
            }
        };
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DISGUISED, false);
        builder.define(FRIEND, Optional.empty());
    }

    /** Skin, name, armour and the thing in the hand, as they are right now. */
    public void disguise(ServerPlayer friend, @Nullable BlockPos trunk) {
        this.setStep(PLAYER_STEP);
        this.entityData.set(FRIEND, Optional.of(friend.getUUID()));
        this.entityData.set(DISGUISED, true);
        this.setCustomName(friend.getDisplayName().copy());
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!slot.isArmor() && slot != EquipmentSlot.MAINHAND || slot == EquipmentSlot.BODY) continue;
            this.setItemSlot(slot, friend.getItemBySlot(slot).copy());
            this.setDropChance(slot, 0);
        }
        this.work = new FakePlayerWork(this, trunk);
    }

    /** A player has to jump up a block, a monster does not. */
    private void setStep(double height) {
        AttributeInstance step = this.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) step.setBaseValue(height);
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

    /** A player is simply there. */
    @Override
    protected Arrival chooseArrival(int ceiling) {
        return this.isDisguised() ? Arrival.NONE : super.chooseArrival(ceiling);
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
        // While it comes over itself, only somebody who almost touches it finds out early.
        double tooClose = this.work != null && this.work.isVisiting() ? TOUCH_DISTANCE : REVEAL_DISTANCE;
        if (near instanceof ServerPlayer player && this.distanceTo(player) < tooClose && Sight.clear(this.level(), this.getEyePosition(), player.getEyePosition())) {
            this.reveal(player);
            return;
        }
        if ((victim == null || near == null || this.life > MAX_WAIT) && !Sight.observed(this, Sight.ON_SCREEN)) {
            if (this.work != null) this.work.dropLoot();
            this.discard();
            return;
        }
        if (near != null) this.greet(near);
        if (near != null && victim != null) this.talk(near, victim);
        if (victim == null || this.work == null) this.stopMoving();
        else if (this.work.tick(victim)) this.reveal(victim);
        else if (this.getNavigation().isDone()) this.stopMoving();
    }

    private void talk(Player near, ServerPlayer victim) {
        if (this.distanceTo(near) < SPEAK_DISTANCE && this.words < MAX_WORDS && this.life >= this.nextWords) {
            this.nextWords = this.life + WORDS_DELAY;
            if (HauntDirector.speakAs(this.getFriend(), victim, this.getEyePosition())) this.words++;
        }
    }

    void bow() {
        this.greeting = GREETING_TICKS;
    }

    /** Two quick bows, the way players say hello. It answers them, too. */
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
        this.setStep(DefaultAttributes.getSupplier(ModRegistry.MIMIC.get()).getBaseValue(Attributes.STEP_HEIGHT));
        if (this.work != null) this.work.dropLoot();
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

    /** Somebody has already looked at it for a long time. */
    @Override
    protected float shyness() {
        return 0F;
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
