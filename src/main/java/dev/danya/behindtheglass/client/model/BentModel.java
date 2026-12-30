package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.BentEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class BentModel extends HauntModel<BentEntity> {
    private static final String[] LIMBS = {"fl", "fr", "bl", "br"};
    private static final float[] PHASE = {0, Mth.PI, Mth.PI * 0.85F, -Mth.PI * 0.15F};

    private final ModelPart body, chest, abdomen, neck1, neck2, head, jaw, tongue, tongue2, hair;
    private final ModelPart[] upper = new ModelPart[4];
    private final ModelPart[] lower = new ModelPart[4];

    public BentModel(ModelPart whole) {
        super(whole);
        this.body = this.part("body");
        this.chest = this.part("chest");
        this.abdomen = this.part("abdomen");
        this.neck1 = this.part("neck1");
        this.neck2 = this.part("neck2");
        this.head = this.part("head");
        this.jaw = this.part("jaw");
        this.tongue = this.part("tongue");
        this.tongue2 = this.part("tongue2");
        this.hair = this.part("hair");
        for (int i = 0; i < 4; i++) {
            this.upper[i] = this.part("up_" + LIMBS[i]);
            this.lower[i] = this.part("lo_" + LIMBS[i]);
        }
    }

    @Override
    protected void animate(BentEntity entity, float swing, float amount, float age, float partial, float headYaw, float headPitch) {
        float cling = blend(entity, partial, Action.CLING);
        float windup = blend(entity, partial, Action.WINDUP);
        float charge = blend(entity, partial, Action.CHARGE);
        float stunned = blend(entity, partial, Action.STUNNED);
        float scare = blend(entity, partial, Action.SCARE);
        float attack = Math.max(0, entity.attackAnim - partial) / 10;
        float breath = Mth.sin(age * 0.13F);
        float rage = Math.max(windup, Math.max(charge, scare));

        float gait = swing * 1.25F;
        float run = amount * (1 - cling) * (1 - stunned);
        this.body.y += breath * 0.5F - Math.abs(Mth.sin(gait)) * run * 2.2F + windup * 5 + stunned * 7;
        this.body.zRot += Mth.sin(gait) * run * 0.09F + stunned * 0.2F;
        this.body.xRot += Mth.cos(gait) * run * 0.07F;
        this.chest.xRot += breath * 0.03F;
        this.abdomen.xRot += breath * 0.05F - charge * 0.1F;

        for (int i = 0; i < 4; i++) {
            float k = i % 2 == 0 ? 1 : -1;
            float front = i < 2 ? 1 : -1;
            float step = Mth.sin(gait + PHASE[i]);
            float lift = Math.max(0, Mth.cos(gait + PHASE[i])) * run;
            this.upper[i].yRot += step * run * 0.62F * -k;
            this.upper[i].zRot -= k * lift * 0.35F;
            this.lower[i].zRot += k * lift * 0.5F;
            // Crouching before the charge: the elbows go up.
            this.upper[i].zRot -= k * (windup * 0.22F + stunned * 0.3F);
            this.lower[i].zRot += k * (windup * 0.3F + stunned * 0.42F);
            // Fingers search for grip while it waits.
            this.lower[i].zRot += twitch(age, i + 3) * 0.12F * (1 - run);
            this.upper[i].yRot += twitch(age, i + 11) * 0.1F * front * (1 - run);
        }

        float look = Mth.clamp(headYaw, -1, 1);
        this.neck1.yRot += look * 0.35F + Mth.sin(age * 0.09F) * 0.08F;
        this.neck2.yRot += look * 0.35F;
        this.head.yRot += look * 0.3F + twitch(age, 2) * 0.4F * (1 - charge);
        this.head.xRot += Mth.clamp(headPitch, -0.7F, 0.7F) * 0.7F * (1 - cling);
        this.head.zRot += twitch(age, 8) * 0.9F * (1 - charge) + scare * Mth.sin(age * 3.1F) * 0.12F + stunned * Mth.sin(age * 0.5F) * 0.5F;

        this.jaw.xRot -= (rage * 38 + attack * 25 + breath * 3 + cling * 12) * DEG + rage * Mth.sin(age * 3.3F) * 0.07F;
        this.tongue.xRot += Mth.sin(age * 0.2F) * 0.14F + rage * Mth.sin(age * 1.7F) * 0.3F;
        this.tongue2.xRot += Mth.sin(age * 0.2F - 0.8F) * 0.25F;
        this.hair.xRot += run * 0.5F + Mth.sin(age * 0.08F) * 0.05F;

        // Jumpscare: rears up until its face is level with yours.
        this.root.xRot -= scare * 34 * DEG;
        this.root.y -= scare * 31;
                this.neck1.xRot += scare * 14 * DEG;
        this.neck2.xRot += scare * 10 * DEG;
        this.upper[0].yRot -= scare * 0.9F;
        this.upper[1].yRot += scare * 0.9F;

        // On the wall: back to the bricks, head down, neck bent so that the face looks in through the glass.
        if (cling > 0) {
            this.root.xRot = to(this.root.xRot, -90, cling);
            this.root.zRot = to(this.root.zRot, 180, cling);
            this.root.y = Mth.lerp(cling, this.root.y, 24 - 58 - (entity.getLookHeight() - 1.03F) * UNITS);
            this.tongue.zScale = Mth.lerp(cling, 1, 0.4F);
            this.tongue2.zScale = Mth.lerp(cling, 1, 0.5F);
            this.root.z = Mth.lerp(cling, this.root.z, -14.5F);
            this.neck1.xRot += cling * 8 * DEG;
            this.neck2.xRot += cling * 34 * DEG;
            this.head.xRot += cling * 46 * DEG;
            this.hair.yScale = Mth.lerp(cling, 1, 0.45F);
        }
    }

    /** Rows with both front limbs at once, and the back ones follow. */
    @Override
    protected void stroke(BentEntity entity, float swim, float phase, float power, float partial) {
        for (int i = 0; i < 4; i++) {
            float k = i % 2 == 0 ? 1 : -1;
            float p = phase * 1.2F - (i < 2 ? 0 : 1.2F);
            float pull = Math.max(0, Mth.sin(p)) * power * swim;
            float fold = Math.max(0, -Mth.sin(p)) * power * swim;
            this.upper[i].xRot -= Mth.cos(p) * 0.75F * power * swim;
            this.upper[i].zRot += k * (0.2F * swim + pull * 0.3F);
            this.lower[i].zRot += k * (fold * 0.45F - pull * 0.55F - 0.25F * swim);
        }
        float glide = Mth.sin(phase * 1.2F) * power * swim;
        this.body.xRot += glide * 0.12F;
        this.body.y -= glide * 2.5F;
        this.abdomen.xRot -= Mth.sin(phase * 1.2F - 0.9F) * 0.2F * power * swim;
        this.hair.xRot += swim * 0.4F;
    }

    @Override
    protected void arrive(float climb, float drop, float land, float age) {
        this.arriveLevel(climb, drop, land);
        // The front hands look for something to hold on to.
        for (int i = 0; i < 2; i++) this.upper[i].yRot += claw(age, i) * 0.5F * (climb + drop);
    }

    @Override
    protected LyingPoses.Death death() {
        return LyingPoses.BENT;
    }
}
