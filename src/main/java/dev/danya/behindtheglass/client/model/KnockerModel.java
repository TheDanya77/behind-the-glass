package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.KnockerEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class KnockerModel extends HauntModel<KnockerEntity> {
    private final ModelPart pelvis, chest, neck, head, doorL, doorR, inner, innerHead, innerJaw, innerArmL, innerArmR, armR, foreR, armL, foreL, handL;
    /** Stooping under a door frame: how far the hips go down (model units) and how far the chest leans (degrees). */
    private static final float STOOP_DROP = 7;
    private static final float STOOP_BEND = 38;
    private static final float THIGH = 14;
    private static final float SHIN = 14.6F;
    /** From the hip joints to the ankles when it stands. */
    private static final float LEG = 27;

    private final ModelPart thighL, thighR, shinL, shinR, footL, footR;
    private final ModelPart[] fingers = new ModelPart[4];

    public KnockerModel(ModelPart whole) {
        super(whole);
        this.pelvis = this.part("pelvis");
        this.chest = this.part("chest");
        this.neck = this.part("neck");
        this.head = this.part("head");
        this.doorL = this.part("door_l");
        this.doorR = this.part("door_r");
        this.inner = this.part("inner");
        this.innerHead = this.part("inner_head");
        this.innerJaw = this.part("inner_jaw");
        this.innerArmL = this.part("inner_arm_l");
        this.innerArmR = this.part("inner_arm_r");
        this.armR = this.part("arm_r");
        this.foreR = this.part("fore_r");
        this.armL = this.part("arm_l");
        this.foreL = this.part("fore_l");
        this.handL = this.part("hand_l");
        this.thighL = this.part("thigh_l");
        this.thighR = this.part("thigh_r");
        this.shinL = this.part("shin_l");
        this.shinR = this.part("shin_r");
        this.footL = this.part("foot_l");
        this.footR = this.part("foot_r");
        for (int i = 0; i < 4; i++) this.fingers[i] = this.part("kf" + i + "_l");
    }

    @Override
    protected float swimTilt() {
        return 62;
    }

    @Override
    protected void animate(KnockerEntity entity, float swing, float amount, float age, float partial, float headYaw, float headPitch) {
        float knock = blend(entity, partial, Action.KNOCK);
        float hunt = blend(entity, partial, Action.HUNT, Action.SQUEEZE, Action.SLAM);
        float slam = blend(entity, partial, Action.SLAM);
        float scare = blend(entity, partial, Action.SCARE);
        // It knocks and scares at full height, only a low ceiling still bends it a little in a jumpscare.
        float stoop = entity.hunch(partial) * (1 - knock) * (1 - scare);
        float bend = stoop * STOOP_BEND + entity.hunch(partial) * scare * 24;
        float attack = Math.max(0, entity.attackAnim - partial) / 10;
        float breath = Mth.sin(age * 0.06F);

        // Heavy, limping walk.
        this.crouch(stoop);
        float gait = swing * 0.62F;
        this.pelvis.y -= Math.abs(Mth.sin(gait)) * amount * 2;
        this.pelvis.zRot += Mth.sin(gait) * amount * 0.09F;
        this.thighL.xRot += Mth.cos(gait) * amount * 0.7F;
        this.thighR.xRot -= Mth.cos(gait) * amount * 0.7F;
        this.shinL.xRot += Math.max(0, Mth.sin(gait)) * amount * 0.6F;
        this.shinR.xRot += Math.max(0, -Mth.sin(gait)) * amount * 0.6F;

        this.chest.xRot += (bend + breath * 1.5F) * DEG;
        this.chest.yRot += Mth.clamp(headYaw, -0.6F, 0.6F) * 0.5F + Mth.sin(gait) * amount * 0.1F;
        this.neck.xRot += breath * 0.03F - stoop * 36 * DEG;
        this.head.xRot -= stoop * 16 * DEG;
        this.head.zRot += Mth.sin(age * 0.05F) * 0.12F + Mth.sin(gait) * amount * 0.3F;

        // The ribs breathe, open a little during the hunt and swing wide in a jumpscare.
        float open = 4 + breath * 3 + hunt * (16 + Mth.sin(age * 0.4F) * 6) + scare * 112 + attack * 30;
        this.doorL.yRot -= Math.min(open, 124) * DEG;
        this.doorR.yRot += Math.min(open, 124) * DEG;
        float out = Math.max(scare, hunt * 0.25F);
        this.inner.z -= out * 9;
        this.inner.xRot += out * 12 * DEG;
        this.innerHead.xRot -= out * 14 * DEG + twitch(age, 3) * 0.3F;
        this.innerHead.zRot += twitch(age, 6) * 0.5F + scare * Mth.sin(age * 3) * 0.14F;
        this.innerHead.yRot += Mth.clamp(headYaw, -0.6F, 0.6F) * 0.6F;
        this.innerJaw.xRot += (scare * 46 + hunt * 10) * DEG + scare * Mth.sin(age * 3.5F) * 0.08F;
        this.innerArmL.xRot -= scare * 0.35F - Mth.sin(age * 0.9F) * 0.25F * out;
        this.innerArmR.xRot -= scare * 0.35F + Mth.sin(age * 0.9F) * 0.25F * out;

        // The big arm knocks and hits.
        this.armR.xRot += Mth.cos(gait) * amount * 0.35F;
        this.armR.xRot = to(this.armR.xRot, -58, knock);
        this.armR.yRot = to(this.armR.yRot, -22, knock);
        this.foreR.xRot = to(this.foreR.xRot, -44, knock);
        this.foreR.xRot += knock * Mth.sin(attack * Mth.PI * 3) * 0.55F;
        this.armL.xRot -= Mth.cos(gait) * amount * 0.35F + hunt * 0.35F;
        this.foreL.xRot -= hunt * 0.3F;
        // The shoulders are wider than a door, so the hands go through first.
        this.reach(this.armR, this.foreR, stoop, -62 - bend, -24, -26, -6);
        this.reach(this.armL, this.foreL, stoop, -50 - bend, 14, -34, 10);
        this.armR.xRot -= (hunt * (1 - stoop * 0.6F) * (1 - slam) + scare) * Mth.sin(attack * Mth.PI) * 1.5F;        this.armR.zRot += scare * 24 * DEG;
        this.armL.zRot -= scare * 20 * DEG;
        this.strike(slam, 1 - attack);
        this.handL.zRot += twitch(age, 4) * 0.2F;
        for (int i = 0; i < 4; i++) this.fingers[i].xRot += Mth.sin(age * 0.17F + i * 0.9F) * 0.2F;
    }

    /** Fist up, then down on the door. The impact is at half time, together with the sound. */
    private void strike(float weight, float time) {
        if (weight <= 0) return;
        float up = time < 0.4F ? Mth.sin(time / 0.4F * Mth.HALF_PI) : Math.max(0, 1 - (time - 0.4F) * 10);
        float hit = time < 0.4F ? 0 : time < 0.5F ? (time - 0.4F) * 10 : 1 - (time - 0.5F) * 2;
        this.armR.xRot = to(this.armR.xRot, -58 - up * 95 - hit * 26, weight);
        this.armR.yRot = to(this.armR.yRot, -22 - hit * 3, weight);
        this.armR.zRot = to(this.armR.zRot, 4, weight);
        this.foreR.xRot = to(this.foreR.xRot, -44 - up * 10 + hit * 30, weight);
        this.foreR.zRot = to(this.foreR.zRot, -8, weight);
        this.chest.xRot += (hit * 12 - up * 8) * weight * DEG;
        this.chest.yRot += up * 14 * weight * DEG;
        this.pelvis.y += hit * weight * 1.5F;
    }

    /** Lowers the hips and bends the knees so that the feet stay on the ground. */
    private void crouch(float weight) {
        if (weight <= 0) return;
        float hip = LEG - STOOP_DROP * weight;
        float thigh = (float) Math.acos((THIGH * THIGH + hip * hip - SHIN * SHIN) / (2 * THIGH * hip));
        float knee = Mth.PI - (float) Math.acos((THIGH * THIGH + SHIN * SHIN - hip * hip) / (2 * THIGH * SHIN));
        this.pelvis.y += STOOP_DROP * weight;
        this.pelvis.z += 4 * weight;
        for (ModelPart part : new ModelPart[] {this.thighL, this.thighR}) part.xRot = Mth.lerp(weight, part.xRot, -thigh);
        for (ModelPart part : new ModelPart[] {this.shinL, this.shinR}) part.xRot = Mth.lerp(weight, part.xRot, knee);
        for (ModelPart part : new ModelPart[] {this.footL, this.footR}) part.xRot = Mth.lerp(weight, part.xRot, thigh - knee);
    }

    private void reach(ModelPart arm, ModelPart fore, float weight, float pitch, float yaw, float elbow, float roll) {
        arm.xRot = to(arm.xRot, pitch, weight);
        arm.yRot = to(arm.yRot, yaw, weight);
        arm.zRot = to(arm.zRot, 0, weight);
        fore.xRot = to(fore.xRot, elbow, weight);
        fore.zRot = to(fore.zRot, roll, weight);
    }

    /** The big arm pulls it along, the other one only paddles. The ribs open while it glides and clap shut with the pull. */
    @Override
    protected void stroke(KnockerEntity entity, float swim, float phase, float power, float partial) {
        float arms = swim * (1 - Math.max(0, entity.attackAnim - partial) / 10);
        float p = phase * 0.85F;
        float back = Math.max(0, -Mth.sin(p)) * power;
        this.armR.xRot = to(this.armR.xRot, -100 - Mth.cos(p) * 66 * power, arms);
        this.armR.yRot = to(this.armR.yRot, 4 + back * 58, arms);
        this.armR.zRot = to(this.armR.zRot, 0, arms);
        this.foreR.xRot = to(this.foreR.xRot, -8 - back * 40, arms);
        this.armL.xRot = to(this.armL.xRot, -62 + Mth.cos(p * 2) * 26 * power, arms);
        this.armL.yRot = to(this.armL.yRot, -14, arms);
        this.foreL.xRot = to(this.foreL.xRot, -34 - Mth.sin(p * 2) * 16 * power, arms);
        this.chest.yRot -= Mth.sin(p) * 0.22F * power * swim;
        float ribs = (12 + Mth.cos(p) * 20 * power) * swim * DEG;
        this.doorL.yRot -= ribs;
        this.doorR.yRot += ribs;
        float kick = Mth.sin(p * 1.3F) * 15 * power;
        this.thighL.xRot = to(this.thighL.xRot, 6 + kick, swim);
        this.thighR.xRot = to(this.thighR.xRot, 6 - kick, swim);
        this.shinL.xRot = to(this.shinL.xRot, 18 + Math.max(0, -kick), swim);
        this.shinR.xRot = to(this.shinR.xRot, 18 + Math.max(0, kick), swim);
        this.footL.xRot = to(this.footL.xRot, 52, swim);
        this.footR.xRot = to(this.footR.xRot, 52, swim);
    }

    @Override
    protected void arrive(float climb, float drop, float land, float age) {
        if (climb <= 0) return;
        this.armR.xRot = to(this.armR.xRot, -165 + claw(age, 0) * 14, climb);
        this.armL.xRot = to(this.armL.xRot, -165 + claw(age, 1) * 14, climb);
        this.foreR.xRot = to(this.foreR.xRot, -12, climb);
        this.foreL.xRot = to(this.foreL.xRot, -12, climb);
    }

    @Override
    protected LyingPoses.Death death() {
        return LyingPoses.KNOCKER;
    }
}
