package dev.danya.behindtheglass.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.danya.behindtheglass.entity.GallowsEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Legs and the grabbing tentacle follow points in the world, everything else sways. 4 units per block, not 32. */
public class GallowsModel extends HauntModel<GallowsEntity> {
    public static final float UNITS_PER_BLOCK = 4;
    private static final int LEGS = GallowsEntity.LEGS;
    private static final int TENTACLES = 22;
    private static final int TENTACLE_PARTS = 5;
    private static final int STRANDS = 8;
    private static final int PETALS = 6;
    private static final int REACH_PARTS = 22;
    /** The last parts of the tentacle, wound around the victim. */
    private static final int COIL_PARTS = 9;
    private static final float REACH_LENGTH = 8;
    private static final double THIGH = GallowsEntity.THIGH * UNITS_PER_BLOCK;
    private static final double SHIN = GallowsEntity.SHIN * UNITS_PER_BLOCK;
    private static final double FOOT = GallowsEntity.FOOT * UNITS_PER_BLOCK;

    private final ModelPart head;
    private final ModelPart[] thigh = new ModelPart[LEGS];
    private final ModelPart[] shin = new ModelPart[LEGS];
    private final ModelPart[] foot = new ModelPart[LEGS];
    private final ModelPart[][] tentacles = new ModelPart[TENTACLES][TENTACLE_PARTS];
    private final ModelPart[][] strands = new ModelPart[STRANDS][3];
    private final ModelPart[] petals = new ModelPart[PETALS];
    private final ModelPart[] reach = new ModelPart[REACH_PARTS];
    private float crumbled;

    public GallowsModel(ModelPart whole) {
        super(whole);
        this.head = this.part("head");
        for (int i = 0; i < LEGS; i++) {
            this.thigh[i] = this.part("thigh_" + i);
            this.shin[i] = this.part("shin_" + i);
            this.foot[i] = this.part("foot_" + i);
        }
        for (int i = 0; i < TENTACLES; i++) for (int j = 0; j < TENTACLE_PARTS; j++) this.tentacles[i][j] = this.part("t" + i + "_" + j);
        for (int i = 0; i < STRANDS; i++) for (int j = 0; j < 3; j++) this.strands[i][j] = this.part("s" + i + "_" + j);
        for (int i = 0; i < PETALS; i++) this.petals[i] = this.part("petal_" + i);
        for (int i = 0; i < REACH_PARTS; i++) this.reach[i] = this.part("g" + i);
    }

    @Override
    protected void animate(GallowsEntity entity, float swing, float amount, float age, float partialTick, float headYaw, float headPitch) {
        Vec3 origin = new Vec3(Mth.lerp(partialTick, entity.xOld, entity.getX()), Mth.lerp(partialTick, entity.yOld, entity.getY()), Mth.lerp(partialTick, entity.zOld, entity.getZ()));
        float yaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        Vec3[] feet = new Vec3[LEGS];
        for (int i = 0; i < LEGS; i++) {
            Vec3 pos = entity.foot(i, partialTick);
            feet[i] = pos == null ? null : toModel(pos.subtract(origin), yaw);
        }
        this.pose(feet, toModel(entity.tip(partialTick).subtract(origin), yaw), entity.coil(partialTick), entity.jaw(partialTick), age, entity.dying(partialTick));
        this.crumbled = entity.crumbled(partialTick);
    }

    public boolean isCrumbling() {
        return this.crumbled > 0;
    }

