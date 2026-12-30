package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.TenantEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class TenantModel extends HauntModel<TenantEntity> {
    /** Height of the eyes in the rest pose, in model units. */
    private static final float EYES = 87;
    private static final float HIP = 43;

    private final ModelPart pelvis, abdomen, chest, neck1, neck2, head, jaw, hairL, hairR, hairB;
    private final ModelPart[] thigh, shin, foot, arm, fore, hand;
    private final ModelPart[][] finger = new ModelPart[2][4];
    private final ModelPart[][] tip = new ModelPart[2][4];

    public TenantModel(ModelPart whole) {
        super(whole);
        this.pelvis = this.part("pelvis");
        this.abdomen = this.part("abdomen");
        this.chest = this.part("chest");
        this.neck1 = this.part("neck1");
        this.neck2 = this.part("neck2");
        this.head = this.part("head");
        this.jaw = this.part("jaw");
        this.hairL = this.part("hair_l");
        this.hairR = this.part("hair_r");
        this.hairB = this.part("hair_b");
        this.thigh = this.pair("thigh");
        this.shin = this.pair("shin");
        this.foot = this.pair("foot");
        this.arm = this.pair("arm");
        this.fore = this.pair("fore");
        this.hand = this.pair("hand");
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < 4; i++) {
                this.finger[side][i] = this.part("f" + i + (side == 0 ? "_l" : "_r"));
                this.tip[side][i] = this.part("f" + i + (side == 0 ? "b_l" : "b_r"));
            }
        }
    }

    private ModelPart[] pair(String name) {
        return new ModelPart[] {this.part(name + "_l"), this.part(name + "_r")};
    }

    @Override
    protected float swimTilt() {
        return 62;
    }

    @Override
    protected void animate(TenantEntity entity, float swing, float amount, float age, float partial, float headYaw, float headPitch) {
        float glass = blend(entity, partial, Action.GLASS);
        float frozen = blend(entity, partial, Action.FROZEN);
        float hunt = blend(entity, partial, Action.HUNT, Action.SQUEEZE, Action.FROZEN);
        float squeeze = blend(entity, partial, Action.SQUEEZE);
        float scare = blend(entity, partial, Action.SCARE);
        float burst = blend(entity, partial, Action.TRANSFORM);
        float hunch = Math.max(entity.hunch(partial) * (1 - glass), squeeze) * (1 - scare);
        float attack = Math.max(0, entity.attackAnim - partial) / 10;
        float alive = 1 - frozen * 0.92F;
        float breath = Mth.sin(age * 0.07F) * alive;

        // Eyes go to the height of the window, or to the player's eyes in a jumpscare.
        float down = glass * Mth.clamp(EYES - entity.getLookHeight() * UNITS, 0, 44);
        float lower = down * 0.42F;
        lower = Mth.lerp(hunch, lower, 18);
        lower = Mth.lerp(scare, lower, 24);
        this.legs(lower, swing, amount * (1 - frozen));
        this.pelvis.y += breath * 0.3F;

        float bend = hunch * 26 + scare * 14 + down * 0.85F;
        this.abdomen.xRot += (bend * 0.55F + breath) * DEG;
        this.chest.xRot += (bend * 0.45F + breath * 1.5F) * DEG;
        this.neck1.xRot += hunch * 10 * DEG;
        float tilt = 80 + bend + hunch * 10;
        this.head.xRot = -tilt * DEG;

        // The neck already leans forward by "tilt", so turning the face left or right is mostly a roll in neck space.
        float yaw = Mth.clamp(headYaw, -1.2F, 1.2F) + twitch(age, 1) * 0.16F * (hunt + glass * 0.4F) * alive;
        this.head.zRot -= Mth.sin(tilt * DEG) * yaw;
        this.head.yRot += Mth.cos(tilt * DEG) * yaw;
        this.head.xRot += Mth.clamp(headPitch, -0.8F, 0.8F);
        // Slowly tips its head to the side while it studies you.
        float curious = Mth.sin(age * 0.021F) * 0.32F * glass + twitch(age, 5) * 0.5F * (hunt * alive + scare) + scare * Mth.sin(age * 2.9F) * 0.09F;
        this.head.yRot += curious;

        this.jaw.xRot += (hunt * 14 + burst * 34 + scare * 44 + attack * 30 + squeeze * 12 + breath * 2) * DEG + scare * Mth.sin(age * 3.7F) * 0.06F;

        for (int side = 0; side < 2; side++) {
            float k = side == 0 ? 1 : -1;
            float walk = Mth.cos(swing * 0.55F + (side == 0 ? 0 : Mth.PI)) * amount * (1 - frozen);
            ModelPart upper = this.arm[side], lowerArm = this.fore[side], palm = this.hand[side];
            upper.xRot += walk * 0.4F * (1 - glass) + breath * 0.02F;
            // Palms flat on the glass at eye height.
            upper.xRot = to(upper.xRot, -12 - bend, glass);
            upper.zRot = to(upper.zRot, -26 * k, glass);
            lowerArm.xRot = to(lowerArm.xRot, -150, glass);
            lowerArm.zRot = to(lowerArm.zRot, 38 * k, glass);
            palm.xRot = to(palm.xRot, 0, glass);
            // Reaching out while it hunts.
            float reach = hunt * (1 - scare);
            upper.xRot = to(upper.xRot, -96 + (side == 0 ? 10 : -6) - bend * 0.5F, reach * 0.85F);
            lowerArm.xRot = to(lowerArm.xRot, -34, reach * 0.85F);
            // Around the player's head.
            upper.xRot = to(upper.xRot, -112 - bend, scare);
            upper.yRot = to(upper.yRot, -52 * k, scare);
            upper.zRot = to(upper.zRot, 0, scare);
            lowerArm.xRot = to(lowerArm.xRot, 0, scare);
            lowerArm.zRot = to(lowerArm.zRot, 58 * k, scare);
            upper.xRot += (side == 0 ? -1 : 0.4F) * attack * 0.9F;

            for (int i = 0; i < 4; i++) {
                ModelPart base = this.finger[side][i], end = this.tip[side][i];
                float claw = Math.max(reach, scare);
                base.xRot = to(base.xRot, 4, glass);
                end.xRot = to(end.xRot, 6, glass);
                base.xRot += claw * -10 * DEG + twitch(age, i + side * 4 + 10) * 0.35F * alive;
                end.xRot += claw * -28 * DEG;
                base.zRot *= 1 + glass * 0.5F + claw * 0.4F;
            }
            // One finger drums on the glass.
            this.finger[side][1].xRot += side == 0 ? glass * Math.max(0, Mth.sin(age * 0.35F)) * 0.3F * (Mth.sin(age * 0.05F) > 0.2F ? 1 : 0) : 0;
        }

        // Hair hangs straight down no matter how the head is turned.
        float sway = Mth.sin(age * 0.06F) * 0.04F * alive + amount * 0.12F;
        this.hairB.xRot += sway - Mth.clamp(headPitch, -0.6F, 0.6F) * 0.6F;
        this.hairL.xRot -= Mth.clamp(headPitch, -0.6F, 0.6F) * 0.7F;
        this.hairR.xRot -= Mth.clamp(headPitch, -0.6F, 0.6F) * 0.7F;
        this.hairL.zRot -= curious * 0.8F;
        this.hairR.zRot -= curious * 0.8F;
    }

    /** Two-bone legs: the hips go down, the knees go forward, the feet stay on the ground. */
    private void legs(float lower, float swing, float amount) {
        float hip = Mth.clamp(HIP - lower, 10, 43);
        this.pelvis.y = -hip;
        float bend = (float) Math.acos(Mth.clamp((hip - 2) / 44, 0, 0.999F));
        for (int side = 0; side < 2; side++) {
            float phase = swing * 0.55F + (side == 0 ? Mth.PI : 0);
            float step = Mth.cos(phase) * amount * 0.65F;
            float lift = Math.max(0, Mth.sin(phase)) * amount * 0.7F;
            this.thigh[side].xRot = -bend + step - lift * 0.5F - this.pelvis.xRot;
            this.shin[side].xRot = bend * 2 + lift;
            this.foot[side].xRot = -bend - lift * 0.4F;
        }
    }

    /** A long, slow crawl. The arms come back out to the sides, because they are too long to go over the water. */
    @Override
    protected void stroke(TenantEntity entity, float swim, float phase, float power, float partial) {
        // When it is being watched it stops, also in the water.
        power *= 1 - blend(entity, partial, Action.FROZEN);
        float arms = swim * (1 - Math.max(0, entity.attackAnim - partial) / 10);
        this.chest.yRot += Mth.sin(phase) * 0.24F * power * swim;
        this.abdomen.xRot += Mth.sin(phase * 2) * 0.06F * power * swim;
        for (int side = 0; side < 2; side++) {
            float k = side == 0 ? 1 : -1;
            float p = phase + side * Mth.PI;
            float back = Math.max(0, -Mth.sin(p)) * power;
            this.arm[side].xRot = to(this.arm[side].xRot, -98 - Mth.cos(p) * 70 * power, arms);
            this.arm[side].yRot = to(this.arm[side].yRot, -k * (6 + back * 62), arms);
            this.arm[side].zRot = to(this.arm[side].zRot, 0, arms);
            this.fore[side].xRot = to(this.fore[side].xRot, -10 - back * 46, arms);
            this.fore[side].zRot = to(this.fore[side].zRot, 0, arms);
            float kick = Mth.sin(phase * 1.6F + side * Mth.PI) * power;
            this.thigh[side].xRot = to(this.thigh[side].xRot, 2 + kick * 21, swim);
            this.shin[side].xRot = to(this.shin[side].xRot, 14 + Math.max(0, -kick) * 26, swim);
            this.foot[side].xRot = to(this.foot[side].xRot, 58, swim);
        }
        this.hairB.xRot += Mth.sin(phase) * 0.12F * swim;
    }

    @Override
    protected void arrive(float climb, float drop, float land, float age) {
        if (climb <= 0) return;
        for (int side = 0; side < 2; side++) {
            this.arm[side].xRot = to(this.arm[side].xRot, -168 + claw(age, side) * 16, climb);
            this.fore[side].xRot = to(this.fore[side].xRot, -14 - claw(age, side) * 14, climb);
        }
        this.head.zRot += climb * 0.55F;
    }

    @Override
    protected LyingPoses.Death death() {
        return LyingPoses.TENANT;
    }
}
