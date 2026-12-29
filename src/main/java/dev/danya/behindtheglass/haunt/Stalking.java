package dev.danya.behindtheglass.haunt;

import dev.danya.behindtheglass.HauntConfig;
import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.home.HomeLayout;
import dev.danya.behindtheglass.net.SilencePayload;
import dev.danya.behindtheglass.util.CaveSpots;
import dev.danya.behindtheglass.util.Sight;
import dev.danya.behindtheglass.voice.VoiceMemory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** What happens before anybody comes: steps, false friends, and the things in the caves. */
final class Stalking {
    private static final int STEPS = 15;
    private static final double STEPS_DISTANCE = 6;
    /** Above 1 a sound does not get louder at its source, but it loses less on the way. */
    private static final float STEPS_PEAK = 4;

    /** Closer than this, the friend could really have made the sound. */
    static final double FRIEND_AWAY = 48;

    private static final float DOOR_VOICE_CHANCE = 0.5F;
    private static final int DOOR_VOICE_DELAY = 50;

    private static final int SILENCE_TICKS = 200;
    private static final float SILENCE_END_CHANCE = 0.35F;

    private static final int SCRATCH_TICKS = 11;
    private static final int SCRATCHES = 26;
    private static final int SCRATCH_DEPTH = 6;

    private static final int HIT_TICKS = 4;
    private static final int HITS_PER_BLOCK = 7;
    private static final int PICKAXE_BLOCKS = 9;
    /** So long the player may stand still before it stops too. */
    private static final int LISTENING_TICKS = 24;
    private static final double PICKAXE_TOO_CLOSE = 11;

    private static final int TORCH_RADIUS = 20;
    private static final int TORCH_HEIGHT = 6;
    private static final int TORCH_MIN = 5;
    private static final int MAX_TORCHES = 4;
    private static final int TORCH_DELAY = 26;

    /** Heavy steps on one spot. Louder and louder, and then nobody is there. */
    static boolean footsteps(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 pos = HauntDirector.behind(player, STEPS_DISTANCE);
        int at = 0;
        for (int i = 0; i < STEPS; i++) {
            float progress = (float) i / (STEPS - 1);
            float volume = progress < 0.6F ? Mth.lerp(progress / 0.6F, 0.12F, 1) : Mth.lerp((progress - 0.6F) / 0.4F, 1, STEPS_PEAK);
            HauntDirector.later(at, () -> {
                if (isHere(player, level)) HauntDirector.playTo(player, ModRegistry.FOOTSTEP.get(), pos, volume, 0.92F - progress * 0.2F);
            });
            at += Math.round(Mth.lerp(progress, 13, 8));
        }
        HauntDirector.later(at, () -> {
            if (isHere(player, level)) HauntDirector.playTo(player, ModRegistry.STEPS_END.get(), pos, STEPS_PEAK, 1);
        });
        return true;
    }

    // ------------------------------------------------------------------ false friends

    /**
     * Those who play on this server, but are certainly not here.
     * Empty if somebody is neither with the player nor far away, because that one could have made the sound.
     */
    static List<ServerPlayer> distantFriends(ServerPlayer player) {
        List<ServerPlayer> group = HauntDirector.group(player);
        List<ServerPlayer> others = player.server.getPlayerList().getPlayers().stream().filter(other -> !group.contains(other) && !other.isSpectator()).toList();
        boolean certain = others.stream().allMatch(other -> group.stream().allMatch(here -> other.level() != here.level() || other.distanceTo(here) >= FRIEND_AWAY));
        return certain ? others : List.of();
    }

    static boolean hasDistantFriend(ServerPlayer player) {
        return !distantFriends(player).isEmpty();
    }

    static boolean isAlone(ServerPlayer player) {
        return player.server.getPlayerList().getPlayerCount() == 1;
    }

