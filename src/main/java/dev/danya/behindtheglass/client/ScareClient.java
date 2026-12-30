package dev.danya.behindtheglass.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.entity.GallowsEntity;
import dev.danya.behindtheglass.entity.HauntEntity;
import dev.danya.behindtheglass.net.DreadPayload;
import dev.danya.behindtheglass.net.ScarePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/** Jumpscares without pictures: the camera is turned to the real 3D monster and the world behind it goes black. Also the heartbeat and the fog. */
public final class ScareClient {
    private static final float TREMOR_RANGE = 90;
    /** In the last ticks of a jumpscare the world comes back. */
    private static final float FADE_TICKS = 5;
    private static int scareEntity = -1;
    private static int scareTicks;
    private static int scareLength;
    private static float dreadTarget;
    private static float dread;
    private static float dreadOld;
    private static float fogTarget;
    private static float fog;
    private static float fogOld;
    private static float tremor;
    private static float tremorOld;
    private static int dreadTimeout;
    private static int heartDelay;

    static void register(IEventBus bus) {
        bus.addListener(ScareClient::onTick);
        bus.addListener(ScareClient::onCamera);
        bus.addListener(ScareClient::onFov);
        bus.addListener(ScareClient::onFog);
        bus.addListener(ScareClient::onLevelDrawn);
        bus.addListener(ScareClient::onHand);
    }

    public static void scare(ScarePayload payload) {
        scareEntity = payload.entityId();
        scareLength = payload.duration();
        scareTicks = scareLength;
    }

