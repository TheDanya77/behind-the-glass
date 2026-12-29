package dev.danya.behindtheglass.haunt;

import dev.danya.behindtheglass.util.Sight;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** One try to start an event. Remembers why it did not work, for the commands. */
final class EventAttempt {
    private final ServerPlayer player;
    private final boolean onlyVictimSees;
    private final Set<String> observers = new LinkedHashSet<>();
    @Nullable
    private Component reason;

    /** With onlyVictimSees, other players may see the monster appear. For testing hunts together. */
    EventAttempt(ServerPlayer player, boolean onlyVictimSees) {
        this.player = player;
        this.onlyVictimSees = onlyVictimSees;
    }

    boolean observed(Vec3 feet) {
        Player observer = Sight.spotObserver(this.player.level(), feet, this.onlyVictimSees ? this.player : null);
        if (observer != null) this.observers.add(observer.getScoreboardName());
        return observer != null;
    }

    /** Always false, so that it can be returned. The first %s of every reason is the name of the player. */
    boolean fail(String key, Object... args) {
        Object[] all = new Object[args.length + 1];
        all[0] = this.player.getScoreboardName();
        System.arraycopy(args, 0, all, 1, args.length);
        // A place was fine except that somebody would have seen it: that is the more useful answer.
        this.reason = this.observers.isEmpty() ? Component.translatable("commands.behindtheglass.event.fail." + key, all)
                : Component.translatable("commands.behindtheglass.event.fail.observed", String.join(", ", this.observers));
        return false;
    }

    Component reason() {
        return this.reason == null ? Component.translatable("commands.behindtheglass.event.fail.spawn", this.player.getScoreboardName()) : this.reason;
    }
}
