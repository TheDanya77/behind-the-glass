package dev.danya.behindtheglass.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.HauntEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/** Shared helpers. All poses are written in code, on top of the rest pose from the geometry class. */
public abstract class HauntModel<T extends HauntEntity> extends HierarchicalModel<T> {
    protected static final float DEG = Mth.DEG_TO_RAD;
    /** Model units per block. */
    protected static final float UNITS = 32;
    private static final float LIFELESS_TICK = 30;

    private final ModelPart whole;
    protected final ModelPart root;
    private final ModelPart headPart;
    private final Map<String, ModelPart> lyingParts = new HashMap<>();
    private float crumbled;

    protected HauntModel(ModelPart whole) {
        this.whole = whole;
        this.root = whole.getChild("root");
        this.headPart = this.part("head");
    }

    @Override
    public ModelPart root() {
        return this.whole;
    }

    protected ModelPart part(String name) {
        return this.whole.getAllParts().filter(p -> p.hasChild(name)).findFirst().orElseThrow(() -> new IllegalStateException("No model part " + name)).getChild(name);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch) {
        this.whole.getAllParts().forEach(ModelPart::resetPose);
        float partialTick = age - entity.tickCount;
        this.crumbled = entity.crumbled(partialTick);
        float dying = entity.dying(partialTick);
        // A corpse does not breathe or twitch.
        if (dying > LIFELESS_TICK && this.falls()) age -= dying - LIFELESS_TICK;
        float speed = Math.min(limbSwingAmount, 1) * (1 - ramp(dying, 0, 6));
        float swim = this.swimWeight(entity, partialTick) * (1 - ramp(dying, 0, 30));
        this.animate(entity, limbSwing, speed * (1 - swim), age, partialTick, headYaw * DEG, headPitch * DEG);
        this.arrive(entity.climbing(partialTick), entity.dropping(partialTick), entity.landing(partialTick), age);
        if (dying > 0) this.die(entity, dying, age);
        if (swim <= 0) return;
        // Treads water slowly, and pulls harder the faster it is.
        this.stroke(entity, swim, age * 0.12F + limbSwing * 0.22F, 0.55F + 0.45F * speed, partialTick);
        this.swim(swim);
    }

    /** Upright for the jumpscare, otherwise the face would be in the wrong place. Whatever else needs the limbs also goes first. */
    protected float swimWeight(T entity, float partialTick) {
        return entity.swim(partialTick) * (1 - blend(entity, partialTick, Action.SCARE, Action.GLASS, Action.CLING, Action.KNOCK, Action.SLAM, Action.DIG,
                Action.WINDUP, Action.CHARGE, Action.STUNNED, Action.LIFT, Action.FLEE, Action.TRANSFORM));
    }

    /**
     * On top of the pose from animate(), each 0..1.
     *
     * @param climb digging itself out of the ground
     * @param drop hanging from a ceiling and falling
     * @param land crouching after the fall
     */
    protected void arrive(float climb, float drop, float land, float age) {}

    /** For those on many legs: head first out of the ground, and head first down from the ceiling. */
    protected void arriveLevel(float climb, float drop, float land) {
        this.root.xRot += (drop * 70 - climb * 65) * DEG;
        this.root.y += land * 7;
    }

    /**
     * Somebody who was killed gets weak, sinks to its knees and lies down. The body never turns over: every part moves
     * straight to its place in the lying pose, which was calculated so that nothing is inside the ground.
     *
     * @param time ticks since the last hit
     */
    protected void die(T entity, float time, float age) {
        LyingPoses.Death death = this.death();
        if (death == null) return;
        float knees = settle(time, 0, LyingPoses.KNEES_TICK);
        boolean kneels = death.joints()[0].kneeling() != null;
        float lie = kneels ? settle(time, LyingPoses.LIE_FROM_TICK, LyingPoses.LIE_TICK) : settle(time, LyingPoses.LEVEL_LIE_FROM_TICK, LyingPoses.LEVEL_LIE_TICK);
        for (int i = 0; i < death.joints().length; i++) {
            LyingPoses.Joint joint = death.joints()[i];
            if (kneels) move(this.lying(joint.part()), joint.kneeling(), knees);
            move(this.lying(joint.part()), joint.lying(), lie);
        }
        PartPose rest = this.root.getInitialPose();
        this.root.x = Mth.lerp(lie, this.root.x, rest.x);
        this.root.z = Mth.lerp(lie, this.root.z, rest.z);
        this.root.xRot = Mth.lerp(lie, this.root.xRot, rest.xRot);
        this.root.yRot = Mth.lerp(lie, this.root.yRot, rest.yRot);
        this.root.zRot = Mth.lerp(lie, this.root.zRot, rest.zRot);
        this.root.y = Mth.lerp(lie, this.root.y, rest.y) - lift(death.lift(), time / LyingPoses.LIFT_STEP);
    }

