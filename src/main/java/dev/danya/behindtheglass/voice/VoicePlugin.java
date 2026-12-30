package dev.danya.behindtheglass.voice;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.AudioPlayer;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import dev.danya.behindtheglass.BehindTheGlass;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.Util;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** The only class that touches Simple Voice Chat. That mod finds and loads it; without it, nobody ever does. */
@ForgeVoicechatPlugin
public class VoicePlugin implements VoicechatPlugin {
    private static final int FRAME_SAMPLES = 960;
    /** Longer gaps between two packets mean that the player let go of the key. */
    private static final long GAP = 400;
    private static final int FADE_IN = 240;
    private static final int FADE_OUT = 1920;

    /** The loudness of the last packets counts, so that a key click is not a shout. */
    private static final double SMOOTH = 0.35;

    private final Map<UUID, Recording> recordings = new ConcurrentHashMap<>();
    private final Map<UUID, Ear> ears = new ConcurrentHashMap<>();

    @Override
    public String getPluginId() {
        return BehindTheGlass.MOD_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, event -> VoiceMemory.setLink(new Speaker(event.getVoicechat(), this.recordings, this.ears)));
        registration.registerEvent(VoicechatServerStoppedEvent.class, event -> {
            VoiceMemory.setLink(null);
            this.recordings.clear();
            this.ears.keySet().forEach(id -> closeEar(this.ears, id));
        });
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
    }

    // ------------------------------------------------------------------ listening

    private static final class Recording {
        private List<byte[]> frames = new ArrayList<>();
        private long last;
        /** The player has not stopped since the last phrase, so this one begins in the middle. */
        private boolean goesOn;
    }

    /** Measures how loud somebody is, for the Listener. The sound itself is thrown away at once. */
    private static final class Ear {
        private final OpusDecoder decoder;
        private double level;
        private boolean closed;

        private Ear(OpusDecoder decoder) {
            this.decoder = decoder;
        }
    }

    private void measure(VoicechatServerApi api, UUID id, byte[] data) {
        Ear ear = this.ears.computeIfAbsent(id, key -> new Ear(api.createDecoder()));
        synchronized (ear) {
            if (ear.closed) return;
            if (data.length == 0) {
                ear.level = 0;
                return;
            }
            short[] frame = ear.decoder.decode(data);
            if (frame == null || frame.length < FRAME_SAMPLES) return;
            ear.level += (loudness(frame, 0) - ear.level) * SMOOTH;
            if (ear.level >= VoiceMemory.MIN_LOUDNESS) VoiceMemory.loud(id, ear.level / VoiceMemory.MIN_LOUDNESS);
        }
    }

    private static void closeEar(Map<UUID, Ear> ears, UUID id) {
        Ear ear = ears.remove(id);
        if (ear == null) return;
        synchronized (ear) {
            ear.closed = true;
            ear.decoder.close();
        }
    }

    private void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        if (sender == null || event.isCancelled()) return;
        UUID id = sender.getPlayer().getUuid();
        // Whoever whispers or talks in a group does not want everybody to hear it.
        boolean secret = sender.isInGroup() || event.getPacket().isWhispering();
        byte[] data = event.getPacket().getOpusEncodedData();
        if (secret || !VoiceMemory.mayMeasure(id)) closeEar(this.ears, id);
        else this.measure(event.getVoicechat(), id, data);
        if (secret || !VoiceMemory.mayRecord(id)) {
            this.recordings.remove(id);
            return;
        }
        long now = System.currentTimeMillis();
        Recording recording = this.recordings.computeIfAbsent(id, key -> new Recording());
        synchronized (recording) {
            // An empty packet means the end.
            if (data.length == 0 || now - recording.last > GAP) this.finish(event.getVoicechat(), id, recording, false);
            if (data.length == 0) return;
            VoiceMemory.spoke(id);
            recording.last = now;
            recording.frames.add(data.clone());
            if (recording.frames.size() < VoiceMemory.MAX_FRAMES) return;
            this.finish(event.getVoicechat(), id, recording, true);
            recording.goesOn = true;
        }
    }

    private void finish(VoicechatServerApi api, UUID speaker, Recording recording, boolean cut) {
        List<byte[]> frames = recording.frames;
        recording.frames = new ArrayList<>();
        boolean whole = !recording.goesOn;
        recording.goesOn = false;
        if (frames.isEmpty()) return;
        long time = System.currentTimeMillis();
        // Not on the thread that has to pass on what everybody says.
        Util.backgroundExecutor().execute(() -> {
            short[] audio = decode(api, frames);
            double[] levels = new double[frames.size()];
            for (int i = 0; i < levels.length; i++) levels[i] = loudness(audio, i * FRAME_SAMPLES);
            int[] phrase = VoiceMemory.phrase(levels, cut);
            if (phrase != null) VoiceMemory.add(new VoiceMemory.Clip(speaker, frames, phrase[0], phrase[1], time), whole);
        });
    }

    private static short[] decode(VoicechatServerApi api, List<byte[]> frames) {
        short[] audio = new short[frames.size() * FRAME_SAMPLES];
        OpusDecoder decoder = api.createDecoder();
        try {
            for (int i = 0; i < frames.size(); i++) {
                short[] frame = decoder.decode(frames.get(i));
                System.arraycopy(frame, 0, audio, i * FRAME_SAMPLES, Math.min(frame.length, FRAME_SAMPLES));
            }
        } finally {
            decoder.close();
        }
        return audio;
    }

    private static double loudness(short[] audio, int from) {
        double sum = 0;
        for (int i = from; i < from + FRAME_SAMPLES; i++) sum += (double) audio[i] * audio[i];
        return Math.sqrt(sum / FRAME_SAMPLES);
    }

    // ------------------------------------------------------------------ speaking

    private static final class Speaker implements VoiceMemory.Link {
        private final VoicechatServerApi api;
        private final Map<UUID, Recording> recordings;
        private final Map<UUID, Ear> ears;
        private final Map<AudioPlayer, UUID> playing = new ConcurrentHashMap<>();
        private final Set<UUID> silenced = ConcurrentHashMap.newKeySet();

        private Speaker(VoicechatServerApi api, Map<UUID, Recording> recordings, Map<UUID, Ear> ears) {
            this.api = api;
            this.recordings = recordings;
            this.ears = ears;
        }

        @Override
        public boolean allowsRecording() {
            return this.api.getServerConfig().getBoolean("allow_recording", true);
        }

        @Override
        public boolean isConnected(UUID player) {
            VoicechatConnection connection = this.api.getConnectionOf(player);
            return connection != null && connection.isInstalled() && connection.isConnected() && !connection.isDisabled();
        }

        @Override
        public void play(ServerLevel level, Set<UUID> listeners, Vec3 pos, VoiceMemory.Clip clip) {
            LocationalAudioChannel channel = this.api.createLocationalAudioChannel(UUID.randomUUID(), this.api.fromServerLevel(level), this.api.createPosition(pos.x, pos.y, pos.z));
            if (channel == null) return;
            channel.setFilter(player -> listeners.contains(player.getUuid()));
            this.silenced.remove(clip.speaker());
            Util.backgroundExecutor().execute(() -> {
                short[] all = decode(this.api, clip.frames());
                short[] audio = new short[(clip.end() - clip.start()) * FRAME_SAMPLES];
                System.arraycopy(all, clip.start() * FRAME_SAMPLES, audio, 0, audio.length);
                fade(audio);
                OpusEncoder encoder = this.api.createEncoder();
                AudioPlayer player = this.api.createAudioPlayer(channel, encoder, audio);
                player.setOnStopped(() -> {
                    this.playing.remove(player);
                    encoder.close();
                });
                this.playing.put(player, clip.speaker());
                player.startPlaying();
                // The speaker may have said no in the meantime.
                if (this.silenced.contains(clip.speaker())) player.stopPlaying();
            });
        }

        @Override
        public void stop(UUID speaker) {
            this.recordings.remove(speaker);
            closeEar(this.ears, speaker);
            this.silenced.add(speaker);
            this.playing.forEach((player, id) -> {
                if (id.equals(speaker)) player.stopPlaying();
            });
        }

        /** Without it, the cut would be heard as a click. */
        private static void fade(short[] audio) {
            for (int i = 0; i < FADE_IN; i++) audio[i] = (short) (audio[i] * i / FADE_IN);
            for (int i = 0; i < FADE_OUT; i++) audio[audio.length - 1 - i] = (short) (audio[audio.length - 1 - i] * i / FADE_OUT);
        }
    }
}
