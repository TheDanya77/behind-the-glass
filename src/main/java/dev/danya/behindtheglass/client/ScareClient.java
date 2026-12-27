package dev.danya.behindtheglass.client;

import com.mojang.blaze3d.shaders.FogShape;
import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.entity.GallowsEntity;
import dev.danya.behindtheglass.entity.HauntEntity;
import dev.danya.behindtheglass.net.DreadPayload;
import dev.danya.behindtheglass.net.ScarePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Jumpscares without pictures: the camera is turned to the real 3D monster. Also the heartbeat and the fog. */
public final class ScareClient {
    private static final float TREMOR_RANGE = 90;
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
