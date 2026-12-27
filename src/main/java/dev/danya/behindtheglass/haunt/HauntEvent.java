package dev.danya.behindtheglass.haunt;

/** Things that can happen. Weights are picked per phase in {@link HauntDirector}. */
public enum HauntEvent {
    /** Something walks across the roof. */
    ROOF_STEPS,
    /** A single tap on a window. Nobody is there. */
    TAP,
    /** Steps behind you that stop when you do. */
    FOOTSTEPS,
    /** Breathing right behind you. */
    BREATH,
    /** A tall figure far away, gone when you look properly. */
    FIGURE,
    /** The Tenant stands at your window and looks in. */
    WATCH_WINDOW,
    /** The Bent hangs upside down at an upper window. */
    WATCH_UPPER,
    /** You are outside. Someone looks out of your own window. */
    WATCH_FROM_INSIDE,
    /** Knocking at the door you use most. */
    KNOCK,
    HUNT_TENANT,
    HUNT_BENT,
    HUNT_KNOCKER;

    public boolean isHunt() {
        return this.ordinal() >= HUNT_TENANT.ordinal();
    }
}
