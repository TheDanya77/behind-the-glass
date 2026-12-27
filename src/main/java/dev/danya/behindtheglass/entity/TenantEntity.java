package dev.danya.behindtheglass.entity;

import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.home.WindowSpot;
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
import net.minecraft.world.phys.Vec3;

/**
 * Tall and thin. Looks in through windows and hates to be seen doing it.
 * When it hunts, it only moves while nobody looks. Staring too long makes it stop caring.
 */
public class TenantEntity extends HauntEntity {
    private static final int RAGE_AFTER = 160;

    private boolean attackAfter;
    private boolean insideHome;
    private boolean bedside;
    private int held;
    private int rage;

    public TenantEntity(EntityType<? extends TenantEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 60).add(Attributes.MOVEMENT_SPEED, 0.36)
                .add(Attributes.ATTACK_DAMAGE, 7).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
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
    protected void tickWatch() {
        if (this.attackAfter && this.window != null) {
            this.tickBreakIn();
            return;
        }
        super.tickWatch();
        if (this.getAction() != Action.GLASS || this.window == null || this.insideHome || this.noticed) return;
        // Not noticed yet? Then it asks for attention. Quietly.
        if (this.life == 260 || this.life == 520 || this.life == 800) this.tap(this.life == 800 ? ModRegistry.GLASS_SQUEAK.get() : ModRegistry.TAP_GLASS.get(), 0.9F);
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
        if (this.life == 40 || this.life == 75 || this.life == 110) this.tap(ModRegistry.TAP_GLASS.get(), 1.0F + this.life / 110F);
        if (this.life > 150) {
            this.attackAfter = false;
            if (this.window.glass() && !this.mayBreakGlass()) this.startHunt();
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

    @Override
    protected void tickHunt() {
        if (this.rage > 0) {
            this.rage--;
            this.setAction(Action.HUNT);
            super.tickHunt();
            return;
        }
        boolean attacking = this.findTarget() != null;
        if (attacking && Sight.observed(this, Sight.ON_SCREEN)) {
            this.setAction(Action.FROZEN);
            this.stopMoving();
            if (++this.held > RAGE_AFTER) {
                this.held = 0;
                this.rage = 100;
                this.playSound(ModRegistry.SCREECH.get(), 1.2F, 0.6F);
            }
            // Bones crack while it waits.
            if (this.held % 40 == 25) this.playSound(ModRegistry.BONE_CRACK.get(), 0.6F, 0.8F);
            return;
        }
        this.setAction(Action.HUNT);
        super.tickHunt();
    }

    @Override
    protected double scareDistance() {
        return 1.95;
    }

    @Override
    public Vec3 facePosition() {
        if (this.getAction() == Action.GLASS) return this.faceAt(1.4, this.getLookHeight());
        BlockPos above = BlockPos.containing(this.getX(), this.getY() + 2.3, this.getZ());
        boolean stoops = !this.level().getBlockState(above).getCollisionShape(this.level(), above).isEmpty();
        return stoops ? this.faceAt(1.3, 1.58) : this.faceAt(1.1, 2.7);
    }

    @Override
    protected float huntSpeed() {
        return this.rage > 0 ? 1.15F : 1.35F;
    }

    @Override
    protected SoundEvent scareSound() {
        return ModRegistry.SCARE_TENANT.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        // Silent. You only know where it is while you look at it.
    }
}
