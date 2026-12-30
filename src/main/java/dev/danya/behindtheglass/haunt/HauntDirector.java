package dev.danya.behindtheglass.haunt;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.BentEntity;
import dev.danya.behindtheglass.entity.GallowsEntity;
import dev.danya.behindtheglass.entity.HauntEntity;
import dev.danya.behindtheglass.entity.KnockerEntity;
import dev.danya.behindtheglass.entity.MimicEntity;
import dev.danya.behindtheglass.entity.TenantEntity;
import dev.danya.behindtheglass.home.DoorSpot;
import dev.danya.behindtheglass.home.HomeCandidate;
import dev.danya.behindtheglass.home.HomeFinder;
import dev.danya.behindtheglass.home.HomeLayout;
import dev.danya.behindtheglass.home.HomeScanner;
import dev.danya.behindtheglass.home.HomeTracker;
import dev.danya.behindtheglass.home.WindowSpot;
import dev.danya.behindtheglass.item.GlassWardBlock;
import dev.danya.behindtheglass.net.DreadPayload;
import dev.danya.behindtheglass.util.CaveSpots;
import dev.danya.behindtheglass.util.Sight;
import dev.danya.behindtheglass.voice.VoiceMemory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Decides, separately for every player, what happens and when. Long silence is part of the design. */
public final class HauntDirector {
    private record Task(long time, Runnable action) {}

    private static final List<Task> TASKS = new ArrayList<>();
    private static long ticks;
    /** Players who are this close to each other hear the same things. */
    static final double GROUP_RADIUS = 24;
    private static final int TREE_SAMPLES = 700;
    private static final double TREE_MIN = 14;
    private static final double TREE_MAX = 32;
    /** Far enough to hear it and see it come running on four legs. */
    private static final double MAULER_DISTANCE = 44;
    /** It should be a shape behind the trees first. Not further, because the world has to be loaded there. */
    /** Water or your home all around: it looks for a place further away. */
    private static final int RISE_NEAR_TRIES = 40;
    private static final int RISE_TRIES = 120;
    private static final int RISE_FARTHEST = 90;
    private static final double GALLOWS_WATCH_DISTANCE = 78;
    private static final double GALLOWS_DREAD = 90;
    /** Always out of the ground. Every third time right in front of you, or behind you. */
    private static final float GALLOWS_CLOSE = 0.35F;
    /** It may walk over a house, but it does not come up inside. */
    private static final double RISE_FROM_HOME = 24;
    private static final double ALTAR_RANGE = 64;
    private static final double ALTAR_GIANTS = 160;
    /** Set while a place of the story places its visitors. */
    private static boolean inStoryPlace;
    /** Watchers stand at least this far apart. */
    private static final double TREE_GAP = 4;
    /** Those that dig get down by themselves, so they may also start far above. */
    private static final int DIGGER_MAX_DEPTH = 45;
    private static final double DARK_DISTANCE = 18;
    private static final double DARK_SPREAD = 12;
    /** So often a hunter comes out of the ground or the air in front of your eyes and not behind your back. */
    private static final float ARRIVES_IN_VIEW = 0.5F;
    private static final double IN_VIEW_ANGLE = 1.3;
    private static final int IN_VIEW_TRIES = 16;
    private static final int EYES_MIN = 14;
    private static final int EYES_MAX = 24;
    private static final int EYES_MAX_LIGHT = 2;
    /** Mining should stay playable: most hunts that would start in a cave turn into silence. */
    private static final float CAVE_HUNT_CHANCE = 0.25F;

