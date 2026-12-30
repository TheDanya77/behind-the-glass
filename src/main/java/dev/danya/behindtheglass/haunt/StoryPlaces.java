package dev.danya.behindtheglass.haunt;

import dev.danya.behindtheglass.BehindTheGlass;
import dev.danya.behindtheglass.util.CaveSpots;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** The places of the diaries. Each one of them frightens whoever comes first, once, and never again. The story belongs to the whole server. */
public final class StoryPlaces {
    static final String BROTHERS = "brothers_house";
    static final String NEIGHBOUR = "neighbour_house";
    static final String CAMP = "forest_camp";
    static final String MINE = "closed_mine";
    private static final List<String> WITH_SCARE = List.of(BROTHERS, NEIGHBOUR, CAMP);

    /** Time to look around first. In checks, one per second. */
    private static final int LOOK_AROUND = 7;
    /** Not every second, because the house has to be scanned for it. */
    private static final int RETRY = 3;
    private static final int SEARCH_RADIUS = 60;
    /** Whoever is already there needs no map. */
    private static final double ALREADY_THERE = 80;

    /** Seconds alone in the mine before the Listener comes, and before it comes back. */
    private static final int MINE_FIRST = 15;
    private static final int MINE_AGAIN = 70;
    private static final int MINE_SPREAD = 25;
    private static final int MINE_RETRY = 4;
    /** Sometimes it lets you wait a little longer. */
    private static final float MINE_CHANCE = 0.85F;
    private static final double MINE_ALONE = 72;

    /** Not once like the other places: somebody lives here. */
    private static void tickMine(ServerPlayer player, PlayerHaunt haunt) {
        boolean inside = CaveSpots.isDeep(player.level(), player.blockPosition()) && at(player.serverLevel(), player.blockPosition(), MINE) != null;
        if (!inside) {
            haunt.mineTime = -1;
            return;
        }
        if (Noises.isListenerNear(player, MINE_ALONE)) {
            haunt.mineTime = MINE_AGAIN + player.getRandom().nextInt(MINE_SPREAD);
            return;
        }
        if (haunt.mineTime < 0) haunt.mineTime = MINE_FIRST + player.getRandom().nextInt(MINE_SPREAD);
        if (haunt.mineTime-- > 0) return;
        boolean comes = player.getRandom().nextFloat() < MINE_CHANCE;
        haunt.mineTime = comes ? MINE_RETRY : MINE_FIRST;
        if (comes) HauntDirector.mineHunt(player);
    }

    /** Once a second. */
    static void tick(ServerPlayer player, PlayerHaunt haunt) {
        tickMine(player, haunt);
        String place = null;
        StructureStart start = null;
        for (String name : WITH_SCARE) {
            StructureStart here = at(player.serverLevel(), player.blockPosition(), name);
            if (here == null) continue;
            place = name;
            start = here;
        }
        if (place == null) {
            haunt.placeTime = 0;
            return;
        }
        if (++haunt.placeTime < LOOK_AROUND || haunt.placeTime % RETRY != 0) return;
        HauntData data = HauntData.get(player.server);
        String key = place + "@" + start.getChunkPos().x + "," + start.getChunkPos().z;
        if (!data.places.contains(key) && HauntDirector.placeScare(player, place)) {
            data.places.add(key);
            data.setDirty();
        }
    }

    private static StructureStart at(ServerLevel level, BlockPos pos, String name) {
        Structure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(BehindTheGlass.id(name));
        // Null if a data pack has removed it.
        StructureStart start = structure == null ? null : level.structureManager().getStructureAt(pos, structure);
        return start != null && start.isValid() ? start : null;
    }

    /** The first diary leads to the house where it was written. Once per player, and only if there is such a house. */
    public static void giveFirstMap(ServerPlayer player) {
        PlayerHaunt haunt = HauntDirector.haunt(player);
        ServerLevel level = player.serverLevel();
        if (haunt.mapGiven || level.dimension() != Level.OVERWORLD) return;
        ResourceLocation id = BehindTheGlass.id(BROTHERS);
        BlockPos house = level.findNearestMapStructure(TagKey.create(Registries.STRUCTURE, id), player.blockPosition(), SEARCH_RADIUS, false);
        if (house == null) return;
        haunt.mapGiven = true;
        HauntData.get(player.server).setDirty();
        if (house.atY(0).closerThan(player.blockPosition().atY(0), ALREADY_THERE)) return;
        ItemStack map = MapItem.create(level, house.getX(), house.getZ(), (byte) 2, true, true);
        MapItem.renderBiomePreviewMap(level, map);
        MapItemSavedData.addTargetDecoration(map, house, "+", MapDecorationTypes.RED_X);
        map.set(DataComponents.ITEM_NAME, Component.translatable("filled_map.behindtheglass." + BROTHERS));
        if (!player.getInventory().add(map)) player.drop(map, false);
        player.displayClientMessage(Component.translatable("message.behindtheglass.map"), false);
    }

    private StoryPlaces() {}
}
