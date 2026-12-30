package dev.danya.behindtheglass.voice;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.entity.HauntEntity;
import dev.danya.behindtheglass.haunt.HauntData;
import dev.danya.behindtheglass.haunt.HauntDirector;
import dev.danya.behindtheglass.haunt.PlayerHaunt;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

/**
 * What players said in voice chat, in short phrases. Only in memory, never on disk.
 * Knows nothing about the voice chat mod itself, so it is safe to use when that mod is missing. See {@link VoicePlugin}.
 * Voice packets arrive on another thread, so everything here is synchronized.
 */
public final class VoiceMemory {
    /** One packet of the voice chat is 20 milliseconds long. */
    static final int FRAMES_PER_SECOND = 50;
    static final int MAX_FRAMES = 5 * FRAMES_PER_SECOND;
    /** Coughs and key clicks are shorter. */
    private static final int MIN_VOICED = FRAMES_PER_SECOND / 2;
    /** After a pause this long, somebody has finished a thought. */
    private static final int PAUSE_FRAMES = 20;
    /** Loudness out of 32768. Below it there is only the noise of the room. */
    static final double MIN_LOUDNESS = 500;
    private static final double QUIET = 0.1;

    private static final int MAX_CLIPS = 8;
    /** So that one long talk does not fill the whole memory. */
    private static final long CLIP_SPACING = 15_000;
    /** Everybody still remembers what was said a moment ago. */
    private static final long FORGOTTEN_AFTER = 120_000;
    /** Nobody can speak in two places at once. */
    private static final long TALKING = 5_000;
    /** Older words have nothing to do with the death. */
    private static final long LAST_WORDS_AGE = 30_000;
    /** The scream may still go on when the player is dead already. */
    private static final int LAST_WORDS_DELAY = 60;
    private static final long LAST_WORDS_REST = 60_000;
    /** Somebody has to come this close to the place. */
    private static final double LAST_WORDS_NEAR = 18;
    private static final double LAST_WORDS_HEARD = 40;

    /** The voice chat mod, if it is installed. */
    interface Link {
        /** The voice chat has an option of its own that forbids recording. */
        boolean allowsRecording();

        boolean isConnected(UUID player);

        void play(ServerLevel level, Set<UUID> listeners, Vec3 pos, Clip clip);

        void stop(UUID speaker);
    }

    /** What a victim said last, and where. */
    private record LastWords(Clip clip, ResourceKey<Level> dimension, Vec3 pos) {}

    /** Everything as it came from the client, still compressed. Only the frames from start to end are played. */
    record Clip(UUID speaker, List<byte[]> frames, int start, int end, long time) {}

    @Nullable private static volatile Link link;
    /** Players near a Listener. Only their loudness is measured, and nothing of it is kept. */
    private static volatile Set<UUID> listenedTo = Set.of();
    private static final Map<UUID, Double> LOUDEST = new HashMap<>();
    /** Alone there is nobody who could hear a phrase again, so none is remembered. */
    private static volatile boolean company;
    private static final Set<UUID> ALLOWED = new HashSet<>();
    private static final Map<UUID, List<Clip>> CLIPS = new HashMap<>();
    private static final Map<UUID, Long> LAST_SPOKE = new HashMap<>();
    /** The newest phrase of everybody, also when it is too soon for the collection. */
    private static final Map<UUID, Clip> NEWEST = new HashMap<>();
    private static final Map<UUID, LastWords> LAST_WORDS = new HashMap<>();

