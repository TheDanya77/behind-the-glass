# Behind the Glass

Horror mod for Minecraft **1.21.1**, **NeoForge**, **Java 21**. Mod id `behindtheglass`, package `dev.danya.behindtheglass`.
Monsters learn where a player lives, find the windows and doors, stalk first and attack later.
Player-facing description, commands and config: see `README.md`.

## Status

`build` passes against the real game. The house scan, automatic home detection and `/behindtheglass debug` were checked on a headless game test server. The Tenant, the Bent and the Knocker were also checked there walking through open and closed doors, the Ripper and the Mauler digging, climbing and dropping from ceilings, the long jumps of the Mauler, and the tree events. The Gallows was tested there too, and once in the real client with screenshots: walking, crushing a house, catching and eating. The Snatcher was tested the same way, and seen in the client: jumpscare, swoop, carrying, dropping and flying away. The events in `Stalking` were checked on the game test server by the sounds each player receives, and `cave_eyes` in the client with screenshots. The voices were checked with a dedicated server and two real clients with Simple Voice Chat, using test tones instead of speech: nobody has heard a real voice yet, and whispering was not tested. The False Friend was checked on the game test server and in the client with screenshots of the whole transformation; the silence in the client by the sounds that were played; last words with the same two clients as the voices. Nobody has listened to `steps_end`, `wall_scratch` or `transform` in the game yet. Nobody has seen the Mauler in the client yet. The Listener's hearing and the closed mine were checked on servers, its poses in the client, and its hearing of the voice chat with one real client and test tones. The places of the story were checked in the client in one generated world, with the scares and the chests; the altar and eye contact on the game test server; the rising Gallows in both. The author has started the client, but "Test in game" is not finished.

1. Done: the build compiles without errors.
2. Then start the client and go through "Test in game" below.
3. When both work, replace this section with the current state.

## Commands

```bash
./gradlew build        # jar goes to build/libs (Windows: gradlew.bat build)
./gradlew runClient    # dev client
./gradlew runServer    # dedicated server; run it after touching client or network code
./gradlew runClient -PvoiceChat   # with Simple Voice Chat, also for runServer
nix-shell -p jdk21 --run "./gradlew build"   # NixOS
```

Test clients run with minimum graphics (fast, low render distance, no clouds, few particles), because the author works on the same laptop.

There are no automated tests. A change is done when `build` passes and the behaviour was checked in game, or when you clearly say it was not checked.

## Requirements from the author

- The mod must be **very scary**. Tension comes from rare, uncertain moments mixed with jumpscares, not from constant noise.
- **3D models only.** No flat pictures, no 2D jumpscare overlays.
- Several different monsters. They stalk first, then attack.
- Must work in singleplayer **and** multiplayer.
- All models and textures are original. Do not copy characters or assets from other games.
- Sounds are synthesized, except the recordings that the author chose: footsteps, wing beats, door and window knocks, and the jumpscares of the Tenant and the Knocker.
- It should run next to Create and Create Aeronautics. Do not depend on them.
- Simple Voice Chat is optional. The mod must start and work without it.

## Code map

Paths are relative to `src/main/java/dev/danya/behindtheglass/`.

