package dev.danya.behindtheglass.haunt;

import dev.danya.behindtheglass.entity.ListenerEntity;
import dev.danya.behindtheglass.voice.VoiceMemory;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.GameEventTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Everything the Listener can hear. Mostly the vibrations that sculk sensors feel, so sneaking and wool work the way
 * players already know. Nothing is counted while no Listener is around.
 */
public final class Noises {
    /** How far each noise carries, in blocks. */
    private static final Map<Holder<GameEvent>, Double> RANGES = new HashMap<>();
    private static final double WALK = 10;
    private static final double SPRINT = 20;
    private static final double START_DIGGING = 16;
    private static final double ATTACK = 18;
    /** Somebody who speaks so quietly that a microphone hardly notices is heard this far. */
    private static final double QUIET_VOICE = 8;
    private static final double LOUDEST_VOICE = 40;
    /** Voices are measured only this close to a Listener. A little more than the loudest one carries. */
    private static final double VOICE_CHECK = 48;

    private static final Set<ListenerEntity> LISTENERS = new HashSet<>();

    static {
        RANGES.put(GameEvent.HIT_GROUND, 12.0);
        RANGES.put(GameEvent.SWIM, 10.0);
        RANGES.put(GameEvent.SPLASH, 14.0);
        RANGES.put(GameEvent.BLOCK_DESTROY, 24.0);
        RANGES.put(GameEvent.BLOCK_PLACE, 16.0);
        RANGES.put(GameEvent.BLOCK_CHANGE, 16.0);
        // Doors, trapdoors, gates.
        RANGES.put(GameEvent.BLOCK_OPEN, 18.0);
        RANGES.put(GameEvent.BLOCK_CLOSE, 18.0);
        // Buttons, levers, and the loose boards under the bells of the old mine.
        RANGES.put(GameEvent.BLOCK_ACTIVATE, 20.0);
        RANGES.put(GameEvent.CONTAINER_OPEN, 18.0);
        RANGES.put(GameEvent.CONTAINER_CLOSE, 18.0);
        RANGES.put(GameEvent.EAT, 10.0);
        RANGES.put(GameEvent.DRINK, 10.0);
        RANGES.put(GameEvent.EQUIP, 8.0);
        RANGES.put(GameEvent.ITEM_INTERACT_START, 8.0);
        RANGES.put(GameEvent.ENTITY_DAMAGE, 14.0);
        RANGES.put(GameEvent.PROJECTILE_SHOOT, 12.0);
        RANGES.put(GameEvent.PROJECTILE_LAND, 20.0);
        RANGES.put(GameEvent.NOTE_BLOCK_PLAY, 32.0);
        RANGES.put(GameEvent.INSTRUMENT_PLAY, 48.0);
        RANGES.put(GameEvent.EXPLODE, 48.0);
    }

    public static void register(IEventBus bus) {
        bus.addListener(Noises::onGameEvent);
        bus.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        bus.addListener((ServerStoppedEvent event) -> LISTENERS.clear());
        bus.addListener((AttackEntityEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) make(player, player.level(), player.position(), ATTACK);
        });
        // The first hit with the pickaxe. The next thing to hear would only be the broken block.
        bus.addListener((PlayerInteractEvent.LeftClickBlock event) -> {
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START && event.getEntity() instanceof ServerPlayer player) {
                make(player, player.level(), Vec3.atCenterOf(event.getPos()), START_DIGGING);
            }
        });
    }

    /** Every Listener calls this as long as it is there. */
    public static void listen(ListenerEntity listener) {
        LISTENERS.add(listener);
    }

    /**
     * @param maker null if nobody is where the noise comes from
     * @param range how far it carries, in blocks
     */
    public static void make(@Nullable ServerPlayer maker, Level level, Vec3 pos, double range) {
        for (ListenerEntity listener : LISTENERS) {
            if (listener.level() == level && !listener.isRemoved()) listener.hear(maker, pos, range);
        }
    }

    private static void onGameEvent(VanillaGameEvent event) {
        if (LISTENERS.isEmpty() || event.getLevel().isClientSide()) return;
        Entity cause = event.getCause();
        // Something that was thrown lies somewhere else than the one who threw it. That is what makes it useful.
        if (cause instanceof Projectile projectile) {
            Double range = RANGES.get(event.getVanillaEvent());
            if (range != null && projectile.getOwner() instanceof ServerPlayer) make(null, event.getLevel(), event.getEventPosition(), range);
            return;
        }
        if (!(cause instanceof ServerPlayer player)) return;
        if (player.isSteppingCarefully() && event.getVanillaEvent().is(GameEventTags.IGNORE_VIBRATIONS_SNEAKING)) return;
        Double range = RANGES.get(event.getVanillaEvent());
        if (event.getVanillaEvent().is(GameEvent.STEP)) range = player.isSprinting() ? SPRINT : WALK;
        if (range == null) return;
        boolean feet = event.getVanillaEvent().is(GameEvent.STEP) || event.getVanillaEvent().is(GameEvent.HIT_GROUND);
        if (feet && isSoft(player)) return;
        make(player, event.getLevel(), event.getEventPosition(), range);
    }

    /** Wool, or a carpet on something hard. */
    private static boolean isSoft(ServerPlayer player) {
        BlockPos feet = BlockPos.containing(player.position().add(0, 0.05, 0));
        return player.level().getBlockState(feet).is(BlockTags.DAMPENS_VIBRATIONS) || player.level().getBlockState(feet.below()).is(BlockTags.DAMPENS_VIBRATIONS);
    }

    private static void tick(MinecraftServer server) {
        LISTENERS.removeIf(Entity::isRemoved);
        Set<UUID> near = new HashSet<>();
        for (ListenerEntity listener : LISTENERS) {
            for (Player player : listener.level().players()) {
                if (player.distanceTo(listener) < VOICE_CHECK) near.add(player.getUUID());
            }
        }
        for (Map.Entry<UUID, Double> voice : VoiceMemory.takeVoices(near).entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(voice.getKey());
            if (player != null && player.isAlive()) make(player, player.level(), player.getEyePosition(), voiceRange(voice.getValue()));
        }
    }

    /** @param loudness 1 for the quietest thing that still counts as speaking */
    static double voiceRange(double loudness) {
        return Math.min(LOUDEST_VOICE, QUIET_VOICE * Math.sqrt(Math.max(1, loudness)));
    }

    /** Whether somebody already has one of them around. */
    static boolean isListenerNear(ServerPlayer player, double range) {
        return LISTENERS.stream().anyMatch(listener -> !listener.isRemoved() && listener.level() == player.level() && listener.distanceTo(player) < range);
    }

    private Noises() {}
}