    public static void register(IEventBus bus) {
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> forget(event.getEntity().getUUID()));
        bus.addListener((ServerStoppedEvent event) -> clear());
        bus.addListener((LivingDeathEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            // The second one is for somebody who was dropped from the sky.
            if (event.getSource().getEntity() instanceof HauntEntity || player.getKillCredit() instanceof HauntEntity) died(player);
        });
    }

    static void setLink(@Nullable Link newLink) {
        link = newLink;
    }

    private static synchronized void clear() {
        ALLOWED.clear();
        CLIPS.clear();
        LAST_SPOKE.clear();
        NEWEST.clear();
        LAST_WORDS.clear();
        LOUDEST.clear();
        listenedTo = Set.of();
        company = false;
    }

    // ------------------------------------------------------------------ permission

    /** Nothing is recorded or measured before the player was told about it. */
    public static void tick(ServerPlayer player, PlayerHaunt haunt) {
        company = player.server.getPlayerList().getPlayerCount() > 1;
        if (haunt.voiceOff || !isEnabled() || !isConnected(player)) return;
        if (!allow(player.getUUID())) return;
        Component off = Component.translatable("chat.behindtheglass.voice.turn_off").withStyle(style -> style.withColor(ChatFormatting.RED).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/behindtheglass voice off")));
        player.sendSystemMessage(Component.translatable("chat.behindtheglass.voice.notice", off).withStyle(ChatFormatting.GRAY));
    }

    public static void setOff(ServerPlayer player, PlayerHaunt haunt, boolean off) {
        haunt.voiceOff = off;
        HauntData.get(player.server).setDirty();
        if (off) forget(player.getUUID());
        // They have just asked for it, so they do not need the notice.
        else allow(player.getUUID());
    }

    /** False if it was allowed already. */
    private static synchronized boolean allow(UUID player) {
        return ALLOWED.add(player);
    }

    private static void forget(UUID player) {
        synchronized (VoiceMemory.class) {
            ALLOWED.remove(player);
            CLIPS.remove(player);
            LAST_SPOKE.remove(player);
            NEWEST.remove(player);
            LAST_WORDS.remove(player);
            LOUDEST.remove(player);
        }
        Link current = link;
        if (current != null) current.stop(player);
    }

    static synchronized boolean mayRecord(UUID player) {
        return company && ALLOWED.contains(player) && isEnabled();
    }

    // ------------------------------------------------------------------ how loud somebody is, for the Listener

    static synchronized boolean mayMeasure(UUID player) {
        return listenedTo.contains(player) && ALLOWED.contains(player) && isEnabled();
    }

    /** @param loudness 1 for the quietest thing that still counts as speaking */
    static synchronized void loud(UUID player, double loudness) {
        if (mayMeasure(player)) LOUDEST.merge(player, loudness, Math::max);
    }

    /** The loudest moment of everybody since the last call. From now on, only these players are measured. */
    public static synchronized Map<UUID, Double> takeVoices(Set<UUID> near) {
        listenedTo = Set.copyOf(near);
        if (LOUDEST.isEmpty()) return Map.of();
        Map<UUID, Double> voices = Map.copyOf(LOUDEST);
        LOUDEST.clear();
        return voices;
    }

    // ------------------------------------------------------------------ remembering

    static synchronized void spoke(UUID player) {
        LAST_SPOKE.put(player, System.currentTimeMillis());
    }

    /** @param whole false if it begins in the middle of a sentence. That is good enough only for last words. */
    static synchronized void add(Clip clip, boolean whole) {
        // The player may have said no while the clip was being checked.
        if (!mayRecord(clip.speaker())) return;
        NEWEST.put(clip.speaker(), clip);
        List<Clip> clips = CLIPS.computeIfAbsent(clip.speaker(), key -> new ArrayList<>());
        if (!whole || !clips.isEmpty() && clip.time() - clips.getLast().time() < CLIP_SPACING) return;
        if (clips.size() >= MAX_CLIPS) clips.removeFirst();
        clips.add(clip);
    }

    /**
     * Finds one phrase: from the first word to the first real pause.
     *
     * @param levels loudness of every frame
     * @param cut    true if the player went on talking after the last frame
     * @return first frame and the one after the last, or null if nobody really spoke
     */
    @Nullable
    static int[] phrase(double[] levels, boolean cut) {
        double peak = 0;
        for (double level : levels) peak = Math.max(peak, level);
        if (peak < MIN_LOUDNESS) return null;
        double quiet = peak * QUIET;
        int start = 0;
        while (levels[start] < quiet) start++;
        int voiced = 0;
        int last = start;
        int quietest = -1;
        for (int i = start; i < levels.length; i++) {
            if (levels[i] >= quiet) {
                voiced++;
                last = i;
            } else if (voiced >= MIN_VOICED && i - last >= PAUSE_FRAMES) {
                cut = false;
                break;
            }
            // Between two words, if there is no pause at all.
            if (voiced >= MIN_VOICED * 2 && (quietest < 0 || levels[i] <= levels[quietest])) quietest = i;
        }
        if (voiced < MIN_VOICED) return null;
        int end = cut && quietest > 0 ? quietest : last;
        return new int[] {Math.max(0, start - 2), Math.min(levels.length, end + 3)};
    }

    // ------------------------------------------------------------------ speaking

    public static boolean isInstalled() {
        return link != null;
    }

    /** What the owner of the server decided. */
    public static boolean isEnabled() {
        Link current = link;
        return HauntConfig.FRIEND_VOICES.get() && (current == null || current.allowsRecording());
    }

    public static boolean isConnected(ServerPlayer player) {
        Link current = link;
        return current != null && current.isConnected(player.getUUID());
    }

    /** True if there is something this player could say now, and nobody remembers it any more. */
    public static synchronized boolean hasOld(ServerPlayer speaker) {
        return !isTalking(speaker.getUUID()) && CLIPS.getOrDefault(speaker.getUUID(), List.of()).stream().anyMatch(VoiceMemory::isOld);
    }

    public static synchronized boolean hasAny(ServerPlayer speaker) {
        return !isTalking(speaker.getUUID()) && !CLIPS.getOrDefault(speaker.getUUID(), List.of()).isEmpty();
    }

    public static synchronized int count(ServerPlayer speaker) {
        return CLIPS.getOrDefault(speaker.getUUID(), List.of()).size();
    }

    /** Remembers what somebody said who was just killed by a monster. */
    public static void died(ServerPlayer player) {
        UUID id = player.getUUID();
        if (!mayRecord(id)) return;
        ResourceKey<Level> dimension = player.level().dimension();
        Vec3 pos = player.getEyePosition();
        long time = System.currentTimeMillis();
        HauntDirector.later(LAST_WORDS_DELAY, () -> {
            synchronized (VoiceMemory.class) {
                Clip clip = NEWEST.get(id);
                if (clip == null || time - clip.time() > LAST_WORDS_AGE) return;
                CLIPS.getOrDefault(id, new ArrayList<>()).remove(clip);
                LAST_WORDS.put(id, new LastWords(clip, dimension, pos));
            }
        });
    }

    /** Plays them if the player is near such a place. With now, also right after the death. */
    public static boolean speakLastWords(ServerPlayer player, boolean now) {
        Link current = link;
        if (current == null || !isEnabled() || !isConnected(player)) return false;
        LastWords words = takeLastWords(player, now);
        if (words == null) return false;
        Set<UUID> listeners = player.serverLevel().players().stream().filter(other -> other.position().distanceTo(words.pos()) < LAST_WORDS_HEARD).map(ServerPlayer::getUUID).collect(Collectors.toSet());
        current.play(player.serverLevel(), listeners, words.pos(), words.clip());
        return true;
    }

    @Nullable
    private static synchronized LastWords takeLastWords(ServerPlayer player, boolean now) {
        for (Map.Entry<UUID, LastWords> entry : LAST_WORDS.entrySet()) {
            LastWords words = entry.getValue();
            if (!words.dimension().equals(player.level().dimension()) || words.pos().distanceTo(player.position()) > LAST_WORDS_NEAR) continue;
            if (!now && System.currentTimeMillis() - words.clip().time() < LAST_WORDS_REST) continue;
            LAST_WORDS.remove(entry.getKey());
            return words;
        }
        return null;
    }

    /** Only the listeners hear it. Every phrase is used once, because the second time everybody would know. */
    public static boolean speak(ServerPlayer speaker, List<ServerPlayer> listeners, Vec3 pos, RandomSource random) {
        Link current = link;
        if (current == null || listeners.isEmpty() || !isEnabled()) return false;
        Clip clip = take(speaker.getUUID(), random);
        if (clip == null) return false;
        current.play(listeners.getFirst().serverLevel(), listeners.stream().map(ServerPlayer::getUUID).collect(Collectors.toSet()), pos, clip);
        return true;
    }

    @Nullable
    private static synchronized Clip take(UUID speaker, RandomSource random) {
        List<Clip> clips = CLIPS.getOrDefault(speaker, List.of());
        if (clips.isEmpty()) return null;
        List<Clip> old = clips.stream().filter(VoiceMemory::isOld).toList();
        List<Clip> choice = old.isEmpty() ? clips : old;
        Clip clip = choice.get(random.nextInt(choice.size()));
        clips.remove(clip);
        return clip;
    }

    private static boolean isOld(Clip clip) {
        return System.currentTimeMillis() - clip.time() >= FORGOTTEN_AFTER;
    }

    private static boolean isTalking(UUID player) {
        return System.currentTimeMillis() - LAST_SPOKE.getOrDefault(player, 0L) < TALKING;
    }

    private VoiceMemory() {}
}
