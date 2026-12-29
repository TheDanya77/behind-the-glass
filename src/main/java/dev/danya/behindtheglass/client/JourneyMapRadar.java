package dev.danya.behindtheglass.client;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * When JourneyMap is on the server too, it shows only the players the server reports, from a list of its own.
 * There is no official way in, so this uses reflection and gives up quietly if JourneyMap ever changes.
 */
final class JourneyMapRadar {
    private static final Logger LOGGER = LoggerFactory.getLogger("Behind the Glass");
    private static boolean usable = ModList.get().isLoaded("journeymap");

    /** The friend is shown here now, and no longer where they really are. */
    static void replace(UUID friend, Player marker) {
        if (!usable) return;
        try {
            Object radar = radar();
            @SuppressWarnings("unchecked")
            Map<UUID, Player> players = (Map<UUID, Player>) radar.getClass().getMethod("getPlayers").invoke(radar);
            // Unknown to the list means that the server does not report this player.
            if (players.containsKey(friend)) players.put(friend, marker);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            giveUp(e);
        }
    }

    /** The next report from the server brings the real one back. */
    static void restore(UUID friend, Player marker) {
        if (!usable) return;
        try {
            Object radar = radar();
            Map<?, ?> players = (Map<?, ?>) radar.getClass().getMethod("getPlayers").invoke(radar);
            if (players.get(friend) == marker) radar.getClass().getMethod("remove", UUID.class).invoke(radar, friend);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            giveUp(e);
        }
    }

    private static Object radar() throws ReflectiveOperationException {
        Method instance = Class.forName("journeymap.common.util.PlayerRadarManager").getMethod("getInstance");
        return instance.invoke(null);
    }

    private static void giveUp(Throwable reason) {
        usable = false;
        LOGGER.warn("JourneyMap has changed, so the False Friend may be missing on its map: {}", reason.toString());
    }

    private JourneyMapRadar() {}
}
