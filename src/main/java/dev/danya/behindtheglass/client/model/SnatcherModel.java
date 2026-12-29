package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.SnatcherEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class SnatcherModel extends HauntModel<SnatcherEntity> {
    private static final int LEGS = 6;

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
        this.pose(swing, amount, age, headYaw, headPitch, entity.hunch(partial), entity.wings(partial), beat, Mth.clamp(beat / 6, 0, 1), swoop, hold, scare,
                blend(entity, partial, Action.WINDUP), Math.max(0, entity.attackAnim - partial) / 10);
    }

    void pose(float swing, float amount, float age, float headYaw, float headPitch, float hunch, float wings, float beat, float air, float swoop, float hold, float scare, float windup, float attack) {
        float breath = Mth.sin(age * 0.09F);
        // The beat goes down at the start, together with the sound.
        float flap = Mth.cos(beat * Mth.TWO_PI / SnatcherEntity.BEAT_TICKS);
        float ground = 1 - air;
        float walk = amount * ground;
        hunch *= ground;

        this.body.y += breath * 0.6F * ground + hunch * 13 + windup * 7 - Mth.sin(beat * Mth.TWO_PI / SnatcherEntity.BEAT_TICKS) * air * 2.5F;
        this.body.xRot += (scare * -16 - windup * 12 + swoop * 14 - hold * 8 + walk * 6) * DEG;
        this.body.zRot += Mth.sin(swing * 0.5F) * walk * 0.05F;
        this.abdomen.xRot += (breath * 2 - swoop * 14 + hold * 18 - hunch * 14) * DEG;

        for (int i = 0; i < LEGS; i++) {
            int row = i % 3;
            float side = i < 3 ? 1 : -1;
            // Three legs are always on the ground: front and back of one side, the middle one of the other.
            float phase = swing * 0.95F + ((row == 1) == (side > 0) ? 0 : Mth.PI);
            float lift = Math.max(0, Mth.cos(phase)) * walk;
            this.leg[i].y += hunch * 13 + windup * 7;
            this.leg[i].yRot += side * Mth.sin(phase) * walk * 0.42F;
            this.up[i].xRot -= (hunch * 28 + windup * 16 + lift * 24) * DEG;
            this.lo[i].xRot += (hunch * 17 + windup * 10 + lift * 14) * DEG;
            float tremble = twitch(age, 5 + i) * 0.12F * (1 - amount);
            this.up[i].xRot += tremble;

            // In the air they hang down and trail behind, slightly out of step.
            float sway = Mth.sin(age * 0.17F + i * 1.3F) * 5;
            float trail = row == 0 ? 6 : row == 1 ? 0 : -8;
            this.up[i].xRot = to(this.up[i].xRot, -20 + sway + trail, air);
            this.lo[i].xRot = to(this.lo[i].xRot, 20 - sway * 1.4F, air);
            // Reaching for somebody, then closed around them like a cage.
            float reach = swoop * air * (row == 2 ? 0.3F : 1);
            this.up[i].xRot -= reach * 26 * DEG;
            this.up[i].xRot = to(this.up[i].xRot, -40, hold);
            this.lo[i].xRot = to(this.lo[i].xRot, 58 + Mth.sin(age * 0.5F + i) * 3, hold);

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
        return super.swimWeight(entity, partialTick) * (1 - Mth.clamp(entity.beat(partialTick) / 6, 0, 1));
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
}
