package dev.danya.behindtheglass.home;

import net.minecraft.core.BlockPos;

/** Glass or a door that the scan touched but did not accept. Only the debug mode uses it. */
public record MissedSpot(BlockPos pos, Reason reason) {
    public enum Reason {
        /** Leads from one room to another, so ignoring it is correct. */
        ROOM_BEHIND,
        /** A solid block is right behind it. */
        BLOCKED,
        /** No open sky within a few blocks outside. */
        COVERED,
        /** Nothing to stand on in front of the door. */
        NO_GROUND
    }

    /** False when the scan was right to ignore it. */
    public boolean suspicious() {
        return this.reason != Reason.ROOM_BEHIND;
    }
}