    public static void dread(DreadPayload payload) {
        dreadTarget = payload.level();
        fogTarget = payload.fog();
        dreadTimeout = 50;
    }

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            scareTicks = 0;
            dreadTarget = dread = dreadOld = 0;
            fogTarget = fog = fogOld = 0;
            tremor = tremorOld = 0;
            return;
        }
        if (minecraft.isPaused()) return;

        if (dreadTimeout > 0 && --dreadTimeout == 0) dreadTarget = fogTarget = 0;
        dreadOld = dread;
        dread = Mth.approach(dread, dreadTarget, 0.02F);
        fogOld = fog;
        fog = Mth.approach(fog, fogTarget, 0.02F);
        tremorOld = tremor;
        tremor = 0;
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof GallowsEntity gallows) tremor = Math.max(tremor, gallows.tremor() * Mth.clamp(1 - gallows.distanceTo(player) / TREMOR_RANGE, 0, 1));
        }
        if (dread > 0.08F && --heartDelay <= 0) {
            heartDelay = (int) Mth.lerp(dread, 28, 11);
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(ModRegistry.HEARTBEAT.get(), 0.95F + dread * 0.15F, 0.25F + dread * 0.6F));
        }

        if (scareTicks > 0) {
            scareTicks--;
            Entity monster = minecraft.level.getEntity(scareEntity);
            if (monster == null) {
                scareTicks = 0;
            } else if (HauntConfig.CAMERA_SCARES.get() && scareTicks > 4) {
                Vec3 delta = (monster instanceof HauntEntity haunt ? haunt.scareFocus() : monster.position()).subtract(player.getEyePosition());
                float yaw = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90;
                float pitch = (float) -(Mth.atan2(delta.y, delta.horizontalDistance()) * Mth.RAD_TO_DEG);
                player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * 0.6F);
                player.setXRot(Mth.lerp(0.6F, player.getXRot(), Mth.clamp(pitch, -60, 60)));
            }
        }
    }

    /** 1 right after the hit, fading to 0. */
    private static float strength(double partialTick) {
        return scareTicks <= 0 || !HauntConfig.CAMERA_SCARES.get() ? 0 : Mth.clamp((scareTicks - (float) partialTick) / scareLength, 0, 1);
    }

    /** How black the world behind the screaming monster is, 0..1. Black at once, without a warning. */
    private static float blackness(float partialTick) {
        return scareTicks <= 0 || !HauntConfig.CAMERA_SCARES.get() ? 0 : Mth.clamp((scareTicks - partialTick) / FADE_TICKS, 0, 1);
    }

    /** Covers the finished world with black and draws the monster once more on top of it. */
    private static void onLevelDrawn(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float black = blackness(partialTick);
        Minecraft minecraft = Minecraft.getInstance();
        if (black <= 0 || minecraft.level == null) return;
        Entity monster = minecraft.level.getEntity(scareEntity);
        if (monster == null) return;

        cover(black);
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        FogRenderer.setupNoFog();
        Lighting.setupLevel();
        minecraft.gameRenderer.lightTexture().turnOnLightLayer();

        // Most of them are dark. Without light of its own, it would not be visible in front of black.
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        int light = dispatcher.getPackedLightCoords(monster, partialTick);
        int glow = Math.round(black * 15);
        light = LightTexture.pack(Math.max(glow, LightTexture.block(light)), Math.max(glow, LightTexture.sky(light)));
        Vec3 position = monster.getPosition(partialTick).subtract(event.getCamera().getPosition());
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        dispatcher.setRenderShadow(false);
        dispatcher.render(monster, position.x, position.y, position.z, monster.getViewYRot(partialTick), partialTick, new PoseStack(), buffers, light);
        buffers.endBatch();
        dispatcher.setRenderShadow(true);

        minecraft.gameRenderer.lightTexture().turnOffLightLayer();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void cover(float alpha) {
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        quad.addVertex(-1, -1, 0).setColor(0, 0, 0, alpha);
        quad.addVertex(1, -1, 0).setColor(0, 0, 0, alpha);
        quad.addVertex(1, 1, 0).setColor(0, 0, 0, alpha);
        quad.addVertex(-1, 1, 0).setColor(0, 0, 0, alpha);
        BufferUploader.drawWithShader(quad.buildOrThrow());
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
    }

    /** The hand would be the only other thing left in the black. */
    private static void onHand(RenderHandEvent event) {
        if (blackness(event.getPartialTick()) > 0) event.setCanceled(true);
    }

    private static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        // The ground shakes under every step of the Gallows.
        float shake = HauntConfig.CAMERA_SCARES.get() ? (float) Mth.lerp(event.getPartialTick(), tremorOld, tremor) : 0;
        if (shake > 0.01F) {
            double time = (Minecraft.getInstance().level.getGameTime() % 24000 + event.getPartialTick()) * 2.4;
            event.setPitch(event.getPitch() + (float) Math.sin(time) * 1.8F * shake);
            event.setRoll(event.getRoll() + (float) Math.cos(time * 0.8) * 1.6F * shake);
        }
        float strength = strength(event.getPartialTick());
        if (strength <= 0) return;
        double time = (scareLength - scareTicks + event.getPartialTick()) * 1.9;
        event.setRoll(event.getRoll() + (float) Math.sin(time * 1.7) * 5 * strength);
        event.setYaw(event.getYaw() + (float) Math.sin(time * 2.3) * 1.6F * strength);
        event.setPitch(event.getPitch() + (float) Math.cos(time * 2.9) * 1.6F * strength);
    }

    private static void onFov(ViewportEvent.ComputeFov event) {
        float strength = strength(event.getPartialTick());
        if (strength > 0 && event.usedConfiguredFov()) event.setFOV(event.getFOV() * (1 - 0.22 * Math.min(1, strength * 1.6)));
    }

    /** The night closes in while something hunts you. */
    private static void onFog(ViewportEvent.RenderFog event) {
        float amount = Mth.lerp((float) event.getPartialTick(), fogOld, fog);
        if (amount <= 0.01F || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN || event.getType() != FogType.NONE) return;
        event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), Mth.lerp(amount, event.getFarPlaneDistance(), 24)));
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), Mth.lerp(amount, event.getNearPlaneDistance(), 2)));
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }

    private ScareClient() {}
}
