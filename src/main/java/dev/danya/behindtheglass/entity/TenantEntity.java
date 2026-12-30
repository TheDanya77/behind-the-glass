package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.home.WindowSpot;
import dev.danya.behindtheglass.util.Sight;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Tall and thin. Looks in through windows and hates to be seen doing it.
 * When it hunts, a look stops it for a moment, then it creeps closer. Unseen it runs. Staring too long makes it stop caring.
 */
public class TenantEntity extends HauntEntity {
    private static final int RAGE_AFTER = 160;
    /** How long a look stops it. It gets this back as slowly as it was used up, so blinking does not hold it. */
    private static final int FREEZE_TICKS = 18;
    private static final float GLASS_TURN = 15;
    /** Narrower than the screen: something at the edge of the view does not stop it. */
    private static final double LOOKED_AT = 0.8;
    /** Blocks between two step sounds. */
    private static final float RUN_STRIDE = 3.6F;
    private static final float CREEP_STRIDE = 1.8F;
    private static final int[] BREAK_IN_TAPS = {12, 36, 60};
    private static final int BREAK_IN_AFTER = 85;

    private boolean attackAfter;
    private boolean insideHome;
    private boolean bedside;
    private int held;
    private int frozen;
    private boolean creeping;
    private int rage;

    public TenantEntity(EntityType<? extends TenantEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 60).add(Attributes.MOVEMENT_SPEED, 0.403)
                .add(Attributes.ATTACK_DAMAGE, 7).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    @Override
    public void setWindow(WindowSpot window, boolean attackAfter) {
        super.setWindow(window, attackAfter);
        this.attackAfter = attackAfter;
    }

    /** It is in your house and looks out of your window. */
    public void setInsideHome(WindowSpot window) {
        super.setWindow(window, false);
        this.insideHome = true;
        this.patience = 50 + this.random.nextInt(40);
    }

    public void setBedside() {
        this.bedside = true;
        this.patience = 14;
    }

    @Override
    protected int climbTicks() {
        return 62;
    }

    @Override
    protected float buriedDepth() {
        return 4.6F;
    }

    @Override
    protected void tickArrival() {
        super.tickArrival();
        if (this.getAction() == Action.GLASS && this.window != null && !this.insideHome) this.stayAtGlass(this.window.out().getOpposite().toYRot());
    }

    @Override
    protected void tickWatch() {
        if (this.attackAfter && this.window != null) {
            this.tickBreakIn();
            return;
        }
        super.tickWatch();
        if (this.getAction() == Action.GLASS && this.window != null && !this.insideHome) this.stayAtGlass(this.window.out().getOpposite().toYRot());
        if (this.getAction() != Action.GLASS || this.window == null || this.insideHome || this.noticed) return;
        // Not noticed yet? Then it asks for attention. Quietly.
        if (this.life == 260 || this.life == 520 || this.life == 800) this.tap(this.life == 800 ? ModRegistry.GLASS_SQUEAK.get() : ModRegistry.TAP_GLASS.get(), 0.9F);
    }

    /** Only the head follows somebody to the side. The body would push the face into the wall next to a small window. */
    private void stayAtGlass(float straight) {
        this.setYRot(straight + Mth.clamp(Mth.wrapDegrees(this.getYRot() - straight), -GLASS_TURN, GLASS_TURN));
        this.setYBodyRot(this.getYRot());
    }

    /** Taps three times, waits, comes in. */
    private void tickBreakIn() {
        this.stopMoving();
        ServerPlayer victim = this.victim();
        if (victim == null) {
            this.vanish();
            return;
        }
        this.face(victim.getEyePosition(), 6);
        for (int time : BREAK_IN_TAPS) {
            if (this.life == time) this.tap(ModRegistry.TAP_GLASS.get(), 1.0F + this.life / 60F);
        }
        if (this.life > BREAK_IN_AFTER) {
            this.attackAfter = false;
            if (!this.canEnter(this.window)) this.startHunt();
            else this.breakIn(this.window);
        }
    }

    private void tap(SoundEvent sound, float volume) {
        Vec3 pane = Vec3.atCenterOf(this.window.center());
        this.level().playSound(null, pane.x, pane.y, pane.z, sound, SoundSource.HOSTILE, volume, 1.0F);
    }

    @Override
    protected float keepAway() {
        if (this.getAction() == Action.GLASS) return this.insideHome ? 7 : 1.6F;
        return this.bedside ? 0 : 12;
    }

    @Override
    protected int maxWatchTicks() {
        return this.bedside ? 50 : 1200;
    }

    /** It fears the look more than the others do. */
    @Override
    protected float shyness() {
        return 0.5F;
    }

    /** Runs without stopping, also while somebody looks. */
    protected void enrage(int ticks) {
        this.rage = ticks;
    }

    @Override
    protected void tickHunt() {
        if (this.rage > 0) {
            this.rage--;
            this.setAction(Action.HUNT);
            super.tickHunt();
            return;
        }
        this.creeping = this.findTarget() != null && Sight.observed(this, LOOKED_AT);
        if (this.creeping) {
            if (++this.held > RAGE_AFTER) {
                this.held = 0;
                this.rage = 100;
                this.playSound(ModRegistry.SCREECH.get(), 1.2F, 0.6F);
            }
            // Bones crack with every slow step.
            if (this.held % 25 == 20) this.playSound(ModRegistry.BONE_CRACK.get(), 0.8F, 0.8F);
            if (this.frozen < FREEZE_TICKS) {
                this.frozen++;
                this.setAction(Action.FROZEN);
                this.stopMoving();
                return;
            }
        } else {
            this.held = Math.max(0, this.held - 1);
            this.frozen = Math.max(0, this.frozen - 1);
        }
        this.setAction(Action.HUNT);
        super.tickHunt();
        // The path may be older than the look.
        this.getNavigation().setSpeedModifier(this.huntSpeed());
    }

    @Override
    protected double scareDistance() {
        return 1.95;
    }

    @Override
    public Vec3 facePosition() {
        if (this.getAction() == Action.GLASS) return this.faceAt(1.4, this.getLookHeight());
        return this.underLowCeiling() ? this.faceAt(1.3, 1.58) : this.faceAt(1.1, 2.7);
    }

    @Override
    protected float huntSpeed() {
        if (this.rage > 0) return 1.15F;
        return this.creeping ? 0.68F : 1.35F;
    }

    @Override
    protected double swimSpeed() {
        return this.creeping ? 0.12 : 0.34;
    }

    @Override
    protected SoundEvent scareSound() {
        return ModRegistry.SCARE_TENANT.get();
    }

    /** Long strides: at full speed vanilla would play eight steps per second. */
    @Override
    protected float nextStep() {
        return this.moveDist + (this.creeping ? CREEP_STRIDE : RUN_STRIDE) * 0.6F;
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        this.playSound(ModRegistry.TENANT_STEP.get(), this.stepVolume(this.creeping ? 1.2F : 2.0F), 0.95F + this.random.nextFloat() * 0.1F);
    }
}
