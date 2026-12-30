package dev.danya.behindtheglass;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Written to config/behindtheglass-common.toml on first launch. */
public final class HauntConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue NIGHTS_PER_PHASE = B
            .comment("Nights between phases: 1 = signs, 2 = watching windows, 3 = knocking, 4 = attacks.")
            .defineInRange("nightsPerPhase", 2, 1, 50);
    public static final ModConfigSpec.DoubleValue EVENT_RATE = B
            .comment("How often things happen. 2.0 = twice as often. Rare events are usually scarier.")
            .defineInRange("eventRate", 1.0, 0.1, 10.0);
    public static final ModConfigSpec.DoubleValue DAMAGE = B
            .comment("Damage multiplier for all monsters.")
            .defineInRange("damageMultiplier", 1.0, 0.0, 10.0);
    public static final ModConfigSpec.BooleanValue BREAK_GLASS = B
            .comment("Monsters may smash windows (also needs the mobGriefing gamerule).")
            .define("breakGlass", true);
    public static final ModConfigSpec.BooleanValue BREAK_DOORS = B
            .comment("The Knocker may break wooden doors (also needs the mobGriefing gamerule).")
            .define("breakDoors", true);
    public static final ModConfigSpec.BooleanValue DIG_BLOCKS = B
            .comment("The Ripper and the Mauler may dig through any block that can be broken, the Gallows may crush trees and houses, and the False Friend may fell trees and mine ores, but not near your home (also needs the mobGriefing gamerule).")
            .define("digBlocks", true);
    public static final ModConfigSpec.BooleanValue PUT_OUT_TORCHES = B
            .comment("Torches behind you in caves may go out and drop as items (also needs the mobGriefing gamerule).")
            .define("putOutTorches", true);
    public static final ModConfigSpec.BooleanValue FRIEND_VOICES = B
            .comment("With Simple Voice Chat: the server remembers short phrases of the players, and monsters use them. Only in memory. The Listener also hears how loud somebody is. Every player is told and can turn it off for themselves.")
            .define("friendVoices", true);
    public static final ModConfigSpec.BooleanValue SLEEP_SCARES = B
            .comment("Something may wake you up at night.")
            .define("sleepScares", true);
    public static final ModConfigSpec.BooleanValue CAMERA_SCARES = B
            .comment("Client: jumpscares turn your camera towards the monster, shake it and make everything behind the monster black.")
            .define("cameraScares", true);

    public static final ModConfigSpec SPEC = B.build();

    private HauntConfig() {}
}
