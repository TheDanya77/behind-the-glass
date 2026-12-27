package dev.danya.behindtheglass.client.model;

import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.HauntEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Shared helpers. All poses are written in code, on top of the rest pose from the geometry class. */
public abstract class HauntModel<T extends HauntEntity> extends HierarchicalModel<T> {
    protected static final float DEG = Mth.DEG_TO_RAD;
    /** Model units per block. */
    protected static final float UNITS = 32;

    private final ModelPart whole;
    protected final ModelPart root;
    private final ModelPart headPart;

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
        this.animate(entity, limbSwing, Math.min(limbSwingAmount, 1), age, age - entity.tickCount, headYaw * DEG, headPitch * DEG);
        float partialTick = age - entity.tickCount;
        // Upright for the jumpscare, otherwise the face would be in the wrong place.
        this.swim(entity.swim(partialTick) * (1 - entity.blend(Action.SCARE, partialTick)));
    }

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
