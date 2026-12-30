package dev.danya.behindtheglass.home;

import dev.danya.behindtheglass.haunt.HauntData;
import dev.danya.behindtheglass.haunt.PlayerHaunt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Learns where the player lives by watching what they use and where they spend time. */
public final class HomeTracker {
    /** Two minutes, at one look every five seconds. */
    private static final int VISITS = 24;

    public static void register(IEventBus bus) {
        bus.addListener(HomeTracker::onUseBlock);
        bus.addListener(HomeTracker::onPlace);
        bus.addListener(HomeTracker::onBreak);
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) HomeFinder.touched(player, HauntData.get(player.server).player(player.getUUID()), event.getPos());
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player) HomeFinder.broke(player, HauntData.get(player.server).player(player.getUUID()));
    }

    private static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        BlockPos pos = event.getPos();
        BlockState state = player.level().getBlockState(pos);
        PlayerHaunt haunt = HauntData.get(player.server).player(player.getUUID());

        if (state.getBlock() instanceof DoorBlock) {
            BlockPos lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
            HomeCandidate home = haunt.candidateAt(player, pos, false);
            if (home != null) home.doorUses.merge(lower.immutable(), 1, Integer::sum);
        }
        if (!haunt.countUse(pos, player.level().getGameTime())) return;

        float points = 0;
        boolean bed = state.getBlock() instanceof BedBlock;
        if (bed) points = 15;
        else if (player.level().getBlockEntity(pos) instanceof Container) points = 4;
        else if (state.getBlock() instanceof CraftingTableBlock || state.getBlock() instanceof BaseEntityBlock) points = 2;
        else if (state.getBlock() instanceof DoorBlock) points = 1;
        if (points == 0) return;

        HomeCandidate home = haunt.candidateAt(player, pos, true);
        home.score += points;
        if (bed) {
            home.hasBed = true;
            // Moving into a house somebody else built, for example in a village or with friends.
            if (!home.house) HomeFinder.touched(player, haunt, pos);
            haunt.learnBedtime(player.level().getDayTime() % 24000L);
        }
        HauntData.get(player.server).setDirty();
    }

    /** Called every five seconds: time spent under a roof near the place counts too. */
    public static void sample(ServerPlayer player, PlayerHaunt haunt) {
        BlockPos pos = player.blockPosition();
        if (HomeScanner.seesSky(player.level(), pos)) return;
        visit(player, haunt, pos);
        HomeCandidate home = haunt.candidateAt(player, pos, false);
        if (home == null) return;
        // Once the house is known, a tree in the garden is not a new home.
        boolean inHouse = haunt.layout != null && haunt.layout.contains(pos);
        if (home.house && !inHouse) return;
        home.score = Math.min(home.score + 0.25F, 2000);
        home.lastInside = pos.immutable();
        HauntData.get(player.server).setDirty();
    }

    /** Whoever stays in the house of a friend for a while lives there too, so the monsters come to its door for them as well. */
    private static void visit(ServerPlayer player, PlayerHaunt haunt, BlockPos pos) {
        HomeCandidate own = haunt.candidateAt(player, pos, false);
        PlayerHaunt host = own != null && own.house ? null : HauntData.get(player.server).hostAt(haunt, player.level().dimension().location(), pos);
        if (host == null) {
            haunt.visits = 0;
            return;
        }
        if (++haunt.visits < VISITS) return;
        haunt.visits = 0;
        boolean homeless = haunt.home() == null;
        if (HomeFinder.settle(player, haunt) && homeless) haunt.nights = Math.max(haunt.nights, host.nights);
    }

    private HomeTracker() {}
}
