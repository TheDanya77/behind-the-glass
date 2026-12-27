package dev.danya.behindtheglass.haunt;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Saved with the world, so the monsters remember every player after a restart. */
public class HauntData extends SavedData {
    private final Map<UUID, PlayerHaunt> players = new HashMap<>();

    public static HauntData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(HauntData::new, HauntData::load, null), "behindtheglass");
    }

    public PlayerHaunt player(UUID id) {
        return this.players.computeIfAbsent(id, key -> new PlayerHaunt());
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag all = new CompoundTag();
        this.players.forEach((id, haunt) -> all.put(id.toString(), haunt.save()));
        tag.put("players", all);
        return tag;
    }

    private static HauntData load(CompoundTag tag, HolderLookup.Provider registries) {
        HauntData data = new HauntData();
        CompoundTag all = tag.getCompound("players");
        for (String id : all.getAllKeys()) data.players.put(UUID.fromString(id), PlayerHaunt.load(all.getCompound(id)));
        return data;
    }
}