    /** The ordinary sounds of another player, where no player is. Only the group of the victim hears them. */
    static boolean friend(EventAttempt attempt, ServerPlayer player) {
        if (!hasDistantFriend(player)) return attempt.fail("no_friend", (int) FRIEND_AWAY);
        // In a cave everybody digs. Anything else would give it away.
        if (CaveSpots.isDeep(player.level(), player.blockPosition())) {
            dig(player, soundPlace(player, 9, 15), 0.7F, 3 + player.getRandom().nextInt(3));
            return true;
        }
        BlockPos chest = hiddenChest(player);
        switch (player.getRandom().nextInt(chest == null ? 3 : 4)) {
            case 0 -> walk(player, soundPlace(player, 7, 12));
            case 1 -> dig(player, soundPlace(player, 8, 14), 0.6F, 3 + player.getRandom().nextInt(3));
            case 2 -> eat(player, soundPlace(player, 5, 8));
            default -> openChest(player, Vec3.atCenterOf(chest));
        }
        return true;
    }

    /** Friends who are far away and have said something that can be used. */
    static List<ServerPlayer> voices(ServerPlayer player, boolean onlyOld) {
        if (!VoiceMemory.isEnabled() || !VoiceMemory.isConnected(player)) return List.of();
        return distantFriends(player).stream().filter(other -> onlyOld ? VoiceMemory.hasOld(other) : VoiceMemory.hasAny(other)).toList();
    }

    /** What a friend said some time ago, behind a tree or in the next room. */
    static boolean friendVoice(EventAttempt attempt, ServerPlayer player) {
        if (!VoiceMemory.isInstalled()) return attempt.fail("no_voice_chat");
        if (!VoiceMemory.isEnabled()) return attempt.fail("voices_off");
        if (!VoiceMemory.isConnected(player)) return attempt.fail("voice_listener");
        if (!hasDistantFriend(player)) return attempt.fail("no_friend", (int) FRIEND_AWAY);
        List<ServerPlayer> friends = voices(player, true);
        if (friends.isEmpty()) friends = voices(player, false);
        if (friends.isEmpty()) return attempt.fail("no_voices");
        return speak(player, friends, soundPlace(player, 8, 14).add(0, 1, 0));
    }

    /** Sometimes the one who knocks also says something. */
    static void voiceAtDoor(ServerPlayer player, Vec3 feet) {
        if (player.getRandom().nextFloat() >= DOOR_VOICE_CHANCE || voices(player, true).isEmpty()) return;
        ServerLevel level = player.serverLevel();
        HauntDirector.later(DOOR_VOICE_DELAY, () -> {
            // The friend may have come here or started to talk.
            List<ServerPlayer> friends = voices(player, true);
            if (isHere(player, level) && !friends.isEmpty()) speak(player, friends, feet.add(0, 1.6, 0));
        });
    }

    private static boolean speak(ServerPlayer player, List<ServerPlayer> friends, Vec3 pos) {
        return VoiceMemory.speak(friends.get(player.getRandom().nextInt(friends.size())), HauntDirector.group(player), pos, player.getRandom());
    }

    /** The command. By itself this happens as soon as somebody comes near such a place at night. */
    static boolean lastWords(EventAttempt attempt, ServerPlayer player) {
        if (!VoiceMemory.isInstalled()) return attempt.fail("no_voice_chat");
        if (!VoiceMemory.isEnabled()) return attempt.fail("voices_off");
        if (!VoiceMemory.isConnected(player)) return attempt.fail("voice_listener");
        return VoiceMemory.speakLastWords(player, true) || attempt.fail("no_last_words");
    }

    // ------------------------------------------------------------------ silence

    /** Nothing makes a sound any more. Sometimes there is a reason for it. */
    static boolean silence(ServerPlayer player, int phase) {
        ServerLevel level = player.serverLevel();
        for (ServerPlayer listener : HauntDirector.group(player)) PacketDistributor.sendToPlayer(listener, new SilencePayload(SILENCE_TICKS));
        if (player.getRandom().nextFloat() >= SILENCE_END_CHANCE) return true;
        HauntDirector.later(SILENCE_TICKS + player.getRandom().nextInt(30), () -> {
            if (!isHere(player, level)) return;
            // By day or on Peaceful it could not stay anyway.
            boolean attack = phase >= 4 && level.isNight() && level.getDifficulty() != Difficulty.PEACEFUL && player.getRandom().nextBoolean();
            if (!attack || !HauntDirector.run(player, player.getRandom().nextBoolean() ? HauntEvent.HUNT_BENT : HauntEvent.HUNT_TENANT)) HauntDirector.run(player, HauntEvent.BREATH);
        });
        return true;
    }

