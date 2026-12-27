package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.KnockerEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class KnockerModel extends HauntModel<KnockerEntity> {
    private final ModelPart pelvis, chest, neck, head, doorL, doorR, inner, innerHead, innerJaw, innerArmL, innerArmR, armR, foreR, armL, foreL, handL;
    private final ModelPart thighL, thighR, shinL, shinR;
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
        for (int i = 0; i < 4; i++) this.fingers[i] = this.part("kf" + i + "_l");
    }

    @Override
    protected void animate(KnockerEntity entity, float swing, float amount, float age, float partial, float headYaw, float headPitch) {
        float knock = blend(entity, partial, Action.KNOCK);
        float hunt = blend(entity, partial, Action.HUNT, Action.SQUEEZE);
        float scare = blend(entity, partial, Action.SCARE);
        float hunch = entity.hunch(partial);
        float attack = Math.max(0, entity.attackAnim - partial) / 10;
        float breath = Mth.sin(age * 0.06F);

        // Heavy, limping walk.
        float gait = swing * 0.62F;
        this.pelvis.y -= Math.abs(Mth.sin(gait)) * amount * 2;
        this.pelvis.zRot += Mth.sin(gait) * amount * 0.09F;
        this.thighL.xRot += Mth.cos(gait) * amount * 0.7F;
        this.thighR.xRot -= Mth.cos(gait) * amount * 0.7F;
        this.shinL.xRot += Math.max(0, Mth.sin(gait)) * amount * 0.6F;
        this.shinR.xRot += Math.max(0, -Mth.sin(gait)) * amount * 0.6F;

        this.chest.xRot += (hunch * 24 + breath * 1.5F) * DEG;
        this.chest.yRot += Mth.clamp(headYaw, -0.6F, 0.6F) * 0.5F + Mth.sin(gait) * amount * 0.1F;
        this.neck.xRot += breath * 0.03F;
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
        this.foreR.xRot = to(this.foreR.xRot, -44, knock);
        this.foreR.xRot += knock * Mth.sin(attack * Mth.PI * 3) * 0.55F;
        this.armR.xRot -= (hunt + scare) * Mth.sin(attack * Mth.PI) * 1.5F;
        this.armL.xRot -= Mth.cos(gait) * amount * 0.35F + hunt * 0.35F;
        this.foreL.xRot -= hunt * 0.3F;
        this.armR.zRot += scare * 24 * DEG;
        this.armL.zRot -= scare * 20 * DEG;
        this.handL.zRot += twitch(age, 4) * 0.2F;
        for (int i = 0; i < 4; i++) this.fingers[i].xRot += Mth.sin(age * 0.17F + i * 0.9F) * 0.2F;
    }
}
