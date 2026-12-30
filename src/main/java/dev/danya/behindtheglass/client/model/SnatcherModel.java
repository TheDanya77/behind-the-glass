package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.SnatcherEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class SnatcherModel extends HauntModel<SnatcherEntity> {
    private static final int LEGS = 6;
    /** Hip and knee in flight, in degrees: front, middle and back legs. */
    private static final float[] FOLD_UP = {-98, -84, -66};
    private static final float[] FOLD_LO = {122, 112, 76};

    private final ModelPart body, abdomen, neck, head, jaw, beard;
    private final ModelPart[] leg = new ModelPart[LEGS], up = new ModelPart[LEGS], lo = new ModelPart[LEGS];
    private final ModelPart[] wing = new ModelPart[2], tip = new ModelPart[2], feeler = new ModelPart[2];

    public SnatcherModel(ModelPart whole) {
        super(whole);
        this.body = this.part("body");
        this.abdomen = this.part("abdomen");
        this.neck = this.part("neck");
        this.head = this.part("head");
        this.jaw = this.part("jaw");
        this.beard = this.part("beard");
        for (int i = 0; i < LEGS; i++) {
            this.leg[i] = this.part("leg_" + i);
            this.up[i] = this.part("up_" + i);
            this.lo[i] = this.part("lo_" + i);
        }
        for (int i = 0; i < 2; i++) {
            String side = i == 0 ? "l" : "r";
            this.wing[i] = this.part("wing_" + side);
            this.tip[i] = this.part("tip_" + side);
            this.feeler[i] = this.part("feeler_" + side);
        }
    }

    @Override
    protected void animate(SnatcherEntity entity, float swing, float amount, float age, float partial, float headYaw, float headPitch) {
        float scare = blend(entity, partial, Action.SCARE);
        float hold = blend(entity, partial, Action.LIFT);
        float swoop = blend(entity, partial, Action.CHARGE, Action.FLEE);
        float beat = entity.beat(partial);
        this.pose(swing, amount, age, headYaw, headPitch, entity.hunch(partial), entity.wings(partial), beat, entity.air(partial), swoop, blend(entity, partial, Action.CHARGE), hold, scare,
                blend(entity, partial, Action.WINDUP), Math.max(0, entity.attackAnim - partial) / 10);
    }

    void pose(float swing, float amount, float age, float headYaw, float headPitch, float hunch, float wings, float beat, float air, float swoop, float reach, float hold, float scare, float windup, float attack) {
        float breath = Mth.sin(age * 0.09F);
        // The beat goes down at the start, together with the sound.
        float flap = Mth.cos(beat * Mth.TWO_PI / SnatcherEntity.BEAT_TICKS);
        float ground = 1 - air;
        float walk = amount * ground;
        hunch *= ground;

        float bob = -Mth.sin(beat * Mth.TWO_PI / SnatcherEntity.BEAT_TICKS) * air * 2.5F;
        // On open wings and nothing else to do: the feet look for the ground.
        float landing = Mth.clamp(1 - swoop - hold - windup, 0, 1);

        this.body.y += breath * 0.6F * ground + hunch * 13 + windup * 7 + bob;
        this.body.xRot += (scare * -16 - windup * 12 + swoop * 14 - hold * 8 + walk * 6) * DEG;
        this.body.zRot += Mth.sin(swing * 0.5F) * walk * 0.05F;
        this.abdomen.xRot += (breath * 2 - swoop * 14 + hold * 18 - hunch * 14) * DEG;

        for (int i = 0; i < LEGS; i++) {
            int row = i % 3;
            float side = i < 3 ? 1 : -1;
            // Three legs are always on the ground: front and back of one side, the middle one of the other.
            float phase = swing * 0.95F + ((row == 1) == (side > 0) ? 0 : Mth.PI);
            float lift = Math.max(0, Mth.cos(phase)) * walk;
            this.leg[i].y += hunch * 13 + windup * 7 + bob;
            this.leg[i].yRot += side * Mth.sin(phase) * walk * 0.42F;
            this.up[i].xRot -= (hunch * 28 + windup * 16 + lift * 24) * DEG;
            this.lo[i].xRot += (hunch * 17 + windup * 10 + lift * 14) * DEG;
            float tremble = twitch(age, 5 + i) * 0.12F * (1 - amount);
            this.up[i].xRot += tremble;

            // In the air they are folded like those of an insect, knees up. Every beat of the wings shakes them,
            // from the front to the back, and each one also moves on its own.
            float kick = Mth.sin((beat - 2 - row * 1.6F) * Mth.TWO_PI / SnatcherEntity.BEAT_TICKS);
            float sway = Mth.sin(age * 0.17F + i * 1.3F);
            float knee = FOLD_UP[row] + kick * 8 + sway * 6;
            float shin = FOLD_LO[row] - kick * 15 - sway * 11;
            // Open claws in front of somebody, and the back legs stay behind.
            float grasp = row == 2 ? 0 : reach;
            knee = Mth.lerp(grasp, knee, -82 + sway * 5);
            shin = Mth.lerp(grasp, shin, 38 + kick * 9);
            knee = Mth.lerp(landing, knee, -52 + sway * 3);
            shin = Mth.lerp(landing, shin, 58 + kick * 6);
            // Closed around them like a cage. It pulls tighter with every beat.
            knee = Mth.lerp(hold, knee, -60 + kick * 4);
            shin = Mth.lerp(hold, shin, 94 + kick * 7);
            this.up[i].xRot = to(this.up[i].xRot, knee, air);
            this.lo[i].xRot = to(this.lo[i].xRot, shin, air);
            // The front ones point forward, the back ones trail behind.
            this.leg[i].yRot += side * (row == 0 ? 14 : row == 2 ? -20 : 0) * DEG * air * (1 - hold) * (1 - landing);

            if (row != 0) continue;
            // The front legs hit and frame the face in a jumpscare.
            float blow = scare * (0.85F + 0.15F * Mth.sin(age * 2.4F + i)) + attack;
            this.leg[i].yRot = Mth.lerp(Math.min(1, blow), this.leg[i].yRot, -side * 22 * DEG);
            this.up[i].xRot -= Math.min(1, blow) * 88 * DEG;
            this.lo[i].xRot += Math.min(1, blow) * 28 * DEG;
        }

        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1;
            float shiver = twitch(age * 1.7F, 40 + i) * 0.09F * (1 - wings);
            float spread = 44 + flap * 40 * air + scare * (8 + Mth.sin(age * 2.9F) * 6);
            this.wing[i].xRot = Mth.lerp(wings, this.wing[i].xRot + shiver, (-24 - flap * 8 * air) * DEG);
            this.wing[i].zRot = Mth.lerp(wings, this.wing[i].zRot, side * spread * DEG);
            this.wing[i].yRot = wings * side * -14 * DEG;
            // The end follows later, like cloth.
            this.tip[i].zRot = side * Mth.cos((beat - 2) * Mth.TWO_PI / SnatcherEntity.BEAT_TICKS) * air * -20 * DEG;
            this.feeler[i].xRot += (twitch(age, 60 + i) * 0.5F + Mth.sin(age * 0.13F + i * 2) * 0.12F) - scare * 0.4F;
            this.feeler[i].zRot += side * scare * 0.5F;
        }

        float free = 1 - scare;
        this.neck.yRot += Mth.clamp(headYaw, -1, 1) * 0.5F * free;
        this.head.yRot += Mth.clamp(headYaw, -1, 1) * 0.4F * free;
        this.neck.xRot += (hold * 34 + swoop * 6 - hunch * 6 + scare * 10) * DEG;
        this.head.xRot += Mth.clamp(headPitch, -0.7F, 0.7F) * 0.7F * free * (1 - hold) + (hold * 20 + scare * 8) * DEG;
        this.head.zRot += twitch(age * 0.7F, 9) * 0.35F * free + scare * Mth.sin(age * 3.1F) * 0.08F;
        this.jaw.xRot += (scare * 44 + attack * 26 + windup * 34 + Math.max(0, breath) * 5) * DEG + scare * Mth.sin(age * 4.1F) * 0.08F;
        this.beard.xRot += (swoop * 38 + breath * 3 + walk * Mth.sin(swing) * 6) * DEG;
    }

    @Override
    protected float swimWeight(SnatcherEntity entity, float partialTick) {
        return super.swimWeight(entity, partialTick) * (1 - entity.air(partialTick));
    }

    /** Like a jellyfish: all legs open slowly and close at once, and that pushes it forward. */
    @Override
    protected void stroke(SnatcherEntity entity, float swim, float phase, float power, float partial) {
        float legs = swim * (1 - Math.max(0, entity.attackAnim - partial) / 10);
        float push = 0;
        for (int i = 0; i < LEGS; i++) {
            int row = i % 3;
            float open = open(phase - row * 0.35F) * power;
            push += (1 - open) / LEGS;
            this.leg[i].y += swim * 15;
            this.up[i].xRot = to(this.up[i].xRot, -14 - open * 62, legs);
            this.lo[i].xRot = to(this.lo[i].xRot, 34 - open * 16, legs);
        }
        this.body.y += swim * (15 - push * 4);
        this.body.xRot += (12 - push * 8) * DEG * swim;
        this.abdomen.xRot += (push * 20 - 6) * DEG * swim;
        for (int i = 0; i < 2; i++) this.tip[i].zRot += (i == 0 ? 1 : -1) * Mth.sin(phase + 1) * 0.08F * swim;
        this.beard.xRot += (0.5F + push * 0.3F) * swim;
    }

    /** 0..1. Opens during the first two thirds and closes in the last one. */
    private static float open(float phase) {
        float t = Mth.positiveModulo(phase / Mth.TWO_PI, 1);
        return t < 0.66F ? Mth.sin(t / 0.66F * Mth.HALF_PI) : Mth.cos((t - 0.66F) / 0.34F * Mth.HALF_PI);
    }

    @Override
    protected void arrive(float climb, float drop, float land, float age) {
        this.arriveLevel(climb, drop, land);
    }

    @Override
    protected LyingPoses.Death death() {
        return LyingPoses.SNATCHER;
    }
}
