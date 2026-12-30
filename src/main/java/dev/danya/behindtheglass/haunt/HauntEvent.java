package dev.danya.behindtheglass.haunt;

/** Things that can happen. Weights are picked per phase in {@link HauntDirector}. */
public enum HauntEvent {
    /** Something walks across the roof. */
    ROOF_STEPS,
    /** A single tap on a window. Nobody is there. */
    TAP,
    /** Steps on one spot behind you, louder and louder. Then nobody is there. */
    FOOTSTEPS,
    /** Breathing right behind you. */
    BREATH,
    /** A tall figure far away, gone when you look properly. */
    FIGURE,
    /** Somebody stands next to a tree and watches. */
    WATCH_TREES,
    /** Up to four of them, each at a different tree. */
    WATCH_TREES_GROUP,
    /** The Gallows stands far away, higher than the trees. */
    WATCH_GALLOWS,
    /** The Tenant stands at your window and looks in. */
    WATCH_WINDOW,
    /** The Bent hangs upside down at an upper window. */
    WATCH_UPPER,
    /** You are outside. Someone looks out of your own window. */
    WATCH_FROM_INSIDE,
    /** Knocking at the door you use most. */
    KNOCK,
    /** The sounds of a friend who is somewhere else. Multiplayer only. */
    FRIEND,
    /** Something a friend really said in voice chat, from a place where no friend is. */
    FRIEND_VOICE,
    /** The last thing somebody said before a monster killed them, from the place where it happened. */
    LAST_WORDS,
    /** A friend stands between the trees, with their back to you. It is not the friend. */
    FALSE_FRIEND,
    /** The whole world stops making sounds for a while. */
    SILENCE,
    /** Somebody mines in the dark of the cave, and listens when you listen. */
    PICKAXE,
    /** Something scratches inside the rock and keeps up with you. */
    WALL_SCRATCH,
    /** Your torches go out behind you. */
    TORCHES_OUT,
    /** A monster in the dark of the cave: only the eyes can be seen. */
    CAVE_EYES,
    HUNT_TENANT,
    HUNT_BENT,
    HUNT_KNOCKER,
    HUNT_RIPPER,
    HUNT_MAULER,
    HUNT_SNATCHER,
    HUNT_LISTENER,
    HUNT_GALLOWS;

    /** Whether somebody may end up being attacked. */
    public boolean isDangerous() {
        return this.isHunt() || this == FALSE_FRIEND;
    }

    public boolean isHunt() {
        return this.ordinal() >= HUNT_TENANT.ordinal();
    }
}
