package dev.danya.behindtheglass.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.entity.GallowsEntity;
import dev.danya.behindtheglass.entity.HauntEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** In complete darkness the eyes of a watcher shine. The painted ones are smaller than a pixel from far away. */
final class EyeShine {
    private static final int MAX_LIGHT = 2;
    /** Closer than this the eyes of the model itself are big enough. */
    private static final double NEAR = 9;
    /** Size per block of distance, so that they look equally big from everywhere. */
    private static final double SIZE = 0.0042;
    private static final double MAX_SIZE = 0.18;
    /** SIZE is right for the default field of view of 70 degrees. A wider one makes everything smaller. */
    private static final double DEFAULT_VIEW = Math.tan(Math.toRadians(35));
    private static final int BLINK_EVERY = 70;
    private static final int BLINK_TICKS = 3;
    private static final int RED = 0xFFFF3A1E;
    private static final int PALE = 0xFFFFE9B0;

    static void render(HauntEntity entity, Vec3 camera, PoseStack stack, MultiBufferSource buffers) {
        if (entity instanceof GallowsEntity) return;
        BlockPos pos = entity.blockPosition();
        if (entity.level().getBrightness(LightLayer.BLOCK, pos) > MAX_LIGHT || entity.level().getBrightness(LightLayer.SKY, pos) > 0) return;
        double distance = camera.distanceTo(entity.facePosition());
        if (distance < NEAR || (entity.tickCount + entity.getId() * 13) % BLINK_EVERY < BLINK_TICKS) return;
        double view = Math.tan(Math.toRadians(Minecraft.getInstance().options.fov().get() / 2.0)) / DEFAULT_VIEW;
        double half = Math.min(MAX_SIZE, distance * SIZE * view);
        Vec3 ahead = Vec3.directionFromRotation(0, entity.getYRot());
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
        Vec3 face = entity.facePosition().subtract(entity.position()).add(ahead.scale(half));
        VertexConsumer buffer = buffers.getBuffer(RenderType.lightning());
        Matrix4f pose = stack.last().pose();
        EntityType<?> type = entity.getType();
        int color = type == ModRegistry.TENANT.get() || type == ModRegistry.KNOCKER.get() ? PALE : RED;
        for (int sign = -1; sign <= 1; sign += 2) cube(buffer, pose, face.add(side.scale(sign * half * 2.3)), half, color);
    }

    private static void cube(VertexConsumer buffer, Matrix4f pose, Vec3 center, double half, int color) {
        for (int axis = 0; axis < 3; axis++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                for (int corner = 0; corner < 4; corner++) {
                    // Around the face, the other way on the opposite side, so that all of them look outwards.
                    int turn = sign > 0 ? corner : 3 - corner;
                    double u = turn == 1 || turn == 2 ? half : -half;
                    double v = turn >= 2 ? half : -half;
                    double[] offset = new double[3];
                    offset[axis] = sign * half;
                    offset[(axis + 1) % 3] = u;
                    offset[(axis + 2) % 3] = v;
                    buffer.addVertex(pose, (float) (center.x + offset[0]), (float) (center.y + offset[1]), (float) (center.z + offset[2])).setColor(color);
                }
            }
        }
    }

    private EyeShine() {}
}