    /** While it crumbles, alpha is the threshold below which texels are already gone. */
    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay, int color) {
        super.renderToBuffer(stack, buffer, light, overlay, this.isCrumbling() ? FastColor.ARGB32.color(Math.max(1, (int) (this.crumbled * 255)), color) : color);
    }

    /** From blocks in the world to units inside the root part: x to the side, y down, z to the back. */
    static Vec3 toModel(Vec3 delta, float yaw) {
        double sin = Math.sin(yaw * DEG);
        double cos = Math.cos(yaw * DEG);
        return new Vec3(delta.x * cos + delta.z * sin, -delta.y, delta.x * sin - delta.z * cos).scale(UNITS_PER_BLOCK);
    }

    /** 0..1 between two moments, soft at both ends. */
    private static float ramp(float value, float from, float to) {
        float t = Mth.clamp((value - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    void pose(Vec3[] feet, Vec3 tip, float coil, float jaw, float age, float dying) {
        float limp = ramp(dying, GallowsEntity.IMPACT_TICK - 20, GallowsEntity.IMPACT_TICK + 14);
        // Thrown back towards the sky, every tentacle stretched out and trembling.
        float agony = ramp(dying, 0, 14) * (1 - limp);
        float alive = 1 - Math.max(agony * 0.85F, limp);
        float breath = Mth.sin(age * 0.045F) * alive;
        this.head.xRot += (agony * (-24 + Mth.sin(age * 1.9F) * 1.6F) + limp * 13) * DEG;
        this.head.zRot += (agony * Mth.sin(age * 1.3F) * 2.5F + limp * 11) * DEG;
        this.head.y += breath * 1.2F;
        this.head.zRot += Mth.sin(age * 0.021F) * 2 * alive * DEG;
        this.head.xRot += (2 + breath * 1.5F) * DEG;
        for (int i = 0; i < LEGS; i++) if (feet[i] != null) this.leg(i, feet[i]);
        for (int i = 0; i < TENTACLES; i++) {
            // Slow waves that run outwards. Every one has its own rhythm, so they never move together.
            float speed = 0.035F + i % 5 * 0.006F;
            for (int j = 0; j < TENTACLE_PARTS; j++) {
                float strength = (6 + j * 5) * alive * DEG;
                this.tentacles[i][j].xRot += Mth.sin(age * speed - j * 0.75F + i * 2.1F) * strength;
                this.tentacles[i][j].zRot += Mth.cos(age * speed * 0.8F - j * 0.6F + i * 1.3F) * strength;
                if (dying <= 0) continue;
                this.tentacles[i][j].xRot = Mth.lerp(agony * (j == 0 ? 0.3F : 0.8F), this.tentacles[i][j].xRot, 0) + (agony * Mth.sin(age * 2.3F + i * 1.7F - j) * 4 + limp * (j == 0 ? 34 : 17)) * DEG;
            }
        }
        for (int i = 0; i < STRANDS; i++) for (int j = 0; j < 3; j++) {
            this.strands[i][j].xRot += Mth.sin(age * 0.05F - j * 0.8F + i) * 7 * alive * DEG;
            this.strands[i][j].zRot += Mth.cos(age * 0.04F - j * 0.7F + i * 1.7F) * 7 * alive * DEG;
        }
        for (int i = 0; i < PETALS; i++) this.petals[i].xRot -= (jaw * 125 + Mth.sin(age * 0.08F + i) * 3 * jaw) * DEG;
        // The wave in it stops when it is dead.
        this.reach(tip, coil, dying > GallowsEntity.IMPACT_TICK ? age - dying + GallowsEntity.IMPACT_TICK : age);
    }

    /** Two bones from the hip to the ankle, with the knee up and outwards. */
    private void leg(int i, Vec3 target) {
        ModelPart hip = this.thigh[i];
        double x = target.x - hip.x;
        double y = target.y - FOOT - hip.y;
        double z = target.z - hip.z;
        double flat = Math.sqrt(x * x + z * z);
        double length = Mth.clamp(Math.sqrt(flat * flat + y * y), 1, THIGH + SHIN - 0.4);
        double up = Math.acos(Mth.clamp((THIGH * THIGH + length * length - SHIN * SHIN) / (2 * THIGH * length), -1, 1));
        double knee = Math.acos(Mth.clamp((THIGH * THIGH + SHIN * SHIN - length * length) / (2 * THIGH * SHIN), -1, 1));
        double polar = Math.atan2(flat, y) + up;
        hip.yRot = (float) Math.atan2(x, z);
        hip.xRot = (float) polar;
        this.shin[i].xRot = (float) (knee - Math.PI);
        // The spike always points straight down.
        this.foot[i].xRot = (float) (Math.PI - knee - polar);
    }

    /** A chain of separate parts along a curve from under the mouth to the tip. Each one is stretched to fit. */
    private void reach(Vec3 tip, float coil, float age) {
        Vec3 from = new Vec3(0, this.head.y + 17, -12);
        // Around the waist and the legs of the victim. It comes from behind and below, so that they see the mouth.
        Vec3[] points = new Vec3[REACH_PARTS + 1];
        int straight = REACH_PARTS - (int) Math.ceil(COIL_PARTS * coil);
        double sag = Math.min(30, tip.distanceTo(from) * 0.35);
        Vec3 middle = from.lerp(tip, 0.5).add(Math.sin(age * 0.06) * 4, -4 + coil * 16, -sag - coil * 16);
        Vec3 end = coil > 0 ? tip.add(coilOffset(0).scale(coil)) : tip;
        for (int i = 0; i <= REACH_PARTS; i++) {
            if (i <= straight) {
                double t = (double) i / straight;
                double wave = Math.sin(t * 9 - age * 0.12) * Math.sin(t * Math.PI) * 2.2;
                points[i] = from.lerp(middle, t).lerp(middle.lerp(end, t), t).add(wave, 0, wave * 0.5);
            } else {
                points[i] = tip.add(coilOffset((double) (i - straight) / (REACH_PARTS - straight)).scale(coil));
            }
        }
        for (int i = 0; i < REACH_PARTS; i++) {
            Vec3 delta = points[i + 1].subtract(points[i]);
            ModelPart part = this.reach[i];
            part.x = (float) points[i].x;
            part.y = (float) points[i].y;
            part.z = (float) points[i].z;
            part.yRot = (float) Math.atan2(delta.x, delta.z);
            part.xRot = (float) Math.atan2(delta.horizontalDistance(), delta.y);
            part.yScale = (float) Math.max(0.02, delta.length() / REACH_LENGTH);
        }
    }

    private static Vec3 coilOffset(double t) {
        double angle = t * Math.PI * 4.4;
        return new Vec3(-Math.sin(angle) * 2.6, 0.8 + t * 3.4, -Math.cos(angle) * 2.6);
    }
}
