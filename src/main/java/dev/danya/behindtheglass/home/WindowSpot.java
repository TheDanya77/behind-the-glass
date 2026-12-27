package dev.danya.behindtheglass.home;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/**
 * One window: every connected pane on the same wall.
 *
 * @param panes   blocks of the window (empty holes in the wall count too)
 * @param center  the lowest, most central pane
 * @param out     direction from the room to the outdoors
 * @param inside  room cell right behind the glass
 * @param stand   ground outside where something can stand and look in, or null (for example over water or a cliff)
 * @param glass   false when it is just a hole
 */
public record WindowSpot(List<BlockPos> panes, BlockPos center, Direction out, BlockPos inside, @Nullable BlockPos stand, boolean glass) {
    public BlockPos outsideCell() {
        return this.center.relative(this.out);
    }

    /** How high the glass is above the ground outside. */
    public int drop() {
        return this.stand == null ? Integer.MAX_VALUE : this.center.getY() - this.stand.getY();
    }

    public boolean reachableFromGround() {
        return this.stand != null && this.drop() >= 0 && this.drop() <= 2;
    }
}
