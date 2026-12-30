package dev.danya.behindtheglass.entity;

/** What a monster is doing. Synced to clients, where every action has its own pose. */
public enum Action {
    /** Just stands and stares. */
    STAND,
    /** Hands on the window, looking in. */
    GLASS,
    /** Hangs upside down on the outside wall. */
    CLING,
    /** Knocks on a door. */
    KNOCK,
    /** Noticed: gone in half a second. */
    VANISH,
    /** Morning: walks away to the north. */
    LEAVE,
    /** The Gallows only: breaks down and crumbles. */
    DIE,
    HUNT,
    /** The Tenant stops when somebody looks at it. */
    FROZEN,
    /** The Listener stands still, a hand behind each ear. */
    LISTEN,
    /** The False Friend stops looking like a player. */
    TRANSFORM,
    WINDUP,
    CHARGE,
    STUNNED,
    /** Beats on a closed door. */
    SLAM,
    /** The Ripper tears blocks out of the way. */
    DIG,
    /** The Gallows: the tentacle comes down. */
    GRAB,
    /** Carries somebody up: the Gallows to its mouth, the Snatcher into the sky. */
    LIFT,
    EAT,
    /** The Gallows digs itself out of the ground. */
    RISE,
    /** The Snatcher, almost dead: flies away and does not come back. */
    FLEE,
    /** Crawls through a window. */
    SQUEEZE,
    /** Jumpscare, right in front of the player. */
    SCARE;

    public static final Action[] ALL = values();

    public boolean isHunting() {
        return this.ordinal() >= HUNT.ordinal();
    }
}
