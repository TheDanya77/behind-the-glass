package dev.danya.behindtheglass.home;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** A door that leads outdoors. {@code pos} is its lower half. */
public record DoorSpot(BlockPos pos, Direction out, BlockPos stand, BlockPos inside) {}
