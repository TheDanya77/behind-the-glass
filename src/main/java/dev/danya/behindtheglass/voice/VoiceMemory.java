package dev.danya.behindtheglass.voice;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.haunt.HauntData;
import dev.danya.behindtheglass.haunt.PlayerHaunt;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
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
    private static final double MIN_LOUDNESS = 500;
    private static final double QUIET = 0.1;

    private static final int MAX_CLIPS = 8;
    /** So that one long talk does not fill the whole memory. */
    private static final long CLIP_SPACING = 15_000;
    /** Everybody still remembers what was said a moment ago. */
    private static final long FORGOTTEN_AFTER = 120_000;
    /** Nobody can speak in two places at once. */
    private static final long TALKING = 5_000;

    /** The voice chat mod, if it is installed. */
    interface Link {
        /** The voice chat has an option of its own that forbids recording. */
        boolean allowsRecording();

        boolean isConnected(UUID player);

        void play(ServerPlayer listener, Vec3 pos, Clip clip);

        void stop(UUID speaker);
    }

    /** Everything as it came from the client, still compressed. Only the frames from start to end are played. */
    record Clip(UUID speaker, List<byte[]> frames, int start, int end, long time) {}

    @Nullable private static volatile Link link;
    private static final Set<UUID> ALLOWED = new HashSet<>();
    private static final Map<UUID, List<Clip>> CLIPS = new HashMap<>();
    private static final Map<UUID, Long> LAST_SPOKE = new HashMap<>();

    public static void register(IEventBus bus) {
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> forget(event.getEntity().getUUID()));
        bus.addListener((ServerStoppedEvent event) -> clear());
    }

    static void setLink(@Nullable Link newLink) {
        link = newLink;
    }

    private static synchronized void clear() {
        ALLOWED.clear();
        CLIPS.clear();
        LAST_SPOKE.clear();
    }

    // ------------------------------------------------------------------ permission

    /** Nothing is recorded before the player was told about it. */
    public static void tick(ServerPlayer player, PlayerHaunt haunt) {
        if (haunt.voiceOff || !isEnabled() || !isConnected(player)) return;
        if (player.server.getPlayerList().getPlayerCount() < 2 || !allow(player.getUUID())) return;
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
        }
        Link current = link;
        if (current != null) current.stop(player);
    }

    static synchronized boolean mayRecord(UUID player) {
        return ALLOWED.contains(player) && isEnabled();
    }

    // ------------------------------------------------------------------ remembering

    static synchronized void spoke(UUID player) {
        LAST_SPOKE.put(player, System.currentTimeMillis());
    }

    static synchronized boolean wantsMore(UUID player) {
        List<Clip> clips = CLIPS.get(player);
        return clips == null || clips.isEmpty() || System.currentTimeMillis() - clips.getLast().time() >= CLIP_SPACING;
    }

    static synchronized void add(Clip clip) {
        // The player may have said no while the clip was being checked.
        if (!mayRecord(clip.speaker())) return;
        List<Clip> clips = CLIPS.computeIfAbsent(clip.speaker(), key -> new ArrayList<>());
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

    /** Only the listener hears it. Every phrase is used once, because the second time everybody would know. */
    public static boolean speak(ServerPlayer speaker, ServerPlayer listener, Vec3 pos, RandomSource random) {
        Link current = link;
        Clip clip = take(speaker.getUUID(), random);
        if (current == null || clip == null || !isEnabled()) return false;
        current.play(listener, pos, clip);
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