    public static void register(IEventBus bus) {
        bus.addListener(HauntDirector::onServerTick);
        bus.addListener(HauntDirector::onWakeUp);
        bus.addListener(HauntDirector::onServerStopped);
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        TASKS.clear();
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        ticks++;
        if (!TASKS.isEmpty()) {
            List<Task> due = new ArrayList<>();
            for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
                Task task = it.next();
                if (task.time <= ticks) {
                    due.add(task);
                    it.remove();
                }
            }
            due.forEach(task -> task.action.run());
        }
        if (ticks % 10 != 0) return;
        for (ServerPlayer player : List.copyOf(event.getServer().getPlayerList().getPlayers())) tick(player);
    }

    public static void later(int delay, Runnable action) {
        TASKS.add(new Task(ticks + delay, action));
    }

    private static HauntData data(ServerPlayer player) {
        return HauntData.get(player.server);
    }

    public static PlayerHaunt haunt(ServerPlayer player) {
        return data(player).player(player.getUUID());
    }

    @Nullable
    public static HomeLayout layoutFor(MinecraftServer server, @Nullable UUID player) {
        return player == null ? null : HauntData.get(server).player(player).layout;
    }

    private static void tick(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        PlayerHaunt haunt = haunt(player);
        long now = level.getGameTime();
        // Before the spectator check: flying through the walls is the best way to look at the scan.
        if (haunt.debug) HouseDebug.tick(player, haunt, ticks);
        VoiceMemory.tick(player, haunt);
        if (player.isSpectator() || !player.isAlive()) return;

        if (ticks % 100 == 0) HomeTracker.sample(player, haunt);
        HomeLayout.Readiness checked = HomeFinder.tick(player, haunt);
        if (checked != null && haunt.debug) HouseDebug.checked(player, checked);
        countNights(player, haunt, level);
        // Moved to another house: do not wait for the next look at it.
        if (ticks % 40 == 0 && haunt.homeNear(player, 64) instanceof HomeCandidate near && near != haunt.scanned) haunt.nextScan = now;
        if (now >= haunt.nextScan) {
            haunt.nextScan = now + 600;
            rescan(player, haunt);
        }
        if (ticks % 20 == 0) sendDread(player, level);
        if (ticks % 20 == 0 && !player.isCreative() && level.getDifficulty() != Difficulty.PEACEFUL) StoryPlaces.tick(player, haunt);

        int phase = haunt.phase();
        if (phase == 0 || !level.isNight() || level.getDifficulty() == Difficulty.PEACEFUL || player.isCreative()) {
            haunt.nextEvent = -1;
            haunt.sleepRolled = false;
            return;
        }
        if (player.isSleeping()) {
            maybeWake(player, haunt, phase);
            return;
        }
        haunt.sleepRolled = false;
        if (haunt.nextEvent < 0 || haunt.nextEvent - now > 24000) haunt.nextEvent = now + delay(player.getRandom(), phase) / 2;

        // It knows when you usually go to bed.
        long time = level.getDayTime() % 24000L;
        long day = level.getDayTime() / 24000L;
        if (phase >= 2 && haunt.bedtime >= 0 && Math.abs(time - haunt.bedtime) < 150 && haunt.lastBedtimeVisitDay != day && !monstersNear(player)) {
            haunt.lastBedtimeVisitDay = day;
            if (player.getRandom().nextBoolean() && run(player, HauntEvent.WATCH_WINDOW)) {
                haunt.nextEvent = now + delay(player.getRandom(), phase);
                return;
            }
        }

        if (ticks % 40 == 0) VoiceMemory.speakLastWords(player, false);
        if (now < haunt.nextEvent) return;
        haunt.nextEvent = now + delay(player.getRandom(), phase);
        if (monstersNear(player)) return;
        for (int attempt = 0; attempt < 4; attempt++) {
            HauntEvent event = pick(player, haunt, phase);
            if (event != null && event.isHunt() && inCave(player, haunt) && player.getRandom().nextFloat() >= CAVE_HUNT_CHANCE) return;
            if (event != null && run(player, event)) {
                haunt.lastEvent = event;
                // The others were part of it. Otherwise a group would hear something all the time.
                for (ServerPlayer other : group(player)) {
                    PlayerHaunt theirs = haunt(other);
                    if (other != player && theirs.nextEvent >= 0) theirs.nextEvent = Math.max(theirs.nextEvent, now + delay(player.getRandom(), phase) / 2);
                }
                return;
            }
        }
    }

    private static int delay(RandomSource random, int phase) {
        int min = new int[] {0, 2400, 1800, 1300, 1000}[phase];
        return (int) ((min + random.nextInt(min)) / HauntConfig.EVENT_RATE.get());
    }

    private static void countNights(ServerPlayer player, PlayerHaunt haunt, ServerLevel level) {
        if (level.dimensionType().hasFixedTime()) return;
        long day = level.getDayTime() / 24000L;
        if (haunt.lastDay < 0 || day < haunt.lastDay) haunt.lastDay = day;
        if (day == haunt.lastDay) return;
        haunt.lastDay = day;
        if (haunt.home() != null) haunt.nights++;
        haunt.candidates.forEach(c -> c.score *= 0.97F);
        haunt.candidates.removeIf(c -> c.score < 1);
        data(player).setDirty();
    }

    /** Looks at the house again, because players rebuild. */
    public static void rescan(ServerPlayer player, PlayerHaunt haunt) {
        HomeCandidate home = haunt.homeNear(player, 64);
        if (home == null) {
            if (haunt.home() == null) haunt.layout = null;
            return;
        }
        if (home != haunt.scanned) haunt.layout = null;
        haunt.scanned = home;
        HomeLayout layout = home.lastInside == null ? null : HomeScanner.scan(player.serverLevel(), home.lastInside);
        if (layout == null) layout = HomeScanner.scan(player.serverLevel(), home.center.above());
        haunt.scanFailed = layout == null;
        if (layout == null) return;
        haunt.layout = layout;
        if (!home.house && layout.readiness() == HomeLayout.Readiness.READY) {
            home.house = true;
            data(player).setDirty();
        }
    }

    private static boolean monstersNear(ServerPlayer player) {
        return !player.serverLevel().getEntitiesOfClass(HauntEntity.class, player.getBoundingBox().inflate(80)).isEmpty();
    }

    private static void sendDread(ServerPlayer player, ServerLevel level) {
        float dread = 0;
        for (HauntEntity monster : level.getEntitiesOfClass(HauntEntity.class, player.getBoundingBox().inflate(28))) {
            if (monster.isHunting() && !(monster instanceof GallowsEntity)) dread = Math.max(dread, 1 - Math.max(0, monster.distanceTo(player) - 4) / 26);
        }
        float fog = dread;
        for (GallowsEntity giant : level.getEntitiesOfClass(GallowsEntity.class, player.getBoundingBox().inflate(GALLOWS_DREAD))) {
            if (giant.isHunting()) dread = Math.max(dread, (float) Mth.clamp(1 - giant.distanceTo(player) / GALLOWS_DREAD, 0, 1));
        }
        if (dread > 0) PacketDistributor.sendToPlayer(player, new DreadPayload(dread, fog));
    }

    // ------------------------------------------------------------------ choosing

    @Nullable
    private static HauntEvent pick(ServerPlayer player, PlayerHaunt haunt, int phase) {
        boolean home = haunt.homeNear(player, 48) != null && haunt.layout != null;
        boolean inside = home && haunt.layout.contains(player.blockPosition());
        Map<HauntEvent, Integer> weights = new EnumMap<>(HauntEvent.class);
        if (inside) {
            weights.put(HauntEvent.ROOF_STEPS, phase == 1 ? 10 : 5);
            weights.put(HauntEvent.TAP, phase == 1 ? 10 : 4);
            weights.put(HauntEvent.WATCH_TREES, 4);
            if (phase >= 2) {
                weights.put(HauntEvent.WATCH_TREES_GROUP, phase == 2 ? 2 : 4);
                weights.put(HauntEvent.WATCH_WINDOW, 12);
                weights.put(HauntEvent.WATCH_UPPER, 7);
                weights.put(HauntEvent.BREATH, 3);
                weights.put(HauntEvent.KNOCK, phase == 2 ? 3 : 9);
            }
        } else if (inCave(player, haunt)) {
            weights.put(HauntEvent.PICKAXE, 9);
            weights.put(HauntEvent.WALL_SCRATCH, 9);
            weights.put(HauntEvent.FOOTSTEPS, 6);
            if (phase >= 2) {
                weights.put(HauntEvent.TORCHES_OUT, 8);
                weights.put(HauntEvent.CAVE_EYES, 9);
                weights.put(HauntEvent.BREATH, 4);
            }
        } else {
            weights.put(HauntEvent.FOOTSTEPS, 8);
            weights.put(HauntEvent.FIGURE, 7);
            weights.put(HauntEvent.WATCH_TREES, 8);
            if (phase >= 2) weights.put(HauntEvent.WATCH_TREES_GROUP, 5);
            if (phase >= 2) weights.put(HauntEvent.BREATH, 4);
            if (phase >= 2) weights.put(HauntEvent.WATCH_GALLOWS, 3);
            if (phase >= 2 && home) weights.put(HauntEvent.WATCH_FROM_INSIDE, 12);
            // Alone you meet yourself. That should stay something special.
            if (phase >= 3) weights.put(HauntEvent.FALSE_FRIEND, Stalking.isAlone(player) ? 2 : Stalking.hasDistantFriend(player) ? 7 : 0);
        }
        weights.put(HauntEvent.SILENCE, 5);
        if (Stalking.hasDistantFriend(player)) {
            // In a cave a voice gives itself away, digging does not.
            boolean voice = !inCave(player, haunt) && !Stalking.voices(player, true).isEmpty();
            weights.put(HauntEvent.FRIEND, voice ? 5 : 9);
            if (voice) weights.put(HauntEvent.FRIEND_VOICE, 8);
        }
        if (phase >= 3) {
            int hunt = phase == 4 ? 9 : 2;
            // The two that need a house. Nobody else comes to the window or the door.
            int house = phase == 4 ? 15 : 4;
            weights.put(HauntEvent.HUNT_TENANT, inside ? house : hunt);
            weights.put(HauntEvent.HUNT_BENT, hunt);
            weights.put(HauntEvent.HUNT_RIPPER, phase == 4 ? 7 : 1);
            weights.put(HauntEvent.HUNT_SNATCHER, phase == 4 ? 7 : 1);
            if (phase == 4) weights.put(HauntEvent.HUNT_MAULER, 6);
            // In a cave there is nothing to see anyway.
            weights.put(HauntEvent.HUNT_LISTENER, inCave(player, haunt) ? hunt + 5 : phase == 4 ? 7 : 1);
            // Rare. It flattens whatever it walks over.
            if (phase == 4) weights.put(HauntEvent.HUNT_GALLOWS, 2);
            if (inside) weights.put(HauntEvent.HUNT_KNOCKER, house);
        }
        weights.remove(haunt.lastEvent);
        int total = weights.values().stream().mapToInt(Integer::intValue).sum();
        if (total == 0) return null;
        int roll = player.getRandom().nextInt(total);
        for (Map.Entry<HauntEvent, Integer> entry : weights.entrySet()) {
            roll -= entry.getValue();
            if (roll < 0) return entry.getKey();
        }
        return null;
    }

    /** Deep under the ground, and not in the cellar of the own house. */
    private static boolean inCave(ServerPlayer player, PlayerHaunt haunt) {
        boolean atHome = haunt.homeNear(player, 64) != null && haunt.layout != null && haunt.layout.contains(player.blockPosition());
        return !atHome && CaveSpots.isDeep(player.level(), player.blockPosition());
    }

    /** Returns false if the event is not possible right now. */
    public static boolean run(ServerPlayer player, HauntEvent event) {
        return run(player, event, new EventAttempt(player, false));
    }

    /** For the commands. Returns null if it has begun, otherwise the reason why not. */
    @Nullable
    public static Component runByCommand(ServerPlayer player, HauntEvent event) {
        EventAttempt attempt = new EventAttempt(player, event.isHunt());
        rescan(player, haunt(player));
        if (player.level().getDifficulty() == Difficulty.PEACEFUL) attempt.fail("peaceful");
        else if (run(player, event, attempt)) return null;
        return attempt.reason();
    }

    private static boolean run(ServerPlayer player, HauntEvent event, EventAttempt attempt) {
        PlayerHaunt haunt = haunt(player);
        HomeLayout layout = haunt.homeNear(player, 64) == null ? null : haunt.layout;
        boolean done = switch (event) {
            case ROOF_STEPS -> roofSteps(attempt, player, layout);
            case TAP -> tap(attempt, player, layout);
            case FOOTSTEPS -> Stalking.footsteps(player);
            case BREATH -> breath(player);
            case FIGURE -> figure(attempt, player);
            case WATCH_TREES -> watchTrees(attempt, player, layout, 1);
            case WATCH_TREES_GROUP -> watchTrees(attempt, player, layout, 4);
            case WATCH_GALLOWS -> watchGallows(attempt, player);
            case WATCH_WINDOW -> watchWindow(attempt, player, layout, false);
            case WATCH_UPPER -> watchUpper(attempt, player, layout);
            case WATCH_FROM_INSIDE -> watchFromInside(attempt, player, layout);
            case KNOCK -> knock(attempt, player, haunt, layout, false);
            case FRIEND -> Stalking.friend(attempt, player);
            case FRIEND_VOICE -> Stalking.friendVoice(attempt, player);
            case LAST_WORDS -> Stalking.lastWords(attempt, player);
            case FALSE_FRIEND -> falseFriend(attempt, player, layout);
            case SILENCE -> Stalking.silence(player, haunt.phase());
            case WALL_SCRATCH -> Stalking.wallScratch(attempt, player);
            case PICKAXE -> Stalking.pickaxe(attempt, player);
            case TORCHES_OUT -> Stalking.torchesOut(attempt, player, layout);
            case CAVE_EYES -> caveEyes(attempt, player, layout);
            case HUNT_TENANT -> watchWindow(attempt, player, layout, true) || huntFromDark(attempt, player, ModRegistry.TENANT.get());
            case HUNT_BENT -> huntFromDark(attempt, player, ModRegistry.BENT.get());
            case HUNT_KNOCKER -> knock(attempt, player, haunt, layout, true);
            case HUNT_RIPPER -> huntFromDark(attempt, player, ModRegistry.RIPPER.get());
            case HUNT_MAULER -> huntFromDark(attempt, player, ModRegistry.MAULER.get());
            case HUNT_SNATCHER -> huntFromDark(attempt, player, ModRegistry.SNATCHER.get());
            case HUNT_LISTENER -> huntFromDark(attempt, player, ModRegistry.LISTENER.get());
            case HUNT_GALLOWS -> huntGallows(attempt, player);
        };
        if (done && event.isHunt()) {
            haunt.calmDown();
            data(player).setDirty();
        }
        return done;
    }

    // ------------------------------------------------------------------ sounds without anything that makes them

    /** Everybody who is together with this player, and the player. They all hear the same, so nobody can say that it was imagined. */
    static List<ServerPlayer> group(ServerPlayer player) {
        List<ServerPlayer> group = new ArrayList<>(List.of(player));
        for (ServerPlayer other : player.serverLevel().players()) {
            if (other != player && other.isAlive() && !other.isSpectator() && other.distanceTo(player) < GROUP_RADIUS) group.add(other);
        }
        return group;
    }

    static void playTo(ServerPlayer player, SoundEvent sound, Vec3 pos, float volume, float pitch) {
        playTo(player, sound, SoundSource.HOSTILE, pos, volume, pitch);
    }

    static void playTo(ServerPlayer player, SoundEvent sound, SoundSource source, Vec3 pos, float volume, float pitch) {
        for (ServerPlayer listener : group(player)) whisperTo(listener, sound, source, pos, volume, pitch);
    }

    /** Only for one of them. */

    public static void whisperTo(ServerPlayer player, SoundEvent sound, Vec3 pos, float volume, float pitch) {
        whisperTo(player, sound, SoundSource.HOSTILE, pos, volume, pitch);
    }

    static void whisperTo(ServerPlayer player, SoundEvent sound, SoundSource source, Vec3 pos, float volume, float pitch) {
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source,
                pos.x, pos.y, pos.z, volume, pitch, player.getRandom().nextLong()));
    }

    /** Why there is no scanned house to work with. */
    private static boolean noLayout(EventAttempt attempt, ServerPlayer player) {
        PlayerHaunt haunt = haunt(player);
        if (haunt.home() == null) return attempt.fail("no_home");
        return attempt.fail(haunt.homeNear(player, 64) == null ? "far_home" : "no_scan");
    }

    private static boolean roofSteps(EventAttempt attempt, ServerPlayer player, @Nullable HomeLayout layout) {
        if (layout == null) return noLayout(attempt, player);
        if (layout.roof().isEmpty()) return attempt.fail("no_roof");
        RandomSource random = player.getRandom();
        Vec3 from = Vec3.atCenterOf(layout.roof().get(random.nextInt(layout.roof().size())));
        // Walks from a random corner to the spot right above the player and stops there.
        Vec3 to = new Vec3(player.getX(), from.y, player.getZ());
        int steps = 6 + random.nextInt(5);
        for (int i = 0; i < steps; i++) {
            Vec3 pos = from.lerp(to, (double) i / (steps - 1));
            later(i * 14 + random.nextInt(4), () -> playTo(player, ModRegistry.ROOF_STEPS.get(), pos, 1.8F, 0.9F + random.nextFloat() * 0.15F));
        }
        if (random.nextInt(3) == 0) later(steps * 14 + 60, () -> playTo(player, ModRegistry.SCRATCH.get(), to, 1.0F, 1.0F));
        return true;
    }

    private static boolean tap(EventAttempt attempt, ServerPlayer player, @Nullable HomeLayout layout) {
        if (layout == null) return noLayout(attempt, player);
        WindowSpot window = layout.windows().stream().filter(WindowSpot::glass)
                .min(Comparator.comparingDouble(w -> w.center().distSqr(player.blockPosition()))).orElse(null);
        if (window == null) return attempt.fail("no_glass");
        playTo(player, ModRegistry.TAP_GLASS.get(), Vec3.atCenterOf(window.center()), 1.5F, 1.0F);
        return true;
    }

    static Vec3 behind(ServerPlayer player, double distance) {
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        return player.position().subtract(look.scale(distance));
    }

    private static boolean breath(ServerPlayer player) {
        SoundEvent sound = player.getRandom().nextInt(3) == 0 ? ModRegistry.WHISPER.get() : ModRegistry.BREATH.get();
        playTo(player, sound, behind(player, 0.8).add(0, 1.6, 0), 0.8F, 1.0F);
        return true;
    }

    // ------------------------------------------------------------------ somebody is there

    @Nullable
    private static <T extends HauntEntity> T spawn(ServerPlayer player, EntityType<T> type, Vec3 pos, Vec3 lookAt, Action action) {
        T monster = type.create(player.serverLevel());
        if (monster == null) return null;
        float yaw = (float) (Mth.atan2(lookAt.z - pos.z, lookAt.x - pos.x) * Mth.RAD_TO_DEG) - 90;
        monster.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        monster.setYHeadRot(yaw);
        monster.setYBodyRot(yaw);
        monster.setVictim(player);
        monster.setAction(action);
        if (inStoryPlace) monster.stayByDay();
        // Whatever only stands somewhere should simply be there when you turn around.
        if (action != Action.STAND) monster.startArrival();
        return player.serverLevel().addFreshEntity(monster) ? monster : null;
    }

    private static boolean figure(EventAttempt attempt, ServerPlayer player) {
        Vec3 pos = openSpot(attempt, player, 26, 42);
        if (pos == null) return attempt.fail("no_open");
        return spawn(player, ModRegistry.TENANT.get(), pos, player.position(), Action.STAND) != null;
    }

    /** On the surface, in view as soon as somebody turns that way. */
    @Nullable
    private static Vec3 openSpot(EventAttempt attempt, ServerPlayer player, double min, double max) {
        ServerLevel level = player.serverLevel();
        RandomSource random = player.getRandom();
        for (int i = 0; i < 24; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = min + random.nextDouble() * (max - min);
            BlockPos column = BlockPos.containing(player.getX() + Math.cos(angle) * distance, player.getY(), player.getZ() + Math.sin(angle) * distance);
            if (!level.isLoaded(column)) continue;
            BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            Vec3 pos = Vec3.atBottomCenterOf(ground);
            if (Math.abs(ground.getY() - player.getY()) > 14 || !level.getFluidState(ground.below()).isEmpty()) continue;
            if (!attempt.observed(pos) && Sight.clear(level, player.getEyePosition(), pos.add(0, 2, 0))) return pos;
        }
        return null;
    }

    /** A copy of somebody who is far away, busy with a tree. Alone in the world, it is a copy of the player. */
    private static boolean falseFriend(EventAttempt attempt, ServerPlayer player, @Nullable HomeLayout layout) {
        ServerLevel level = player.serverLevel();
        List<ServerPlayer> friends = Stalking.distantFriends(player);
        if (friends.isEmpty() && !Stalking.isAlone(player)) return attempt.fail("no_friend", (int) Stalking.FRIEND_AWAY);
        if (level.dimensionType().hasCeiling()) return attempt.fail("ceiling");
        if (CaveSpots.isDeep(level, player.blockPosition())) return attempt.fail("too_deep");
        ServerPlayer friend = friends.isEmpty() ? player : farAway(player, friends);
        Vec3 pos = null;
        BlockPos trunk = null;
        for (Vec3 spot : treeSpots(attempt, player, layout)) {
            if (!Sight.clear(level, player.getEyePosition(), spot.add(0, 1.6, 0))) continue;
            BlockPos ground = BlockPos.containing(spot);
            // Low leaves would hide its face while it changes. Such a tree is only the second choice.
            boolean free = level.getBlockState(ground.above(2)).isAir() && level.getBlockState(ground.above(3)).isAir();
            if (!free && pos != null) continue;
            Vec3 away = spot.subtract(player.position()).multiply(1, 0, 1).normalize();
            boolean found = false;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                // The tree has to be in front of it when its back is turned to the player.
                if (!isTrunk(level, ground.relative(side)) || away.dot(Vec3.atLowerCornerOf(side.getNormal())) < 0.35) continue;
                pos = spot;
                trunk = ground.relative(side).above();
                found = true;
            }
            if (found && free) break;
        }
        if (pos == null) pos = openSpot(attempt, player, 18, 32);
        if (pos == null) return attempt.fail("no_open");
        Vec3 ahead = trunk == null ? pos.scale(2).subtract(player.position()) : Vec3.atCenterOf(trunk);
        MimicEntity mimic = spawn(player, ModRegistry.MIMIC.get(), pos, ahead, Action.STAND);
        if (mimic == null) return attempt.fail("spawn");
        mimic.disguise(friend, trunk != null && level.getBlockState(trunk).is(BlockTags.LOGS) ? trunk : null);
        return true;
    }

    /** Best is one the client does not know about, or a map mod shows the same player twice. Otherwise the farthest. */
    private static ServerPlayer farAway(ServerPlayer player, List<ServerPlayer> friends) {
        double view = player.server.getPlayerList().getViewDistance() * 16 + 16;
        List<ServerPlayer> unseen = friends.stream().filter(friend -> friend.level() != player.level() || friend.distanceTo(player) > view).toList();
        if (!unseen.isEmpty()) return unseen.get(player.getRandom().nextInt(unseen.size()));
        return friends.stream().max(Comparator.comparingDouble(friend -> friend.distanceTo(player))).orElseThrow();
    }

    /** With the voice of a friend, for everybody around the player. False if there is nothing to say. */
    public static boolean speakAs(@Nullable UUID friend, ServerPlayer player, Vec3 pos) {
        ServerPlayer speaker = friend == null ? null : player.server.getPlayerList().getPlayer(friend);
        return speaker != null && speaker != player && VoiceMemory.hasAny(speaker) && VoiceMemory.speak(speaker, group(player), pos, player.getRandom());
    }

    /** One or several of them, each next to its own tree. They leave one by one when you look at them. */
    private static boolean watchTrees(EventAttempt attempt, ServerPlayer player, @Nullable HomeLayout layout, int count) {
        ServerLevel level = player.serverLevel();
        List<Vec3> spots = treeSpots(attempt, player, layout);
        List<EntityType<? extends HauntEntity>> types = new ArrayList<>(List.of(ModRegistry.TENANT.get(), ModRegistry.BENT.get(), ModRegistry.KNOCKER.get(), ModRegistry.RIPPER.get(), ModRegistry.MAULER.get(), ModRegistry.SNATCHER.get()));
        Collections.shuffle(types, new Random(player.getRandom().nextLong()));
        List<Vec3> chosen = new ArrayList<>();
        List<EntityType<? extends HauntEntity>> who = new ArrayList<>();
        for (EntityType<? extends HauntEntity> type : types) {
            if (chosen.size() == count) break;
            for (Vec3 spot : spots) {
                if (chosen.stream().anyMatch(other -> other.closerThan(spot, TREE_GAP))) continue;
                // The low ones disappear behind a small hill much sooner.
                if (!Sight.clear(level, player.getEyePosition(), spot.add(0, type.getHeight() * 0.8, 0))) continue;
                chosen.add(spot);
                who.add(type);
                break;
            }
        }
        // One of them alone is a different event.
        if (chosen.size() < Math.min(count, 2)) return attempt.fail("no_trees");
        for (int i = 0; i < chosen.size(); i++) {
            HauntEntity monster = spawn(player, who.get(i), chosen.get(i), player.position(), Action.STAND);
            if (monster != null) monster.linger();
        }
        Vec3 first = chosen.getFirst();
        // They are behind you. Something has to make you turn around.
        later(50, () -> playTo(player, ModRegistry.WHISPER.get(), first.add(0, 1.5, 0), 2.0F, 0.8F));
        return true;
    }

    /** Free places next to tree trunks that nobody is looking at. */
    private static List<Vec3> treeSpots(EventAttempt attempt, ServerPlayer player, @Nullable HomeLayout layout) {
        ServerLevel level = player.serverLevel();
        RandomSource random = player.getRandom();
        List<Vec3> spots = new ArrayList<>();
        for (int i = 0; i < TREE_SAMPLES; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = TREE_MIN + random.nextDouble() * (TREE_MAX - TREE_MIN);
            BlockPos column = BlockPos.containing(player.getX() + Math.cos(angle) * distance, player.getY(), player.getZ() + Math.sin(angle) * distance);
            if (!level.isLoaded(column)) continue;
            BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            if (Math.abs(ground.getY() - player.getY()) > 14 || !level.getFluidState(ground.below()).isEmpty()) continue;
            if (Direction.Plane.HORIZONTAL.stream().noneMatch(side -> isTrunk(level, ground.relative(side)))) continue;
            if (!level.getBlockState(ground).getCollisionShape(level, ground).isEmpty() || !level.getBlockState(ground.above()).getCollisionShape(level, ground.above()).isEmpty()) continue;
            Vec3 pos = Vec3.atBottomCenterOf(ground);
            if ((layout != null && layout.contains(ground)) || spots.contains(pos) || attempt.observed(pos)) continue;
            spots.add(pos);
        }
        return spots;
    }

    /** Logs with leaves on top. A log cabin is not a tree. */
    public static boolean isTrunk(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).is(BlockTags.LOGS)) return false;
        BlockPos.MutableBlockPos top = pos.mutable();
        for (int i = 0; i < 32 && level.getBlockState(top).is(BlockTags.LOGS); i++) top.move(Direction.UP);
        return level.getBlockState(top).is(BlockTags.LEAVES);
    }

    /** Leaning forward, the face is 1.5 blocks in front of the feet. So it stands that far away, with its nose on the glass. */
    @Nullable
    static Vec3 leanSpot(ServerLevel level, BlockPos pane, Direction side, int floorY) {
        Vec3 out = Vec3.atLowerCornerOf(side.getNormal());
        Vec3 spot = Vec3.atBottomCenterOf(pane).add(out.scale(2.05));
        for (int dy : new int[] {0, -1, 1}) {
            BlockPos feet = BlockPos.containing(spot.x, floorY + dy, spot.z);
            boolean ground = !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty();
            boolean space = level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
            if (ground && space && pane.getY() >= feet.getY()) return new Vec3(spot.x, feet.getY(), spot.z);
        }
        return null;
    }

    private static boolean watchWindow(EventAttempt attempt, ServerPlayer player, @Nullable HomeLayout layout, boolean thenAttack) {
        if (layout == null) return noLayout(attempt, player);
        if (!layout.contains(player.blockPosition())) return attempt.fail("not_inside");
        ServerLevel level = player.serverLevel();
        List<WindowSpot> windows = new ArrayList<>(layout.windows().stream()
                .filter(w -> w.reachableFromGround() && w.center().closerThan(player.blockPosition(), 18)).toList());
        windows.sort(Comparator.comparingDouble(w -> w.center().distSqr(player.blockPosition()) * (0.6 + player.getRandom().nextDouble())));
        for (WindowSpot window : windows) {
            Vec3 pos = leanSpot(level, window.center(), window.out(), window.stand().getY());
            if (pos == null || attempt.observed(pos)) continue;
            TenantEntity tenant = spawn(player, ModRegistry.TENANT.get(), pos, player.position(), Action.GLASS);
            if (tenant == null) return false;
            tenant.setWindow(window, thenAttack);
            return true;
        }
        return attempt.fail("no_window");
    }

    private static boolean watchUpper(EventAttempt attempt, ServerPlayer player, @Nullable HomeLayout layout) {
        if (layout == null) return noLayout(attempt, player);
        if (!layout.contains(player.blockPosition())) return attempt.fail("not_inside");
        ServerLevel level = player.serverLevel();
        for (WindowSpot window : layout.windows()) {
            if (window.reachableFromGround() || !window.center().closerThan(player.blockPosition(), 16)) continue;
            Vec3 pos = Vec3.atBottomCenterOf(window.outsideCell()).add(Vec3.atLowerCornerOf(window.out().getNormal()).scale(0.1));
            if (attempt.observed(pos)) continue;
            BentEntity bent = spawn(player, ModRegistry.BENT.get(), pos, Vec3.atCenterOf(window.inside()), Action.CLING);
            if (bent == null) return false;
            bent.setNoGravity(true);
            bent.setWindow(window, false);
            return true;
        }
        return attempt.fail("no_upper");
    }

    private static boolean watchFromInside(EventAttempt attempt, ServerPlayer player, @Nullable HomeLayout layout) {
        if (layout == null) return noLayout(attempt, player);
        if (layout.contains(player.blockPosition())) return attempt.fail("not_outside");
        ServerLevel level = player.serverLevel();
        for (WindowSpot window : layout.windows()) {
            Vec3 inside = Vec3.atBottomCenterOf(window.inside());
            double distance = inside.distanceTo(player.position());
            if (!window.glass() || distance < 11 || distance > 48) continue;
            // The player must be on the outer side of this wall.
            if (player.position().subtract(inside).dot(Vec3.atLowerCornerOf(window.out().getNormal())) < 4) continue;
            BlockPos floor = HomeScanner.floorBelow(level, window.inside());
            Vec3 pos = window.center().getY() - floor.getY() > 2 ? null : leanSpot(level, window.center(), window.out().getOpposite(), floor.getY());
            if (pos == null || attempt.observed(pos)) continue;
            TenantEntity tenant = spawn(player, ModRegistry.TENANT.get(), pos, player.position(), Action.GLASS);
            if (tenant == null) return false;
            tenant.setInsideHome(window);
            return true;
        }
        return attempt.fail("no_inside_window");
    }

    /** An arm's length from the door if there is ground, otherwise right in front of it. */
    private static Vec3 knockSpot(ServerLevel level, DoorSpot door) {
        Vec3 far = KnockerEntity.standOff(level, door.pos(), door.out());
        BlockPos feet = BlockPos.containing(far.x, door.stand().getY(), far.z);
        boolean ground = !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty();
        boolean space = level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
        return ground && space ? new Vec3(far.x, feet.getY(), far.z) : Vec3.atBottomCenterOf(door.stand());
    }

    private static boolean knock(EventAttempt attempt, ServerPlayer player, PlayerHaunt haunt, @Nullable HomeLayout layout, boolean breakIn) {
        HomeCandidate home = haunt.homeNear(player, 64);
        if (layout == null || home == null) return noLayout(attempt, player);
        if (!layout.contains(player.blockPosition())) return attempt.fail("not_inside");
        ServerLevel level = player.serverLevel();
        // The door you use most often.
        DoorSpot door = layout.doors().stream().max(Comparator.comparingInt(d -> home.doorUses.getOrDefault(d.pos(), 0))).orElse(null);
        if (door == null || !door.pos().closerThan(player.blockPosition(), 28)) return attempt.fail("no_door");
        Vec3 pos = knockSpot(level, door);
        if (haunt.phase() <= 2 && !breakIn) {
            // Early on there is nobody behind the door. That comes later.
            Vec3 sound = Vec3.atCenterOf(door.pos());
            level.playSound(null, sound.x, sound.y, sound.z, ModRegistry.KNOCK_SOFT.get(), SoundSource.HOSTILE, 1.5F, 1.0F);
            Stalking.voiceAtDoor(player, pos);
            return true;
        }
        if (attempt.observed(pos)) return attempt.fail("no_door");
        KnockerEntity knocker = spawn(player, ModRegistry.KNOCKER.get(), pos, Vec3.atCenterOf(door.pos()), Action.KNOCK);
        if (knocker == null) return false;
        knocker.setDoor(door, breakIn);
        if (!breakIn) Stalking.voiceAtDoor(player, pos);
        return true;
    }

    /** Stands where no light reaches, in view as soon as the player turns around. */
    private static boolean caveEyes(EventAttempt attempt, ServerPlayer player, @Nullable HomeLayout layout) {
        ServerLevel level = player.serverLevel();
        if (!CaveSpots.isDeep(level, player.blockPosition())) return attempt.fail("not_cave", CaveSpots.DEEP);
        List<BlockPos> spots = CaveSpots.find(level, player.blockPosition(), EYES_MIN, EYES_MAX);
        Collections.shuffle(spots, new Random(player.getRandom().nextLong()));
        for (BlockPos spot : spots) {
            if (level.getBrightness(LightLayer.BLOCK, spot) > EYES_MAX_LIGHT || layout != null && layout.contains(spot)) continue;
            // The tall ones would have their face in the ceiling.
            boolean high = level.getBlockState(spot.above(2)).getCollisionShape(level, spot.above(2)).isEmpty();
            List<EntityType<? extends HauntEntity>> types = high ? List.of(ModRegistry.TENANT.get(), ModRegistry.SNATCHER.get(), ModRegistry.BENT.get(), ModRegistry.RIPPER.get())
                    : List.of(ModRegistry.BENT.get(), ModRegistry.RIPPER.get());
            EntityType<? extends HauntEntity> type = types.get(player.getRandom().nextInt(types.size()));
            Vec3 pos = Vec3.atBottomCenterOf(spot);
            if (!Sight.clear(level, player.getEyePosition(), pos.add(0, type.getHeight() * 0.8, 0)) || attempt.observed(pos)) continue;
            if (spawn(player, type, pos, player.position(), Action.STAND) == null) return attempt.fail("spawn");
            // Something has to make the player turn around.
            later(50, () -> playTo(player, ModRegistry.BONE_CRACK.get(), pos.add(0, 1, 0), 2.0F, 0.7F));
            return true;
        }
        return attempt.fail("no_dark_view", EYES_MIN, EYES_MAX);
    }

    /** On foot out of the dark: through the cave if the player is in one, otherwise over the land. */
    private static boolean huntFromDark(EventAttempt attempt, ServerPlayer player, EntityType<? extends HauntEntity> type) {
        boolean deep = CaveSpots.isDeep(player.level(), player.blockPosition());
        // The Mauler needs room for its long run.
        boolean fits = deep && type != ModRegistry.MAULER.get();
        if (fits && inCave(player, haunt(player))) return huntFromCave(attempt, player, type) || huntFromLand(attempt, player, type, true);
        return huntFromLand(attempt, player, type, deep) || fits && huntFromCave(attempt, player, type);
    }

    private static boolean huntFromCave(EventAttempt attempt, ServerPlayer player, EntityType<? extends HauntEntity> type) {
        HomeLayout layout = haunt(player).layout;
        List<BlockPos> spots = CaveSpots.find(player.level(), player.blockPosition(), DARK_DISTANCE, DARK_DISTANCE + DARK_SPREAD);
        Collections.shuffle(spots, new Random(player.getRandom().nextLong()));
        if (layout != null) spots.removeIf(layout::contains);
        if (player.getRandom().nextFloat() < ARRIVES_IN_VIEW) {
            for (BlockPos spot : spots) {
                Vec3 pos = Vec3.atBottomCenterOf(spot);
                if (Sight.canSeePoint(player, pos.add(0, 1, 0), Math.cos(IN_VIEW_ANGLE / 2), DARK_DISTANCE + DARK_SPREAD)) return startHunt(attempt, player, type, pos);
            }
        }
        for (BlockPos spot : spots) {
            Vec3 pos = Vec3.atBottomCenterOf(spot);
            if (!attempt.observed(pos)) return startHunt(attempt, player, type, pos);
        }
        return attempt.fail("no_cave", (int) DARK_DISTANCE, (int) (DARK_DISTANCE + DARK_SPREAD));
    }

    private static boolean huntFromLand(EventAttempt attempt, ServerPlayer player, EntityType<? extends HauntEntity> type, boolean deep) {
        double from = type == ModRegistry.MAULER.get() ? MAULER_DISTANCE : DARK_DISTANCE;
        ServerLevel level = player.serverLevel();
        // The heightmap there is the bedrock roof.
        if (level.dimensionType().hasCeiling()) return attempt.fail(deep && type != ModRegistry.MAULER.get() ? "no_cave" : "ceiling", (int) from, (int) (from + DARK_SPREAD));
        RandomSource random = player.getRandom();
        boolean digs = type == ModRegistry.RIPPER.get() || type == ModRegistry.MAULER.get();
        int maxDepth = digs ? DIGGER_MAX_DEPTH : CaveSpots.DEEP;
        boolean inView = random.nextFloat() < ARRIVES_IN_VIEW;
        for (int i = 0; i < 40; i++) {
            boolean ahead = inView && i < IN_VIEW_TRIES;
            double angle = ahead ? player.getYRot() * Mth.DEG_TO_RAD + Mth.HALF_PI + (random.nextDouble() - 0.5) * IN_VIEW_ANGLE : random.nextDouble() * Math.PI * 2;
            double distance = from + random.nextDouble() * DARK_SPREAD;
            BlockPos column = BlockPos.containing(player.getX() + Math.cos(angle) * distance, player.getY(), player.getZ() + Math.sin(angle) * distance);
            if (!level.isLoaded(column)) continue;
            BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            if (!level.canSeeSky(player.blockPosition()) && Math.abs(ground.getY() - player.getY()) >= maxDepth) continue;
            if (!level.getFluidState(ground.below()).isEmpty()) continue;
            Vec3 pos = Vec3.atBottomCenterOf(ground);
            if (ahead ? Sight.clear(level, player.getEyePosition(), pos.add(0, 1, 0)) : !attempt.observed(pos)) return startHunt(attempt, player, type, pos);
        }
        return attempt.fail(!deep ? "no_ground" : type == ModRegistry.MAULER.get() ? "too_deep" : "no_cave", (int) from, (int) (from + DARK_SPREAD));
    }

    private static boolean startHunt(EventAttempt attempt, ServerPlayer player, EntityType<? extends HauntEntity> type, Vec3 pos) {
        return spawn(player, type, pos, player.position(), Action.HUNT) != null || attempt.fail("spawn");
    }

    /** In any direction, also where somebody looks. */
    private static boolean riseNear(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        RandomSource random = player.getRandom();
        HomeCandidate home = haunt(player).homeNear(player, 128);
        boolean close = random.nextFloat() < GALLOWS_CLOSE;
        for (int i = 0; i < RISE_TRIES; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = i >= RISE_NEAR_TRIES ? 40 + random.nextDouble() * (RISE_FARTHEST - 40) : close ? 24 + random.nextDouble() * 8 : 34 + random.nextDouble() * 28;
            BlockPos column = BlockPos.containing(player.getX() + Math.cos(angle) * distance, player.getY(), player.getZ() + Math.sin(angle) * distance);
            if (!level.isLoaded(column)) continue;
            BlockPos ground = level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR, column);
            if (ground.getY() - player.getY() > 20 || player.getY() - ground.getY() > DIGGER_MAX_DEPTH || !level.getFluidState(ground).isEmpty()) continue;
            if (home != null && home.center.closerThan(ground, RISE_FROM_HOME)) continue;
            if (!GlassWardBlock.near(level, ground, GlassWardBlock.KEEPS_AWAY).isEmpty()) continue;
            return GallowsEntity.rise(player, Vec3.atBottomCenterOf(ground));
        }
        return false;
    }

    /** The eye in the altar has found somebody. False if nobody is there, or one of them is already on its way. */
    public static boolean callGallows(ServerLevel level, BlockPos altar) {
        List<ServerPlayer> near = nearAltar(level, altar);
        if (near.isEmpty() || !level.getEntitiesOfClass(GallowsEntity.class, new AABB(altar).inflate(ALTAR_GIANTS)).isEmpty()) return false;
        return riseNear(near.get(level.random.nextInt(near.size())));
    }

    /** Sounds that could be the beginning of it. */
    public static void altarOmen(ServerLevel level, BlockPos altar) {
        List<ServerPlayer> near = nearAltar(level, altar);
        if (near.isEmpty()) return;
        ServerPlayer player = near.get(level.random.nextInt(near.size()));
        Vec3 side = Vec3.directionFromRotation(0, level.random.nextFloat() * 360);
        switch (level.random.nextInt(4)) {
            case 0 -> playTo(player, ModRegistry.GALLOWS_STEP.get(), player.position().add(side.scale(30)), 4, 0.45F);
            case 1 -> playTo(player, ModRegistry.WHISPER.get(), player.getEyePosition().add(side.scale(3)), 1.2F, 0.8F);
            case 2 -> playTo(player, ModRegistry.GALLOWS_CALL.get(), player.position().add(side.scale(60)), 5, 0.7F);
            default -> playTo(player, ModRegistry.GLASS_SQUEAK.get(), Vec3.atCenterOf(altar), 1.5F, 0.7F);
        }
    }

    private static List<ServerPlayer> nearAltar(ServerLevel level, BlockPos altar) {
        return level.players().stream().filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator() && p.blockPosition().closerThan(altar, ALTAR_RANGE)).toList();
    }

    /** What waits in a place of the story. By day, too. */
    static boolean placeScare(ServerPlayer player, String place) {
        EventAttempt attempt = new EventAttempt(player, false);
        inStoryPlace = true;
        try {
            return switch (place) {
                // The brother still looks in through the window that is whole.
                case StoryPlaces.BROTHERS -> watchWindow(attempt, player, HomeScanner.scan(player.serverLevel(), player.blockPosition()), false);
                case StoryPlaces.NEIGHBOUR -> neighbour(attempt, player);
                default -> watchTrees(attempt, player, null, 4) || figure(attempt, player);
            };
        } finally {
            inStoryPlace = false;
        }
    }

    /** The Listener lives in the closed mine. It comes out of the dark there at any time of the day. */
    static boolean mineHunt(ServerPlayer player) {
        return huntFromCave(new EventAttempt(player, false), player, ModRegistry.LISTENER.get());
    }

    /** Three knocks from outside, where there is no door any more. */
    private static boolean neighbour(EventAttempt attempt, ServerPlayer player) {
        Vec3 pos = openSpot(attempt, player, 13, 19);
        if (pos == null || spawn(player, ModRegistry.KNOCKER.get(), pos, player.position(), Action.STAND) == null) return false;
        Vec3 sound = player.position().lerp(pos, 0.25).add(0, 1.2, 0);
        for (int i = 0; i < 3; i++) later(i * 16, () -> playTo(player, ModRegistry.KNOCK_HARD.get(), sound, 1.6F, 0.9F));
        return true;
    }

    private static boolean huntGallows(EventAttempt attempt, ServerPlayer player) {
        if (player.level().dimensionType().hasCeiling()) return attempt.fail("ceiling");
        if (riseNear(player)) return true;
        return attempt.fail(CaveSpots.isDeep(player.level(), player.blockPosition()) ? "too_deep" : "no_ground", 24, RISE_FARTHEST);
    }

    /** Behind the player, on land that is about as high as theirs. */
    private static boolean watchGallows(EventAttempt attempt, ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        // The heightmap there is the bedrock roof.
        if (level.dimensionType().hasCeiling()) return attempt.fail("ceiling");
        RandomSource random = player.getRandom();
        for (int i = 0; i < 60; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = GALLOWS_WATCH_DISTANCE + random.nextDouble() * 14;
            BlockPos column = BlockPos.containing(player.getX() + Math.cos(angle) * distance, player.getY(), player.getZ() + Math.sin(angle) * distance);
            if (!level.isLoaded(column)) continue;
            Vec3 pos = Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR, column));
            if (pos.y - player.getY() > 35 || player.getY() - pos.y > DIGGER_MAX_DEPTH) continue;
            // It is visible above the trees, so the ground alone says nothing.
            boolean observed = false;
            for (int height = 0; height <= 48 && !observed; height += 12) observed = attempt.observed(pos.add(0, height, 0));
            if (observed) continue;
            return spawn(player, ModRegistry.GALLOWS.get(), pos, player.position(), Action.STAND) != null;
        }
        return attempt.fail(CaveSpots.isDeep(level, player.blockPosition()) ? "too_deep" : "no_ground", (int) GALLOWS_WATCH_DISTANCE, (int) GALLOWS_WATCH_DISTANCE + 14);
    }

    // ------------------------------------------------------------------ sleeping

    /** You wake up in the middle of the night, and it is in the room. */
    private static void maybeWake(ServerPlayer player, PlayerHaunt haunt, int phase) {
        if (haunt.sleepRolled || player.getSleepTimer() < 50) return;
        haunt.sleepRolled = true;
        if (phase < 3 || !HauntConfig.SLEEP_SCARES.get() || player.getRandom().nextInt(5) != 0) return;
        player.stopSleepInBed(true, true);
        later(6, () -> visitBed(player));
    }

    private static void onWakeUp(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.wakeImmediately() || !HauntConfig.SLEEP_SCARES.get()) return;
        if (haunt(player).phase() >= 2 && player.getRandom().nextInt(6) == 0) {
            whisperTo(player, ModRegistry.BREATH.get(), behind(player, 0.6).add(0, 1, 0), 1.0F, 0.9F);
        }
    }

    public static boolean visitBed(ServerPlayer player) {
        if (!player.isAlive()) return false;
        ServerLevel level = player.serverLevel();
        BlockPos base = player.blockPosition();
        List<BlockPos> spots = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-3, -1, -3), base.offset(3, 1, 3))) {
            double distance = Math.sqrt(pos.distSqr(base));
            if (distance < 1.9 || distance > 3.7) continue;
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) continue;
            if (level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) continue;
            if (Sight.clear(level, player.getEyePosition(), Vec3.atCenterOf(pos.above()))) spots.add(pos.immutable());
        }
        if (spots.isEmpty()) return false;
        Vec3 pos = Vec3.atBottomCenterOf(spots.get(player.getRandom().nextInt(spots.size())));
        TenantEntity tenant = spawn(player, ModRegistry.TENANT.get(), pos, player.position(), Action.STAND);
        if (tenant == null) return false;
        tenant.setBedside();
        return true;
    }

    private HauntDirector() {}
}
