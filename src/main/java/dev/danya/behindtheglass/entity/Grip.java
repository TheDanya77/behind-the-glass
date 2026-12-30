package dev.danya.behindtheglass.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Somebody is held and tries to wriggle out by pressing the sneak key again and again. A little luck is part of it. */
public class Grip {
    /** A monster that carries players. They sit on it, but getting off is not up to them. */
    public interface Holder {
        /** True only while the monster itself opens its hands. */
        boolean isLettingGo();

        void letGo();
    }

    private static final int BAR = 10;
    /** The hint of the game about sneaking comes first, and it is wrong here. */
    private static final int HINT_TICK = 4;
    /** The key has to be up for this long. A lost packet must not count as a new press. */
    private static final int UP_TICKS = 2;

    /** Somebody who was saved falls like everybody else, but the landing takes at most this part of their health. */
    private static final float SAVED_FALL = 0.5F;
    private static final int SAVED_TICKS = 400;
    /** Who was saved, and the game time until which their next landing cannot kill them. */
    private static final Map<UUID, Long> SAVED = new HashMap<>();

    private float progress;
    private int up;
    private int ticks;

    public static void register(IEventBus bus) {
        bus.addListener(Grip::onMount);
        bus.addListener(Grip::onLogout);
        bus.addListener(Grip::onDamage);
    }

    /** Call this on the server when a friend or the player's own fight has opened the claws high above the ground. */
    static void save(Entity entity) {
        long now = entity.level().getGameTime();
        SAVED.values().removeIf(until -> until < now);
        if (entity instanceof ServerPlayer player && player.isAlive()) SAVED.put(player.getUUID(), now + SAVED_TICKS);
    }

    /** After armour and enchantments, so that good boots still help. */
    private static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getSource().is(DamageTypeTags.IS_FALL)) return;
        Long until = SAVED.remove(player.getUUID());
        if (until == null || until < player.level().getGameTime()) return;
        event.setNewDamage(Math.min(event.getNewDamage(), player.getHealth() * SAVED_FALL));
    }

    private static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && !event.getLevel().isClientSide() && event.getEntityBeingMounted() instanceof Holder holder && !holder.isLettingGo()
                && !event.getEntityBeingMounted().isRemoved() && event.getEntityMounting() instanceof Player player && player.isAlive()) event.setCanceled(true);
    }

    /** Otherwise the game would save the monster together with the player. */
    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity().getVehicle() instanceof Holder holder) holder.letGo();
    }

    void start() {
        this.progress = 0;
        this.up = 0;
        this.ticks = 0;
    }

    /** One tick of being held. True when the player has slipped out. Every press counts 0.5 to 1.5. */
    boolean slips(ServerPlayer player, RandomSource random, float presses, String hint) {
        this.ticks++;
        boolean down = player.isShiftKeyDown();
        boolean pressed = down && this.up >= UP_TICKS;
        this.up = down ? 0 : this.up + 1;
        if (pressed) this.progress += 0.5F + random.nextFloat();
        if (pressed || this.ticks % 20 == HINT_TICK) {
            int full = Math.min(BAR, (int) (this.progress / presses * BAR));
            player.displayClientMessage(Component.translatable(hint, Component.keybind("key.sneak"), "■".repeat(full) + "□".repeat(BAR - full)), true);
        }
        return this.progress >= presses;
    }
}