    /** Null for the Gallows, which has a death of its own. */
    @Nullable
    protected LyingPoses.Death death() {
        return null;
    }

    private ModelPart lying(String name) {
        return this.lyingParts.computeIfAbsent(name, this::part);
    }

    private static void move(ModelPart part, float[] pose, float weight) {
        part.x = Mth.lerp(weight, part.x, pose[0]);
        part.y = Mth.lerp(weight, part.y, pose[1]);
        part.z = Mth.lerp(weight, part.z, pose[2]);
        part.xRot = to(part.xRot, pose[3], weight);
        part.yRot = to(part.yRot, pose[4], weight);
        part.zRot = to(part.zRot, pose[5], weight);
    }

    private static float lift(float[] lift, float index) {
        int i = Math.min((int) index, lift.length - 1);
        return Mth.lerp(Math.min(index - i, 1), lift[i], lift[Math.min(i + 1, lift.length - 1)]);
    }

    /** Like ramp(), but even softer. build_deaths.py uses the same curve. */
    private static float settle(float value, float from, float to) {
        float t = Mth.clamp((value - from) / (to - from), 0, 1);
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    /** False for the Gallows, which has a death of its own. */
    protected boolean falls() {
        return true;
    }

    /** 0..1 between two moments, soft at both ends. */
    protected static float ramp(float value, float from, float to) {
        float t = Mth.clamp((value - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    public boolean isCrumbling() {
        return this.crumbled > 0;
    }

    /** While it crumbles, alpha is the threshold below which texels are already gone. */
    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay, int color) {
        super.renderToBuffer(stack, buffer, light, overlay, this.isCrumbling() ? FastColor.ARGB32.color(Math.max(1, (int) (this.crumbled * 255)), color) : color);
    }

    /** One hand after the other. */
    protected static float claw(float age, int side) {
        return Mth.sin(age * 0.45F + side * Mth.PI);
    }

    /**
     * The limbs in the water, on top of the pose from animate().
     *
     * @param phase grows with time, one stroke every 2 PI
     * @param power 0.55 on the spot, 1 at full speed
     */
    protected void stroke(T entity, float swim, float phase, float power, float partialTick) {}

    /** Those that walk upright lie down in the water. The feet are the pivot, so the body also has to move up and back. */
    void swim(float amount) {
        if (this.swimTilt() == 0) return;
        float tilt = this.swimTilt() * amount;
        this.root.xRot += tilt * DEG;
        this.root.y -= amount * 0.7F * UNITS;
        this.root.z += amount * 1.1F * UNITS;
        // Looks ahead, not at the ground.
        this.headPart.xRot -= tilt * 0.8F * DEG;
    }

    /** Degrees. 0 for those that are level anyway. */
    protected float swimTilt() {
        return 0;
    }

    protected abstract void animate(T entity, float swing, float amount, float age, float partialTick, float headYaw, float headPitch);

    protected static float blend(HauntEntity entity, float partialTick, Action... actions) {
        float sum = 0;
        for (Action action : actions) sum += entity.blend(action, partialTick);
        return Math.min(1, sum);
    }

    /** Moves a value towards an absolute angle in degrees. */
    protected static float to(float current, float degrees, float weight) {
        return Mth.lerp(weight, current, degrees * DEG);
    }

    /** Rare, sudden jerks: zero most of the time, then a snap that fades. */
    protected static float twitch(float age, float seed) {
        float t = age * 0.11F + seed * 7.3F;
        float cell = Mth.floor(t);
        float random = Mth.frac(Mth.sin(cell * 12.9898F + seed * 78.233F) * 43758.547F);
        if (random < 0.62F) return 0;
        float fade = 1 - (t - cell);
        return (random > 0.81F ? 1 : -1) * fade * fade * fade;
    }
}
