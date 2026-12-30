package dev.danya.behindtheglass.haunt;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.danya.behindtheglass.entity.HauntEntity;
import dev.danya.behindtheglass.home.DoorSpot;
import dev.danya.behindtheglass.home.HomeCandidate;
import dev.danya.behindtheglass.home.HomeLayout;
import dev.danya.behindtheglass.home.WindowSpot;
import dev.danya.behindtheglass.voice.VoiceMemory;
import dev.danya.behindtheglass.util.CaveSpots;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /behindtheglass home | debug | phase | event | player_event | wake | clear, for testing with cheats. And voice, for everybody. */
public final class HauntCommands {
    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("behindtheglass");
        root.then(cheat("home").executes(ctx -> home(ctx.getSource(), ctx.getSource().getPlayerOrException())));
        root.then(cheat("debug").executes(ctx -> HouseDebug.toggle(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("report").executes(ctx -> HouseDebug.report(ctx.getSource(), ctx.getSource().getPlayerOrException()))));
        root.then(cheat("sethome").executes(ctx -> setHome(ctx.getSource(), ctx.getSource().getPlayerOrException())));
        root.then(cheat("wake").executes(ctx -> HauntDirector.visitBed(ctx.getSource().getPlayerOrException()) ? 1 : 0));
        root.then(cheat("clear").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            List<HauntEntity> all = player.serverLevel().getEntitiesOfClass(HauntEntity.class, player.getBoundingBox().inflate(200));
            all.forEach(HauntEntity::discard);
            return all.size();
        }));
        root.then(cheat("phase")
                .then(Commands.literal("auto").executes(ctx -> phase(ctx.getSource(), ctx.getSource().getPlayerOrException(), -1)))
                .then(Commands.argument("phase", IntegerArgumentType.integer(0, 4))
                        .executes(ctx -> phase(ctx.getSource(), ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "phase")))));
        LiteralArgumentBuilder<CommandSourceStack> events = cheat("event");
        RequiredArgumentBuilder<CommandSourceStack, EntitySelector> target = Commands.argument("player", EntityArgument.player());
        for (HauntEvent type : HauntEvent.values()) {
            String name = type.name().toLowerCase(Locale.ROOT);
            events.then(Commands.literal(name).executes(ctx -> event(ctx.getSource(), ctx.getSource().getPlayerOrException(), type)));
            target.then(Commands.literal(name).executes(ctx -> event(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), type)));
        }
        root.then(events);
        root.then(cheat("player_event").then(target));
        // For everybody: it is their own voice.
        root.then(Commands.literal("voice").executes(ctx -> voice(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("on").executes(ctx -> setVoice(ctx.getSource(), ctx.getSource().getPlayerOrException(), true)))
                .then(Commands.literal("off").executes(ctx -> setVoice(ctx.getSource(), ctx.getSource().getPlayerOrException(), false))));
        event.getDispatcher().register(root);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> cheat(String name) {
        return Commands.literal(name).requires(source -> source.hasPermission(2));
    }

    private static int setVoice(CommandSourceStack source, ServerPlayer player, boolean on) {
        VoiceMemory.setOff(player, HauntDirector.haunt(player), !on);
        return voice(source, player);
    }

    private static int voice(CommandSourceStack source, ServerPlayer player) {
        boolean off = HauntDirector.haunt(player).voiceOff;
        int phrases = VoiceMemory.count(player);
        source.sendSuccess(() -> off ? Component.translatable("commands.behindtheglass.voice.off") : Component.translatable("commands.behindtheglass.voice.on", phrases), false);
        if (!VoiceMemory.isEnabled()) source.sendSuccess(() -> Component.translatable("commands.behindtheglass.voice.server_off"), false);
        else if (!VoiceMemory.isInstalled()) source.sendSuccess(() -> Component.translatable("commands.behindtheglass.voice.not_installed"), false);
        return off ? 0 : 1;
    }


    private static int event(CommandSourceStack source, ServerPlayer player, HauntEvent type) {
        Component problem = HauntDirector.runByCommand(player, type);
        if (problem != null) {
            source.sendFailure(problem);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.behindtheglass.event.ok", player.getScoreboardName()), false);
        if (type.isDangerous()) {
            // It did appear, but these two make it look as if nothing happened.
            if (player.isCreative() || player.isSpectator()) source.sendSuccess(() -> Component.translatable("commands.behindtheglass.event.note.mode", player.getScoreboardName()), false);
            if (player.level().isDay() && !CaveSpots.isDeep(player.level(), player.blockPosition())) source.sendSuccess(() -> Component.translatable("commands.behindtheglass.event.note.day"), false);
        }
        return 1;
    }

    private static int phase(CommandSourceStack source, ServerPlayer player, int phase) {
        PlayerHaunt haunt = HauntDirector.haunt(player);
        haunt.forcedPhase = phase;
        haunt.nextEvent = -1;
        HauntData.get(player.server).setDirty();
        source.sendSuccess(() -> Component.translatable("commands.behindtheglass.phase", haunt.phase()), false);
        return 1;
    }

    /** Makes the current place home at once, so you do not have to live there for days while testing. */
    private static int setHome(CommandSourceStack source, ServerPlayer player) {
        PlayerHaunt haunt = HauntDirector.haunt(player);
        HomeCandidate home = haunt.candidateAt(player, player.blockPosition(), true);
        home.score = 2000;
        home.hasBed = true;
        home.lastInside = player.blockPosition().immutable();
        HauntData.get(player.server).setDirty();
        return home(source, player);
    }

    /** Shows what they know: windows glow with flames, doors with blue flames. */
    private static int home(CommandSourceStack source, ServerPlayer player) {
        PlayerHaunt haunt = HauntDirector.haunt(player);
        HomeCandidate home = haunt.homeFor(player);
        if (home == null) {
            source.sendSuccess(() -> Component.translatable("commands.behindtheglass.home.unknown"), false);
            return 0;
        }
        HauntDirector.rescan(player, haunt);
        HomeLayout layout = haunt.layout;
        if (layout == null) {
            source.sendSuccess(() -> Component.translatable("commands.behindtheglass.home.noscan", home.center.toShortString()), false);
            return 0;
        }
        for (WindowSpot window : layout.windows()) window.panes().forEach(pos -> mark(player, pos, ParticleTypes.FLAME));
        for (DoorSpot door : layout.doors()) mark(player, door.pos(), ParticleTypes.SOUL_FIRE_FLAME);
        source.sendSuccess(() -> Component.translatable("commands.behindtheglass.home.info", home.center.toShortString(), layout.interior().size(),
                layout.windows().size(), layout.doors().size(), haunt.phase(), haunt.nights), false);
        return 1;
    }

    private static void mark(ServerPlayer player, BlockPos pos, ParticleOptions particle) {
        player.serverLevel().sendParticles(particle, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 25, 0.3, 0.3, 0.3, 0.005);
    }

    private HauntCommands() {}
}
