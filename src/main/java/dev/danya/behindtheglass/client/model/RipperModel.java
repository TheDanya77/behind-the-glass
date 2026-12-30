package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.RipperEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class RipperModel extends HauntModel<RipperEntity> {
    private static final String[] LIMBS = {"fl", "fr", "ml", "mr", "bl", "br"};
    /** Two groups of three legs, slightly out of step. */
    private static final float[] PHASE = {0, Mth.PI, Mth.PI * 1.1F, Mth.PI * 0.1F, Mth.PI * 0.2F, Mth.PI * 1.2F};
    /** Height of the hitbox in model units: on the ceiling the feet are at its top. */
    private static final float HEIGHT = 0.95F * UNITS;

    private final ModelPart body, chest, abdomen, neck, head, jawL, jawR, tongue;
    private final ModelPart[] upper = new ModelPart[6];
    private final ModelPart[] lower = new ModelPart[6];
    private final ModelPart[] hand = new ModelPart[6];

    public RipperModel(ModelPart whole) {
        super(whole);
        this.body = this.part("body");
        this.chest = this.part("chest");
        this.abdomen = this.part("abdomen");
        this.neck = this.part("neck");
        this.head = this.part("head");
        this.jawL = this.part("jaw_l");
        this.jawR = this.part("jaw_r");
        this.tongue = this.part("tongue");
        for (int i = 0; i < 6; i++) {
            this.upper[i] = this.part("up_" + LIMBS[i]);
            this.lower[i] = this.part("lo_" + LIMBS[i]);
            this.hand[i] = this.part("hand_" + LIMBS[i]);
        }
    }

    @Override
    protected void animate(RipperEntity entity, float swing, float amount, float age, float partial, float headYaw, float headPitch) {
        this.pose(swing, amount, age, headYaw, headPitch, blend(entity, partial, Action.DIG), blend(entity, partial, Action.SCARE),
                Math.max(0, entity.attackAnim - partial) / 10, entity.hunch(partial), entity.onWall(partial), entity.onCeiling(partial));
    }

    void pose(float swing, float amount, float age, float headYaw, float headPitch, float dig, float scare, float attack, float narrow, float wall, float ceiling) {
        float breath = Mth.sin(age * 0.17F);
        float gait = swing * 1.5F;
        float run = amount * (1 - dig) * (1 - scare);

        this.body.y += breath * 0.4F - Math.abs(Mth.sin(gait)) * run * 1.6F;
        this.body.zRot += Mth.sin(gait) * run * 0.07F;
        this.abdomen.yRot += Mth.sin(gait) * run * 0.16F;
        this.abdomen.xRot += breath * 0.04F;
        this.chest.yRot -= Mth.sin(gait) * run * 0.08F;

        for (int i = 0; i < 6; i++) {
            float k = i % 2 == 0 ? 1 : -1;
            float step = Mth.sin(gait + PHASE[i]);
            float lift = Math.max(0, Mth.cos(gait + PHASE[i])) * run;
            this.upper[i].yRot += step * run * 0.55F * -k;
            // Between two walls the elbows go up instead of out.
            this.upper[i].zRot -= k * (lift * 0.35F + narrow * 0.62F);
            this.lower[i].zRot += k * (lift * 0.5F + narrow * 0.62F);
            this.lower[i].zRot += twitch(age, i + 5) * 0.12F * (1 - run);
        }
        // Standing up for the jumpscare: the other four legs stretch down to the floor.
        for (int i = 2; i < 6; i++) {
            float k = i % 2 == 0 ? 1 : -1;
            this.upper[i].zRot += k * scare * (i < 4 ? 1.55F : 1.15F);
            this.lower[i].zRot -= k * scare * (i < 4 ? 1.7F : 1.1F);
            if (i < 4) this.upper[i].xRot += scare * 0.6F;
        }
        // The two blades take turns.
        for (int i = 0; i < 2; i++) {
            float k = i == 0 ? 1 : -1;
            float blow = Mth.sin(age * 1.5F + i * Mth.PI);
            this.upper[i].yRot -= k * dig * (0.75F + blow * 0.5F);
            this.upper[i].zRot -= k * dig * (0.3F + blow * 0.35F);
            this.lower[i].zRot += k * dig * (0.2F - blow * 0.5F);
            this.hand[i].xRot -= dig * 0.5F;
            this.upper[i].yRot -= k * scare * 0.7F;
            this.upper[i].zRot -= k * scare * (0.55F + Mth.sin(age * 2.3F + i) * 0.08F);
            this.lower[i].zRot -= k * scare * 0.45F;
            this.upper[i].yRot -= k * attack * 0.9F;
        }
        this.body.xRot += dig * Mth.sin(age * 1.5F) * 0.05F;

        // Upside down the head has to turn the other way.
        float flip = 1 - 2 * ceiling;
        this.neck.yRot += Mth.clamp(headYaw, -1, 1) * 0.5F * flip * (1 - wall);
        this.head.yRot += Mth.clamp(headYaw, -1, 1) * 0.4F * flip * (1 - wall) + twitch(age, 2) * 0.3F * (1 - scare);
        this.head.xRot += Mth.clamp(headPitch, -0.7F, 0.7F) * 0.7F * flip * (1 - wall) - wall * 0.35F;
        this.head.zRot += twitch(age, 9) * 0.8F * (1 - scare) + scare * Mth.sin(age * 3.3F) * 0.1F;

        float open = scare * 40 + attack * 30 + dig * 10 + (breath + 1) * 2 + Math.abs(twitch(age, 14)) * 22;
        this.jawL.yRot -= (open + scare * Mth.sin(age * 3.7F) * 5) * DEG;
        this.jawR.yRot += (open - scare * Mth.sin(age * 3.1F) * 5) * DEG;
        this.tongue.xRot += Mth.sin(age * 0.23F) * 0.12F + scare * Mth.sin(age * 1.9F) * 0.3F;

        // Jumpscare: rears up until the open face is level with yours.
        this.root.xRot -= scare * 38 * DEG;
        this.root.y -= scare * 20;
        this.neck.xRot += scare * 16 * DEG;
        this.head.xRot += scare * 20 * DEG;

        // Belly to the wall, head up.
        this.root.xRot -= wall * 90 * DEG;
        this.root.z -= wall * 9.6F;
        this.root.y -= wall * 14;
        this.root.zRot += ceiling * Mth.PI;
        this.root.y -= ceiling * HEIGHT;
    }

    /** Not while it holds on to a wall or a ceiling under water. */
    @Override
    protected float swimWeight(RipperEntity entity, float partialTick) {
        return super.swimWeight(entity, partialTick) * (1 - entity.onWall(partialTick)) * (1 - entity.onCeiling(partialTick));
    }

    /** Winds through the water like a snake. The blades pull in turns, the other legs trail behind. */
    @Override
    protected void stroke(RipperEntity entity, float swim, float phase, float power, float partial) {
        float wave = phase * 1.3F;
        this.chest.yRot += Mth.sin(wave) * 0.22F * power * swim;
        this.neck.yRot -= Mth.sin(wave) * 0.2F * power * swim;
        this.abdomen.yRot += Mth.sin(wave - 1) * 0.42F * power * swim;
        this.body.yRot -= Mth.sin(wave) * 0.12F * power * swim;
        this.body.zRot += Mth.cos(wave) * 0.1F * power * swim;
        for (int i = 0; i < 6; i++) {
            float k = i % 2 == 0 ? 1 : -1;
            float p = wave + (i % 2) * Mth.PI;
            if (i < 2) {
                float pull = Math.max(0, Mth.sin(p)) * power * swim;
                float fold = Math.max(0, -Mth.sin(p)) * power * swim;
                this.upper[i].xRot -= Mth.cos(p) * 0.8F * power * swim;
                this.upper[i].zRot += k * pull * 0.3F;
                this.lower[i].zRot += k * (fold * 0.4F - pull * 0.6F);
            } else {
                int row = i / 2;
                this.upper[i].xRot += ((row == 1 ? 0.75F : 1) + Mth.sin(p - row * 0.9F) * 0.24F * power) * swim;
                this.upper[i].zRot += k * 0.3F * swim;
                this.lower[i].zRot -= k * (0.9F + Mth.sin(p - row * 0.9F - 0.7F) * 0.2F * power) * swim;
            }
        }
    }

    @Override
    protected void arrive(float climb, float drop, float land, float age) {
        this.arriveLevel(climb, drop, land);
        // The front hands look for something to hold on to.
        for (int i = 0; i < 2; i++) this.upper[i].yRot += claw(age, i) * 0.5F * (climb + drop);
    }

    @Override
    protected LyingPoses.Death death() {
        return LyingPoses.RIPPER;
    }
}
