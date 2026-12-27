package dev.danya.behindtheglass.home;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** A place where the player keeps doing home-like things. The one with the highest score is "home". */
public class HomeCandidate {
    public static final double MERGE_DISTANCE = 20;

    public final ResourceLocation dimension;
    public BlockPos center;
    public float score;
    public boolean hasBed;
    /** The scan has seen a finished house here. */
    public boolean house;
    /** Last place inside where the player stood: the scan starts here. */
    @Nullable public BlockPos lastInside;
    public final Map<BlockPos, Integer> doorUses = new HashMap<>();

    public HomeCandidate(ResourceLocation dimension, BlockPos center) {
        this.dimension = dimension;
        this.center = center;
    }

    public boolean matches(ResourceLocation dimension, BlockPos pos) {
        return this.dimension.equals(dimension) && this.center.distSqr(pos) < MERGE_DISTANCE * MERGE_DISTANCE;
    }

    public boolean isHome() {
        return this.score >= this.neededScore();
    }

    public int neededScore() {
        return this.hasBed || this.house ? 25 : 50;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("dimension", this.dimension.toString());
        tag.putLong("center", this.center.asLong());
        tag.putFloat("score", this.score);
        tag.putBoolean("bed", this.hasBed);
        tag.putBoolean("house", this.house);
        if (this.lastInside != null) tag.putLong("inside", this.lastInside.asLong());
        ListTag doors = new ListTag();
        this.doorUses.forEach((pos, uses) -> {
            CompoundTag door = new CompoundTag();
            door.putLong("pos", pos.asLong());
            door.putInt("uses", uses);
            doors.add(door);
        });
        tag.put("doors", doors);
        return tag;
    }

    public static HomeCandidate load(CompoundTag tag) {
        HomeCandidate home = new HomeCandidate(ResourceLocation.parse(tag.getString("dimension")), BlockPos.of(tag.getLong("center")));
        home.score = tag.getFloat("score");
        home.hasBed = tag.getBoolean("bed");
        home.house = tag.getBoolean("house");
        if (tag.contains("inside")) home.lastInside = BlockPos.of(tag.getLong("inside"));
        ListTag doors = tag.getList("doors", Tag.TAG_COMPOUND);
        for (int i = 0; i < doors.size(); i++) {
            home.doorUses.put(BlockPos.of(doors.getCompound(i).getLong("pos")), doors.getCompound(i).getInt("uses"));
        }
        return home;
    }
}
