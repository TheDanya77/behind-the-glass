package dev.danya.behindtheglass.client;

import dev.danya.behindtheglass.BehindTheGlass;
import dev.danya.behindtheglass.net.SilencePayload;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/** Everything fades out, and then only your own steps are left. Sounds of this mod still come through. */
public final class SilenceClient {
    private static final int FADE_TICKS = 50;
    /** At exactly 0 the game would throw away every sound, also those that should come back. */
    private static final float ALMOST_NOTHING = 0.002F;
    /** Sounds closer than this are your own. */
    private static final double OWN = 2.5;
    private static final Set<SoundSource> SILENT = EnumSet.of(SoundSource.MUSIC, SoundSource.WEATHER, SoundSource.AMBIENT, SoundSource.HOSTILE, SoundSource.NEUTRAL, SoundSource.BLOCKS, SoundSource.PLAYERS, SoundSource.RECORDS);

    private static int fade;
    private static int silent;

    static void register(IEventBus bus) {
        bus.addListener(SilenceClient::onTick);
        bus.addListener(SilenceClient::onSound);
    }

    public static void begin(SilencePayload payload) {
        fade = FADE_TICKS;
        silent = payload.duration();
    }

    private static void onTick(ClientTickEvent.Post event) {
        if (silent <= 0) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            fade = silent = 0;
            volume(1);
            return;
        }
        if (minecraft.isPaused()) return;
        if (fade > 0) {
            volume((float) --fade / FADE_TICKS);
            if (fade > 0) return;
            for (SoundSource source : SILENT) minecraft.getSoundManager().stop(null, source);
            volume(1);
        }
        silent--;
    }

    /** Never touches the settings of the player. */
    private static void volume(float part) {
        float master = Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER);
        if (master > 0) Minecraft.getInstance().getSoundManager().updateSourceVolume(SoundSource.MASTER, Math.max(ALMOST_NOTHING, master * Mth.clamp(part, 0, 1)));
    }

    private static void onSound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (silent <= 0 || fade > 0 || sound == null || !SILENT.contains(sound.getSource())) return;
        if (sound.getLocation().getNamespace().equals(BehindTheGlass.MOD_ID)) return;
        Minecraft minecraft = Minecraft.getInstance();
        boolean own = minecraft.player != null && !sound.isRelative() && (sound.getSource() == SoundSource.PLAYERS || sound.getSource() == SoundSource.BLOCKS)
                && minecraft.player.position().distanceTo(new Vec3(sound.getX(), sound.getY(), sound.getZ())) < OWN;
        if (!own) event.setSound(null);
    }

    private SilenceClient() {}
}
