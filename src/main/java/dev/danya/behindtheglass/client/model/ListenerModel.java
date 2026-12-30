package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.ListenerEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class ListenerModel extends HauntModel<ListenerEntity> {
    private static final float HIP = 40;
    /** The head leans back this far against the neck, so that the face looks ahead. */
    private static final float NECK_LEAN = 78;

    private final ModelPart pelvis, abdomen, chest, neck, head, jaw;
    private final ModelPart[] thigh, shin, foot, arm, fore, hand, ear, fold, lobe;
    private final ModelPart[][] finger = new ModelPart[2][4];

    public ListenerModel(ModelPart whole) {
        super(whole);
        this.pelvis = this.part("pelvis");
        this.abdomen = this.part("abdomen");
        this.chest = this.part("chest");
        this.neck = this.part("neck");
        this.head = this.part("head");
        this.jaw = this.part("jaw");
        this.thigh = this.pair("thigh");
        this.shin = this.pair("shin");
        this.foot = this.pair("foot");
        this.arm = this.pair("arm");
        this.fore = this.pair("fore");
        this.hand = this.pair("hand");
        this.ear = this.pair("ear");
        this.fold = this.pair("fold");
        this.lobe = this.pair("lobe");
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < 4; i++) this.finger[side][i] = this.part("f" + i + (side == 0 ? "_l" : "_r"));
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
    protected void animate(ListenerEntity entity, float swing, float amount, float age, float partial, float headYaw, float headPitch) {
        float listen = blend(entity, partial, Action.LISTEN);
        float hunt = blend(entity, partial, Action.HUNT, Action.SQUEEZE);
        float squeeze = blend(entity, partial, Action.SQUEEZE);
        float scare = blend(entity, partial, Action.SCARE);
        float hunch = Math.max(entity.hunch(partial), squeeze) * (1 - scare);
        float attack = Math.max(0, entity.attackAnim - partial) / 10;
        // Running it leans forward and throws its arms ahead. Walking it creeps.
        float run = Mth.clamp((amount - 0.45F) * 2.5F, 0, 1) * hunt;
        // Holding its breath while it listens.
        float breath = Mth.sin(age * 0.08F) * (1 - listen * 0.85F);

        float lower = Mth.lerp(scare, Mth.lerp(hunch, 4 + run * 3 + listen * 3, 18), 16);
        this.legs(lower, swing, amount);
        this.pelvis.y += breath * 0.3F;
        float bend = hunch * 24 + scare * 10 + run * 14 - listen * 8;
        this.abdomen.xRot += (bend * 0.5F + breath) * DEG;
        this.chest.xRot += (bend * 0.5F + breath * 1.4F) * DEG;
        this.chest.yRot += Mth.sin(swing * 0.55F) * amount * 0.12F;

        // Turning the face is mostly a roll in the space of the neck.
        float tilt = NECK_LEAN + bend + hunch * 8;
        float yaw = Mth.clamp(headYaw, -1.2F, 1.2F) + twitch(age, 1) * 0.5F * (1 - scare);
        this.head.xRot = -tilt * DEG + Mth.clamp(headPitch, -0.6F, 0.6F);
        this.head.zRot -= Mth.sin(tilt * DEG) * yaw;
        this.head.yRot += Mth.cos(tilt * DEG) * yaw;
        // One ear up, then the other.
        float cock = Mth.sin(age * 0.045F) * 0.42F * listen + twitch(age, 4) * 0.35F * (1 - scare) + scare * Mth.sin(age * 3.1F) * 0.08F;
        this.head.yRot += cock;
        this.jaw.xRot += (listen * 10 + run * 16 + scare * 46 + attack * 30 + breath * 2) * DEG + scare * Mth.sin(age * 3.7F) * 0.07F;

        for (int side = 0; side < 2; side++) {
            float k = side == 0 ? 1 : -1;
            // Each ear searches on its own. When it runs they lie back.
            float search = Mth.sin(age * 0.11F + side * 2.1F) * 0.16F + twitch(age, 20 + side) * 0.5F;
            this.ear[side].yRot += k * (search * (0.4F + listen) + listen * 0.3F - run * 0.7F + scare * 0.35F);
            this.ear[side].zRot += k * (listen * 0.12F - run * 0.2F);
            this.fold[side].yRot += k * (listen * 0.4F + search * 0.5F - run * 0.35F + scare * 0.45F);
            this.lobe[side].xRot += amount * 0.4F + Mth.sin(age * 0.13F + side) * 0.05F;

            float walk = Mth.cos(swing * 0.55F + (side == 0 ? 0 : Mth.PI)) * amount;
            ModelPart upper = this.arm[side], lowerArm = this.fore[side], palm = this.hand[side];
            upper.xRot += walk * 0.45F * (1 - listen) + breath * 0.02F;
            // Feels its way with the hands low in front of it.
            float grope = hunt * (1 - run) * (1 - scare);
            upper.xRot = to(upper.xRot, -58 + claw(age * 0.3F, side) * 9 - bend * 0.5F, grope * 0.8F);
            lowerArm.xRot = to(lowerArm.xRot, -26, grope * 0.8F);
            // Running, and around the head of the player.
            upper.xRot = to(upper.xRot, -98 + (side == 0 ? 8 : -8) - bend * 0.4F, run * 0.85F);
            lowerArm.xRot = to(lowerArm.xRot, -30, run * 0.85F);
            // A hand behind each ear.
            upper.xRot = to(upper.xRot, -39, listen);
            upper.yRot = to(upper.yRot, -77 * k, listen);
            upper.zRot = to(upper.zRot, -37 * k, listen);
            lowerArm.xRot = to(lowerArm.xRot, -147, listen);
            lowerArm.yRot = to(lowerArm.yRot, 23 * k, listen);
            lowerArm.zRot = to(lowerArm.zRot, 28 * k, listen);
            palm.xRot = to(palm.xRot, -1, listen);
            upper.xRot = to(upper.xRot, -112 - bend, scare);
            upper.yRot = to(upper.yRot, -50 * k, scare);
            upper.zRot = to(upper.zRot, 0, scare);
            lowerArm.xRot = to(lowerArm.xRot, 0, scare);
            lowerArm.zRot = to(lowerArm.zRot, 56 * k, scare);
            upper.xRot += (side == 0 ? -1 : 0.4F) * attack * 0.9F;
            for (int i = 0; i < 4; i++) {
                this.finger[side][i].xRot += twitch(age, i + side * 4 + 10) * 0.3F - Math.max(run, scare) * 14 * DEG - listen * 16 * DEG;
                this.finger[side][i].zRot *= 1 + Math.max(run, scare) * 0.4F - listen * 0.5F;
            }
        }
    }

    /** Two-bone legs: the hips go down, the knees go forward, the feet stay on the ground. */
    private void legs(float lower, float swing, float amount) {
        float hip = Mth.clamp(HIP - lower, 10, HIP);
        this.pelvis.y = -hip;
        float bend = (float) Math.acos(Mth.clamp((hip - 2) / 40, 0, 0.999F));
        for (int side = 0; side < 2; side++) {
            float phase = swing * 0.55F + (side == 0 ? Mth.PI : 0);
            float step = Mth.cos(phase) * amount * 0.62F;
            float lift = Math.max(0, Mth.sin(phase)) * amount * 0.7F;
            this.thigh[side].xRot = -bend + step - lift * 0.5F - this.pelvis.xRot;
            this.shin[side].xRot = bend * 2 + lift;
            this.foot[side].xRot = -bend - lift * 0.4F;
        }
    }

    @Override
    protected void stroke(ListenerEntity entity, float swim, float phase, float power, float partial) {
        float arms = swim * (1 - Math.max(0, entity.attackAnim - partial) / 10);
        this.chest.yRot += Mth.sin(phase) * 0.24F * power * swim;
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
    }

    @Override
    protected void arrive(float climb, float drop, float land, float age) {
        if (climb <= 0) return;
        for (int side = 0; side < 2; side++) {
            float k = side == 0 ? 1 : -1;
            this.arm[side].xRot = to(this.arm[side].xRot, -168 + claw(age, side) * 16, climb);
            this.arm[side].zRot = to(this.arm[side].zRot, -7 * k, climb);
            this.fore[side].xRot = to(this.fore[side].xRot, -14 - claw(age, side) * 14, climb);
            this.fore[side].zRot = to(this.fore[side].zRot, 0, climb);
        }
        this.head.zRot -= climb * 0.5F;
    }

    @Override
    protected LyingPoses.Death death() {
        return LyingPoses.LISTENER;
    }
}
