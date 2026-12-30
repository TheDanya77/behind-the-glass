package dev.danya.behindtheglass.entity;

import net.minecraft.util.Mth;

/**
 * How a monster gets into the world, so that it never just stands there. The entity itself is in its place from the
 * first tick; only the model is drawn lower or higher. That way no block and no collision is in the way.
 */
public enum Arrival {
    NONE,
    /** Digs itself out. */
    GROUND,
    /** Lets go of a ceiling or a treetop. */
    DROP,
    /** Out of the sky, on open wings. */
    FLY,
    /** The face comes up behind the window sill. */
    SILL,
    /** Climbs down the wall to an upper window. */
    WALL;

    private static final Arrival[] ALL = values();
    /** It looks out of the ceiling first. */
    static final int HANG_TICKS = 18;
    static final int LAND_TICKS = 16;
    private static final float FALL_GRAVITY = 0.08F;
    /** Until then it hangs from the ceiling with this much of its body in view. */
    private static final float HANGS_DOWN = 1.2F;
    private static final float FLY_HEIGHT = 18;
    private static final float WINDOW_WAY = 3;

    /** One number for the client: what, how high the ceiling is, and how long it takes. */
    int pack(int height, int ticks) {
        return this == NONE ? 0 : this.ordinal() | Math.min(height, 127) << 3 | ticks << 10;
    }

    static Arrival kind(int packed) {
        return ALL[Math.min(packed & 7, ALL.length - 1)];
    }

    static int height(int packed) {
        return packed >> 3 & 127;
    }

    static int ticks(int packed) {
        return packed >> 10;
    }

    static int fallTicks(int height) {
        return Mth.ceil(Mth.sqrt(2 * Math.max(0, height - HANGS_DOWN) / FALL_GRAVITY));
    }

    /** How many blocks above its real place the model is after this time. */
    static float offset(int packed, float time, float depth) {
        float t = Mth.clamp(time / Math.max(1, ticks(packed)), 0, 1);
        int height = height(packed);
        return switch (kind(packed)) {
            case NONE -> 0;
            // Heaves twice. In between it gathers its strength.
            case GROUND -> -depth * (1 - (t < 0.55F ? 0.38F * soft(t / 0.4F) : 0.38F + 0.62F * soft((t - 0.55F) / 0.38F)));
            case DROP -> {
                float hangs = height - HANGS_DOWN;
                if (time < HANG_TICKS) yield Mth.lerp(soft(time / HANG_TICKS), height + 0.4F, hangs);
                float fall = time - HANG_TICKS;
                yield Math.max(0, hangs - FALL_GRAVITY * fall * fall / 2);
            }
            case FLY -> FLY_HEIGHT * (1 - t) * (1 - t);
            case SILL -> -WINDOW_WAY * (1 - soft(t));
            case WALL -> WINDOW_WAY * (1 - soft(t));
        };
    }

    /** 0..1: how much of the climbing or falling pose is left. */
    static float pose(int packed, float time) {
        float t = time / Math.max(1, ticks(packed));
        return switch (kind(packed)) {
            case GROUND -> 1 - soft((t - 0.62F) / 0.38F);
            case DROP -> 1 - soft((time - HANG_TICKS - fallTicks(height(packed)) + 3) / 5);
            default -> 0;
        };
    }

    /** 0..1: how deep it crouches after a fall. */
    static float crouch(int packed, float time) {
        if (kind(packed) != DROP) return 0;
        float since = time - HANG_TICKS - fallTicks(height(packed));
        return since < 0 ? 0 : since < 3 ? since / 3 : 1 - soft((since - 3) / (LAND_TICKS - 3));
    }

    private static float soft(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
