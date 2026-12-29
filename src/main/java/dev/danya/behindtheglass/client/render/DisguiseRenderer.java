package dev.danya.behindtheglass.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.danya.behindtheglass.client.model.DisguiseModel;
import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.MimicEntity;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws the False Friend like a real player: skin, name, armour. The face goes wrong when it turns around. */
final class DisguiseRenderer extends LivingEntityRenderer<MimicEntity, DisguiseModel> {
    /** The same size as in the renderer for players. */
    private static final float PLAYER_SCALE = 0.9375F;
    private static final double NAME_DISTANCE = 64;
    /** Remembered, because the friend may leave the server while the copy is still there. */
    private static final Map<UUID, PlayerSkin> SKINS = new HashMap<>();

    DisguiseRenderer(EntityRendererProvider.Context context, boolean slim) {
        super(context, new DisguiseModel(context.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim), 0.5F);
        this.addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidArmorModel<>(context.bakeLayer(slim ? ModelLayers.PLAYER_SLIM_INNER_ARMOR : ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(slim ? ModelLayers.PLAYER_SLIM_OUTER_ARMOR : ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
        this.addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        this.addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getItemInHandRenderer()));
        this.addLayer(new WrongFace(this));
    }

    @Override
    public void render(MimicEntity entity, float yaw, float partialTick, PoseStack stack, MultiBufferSource buffers, int light) {
        this.model.crouching = entity.isCrouching();
        this.model.rightArmPose = entity.getMainHandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        super.render(entity, yaw, partialTick, stack, buffers, light);
    }

    /** It counts as invisible only for map mods. */
    @Override
    protected boolean isBodyVisible(MimicEntity entity) {
        return true;
    }

    static PlayerSkin skin(MimicEntity entity) {
        UUID friend = entity.getFriend();
        if (friend == null) return DefaultPlayerSkin.get(entity.getUUID());
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(friend);
        if (info != null) SKINS.put(friend, info.getSkin());
        return SKINS.getOrDefault(friend, DefaultPlayerSkin.get(friend));
    }

    @Override
    public ResourceLocation getTextureLocation(MimicEntity entity) {
        return skin(entity).texture();
    }

    @Override
    protected void scale(MimicEntity entity, PoseStack stack, float partialTick) {
        stack.scale(PLAYER_SCALE, PLAYER_SCALE, PLAYER_SCALE);
    }

    /** Names of players can be read from anywhere, not only when you look straight at them. */
    @Override
    protected boolean shouldShowName(MimicEntity entity) {
        return Minecraft.renderNames() && entity.hasCustomName() && this.entityRenderDispatcher.distanceToSqr(entity) < NAME_DISTANCE * NAME_DISTANCE;
    }

    /** Black holes instead of eyes, and a mouth that opens much too far. */
    private static final class WrongFace extends RenderLayer<MimicEntity, DisguiseModel> {
        private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
        private static final int BLACK = 0xFF050304;
        private static final int GUMS = 0xFF3A0A0C;
        private static final int TEETH = 0xFFC9BC9A;
        private static final int GLINT = 0xFFF4F0E6;
        private static final float PIXEL = 1 / 16F;

        private WrongFace(DisguiseRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, MimicEntity entity, float swing, float amount, float partialTick, float age, float headYaw, float headPitch) {
            if (entity.getAction() != Action.TRANSFORM) return;
            float time = entity.transformTime(partialTick);
            float eyes = Mth.clamp((time - 5) / 8, 0, 1);
            float open = Mth.clamp((time - 14) / 16, 0, 1);
            if (eyes <= 0) return;
            stack.pushPose();
            this.getParentModel().head.translateAndRotate(stack);
            VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
            for (int side = -1; side <= 1; side += 2) {
                float x = side * 2;
                box(buffer, stack.last(), x - 1.3F * eyes, -5.2F + (1 - eyes), -4.6F, x + 1.3F * eyes, -5.2F + 2.6F * eyes, -4.2F, BLACK, light);
                float dot = 0.28F * open;
                if (open > 0) box(buffer, stack.last(), x - dot, -4.1F - dot, -4.7F, x + dot, -4.1F + dot, -4.55F, GLINT, 0xF000F0);
            }
            if (open > 0) {
                float bottom = -1.4F + open * 7;
                box(buffer, stack.last(), -2.3F, -2, -4.65F, 2.3F, bottom, -3.2F, GUMS, light);
                box(buffer, stack.last(), -1.9F, -1.7F, -4.72F, 1.9F, bottom - 0.3F, -4.6F, BLACK, light);
                for (int i = 0; i < 5; i++) {
                    float x = -1.75F + i * 0.75F;
                    float length = (i % 2 == 0 ? 1.3F : 0.8F) * open;
                    box(buffer, stack.last(), x, -1.8F, -4.85F, x + 0.45F, -1.8F + length, -4.7F, TEETH, light);
                    box(buffer, stack.last(), x, bottom - 0.2F - length, -4.85F, x + 0.45F, bottom - 0.2F, -4.7F, TEETH, light);
                }
            }
            stack.popPose();
        }

        /** Corners in model pixels. */
        private static void box(VertexConsumer buffer, PoseStack.Pose pose, float x0, float y0, float z0, float x1, float y1, float z1, int color, int light) {
            float[][] c = {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
            int[][] faces = {{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {4, 5, 1, 0}, {3, 2, 6, 7}};
            float[][] normals = {{0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}};
            for (int f = 0; f < faces.length; f++) {
                for (int i : faces[f]) {
                    buffer.addVertex(pose, c[i][0] * PIXEL, c[i][1] * PIXEL, c[i][2] * PIXEL).setColor(color).setUv(0.5F, 0.5F)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, normals[f][0], normals[f][1], normals[f][2]);
                }
            }
        }
    }
}
