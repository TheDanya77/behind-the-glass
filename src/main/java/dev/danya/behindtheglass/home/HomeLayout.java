package dev.danya.behindtheglass.home;

import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;

/** Result of one scan of a house. Never saved: it is rebuilt from the world. */
public record HomeLayout(Set<Long> interior, List<WindowSpot> windows, List<DoorSpot> doors, List<BlockPos> roof,
                         List<MissedSpot> missed, boolean bed, boolean container, boolean complete) {
    private static final int MIN_CELLS = 12;
    /** A few holes are unglazed windows. More than that is an unfinished wall or roof. */
    private static final int MAX_OPEN_CELLS = 8;

    /** How close a building is to being a finished house, from worst to best. */
    public enum Readiness { NOT_CLOSED, TOO_SMALL, TOO_BIG, OPEN, NO_DOOR, EMPTY, READY }

    public boolean contains(BlockPos pos) {
        return this.interior.contains(pos.asLong()) || this.interior.contains(pos.above().asLong());
    }

    public Readiness readiness() {
        if (this.interior.size() < MIN_CELLS) return Readiness.TOO_SMALL;
        // Somebody who puts a bed into a castle still lives there.
        if (!this.complete && !this.bed) return Readiness.TOO_BIG;
        int open = this.windows.stream().filter(w -> !w.glass()).mapToInt(w -> w.panes().size()).sum();
        if (open > MAX_OPEN_CELLS) return Readiness.OPEN;
        if (this.doors.isEmpty()) return Readiness.NO_DOOR;
        boolean furnished = this.bed || this.container || this.windows.stream().anyMatch(WindowSpot::glass);
        return furnished ? Readiness.READY : Readiness.EMPTY;
    }

    /** For choosing between two buildings: a bed first, then size. */
    int quality() {
        return (this.bed ? 100000 : 0) + this.interior.size();
    }
}