| Path | Responsibility |
| --- | --- |
| `ModRegistry` | Entities, sounds, spawn eggs, creative tab, attributes |
| `HauntConfig` | All config values (one COMMON file) |
| `home/HomeTracker` | Scores places by beds, containers, doors and time spent |
| `home/HomeFinder` | Checks what was built after 10 quiet seconds; a finished house becomes home at once |
| `home/HomeScanner` | Flood fill of the house, returns a `HomeLayout` with windows, doors and roof |
| `haunt/HauntDirector` | Per player: phases, timing, choosing and starting events |
| `haunt/PlayerHaunt`, `HauntData` | Per-player memory, saved with the overworld |
| `haunt/HauntCommands` | `/behindtheglass ...` debug commands |
| `haunt/HouseDebug` | `/behindtheglass debug`: live view of the scan, with the reason for every ignored window or door |
| `entity/HauntEntity` | Shared state machine: watch, vanish, hunt, break in, jumpscare |
| `entity/TenantEntity`, `BentEntity`, `KnockerEntity`, `RipperEntity`, `MaulerEntity` | What is special about each monster. The Ripper replaces `pursue()` with its own digging and climbing. The Mauler extends it and adds long jumps |
| `entity/GallowsEntity` | The 50-block giant. No navigation and no collisions: it glides, six feet are planted in the world, a tentacle carries the player as a passenger |
| `entity/SnatcherEntity` | Ordinary hunter on foot that sometimes flies: `WINDUP`, `CHARGE` (swoop), `LIFT`, then it drops the player. `FLEE` only in the morning |
| `entity/MimicEntity` | The False Friend. A Tenant that looks like a player until `TRANSFORM`. Its tick constants drive the entity, `DisguiseModel` and the sound `transform` together |
| `entity/FakePlayerWork` | What the False Friend does until it changes, as goals: gather (nearest tree or visible ore), collect the drops, visit the victim, hello, turn away. No walking without a reason. Its loot drops when it changes. Asks `mayChange()` before every block: config, `mobGriefing`, and never near the home of the victim |
| `client/MapGhosts` | Shows the False Friend as a player on the radar of map mods (tested with Xaero's Minimap and JourneyMap): an undrawn player on the client in the same place, while the False Friend counts as invisible there |
| `entity/Grip` | For monsters that carry a player as a passenger (`Grip.Holder`): blocks dismounting, lets go on logout, counts the presses of the sneak key |
| `item/HunterSword`, `item/DiaryItem` | Swords with double damage against `HauntEntity` and one power each. The diary opens `client/DiaryScreen`, its pages are in the language files (`book.behindtheglass.<volume>.<page>`, at most 14 lines of about 20 letters) |
| `haunt/Stalking` | Steps on one spot, false friend sounds, silence, and what happens in caves before a hunt. Sounds of friends are vanilla sounds with vanilla pitch, and go only to the group of the victim |
| `haunt/Noises` | What a Listener can hear and how far: vanilla game events, thrown things, and the loudness of the voice chat |
| `entity/ListenerEntity` | Blind. Its target is only whoever made the last noise (`hear()`), so it has no use for `Sight` or the sticky targets |
| `voice/VoiceMemory` | Phrases of the players: permission, choosing, last words, forgetting, and how loud somebody is near a Listener. Must not import anything from the voice chat |
| `voice/VoicePlugin` | The only class that uses the API of Simple Voice Chat, which finds it by its annotation. Records on the voice thread, checks and plays on background threads |
| `util/CaveSpots` | Dark places in a cave from which a monster can walk to the player |
| `haunt/StoryPlaces` | The places of the diaries (structures): one scare per place, once per server (`HauntData.places`), and the map from the first diary. The scares themselves are in `HauntDirector.placeScare()` |
| `item/EyeAltarBlock` | The altar. With a Glass Eye it waits for the night and calls the Gallows at a random moment (`HauntDirector.callGallows()`) |
| `item/GlassWardBlock` | The ward against the Gallows: three panes, one breaks per Gallows |
| `haunt/EventAttempt` | One try to start an event: who would see it, and the reason for the command if it fails |
| `util/Sight` | Line of sight that goes through glass |
| `net/` | `ScarePayload`, `DreadPayload`, `SilencePayload` (server to client) |
| `client/ScareClient` | Camera grab, shake, black background, FOV, fog, heartbeat |
| `client/SilenceClient` | Fades everything out and blocks new sounds, except the player's own and those of this mod |
| `client/render/MimicRenderer`, `DisguiseRenderer` | Draws the False Friend: the player outside, the Tenant inside, both while it changes |
| `client/render/EyeShine` | Glowing eye cubes of a watcher in complete darkness, scaled with distance and FOV. The painted eyes are smaller than a pixel from 20 blocks |
| `client/model/*Model` | Animations, written by hand |
| `client/model/*Geometry` | **Generated**, see below |

## Generated files: do not edit by hand

| Output | Source | Command (from the project root) |
| --- | --- | --- |
| `client/model/*Geometry.java`, `textures/entity/*.png` | `tools/spec.py`, painting in `tools/build_models.py` | `python tools/build_models.py . [model ...]` |
| `entity/GallowsShape.java` (tentacle hitboxes), `gallows_dust.png` (crumbling) | written together with the Gallows model | `python tools/build_models.py . gallows` |
| `textures/item/*`, their models, `recipe/`, `advancement/recipes/`, `loot_table/`, the tag `swords` | `tools/build_items.py` | `python tools/build_items.py .` |
| `data/behindtheglass/structure/*.nbt`, `worldgen/`, `tags/worldgen/`, `loot_table/chests/`, everything of the altar and ward blocks | `tools/build_structures.py` | `python tools/build_structures.py .` |
| `client/model/LyingPoses.java` (how the dead lie, again after every change in `spec.py`) | `tools/build_deaths.py`, about 100 seconds | `python tools/build_deaths.py .` |
| `*_dust.png` of the other monsters | `tools/build_models.py` | `python tools/build_models.py . dust` |
| Recorded `sounds/*.ogg` (see `CUTS`) | `tools/import_sounds.py`, source files outside the repository in `../sounds` | `python tools/import_sounds.py ../sounds src/main/resources/assets/behindtheglass/sounds` |
| All other `sounds/*.ogg` | `tools/make_sounds.py` | `python tools/make_sounds.py src/main/resources/assets/behindtheglass/sounds` |

Python needs numpy, pillow and scipy. The sound script also needs ffmpeg with libvorbis.

## Version

The author wants a new `mod_version` in `gradle.properties` with **every** change, to see in the jar name and on the Mods screen which build is installed. New content raises the middle number, fixes and tuning the last one. Always tell the author the new version.

## Rules that are easy to break

- **Enum order matters.** `Action.isHunting()` and `HauntEvent.isHunt()` compare ordinals. Watching actions go before `HUNT`, normal events before `HUNT_TENANT`.
- **Use `Sight`, not `hasLineOfSight()`.** Vanilla treats glass as a wall.
- **Whatever moves arrives with an animation** (`Arrival`, `HauntEntity.startArrival()`, called by `HauntDirector.spawn()` for every action but `STAND`). The entity is in its place from the first tick and does nothing until it is over; only the model is drawn lower or higher. Such a hunter may start in view. The Gallows has its own way (`RISE`), and all its hunts begin with it.
- **Step sounds go through `stepVolume()`**, so that they do not start suddenly.
- **Monsters must not appear while a player is looking.** Check `attempt.observed()` (in `HauntDirector`) or `Sight.spotObserved()` before every spawn. Exceptions: the bedside visitor, and hunts started by a command, which only avoid the eyes of the victim.
- **Heightmaps know nothing about caves.** Under the ground use `CaveSpots`, and in dimensions with a ceiling the heightmap is the bedrock roof.
- **Leave with `vanish()`**, not `discard()`, so the exit is hidden or animated.
- **Hitboxes stay at 0.6 wide and under 2 blocks high.** An open door leaves a gap that is off centre, and anything wider than 0.62 gets stuck on the panel. The models are bigger: they stoop (`HauntEntity.underLowCeiling()`), and `getPickRadius()` makes them easier to hit.
- **The Knocker stops `ARM_REACH` in front of a closed door.** Its head is almost a block in front of its feet, so closer means through the wood.
- **Real speed grows with the square of `MOVEMENT_SPEED` times `huntSpeed()`.** For 1.2 times faster, multiply by 1.1. The Knocker stays just below sprinting speed (5.6 blocks per second), so that running away works.
- **The Ripper and the Mauler move by setting its velocity**, not with navigation, except when the way on foot is short. `getSurface()` says what it holds on to, and gravity is off unless that is the floor. In its AI step `xo`, `yo`, `zo` already equal the position.
- **In the morning they `leave()`**, they do not `vanish()`: `LEAVE` walks north, the Gallows goes to `DIE`. Whatever a monster holds or cracks has to be cleaned up there too. `DIE` also replaces the vanilla death of the Gallows (`tickDeath()`), and its ticks are shared by entity, model and `HauntRenderer`.
- **Killed monsters** also go to `DIE` (`HauntEntity.collapse()`, own counter `deadTicks`). `HauntModel.die()` moves every part straight to its place in `LyingPoses`: no spinning, the author does not want that. `HauntRenderer` crumbles the body with `*_dust.png`. A corpse must ignore hits and `vanish()`.
- **Glass Ward:** the Gallows asks `GlassWardBlock` before it steps, crushes, grabs or rises. Wards are found through the POI type `WARD_POI`, only while `charges > 0`.
- **After 5 seconds on one spot `changeTactic()` runs.** `checkStuck()` counts only `HUNT`, so waiting on purpose needs an action of its own, or a call to `madeProgress()`.
- **The target can change in the middle of a hunt.** `findTarget()` stays with `targetId` until somebody else hits the monster (`provoke()`), the target is out of reach (`avoided`), or it is dead or gone. Whoever died is in `killed` for the rest of the hunt. Anything planned for one player (a door, a tunnel, an entry) must be dropped in `onTargetChanged()`, and actions aimed at one player belong in `isCommitted()`.
- **In deep water `swimTo()` replaces `pursue()`** and sets the velocity straight towards the player. `isAfloat()` tells when. New monsters also go in the tag `can_breathe_under_water`, otherwise they drown.
- **The Gallows runs the same code for feet and tentacle on both sides.** Only the targets are synced. `GallowsModel` bends the legs to them, so hip, thigh and shin lengths in `GallowsEntity` must match `tools/spec.py`. Its hitboxes are `PartEntity` boxes, and its model has 4 units per block.
- **`RISE` is the Gallows coming out of the ground.** It may start in view, because it is animated. Its height does not follow its feet until it is `HUNT`, so `carry()` must not run before.
- **A visitor of a story place comes by day, too** (`stayByDay()`), so it must only watch.
- **Eye contact can end a hunt** (`stareDown()`, chance in `shyness()`). It then leaves away from the player, not north (`leaveWay`).
- **The wings of the Snatcher beat on the client.** Sound and picture both use `BEAT_TICKS`. While `AIRBORNE` is true, gravity is off, so every way out of the air must go through `setAirborne(false)`.
- **Models use 32 units per block**, not 16. `HauntRenderer.scale()` halves them.
- **The face is far in front of the hitbox.** If you change a pose or the geometry, also check `facePosition()`, `scareDistance()` and `HauntDirector.leanSpot()`.
- **Swimming** is `stroke(...)` in each model, on top of `animate(...)`. `swimWeight(...)` fades it out for actions that need the limbs, and `HauntModel` stops the walk meanwhile. The Gallows wades and has none.
- **Poses start from the rest pose.** `setupAnim` resets every part first. Fade actions with `blend(...)`, do not switch poses instantly.
- **Monsters are never saved** (`shouldBeSaved()` is false). Anything that must survive a restart goes in `PlayerHaunt`, with `HauntData.setDirty()`.
- **Keep client classes off the server.** Only `client/` may import `net.minecraft.client`. `ModNetwork` touches `ScareClient` only inside handler lambdas.
- **Breaking blocks** needs the config option and `EventHooks.canEntityGrief()`.
- **Scare sounds without a source are for the whole group**: `HauntDirector.playTo()` sends them to everybody within `GROUP_RADIUS`, because the author wants friends who stand together to hear the same. `whisperTo()` is only for what belongs to one player (the bed, the stinger). Sounds with a real source use `level.playSound(null, ...)`.
- **A distant friend must be far from everybody in the group** (`Stalking.distantFriends()`), or the trick is obvious.
- **Voices are private.** Record only through `VoiceMemory.mayRecord()`: the player was told, did not say no, and the server allows it. Never groups or whispering, never to disk, never into a log. If this changes, the notice in both language files and the README must change too.
- **Only `voice/VoicePlugin` may import `de.maxhenkel.voicechat`.** Any other class would crash the game when the voice chat is missing.
- **The loudness of a player is only measured near a Listener** (`VoiceMemory.mayMeasure()`), after the notice, never in groups or for whispering, and never kept. Recording also needs a second player online. If this changes, change the notice in both languages and the README.
- **The closed mine** has no terrain adaptation and generates after the caves. `start_jigsaw_name` makes the map point at the entrance. The Listener comes there by `StoryPlaces.tickMine()`, not by the phases.
- **The Gallows drops merged stacks, and no earth, leaves or grass** (`GallowsEntity.smash`). With 1500 separate item entities, a tick took 13 to 19 ms after a hunt instead of 6.
- **`PlayerHaunt.home()` is only for the phase.** Everything that happens at a place uses `homeNear()`: the house the player is in. `layout` belongs to `scanned` and is thrown away when that changes.
- **`/behindtheglass voice` is for everybody**, so every other subcommand needs `cheat(...)`.
- **The scan is limited** to 6000 cells and runs every 30 seconds per player near home. Do not run it every tick.

## Adding things

- **Sound:** `make_sounds.py` (add name prefixes at the end of the command to write only those sounds), `ModRegistry`, `sounds.json`, a subtitle in both language files.
- **Item:** `build_items.py`, `ModRegistry` (also the creative tab), language files.
- **Event:** `HauntEvent`, a case in `HauntDirector.run()`, a weight in `pick()`. The debug commands appear automatically. Return `attempt.fail("key")` when it is not possible, and add `commands.behindtheglass.event.fail.key` to both language files.
- **Place:** a builder, a line in the table and a chest in `build_structures.py`, a map name `filled_map.behindtheglass.<name>` in both language files, `StoryPlaces` for its scare.
- **Monster:** `spec.py`, a palette in `build_models.py`, an entity and a model class, `ModRegistry`, `BehindTheGlassClient`, egg model, language files.
- **Text:** always both `en_us.json` and `uk_ua.json`.

## Test in game

Use a new world with cheats, survival mode, night. Monsters do not attack in creative or on Peaceful.

1. Stand inside a house with a roof, windows and a wooden door. Build or change something, wait 10 seconds, then run `/behindtheglass home` (no `sethome` needed). Flames must mark every window, blue flames every door to the outside.
2. `event watch_window` while looking away: the Tenant's face is at the glass, not inside the wall. It leaves when you stare.
3. `event watch_upper` with an upstairs window: the Bent hangs upside down and its hands touch the wall.
4. `phase 3`, then `event knock`: open the door, and the ribs open right at eye level.
5. `event hunt_tenant`, `hunt_bent`, `hunt_knocker`: they get in through glass or doors, and none gets stuck. `hunt_ripper`: comes through the wall, its legs fold in the tunnel, and it turns smoothly onto walls and ceilings. `hunt_mauler`: comes on four legs, stands up smoothly 30 blocks away, and never pauses after a jump.
   `hunt_gallows` (in a test world): the feet do not slide, the tentacle winds around you, and the mouth closes on you. Hitting the tentacle for 40 damage frees you, and so does tapping sneak.
   `hunt_snatcher`: fight it, let it carry you up and drop you, then slip out by tapping sneak. It can be killed, also in the air. Slipping out gives no slow falling.
6. Near a forest, `event watch_trees_group`: up to four of them next to trees behind you. They leave one by one when you look at them.
7. Stand in deep water, dive, and sit in a boat: `event hunt_*` reaches you, and the Tenant and the Knocker lie flat while they swim.
8. During a hunt, `/time set day`: they walk north and disappear, and the Gallows collapses and crumbles.
9. In a cave deeper than 10 blocks, `event hunt_tenant`: it comes out of the dark, not through the wall. Try `player_event <friend> hunt_bent` too.
10. In a dark cave with a few torches behind you: `event pickaxe` (stand still: it stops), `torches_out`, `cave_eyes`. On the surface `event footsteps`: one spot, louder and louder, then the ending.
11. With a friend more than 48 blocks away, `event friend` several times: you hear it, and so does whoever stands next to you. Then `event false_friend`: it fells trees or mines ore, collects the drops and answers when you sneak. Then it runs over, bows, turns its back, and changes. Behind a closed door it gives up and goes back to work. Going up to it while it works makes it change, too. Alone it looks like you.
12. With Simple Voice Chat and a friend more than 48 blocks away: the friend talks outside of groups, waits 5 seconds, then `event friend_voice`. `voice off` deletes everything.
13. `event silence` in the rain. In a cave `event wall_scratch`: walk along a wall, and it keeps up.
14. `/locate structure behindtheglass:brothers_house` in a new world, then `neighbour_house` and `forest_camp`: after some seconds inside, one scare, never a second one. `eye_altar`: put in the Glass Eye at night and wait.
15. During `event hunt_tenant`, look it in the face from more than 5 blocks: about every second one leaves.
16. `event hunt_listener`: stand still and it passes by, sprint and it comes. Throw a snowball. Talk in the voice chat while sneaking. Then `/locate structure behindtheglass:closed_mine`: it comes within a minute, also by day.
17. Join a dedicated server with two players: no crash on start, players together hear the same sounds, a player far away does not.

## Style

Java 21, four spaces, `this.` for fields and methods, no wildcard imports. Comments explain why, not what. Keep numbers that tune the scares in named constants or in the config.
