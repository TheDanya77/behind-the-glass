package dev.danya.behindtheglass.haunt;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Saved with the world, so the monsters remember every player after a restart. */
public class HauntData extends SavedData {
    private final Map<UUID, PlayerHaunt> players = new HashMap<>();
    /** Places of the story that have already frightened somebody. */
    final Set<String> places = new HashSet<>();

    public static HauntData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(HauntData::new, HauntData::load, null), "behindtheglass");
    }

    public PlayerHaunt player(UUID id) {
        return this.players.computeIfAbsent(id, key -> new PlayerHaunt());
    }

    /** Somebody else with a finished house here, or null. */
    @Nullable
    public PlayerHaunt hostAt(PlayerHaunt guest, ResourceLocation dimension, BlockPos pos) {
        return this.players.values().stream().filter(h -> h != guest && h.candidates.stream().anyMatch(c -> c.house && c.isHome() && c.matches(dimension, pos)))
                .max(Comparator.comparingInt(h -> h.nights)).orElse(null);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag all = new CompoundTag();
        this.players.forEach((id, haunt) -> all.put(id.toString(), haunt.save()));
        tag.put("players", all);
        ListTag seen = new ListTag();
        this.places.forEach(place -> seen.add(StringTag.valueOf(place)));
        tag.put("places", seen);
        return tag;
    }

    private static HauntData load(CompoundTag tag, HolderLookup.Provider registries) {
        HauntData data = new HauntData();
        CompoundTag all = tag.getCompound("players");
        for (String id : all.getAllKeys()) data.players.put(UUID.fromString(id), PlayerHaunt.load(all.getCompound(id)));
        tag.getList("places", Tag.TAG_STRING).forEach(place -> data.places.add(place.getAsString()));
        return data;
    }
}