    /** Past the player, not towards them. */
    private static void walk(ServerPlayer player, Vec3 from) {
        ServerLevel level = player.serverLevel();
        Vec3 away = from.subtract(player.position()).multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-away.z, 0, away.x).scale(player.getRandom().nextBoolean() ? 1.7 : -1.7);
        SoundType sound = soundAt(level, BlockPos.containing(from).below());
        int steps = 6 + player.getRandom().nextInt(5);
        for (int i = 0; i < steps; i++) {
            Vec3 pos = from.add(side.scale(i));
            HauntDirector.later(i * 7, () -> {
                if (isHere(player, level)) HauntDirector.playTo(player, sound.getStepSound(), SoundSource.PLAYERS, pos, 0.5F, sound.getPitch());
            });
        }
    }

    private static void eat(ServerPlayer player, Vec3 pos) {
        ServerLevel level = player.serverLevel();
        for (int i = 0; i < 8; i++) {
            HauntDirector.later(i * 4, () -> {
                float volume = 0.5F + 0.5F * player.getRandom().nextInt(2);
                if (isHere(player, level)) HauntDirector.playTo(player, SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, pos, volume, 0.8F + player.getRandom().nextFloat() * 0.4F);
            });
        }
        HauntDirector.later(33, () -> {
            if (isHere(player, level)) HauntDirector.playTo(player, SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, pos, 0.5F, 0.95F);
        });
    }

    private static void openChest(ServerPlayer player, Vec3 pos) {
        ServerLevel level = player.serverLevel();
        HauntDirector.playTo(player, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, pos, 0.5F, 0.95F);
        HauntDirector.later(50 + player.getRandom().nextInt(50), () -> {
            if (isHere(player, level)) HauntDirector.playTo(player, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, pos, 0.5F, 0.95F);
        });
    }

    @Nullable
    private static BlockPos hiddenChest(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos center = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-10, -3, -10), center.offset(10, 3, 10))) {
            if (level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof ChestBlock && !Sight.canSeePoint(player, Vec3.atCenterOf(pos), Sight.ON_SCREEN, 20)) return pos.immutable();
        }
        return null;
    }

    private static void dig(ServerPlayer player, Vec3 pos, float volume, int blocks) {
        ServerLevel level = player.serverLevel();
        SoundType sound = soundAt(level, BlockPos.containing(pos).below());
        int at = 0;
        for (int block = 0; block < blocks; block++) {
            for (int hit = 0; hit < HITS_PER_BLOCK; hit++) {
                boolean breaks = hit == HITS_PER_BLOCK - 1;
                HauntDirector.later(at, () -> {
                    if (isHere(player, level)) hit(player, sound, pos, volume, breaks);
                });
                at += HIT_TICKS;
            }
            at += 4 + player.getRandom().nextInt(8);
        }
    }

    /** Pitch and proportions of the game itself, so that it cannot be told from a real player. */
    private static void hit(ServerPlayer player, SoundType sound, Vec3 pos, float volume, boolean breaks) {
        HauntDirector.playTo(player, breaks ? sound.getBreakSound() : sound.getHitSound(), SoundSource.BLOCKS, pos, breaks ? volume * 1.4F : volume, sound.getPitch() * (breaks ? 0.8F : 0.5F));
    }

    // ------------------------------------------------------------------ in the cave

    /** Somebody mines in the dark. Needs no way there: out of the solid rock is just as good. */
    static boolean pickaxe(EventAttempt attempt, ServerPlayer player) {
        if (!CaveSpots.isDeep(player.level(), player.blockPosition())) return attempt.fail("not_cave", CaveSpots.DEEP);
        new Pickaxe(player, soundPlace(player, 19, 28)).tick();
        return true;
    }

    /** Works while the player works or walks, and listens when the player listens. */
    private static final class Pickaxe {
        private final ServerPlayer player;
        private final ServerLevel level;
        private final Vec3 pos;
        private final SoundType sound;
        private final Map<UUID, Vec3> lastPositions = new HashMap<>();
        private int still;
        private int hits;
        private int silent;

        private Pickaxe(ServerPlayer player, Vec3 pos) {
            this.player = player;
            this.level = player.serverLevel();
            this.pos = pos;
            this.sound = soundAt(this.level, BlockPos.containing(pos).below());
            // At least one block, also for somebody who is standing still already.
            this.still = -HITS_PER_BLOCK * HIT_TICKS;
        }

        private void tick() {
            List<ServerPlayer> group = HauntDirector.group(this.player);
            if (!isHere(this.player, this.level) || group.stream().anyMatch(one -> one.position().distanceTo(this.pos) < PICKAXE_TOO_CLOSE)) return;
            // It stops only when all of them listen.
            boolean busy = false;
            for (ServerPlayer one : group) {
                Vec3 last = this.lastPositions.put(one.getUUID(), one.position());
                busy |= one.swinging || last != null && one.position().distanceToSqr(last) > 0.01;
            }
            this.still = busy ? Math.min(this.still, 0) : this.still + HIT_TICKS;
            if (this.still > LISTENING_TICKS) {
                this.silent += HIT_TICKS;
                if (this.silent > 300) return;
            } else {
                this.hits++;
                hit(this.player, this.sound, this.pos, 2.6F, this.hits % HITS_PER_BLOCK == 0);
                if (this.hits >= HITS_PER_BLOCK * PICKAXE_BLOCKS) return;
            }
            HauntDirector.later(this.hits % HITS_PER_BLOCK == 0 ? HIT_TICKS * 3 : HIT_TICKS, this::tick);
        }
    }

    /** Claws inside the rock, on one side of the player. They move when the player moves. */
    static boolean wallScratch(EventAttempt attempt, ServerPlayer player) {
        if (!CaveSpots.isDeep(player.level(), player.blockPosition())) return attempt.fail("not_cave", CaveSpots.DEEP);
        WallScratch scratch = new WallScratch(player);
        if (scratch.inRock() == null) return attempt.fail("no_rock");
        scratch.tick();
        return true;
    }

    private static final class WallScratch {
        private final ServerPlayer player;
        private final ServerLevel level;
        private Vec3 way;
        private Vec3 lastPosition;
        private int side;
        private int count;
        private int still;

        private WallScratch(ServerPlayer player) {
            this.player = player;
            this.level = player.serverLevel();
            this.way = Vec3.directionFromRotation(0, player.getYRot());
            this.lastPosition = player.position();
            this.side = player.getRandom().nextBoolean() ? 1 : -1;
        }

        private void tick() {
            if (!isHere(this.player, this.level) || this.count >= SCRATCHES) return;
            Vec3 moved = this.player.position().subtract(this.lastPosition).multiply(1, 0, 1);
            this.lastPosition = this.player.position();
            if (moved.length() > 0.3) {
                this.way = moved.normalize();
                this.still = 0;
            } else {
                this.still++;
            }
            this.count++;
            Vec3 pos = this.inRock();
            // Two more after the player has stopped. Then it waits, and one slow scratch says that it is still there.
            if (pos != null && (this.still < 3 || this.still % 6 == 0)) {
                boolean slow = this.still >= 3;
                HauntDirector.playTo(this.player, ModRegistry.WALL_SCRATCH.get(), pos, slow ? 0.7F : 1.1F, (slow ? 0.7F : 0.9F) + this.player.getRandom().nextFloat() * 0.2F);
            }
            HauntDirector.later(SCRATCH_TICKS, this::tick);
        }

        /** Just behind the surface of the wall. In an open cave there may be none on this side. */
        @Nullable
        private Vec3 inRock() {
            for (int turn = 0; turn < 2; turn++) {
                Vec3 out = new Vec3(-this.way.z, 0, this.way.x).scale(this.side);
                for (int i = 1; i <= SCRATCH_DEPTH; i++) {
                    Vec3 pos = this.player.position().add(this.way.scale(0.8)).add(out.scale(i)).add(0, 1.2, 0);
                    BlockPos block = BlockPos.containing(pos);
                    if (this.level.getBlockState(block).isCollisionShapeFullBlock(this.level, block)) return pos.add(out.scale(0.7));
                }
                this.side = -this.side;
            }
            return null;
        }
    }

    /** The torches on the way back go out, the farthest one first. */
    static boolean torchesOut(EventAttempt attempt, ServerPlayer player, @Nullable HomeLayout layout) {
        ServerLevel level = player.serverLevel();
        if (!CaveSpots.isDeep(level, player.blockPosition())) return attempt.fail("not_cave", CaveSpots.DEEP);
        if (!mayPutOut(level)) return attempt.fail("torches_off");
        BlockPos center = player.blockPosition();
        List<BlockPos> torches = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-TORCH_RADIUS, -TORCH_HEIGHT, -TORCH_RADIUS), center.offset(TORCH_RADIUS, TORCH_HEIGHT, TORCH_RADIUS))) {
            if (!level.isLoaded(pos) || !(level.getBlockState(pos).getBlock() instanceof TorchBlock) || pos.closerThan(center, TORCH_MIN)) continue;
            if ((layout == null || !layout.contains(pos)) && !isSeen(level, pos)) torches.add(pos.immutable());
        }
        if (torches.isEmpty()) return attempt.fail("no_torches", TORCH_RADIUS);
        torches.sort(Comparator.comparingDouble(pos -> pos.distSqr(center)));
        List<BlockPos> chosen = new ArrayList<>(torches.subList(0, Math.min(MAX_TORCHES, torches.size())));
        Collections.reverse(chosen);
        for (int i = 0; i < chosen.size(); i++) {
            BlockPos pos = chosen.get(i);
            HauntDirector.later(i * TORCH_DELAY, () -> putOut(level, pos));
        }
        return true;
    }

    private static boolean mayPutOut(ServerLevel level) {
        return HauntConfig.PUT_OUT_TORCHES.get() && EventHooks.canEntityGrief(level, null);
    }

    private static void putOut(ServerLevel level, BlockPos pos) {
        // Somebody may have turned around or taken the torch in the meantime.
        if (!level.isLoaded(pos) || !mayPutOut(level) || isSeen(level, pos)) return;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof TorchBlock)) return;
        level.removeBlock(pos, false);
        Block.popResource(level, pos, new ItemStack(state.getBlock()));
        level.playSound(null, pos, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1.5F, 0.7F);
    }

    /** Also by the friends: nobody may watch a torch go out. */
    private static boolean isSeen(ServerLevel level, BlockPos pos) {
        return level.players().stream().anyMatch(player -> !player.isSpectator() && Sight.canSeePoint(player, Vec3.atCenterOf(pos), 0.25, 64));
    }

    // ------------------------------------------------------------------ helpers

    /** The player may have left, died or gone through a portal since the sound was planned. */
    private static boolean isHere(ServerPlayer player, ServerLevel level) {
        return !player.isRemoved() && player.isAlive() && player.level() == level;
    }

    private static SoundType soundAt(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || !state.getFluidState().isEmpty() ? SoundType.STONE : state.getSoundType();
    }

    /** Somewhere the player cannot see. If there is no such place, then behind their back or inside the rock. */
    private static Vec3 soundPlace(ServerPlayer player, double min, double max) {
        ServerLevel level = player.serverLevel();
        RandomSource random = player.getRandom();
        boolean deep = CaveSpots.isDeep(level, player.blockPosition());
        if (deep) {
            List<BlockPos> spots = CaveSpots.find(level, player.blockPosition(), min, max);
            Collections.shuffle(spots, new Random(random.nextLong()));
            for (BlockPos spot : spots) {
                Vec3 pos = Vec3.atCenterOf(spot);
                if (!Sight.clear(level, player.getEyePosition(), pos)) return pos;
            }
        }
        for (int i = 0; i < 24; i++) {
            Vec3 way = Vec3.directionFromRotation(0, random.nextFloat() * 360).scale(min + random.nextDouble() * (max - min));
            BlockPos column = BlockPos.containing(player.position().add(way));
            if (!level.isLoaded(column)) continue;
            BlockPos pos = deep ? column : level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            Vec3 center = Vec3.atCenterOf(pos);
            if (Math.abs(pos.getY() - player.getY()) <= 5 && !Sight.canSeePoint(player, center, 0.25, 64)) return center;
        }
        return HauntDirector.behind(player, min).add(0, 0.5, 0);
    }

    private Stalking() {}
}
