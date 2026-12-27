package dev.danya.behindtheglass.haunt;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.danya.behindtheglass.entity.HauntEntity;
import dev.danya.behindtheglass.home.DoorSpot;
import dev.danya.behindtheglass.home.HomeCandidate;
import dev.danya.behindtheglass.home.HomeLayout;
import dev.danya.behindtheglass.home.WindowSpot;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /behindtheglass home | debug | phase | event | wake | clear. For testing; needs cheats. */
public final class HauntCommands {
    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("behindtheglass").requires(source -> source.hasPermission(2));
        root.then(Commands.literal("home").executes(ctx -> home(ctx.getSource(), ctx.getSource().getPlayerOrException())));
        root.then(Commands.literal("debug").executes(ctx -> HouseDebug.toggle(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("report").executes(ctx -> HouseDebug.report(ctx.getSource(), ctx.getSource().getPlayerOrException()))));
        root.then(Commands.literal("sethome").executes(ctx -> setHome(ctx.getSource(), ctx.getSource().getPlayerOrException())));
        root.then(Commands.literal("wake").executes(ctx -> HauntDirector.visitBed(ctx.getSource().getPlayerOrException()) ? 1 : 0));
        root.then(Commands.literal("clear").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            List<HauntEntity> all = player.serverLevel().getEntitiesOfClass(HauntEntity.class, player.getBoundingBox().inflate(200));
            all.forEach(HauntEntity::discard);
            return all.size();
        }));
        root.then(Commands.literal("phase")
                .then(Commands.literal("auto").executes(ctx -> phase(ctx.getSource(), ctx.getSource().getPlayerOrException(), -1)))
                .then(Commands.argument("phase", IntegerArgumentType.integer(0, 4))
                        .executes(ctx -> phase(ctx.getSource(), ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "phase")))));
        LiteralArgumentBuilder<CommandSourceStack> events = Commands.literal("event");
        for (HauntEvent type : HauntEvent.values()) {
            events.then(Commands.literal(type.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                HauntDirector.rescan(player, HauntDirector.haunt(player));
                boolean done = HauntDirector.run(player, type);
                ctx.getSource().sendSuccess(() -> Component.translatable(done ? "commands.behindtheglass.event.ok" : "commands.behindtheglass.event.fail"), false);
                return done ? 1 : 0;
            }));
        }
        root.then(events);
        event.getDispatcher().register(root);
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
        HomeCandidate home = haunt.home();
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
