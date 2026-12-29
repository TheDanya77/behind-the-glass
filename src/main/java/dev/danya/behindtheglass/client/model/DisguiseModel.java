package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.MimicEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** The body of a player. It moves like the real one, until it grows and falls apart. */
public class DisguiseModel extends PlayerModel<MimicEntity> {
    private static final float LEG_LENGTH = 12;

    public DisguiseModel(ModelPart root, boolean slim) {
        super(root, slim);
    }

    @Override
    public void setupAnim(MimicEntity entity, float swing, float amount, float age, float headYaw, float headPitch) {
        // The vanilla model sets only some of these again.
        ModelPart[] parts = {this.head, this.body, this.rightArm, this.leftArm, this.rightLeg, this.leftLeg};
        for (ModelPart part : parts) part.resetPose();
        super.setupAnim(entity, swing, amount, age, headYaw, headPitch);
        float time = entity.transformTime(age - entity.tickCount);
        if (time > 0) this.transform(parts, time, age);
        this.hat.copyFrom(this.head);
        this.jacket.copyFrom(this.body);
        this.rightSleeve.copyFrom(this.rightArm);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightPants.copyFrom(this.rightLeg);
        this.leftPants.copyFrom(this.leftLeg);
    }

    private void transform(ModelPart[] parts, float time, float age) {
        float grow = grow(time);
        float shed = shed(time);
        // A shiver at first, cramps later.
        float cramp = Mth.clamp((time - 18) / 10, 0, 1) * 0.05F + grow * 0.16F;
        this.head.zRot = Mth.sin(time * 0.9F) * 0.12F * Mth.clamp(time / 6, 0, 1) + Mth.sin(age * 3.3F) * cramp;

        float legs = 1 + grow * 0.65F;
        float up = LEG_LENGTH * (legs - 1);
        this.rightLeg.yScale = this.leftLeg.yScale = legs;
        this.body.yScale = 1 + grow * 0.25F;
        this.rightArm.yScale = this.leftArm.yScale = 1 + grow * 0.95F;
        for (ModelPart part : parts) part.y -= up;
        this.head.y -= grow * 9;
        this.rightArm.y -= grow * 2;
        this.leftArm.y -= grow * 2;
        this.rightArm.zRot += grow * 0.75F + Mth.sin(age * 2.7F) * cramp;
        this.leftArm.zRot -= grow * 0.75F - Mth.sin(age * 3.1F) * cramp;
        this.rightArm.xRot += Mth.sin(age * 2.2F) * cramp;
        this.leftArm.xRot += Mth.cos(age * 2.4F) * cramp;
        this.body.xRot += Mth.sin(age * 1.9F) * cramp * 0.4F;
        if (shed <= 0) return;

        // Every piece flies off in its own direction, falls and shrinks.
        for (int i = 0; i < parts.length; i++) {
            float angle = i * 2.4F + 0.7F;
            float out = shed * (i == 1 ? 7 : 15);
            parts[i].x += Mth.cos(angle) * out;
            parts[i].z += Mth.sin(angle) * out;
            parts[i].y += shed * shed * 34 - shed * 9;
            parts[i].xRot += shed * (1.6F + i * 0.3F);
            parts[i].zRot += shed * (i % 2 == 0 ? 1.9F : -1.9F);
            float size = 1 - shed * shed;
            parts[i].xScale *= size;
            parts[i].yScale *= size;
            parts[i].zScale *= size;
        }
    }

    /** 0..1, in jerks and not evenly. */
    public static float grow(float time) {
        float t = Mth.clamp((time - MimicEntity.GROW_AT) / (MimicEntity.SHED_AT - MimicEntity.GROW_AT + 4), 0, 1) * 4;
        float step = Mth.floor(t);
        float part = t - step;
        return Math.min(1, (step + (1 - (1 - part) * (1 - part) * (1 - part))) / 4);
    }

    public static float shed(float time) {
        return Mth.clamp((time - MimicEntity.SHED_AT) / (MimicEntity.TRANSFORM_TICKS - MimicEntity.SHED_AT), 0, 1);
    }
}
