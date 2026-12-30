package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.MaulerEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class MaulerModel extends HauntModel<MaulerEntity> {
    private static final String[] SIDES = {"l", "r"};
    /** Height of the hitbox in model units: on the ceiling the feet are at its top. */
    private static final float HEIGHT = 1.95F * UNITS;

    private final ModelPart pelvis, abdomen, chest, neck, head, jaw;
    private final ModelPart[] thigh = new ModelPart[2], shin = new ModelPart[2], hock = new ModelPart[2], paw = new ModelPart[2];
    private final ModelPart[] arm = new ModelPart[2], fore = new ModelPart[2], hand = new ModelPart[2], ear = new ModelPart[2];
    private final ModelPart[][] finger = new ModelPart[2][4];

    public MaulerModel(ModelPart whole) {
        super(whole);
        this.pelvis = this.part("pelvis");
        this.abdomen = this.part("abdomen");
        this.chest = this.part("chest");
        this.neck = this.part("neck");
        this.head = this.part("head");
        this.jaw = this.part("jaw");
        for (int i = 0; i < 2; i++) {
            this.thigh[i] = this.part("thigh_" + SIDES[i]);
            this.shin[i] = this.part("shin_" + SIDES[i]);
            this.hock[i] = this.part("hock_" + SIDES[i]);
            this.paw[i] = this.part("paw_" + SIDES[i]);
            this.arm[i] = this.part("arm_" + SIDES[i]);
            this.fore[i] = this.part("fore_" + SIDES[i]);
            this.hand[i] = this.part("hand_" + SIDES[i]);
            this.ear[i] = this.part("ear_" + SIDES[i]);
            for (int f = 0; f < 4; f++) this.finger[i][f] = this.part("fg" + f + "_" + SIDES[i]);
        }
    }

    @Override
    protected void animate(MaulerEntity entity, float swing, float amount, float age, float partial, float headYaw, float headPitch) {
        float wall = entity.onWall(partial);
        float ceiling = entity.onCeiling(partial);
        float scare = blend(entity, partial, Action.SCARE);
        float crouch = blend(entity, partial, Action.WINDUP, Action.STUNNED);
        float leap = blend(entity, partial, Action.CHARGE);
        float four = Math.max(Math.max(Math.max(1 - entity.upright(partial), entity.swim(partial)), entity.hunch(partial)), Math.max(Math.max(wall, ceiling), crouch)) * (1 - scare) * (1 - leap);
        this.pose(swing, amount * (1 - leap) * (1 - scare) * (1 - crouch), age, headYaw, headPitch, four, crouch, leap, blend(entity, partial, Action.DIG), scare,
                Math.max(0, entity.attackAnim - partial) / 10, wall, ceiling);
    }

    void pose(float swing, float amount, float age, float headYaw, float headPitch, float four, float crouch, float leap, float dig, float scare, float attack, float wall, float ceiling) {
        float breath = Mth.sin(age * 0.11F);
        this.chest.xRot += breath * 0.025F;
        this.chest.yScale = 1 + breath * 0.012F;

        // From two legs to four: the back goes level, the arms reach the ground.
        this.pelvis.y += four * 5 + crouch * 5;
        this.pelvis.z += four * 17;
        this.abdomen.xRot += four * 36 * DEG;
        this.chest.xRot += four * 22 * DEG;
        this.neck.xRot -= four * 26 * DEG;
        this.head.xRot -= four * 24 * DEG;

        // Gallop: hind legs together, then the front ones, with a bend in the back.
        float gait = swing * 0.75F;
        float push = Mth.sin(gait) * amount * four;
        // On two legs: long strides, bent forward, arms swinging against the legs. One step takes six ticks, like the sound.
        float run = amount * (1 - four);
        float stride = Mth.sin(swing * Mth.PI / 6);
        float walk = stride * run;
        this.pelvis.y += run * (4 - 5 * Math.abs(Mth.cos(swing * Mth.PI / 6)));
        this.abdomen.xRot += run * 16 * DEG;
        this.chest.xRot += run * 10 * DEG;
        this.chest.yRot += walk * 0.22F;
        this.neck.xRot -= run * 12 * DEG;
        this.head.xRot -= run * 12 * DEG;
        this.head.yRot -= walk * 0.15F;
        this.pelvis.y -= Math.abs(Mth.cos(gait)) * amount * four * 5;
        this.pelvis.xRot += push * 0.14F;
        this.abdomen.xRot -= push * 0.22F;
        this.neck.xRot += push * 0.1F;
        for (int i = 0; i < 2; i++) {
            float k = i == 0 ? 1 : -1;
            float late = Mth.sin(gait - 0.45F * i) * amount * four;
            this.thigh[i].xRot += (four * -8 - crouch * 14) * DEG + late * 0.8F - k * walk * 0.95F;
            this.shin[i].xRot += (four * 24 + crouch * 22) * DEG + Math.max(0, -late) * 0.6F + Math.max(0, -k * Mth.cos(swing * Mth.PI / 6) * run) * 0.9F;
            this.hock[i].xRot += (four * -16 - crouch * 8) * DEG;
            this.paw[i].xRot += scare * 4 * DEG - late * 0.4F;
            this.arm[i].xRot += four * -34 * DEG - late * 0.6F + (k * walk * 0.75F + run * 0.35F);
            this.arm[i].zRot += k * four * 12 * DEG;
            this.fore[i].xRot += (four * -9 - crouch * 26) * DEG - Math.max(0, late) * 0.2F;
            this.arm[i].xRot += crouch * 14 * DEG;
            this.fore[i].xRot -= run * 0.75F;
            this.hand[i].xRot += four * -30 * DEG;

            // In the air: arms forward with the claws open, legs trailing.
            this.arm[i].xRot -= leap * 118 * DEG;
            this.arm[i].zRot -= k * leap * 14 * DEG;
            this.fore[i].xRot += leap * 8 * DEG;
            this.hand[i].xRot -= leap * 25 * DEG;
            this.thigh[i].xRot += leap * 58 * DEG;
            this.shin[i].xRot -= leap * 14 * DEG;
            this.hock[i].xRot += leap * 20 * DEG;

            // The arms take turns at the wall.
            float blow = Mth.sin(age * 1.35F + i * Mth.PI);
            this.arm[i].xRot -= dig * (0.9F + blow * 0.7F);
            this.fore[i].xRot -= dig * (0.3F - blow * 0.4F);

            // Jumpscare: arms wide, closing in from both sides.
            this.arm[i].xRot -= scare * (74 + 6 * Mth.sin(age * 2.1F + i)) * DEG;
            this.arm[i].yRot -= k * scare * 48 * DEG;
            this.fore[i].xRot -= scare * 40 * DEG;
            this.arm[i].xRot -= attack * (i == 0 ? 1.5F : 0.9F);
            this.arm[i].zRot += k * attack * 0.4F;

            this.ear[i].xRot += twitch(age, 3 + i) * 0.5F - (four * 24 + scare * 34 + leap * 40) * DEG * (1 - crouch * 0.3F);
            for (int f = 0; f < 4; f++) {
                this.finger[i][f].xRot += twitch(age, 20 + i * 4 + f) * 0.35F * (1 - amount) - (scare + leap + attack) * 0.45F - (four - crouch * 0.2F) * 0.5F;
                this.finger[i][f].zRot *= 1 + (scare + leap) * 0.5F;
            }
        }
        this.pelvis.xRot += leap * 52 * DEG;
        this.pelvis.y -= leap * 4;
        this.neck.xRot -= leap * 38 * DEG;
        this.head.xRot -= leap * 22 * DEG;

        float free = (1 - scare) * (1 - wall);
        float flip = 1 - 2 * ceiling;
        this.neck.yRot += Mth.clamp(headYaw, -1, 1) * 0.45F * free * flip;
        this.head.yRot += Mth.clamp(headYaw, -1, 1) * 0.5F * free * flip;
        this.head.xRot += Mth.clamp(headPitch, -0.7F, 0.7F) * 0.7F * free * flip;
        // Tilts its head like a dog that hears something.
        this.head.zRot += twitch(age * 0.6F, 6) * 0.4F * (1 - scare) + scare * Mth.sin(age * 3.2F) * 0.07F;
        float open = scare * 34 + leap * 26 + crouch * 12 + attack * 24 + dig * 8 + Math.max(0, breath) * 5;
        this.jaw.xRot += open * DEG + scare * Mth.sin(age * 3.9F) * 0.06F;

        // It bends down until its open mouth is right in front of the camera.
        this.pelvis.y += scare * 8;
        this.pelvis.z += scare * 10;
        for (int i = 0; i < 2; i++) {
            this.thigh[i].xRot -= scare * 28 * DEG;
            this.shin[i].xRot += scare * 34 * DEG;
            this.hock[i].xRot -= scare * 10 * DEG;
        }
        this.abdomen.xRot += scare * 20 * DEG;
        this.chest.xRot += scare * 12 * DEG;
        this.neck.xRot -= scare * 4 * DEG;
        this.head.xRot -= scare * 24 * DEG;

        // Belly to the wall, head up. Upside down on the ceiling.
        this.root.xRot -= wall * 90 * DEG;
        this.root.z -= wall * 9.6F;
        this.root.y -= wall * 20;
        this.root.zRot += ceiling * Mth.PI;
        this.root.y -= ceiling * HEIGHT;
    }

    /** Not while it holds on to a wall or a ceiling under water. */
    @Override
    protected float swimWeight(MaulerEntity entity, float partialTick) {
        return super.swimWeight(entity, partialTick) * (1 - entity.onWall(partialTick)) * (1 - entity.onCeiling(partialTick));
    }

    /** Like a dog: the back is level and the head stays up, the arms dig through the water in turns, the hind legs kick. */
    @Override
    protected void stroke(MaulerEntity entity, float swim, float phase, float power, float partial) {
        float arms = swim * (1 - Math.max(0, entity.attackAnim - partial) / 10);
        float paddle = phase * 1.5F;
        this.pelvis.xRot += 26 * DEG * swim;
        this.neck.xRot -= 24 * DEG * swim;
        this.pelvis.zRot += Mth.sin(paddle) * 0.07F * power * swim;
        this.pelvis.y -= Math.abs(Mth.cos(paddle)) * 2.5F * power * swim;
        for (int i = 0; i < 2; i++) {
            float k = i == 0 ? 1 : -1;
            float p = paddle + i * Mth.PI;
            float fold = Math.max(0, -Mth.sin(p)) * power;
            this.arm[i].xRot = to(this.arm[i].xRot, -92 - Mth.cos(p) * 42 * power, arms);
            this.arm[i].zRot = to(this.arm[i].zRot, -k * 8, arms);
            this.fore[i].xRot = to(this.fore[i].xRot, -16 - fold * 58, arms);
            this.hand[i].xRot = to(this.hand[i].xRot, -8 + fold * 30, arms);
            float kick = Mth.cos(p + 0.6F) * power * swim;
            this.thigh[i].xRot += 0.1F * swim + kick * 0.6F;
            this.shin[i].xRot += Math.max(0, -Mth.sin(p)) * 0.6F * power * swim;
            this.paw[i].xRot += 0.7F * swim;
        }
    }

    @Override
    protected void arrive(float climb, float drop, float land, float age) {
        if (climb <= 0) return;
        for (int side = 0; side < 2; side++) {
            this.arm[side].xRot = to(this.arm[side].xRot, -160 + claw(age * 1.5F, side) * 26, climb);
            this.fore[side].xRot = to(this.fore[side].xRot, -20 - claw(age * 1.5F, side) * 18, climb);
        }
        this.jaw.xRot += climb * 24 * DEG;
    }

    @Override
    protected LyingPoses.Death death() {
        return LyingPoses.MAULER;
    }
}
