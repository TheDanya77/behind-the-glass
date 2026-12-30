# Behind the Glass

A horror mod for Minecraft 1.21.1 (NeoForge). Works in singleplayer and multiplayer.
The monsters learn where you live, find your windows and doors, and use them.

## Build and install

You need Java 21 and an internet connection for the first build.

| System | Command |
| --- | --- |
| Windows | `gradlew.bat build` |
| Linux | `./gradlew build` |
| NixOS | `nix-shell -p jdk21 --run "./gradlew build"` |

Copy `build/libs/behindtheglass-<version>.jar` to the `mods` folder of a NeoForge 1.21.1 profile.
In multiplayer, both the server and every player need it.

To test without installing: `./gradlew runClient`.

## The monsters

| Monster | Watches | Hunts | How to survive |
| --- | --- | --- | --- |
| **The Tenant** | Leans on ground-floor windows. Sometimes looks out of *your* window while you are outside. | Runs when nobody looks at it. A look stops it for a second, then it creeps closer. | Keep it in view and get away. After 8 seconds of staring it runs anyway. |
| **The Bent** | Hangs upside down at upper windows. | Screeches, then charges very fast. | Step aside. If it hits a wall, it is stunned for 2 seconds. |
| **The Knocker** | Knocks at the door you use most. | Strong, almost as fast as you sprint. Beats wooden doors down. | Do not open. If the door breaks, sprint. |
| **The Ripper** | Next to a tree, like all of them. | Goes straight at you: digs through any block except bedrock, climbs walls, drops from the ceiling. | Walls only slow it down, obsidian the most. Do not hide, run: you sprint a little faster. |
| **The Mauler** | Next to a tree, over three blocks tall, with glowing red eyes. | Comes running on all fours and stands up on two legs 30 blocks away. More than twice as fast as you. Jumps up to 34 blocks. Digs holes three blocks wide, climbs walls and ceilings. | You cannot outrun it. It crouches before a jump: step aside. It turns around at once, so do not stop moving. |
| **The Snatcher** | Next to a tree, on six long legs, wings folded on its back. | Fights on foot first. After some hits, when it is badly hurt, or when it cannot reach you, it opens its wings, grabs you, carries you 20 blocks up and drops you. | It opens its wings and shrieks before it flies: step aside or get under a roof. Caught: tap the sneak key again and again to slip out. You really fall then, so do it early. 10 damage frees you too: you fall as well, but this landing takes at most half of your health. It has 60 health and can be killed. |
| **The False Friend** | Looks exactly like one of your friends: skin, name, armour. Fells trees, mines ores it can see, picks up what drops, and bows back when you sneak. After a while it runs over to you, looks at you and bows. Map mods (tested with Xaero's Minimap and JourneyMap) show it as a player. It may speak with your friend's voice. | When it has said hello it slowly turns its back on you. Then, or when somebody comes closer than 7 blocks to it while it works, or hits it, its head turns around, the body tears open, and something like the Tenant comes out, running. | Ask in the chat where your friend is. Close the door: it cannot get in, and goes back to work. |
| **The Listener** | Never. It has no eyes. | Walks around with its hands behind its huge ears. It hears you, turns its head, and comes to the noise, faster the louder it was. | Be quiet: sneak or stand still. Details below. It has 60 health. |
| **The Gallows** | 50 blocks tall. Stands far away, higher than the trees. | Walks over trees and houses and crushes them. When it is close, a tentacle comes down, lifts you to its mouth and eats you. Eaten means dead, unless you hold a totem. | Sprinting keeps you just ahead. When the tentacle shoots down, jump aside. Caught: tap the sneak key again and again to slip out, or hit the tentacle, best together with a friend. You fall, but the landing takes at most half of your health. Under more than 6 blocks of earth or stone it cannot reach you. |

**The Listener is blind.** How far it hears you, if you do not sneak:

| Noise | Blocks |
| --- | --- |
| Walking / sprinting | 10 / 20 |
| Eating, changing armour | 8 to 10 |
| Doors, chests, placing blocks | 16 to 18 |
| Breaking a block | 24 |
| Talking in Simple Voice Chat | 8 when quiet, up to 40 when you shout |
| Horns, explosions | 48 |

- **Sneaking** makes your steps silent, and so does walking on wool or carpet. Standing still is silent too.
- **Throw something:** a snowball, an egg or an arrow makes a noise where it lands, and it goes there.
- **With friends** it goes for whoever is louder. Shout to draw it away from somebody.
- It taps and clicks while it listens. If it hears nothing for about a minute, it leaves. If it walks into you, it has found you.
- **After it has killed you** it hears you again as soon as you make a noise. The other monsters leave you alone for the rest of that hunt.

**They arrive, they do not appear.** The Tenant, the Knocker, the Mauler and the Listener dig themselves out of the ground, hands first. The Bent and the Ripper drop from a treetop or the ceiling of a cave, or come out of the ground if there is none. The Snatcher lands on open wings. At a window the face comes up from behind the sill, or down the wall. This can happen in front of your eyes or behind your back. Their first steps are almost silent and get louder. Whatever only watches from far away is simply there when you turn around.

**Death:** a monster you kill sinks to its knees, lies down and crumbles to dust.

**Morning:** when it gets light, they stop hunting, walk away to the north and disappear. Deeper than 10 blocks underground they do not notice the morning: there they go on until you reach the daylight. The Gallows is too big to hide: it screams, breaks down and crumbles to dust, and drops whoever it is holding. Killing it (300 health) looks the same. Its tentacles can be hit too, also with arrows.

**Eye contact.** Everything that only watches leaves when you look at it. In a hunt, look the Tenant, the Bent or the Snatcher straight in the face for two seconds, from more than 5 blocks away: sometimes it gives up and leaves (the Tenant every second time, the others about every third). You get one chance per hunt, and none while it is angry because you hit it. The others do not care.

**Nobody waits in front of a wall.** If a monster gets nowhere for 5 seconds, it tries another way in, goes after another player, or turns up on another side when nobody looks. After five attempts in a row it leaves.

**In multiplayer** a monster picks one player and stays with them, also when somebody else is closer. It changes its target only when:
- **somebody else hits it.** It then stays with that player, so you can save a friend by drawing it away. From far away (more than 16 blocks from both the monster and its target, for the Gallows more) it takes three hits.
- **it cannot get to its target.** Then it goes after a friend it can reach.
- **its target dies or gets away.** Then it takes somebody near, best somebody close and weak. Whoever died is safe from it for the rest of the hunt, unless they come back and hit it. If nobody else is near, it leaves.

All of them swim and dive, each in its own way, and none of them drowns. Water does not stop them, and a boat does not either.

## Items

**[Crafting guide with pictures](docs/CRAFTING.md)** ([українською](docs/CRAFTING.uk.md))

Monsters killed by a player drop **Night Glass** and sometimes a **Torn Page**. The Mauler also drops its **claws**. The recipes show up in the recipe book as soon as you have the first drop.

All three swords do double damage to the monsters of this mod, can be enchanted, and are repaired with Night Glass.

| Sword | Damage | What it does | Recipe (rows from top to bottom) |
| --- | --- | --- | --- |
| **Windowpane** | 7, against monsters 14 | Whoever it cuts glows through walls for 10 seconds. | `_ glass _` / `amethyst glass amethyst` / `_ diamond sword _` |
| **Ropecutter** | 7, against monsters 14, a little faster | One hit, and the Snatcher or the Gallows drops whoever it holds, also yourself. | `glass glass _` / `glass, diamond sword, shears` / `_ lead _` |
| **Red Claw** | 10, against monsters 20, slow | Heals 1 heart per hit on a monster, every 1.5 seconds. | `claw glass claw` / `_ netherite scrap _` / `_ diamond sword _` |

`glass` means Night Glass, `_` an empty slot.

**The Diary of the First Tenant** tells in five parts what happened to the people who lived here before you. It also says how to survive.

| Part | Recipe (any order) |
| --- | --- |
| I | Book, ink sac, feather, glass pane |
| II | Book, 1 Torn Page, iron ingot, oak door |
| III | Book, 2 Torn Pages, spruce sapling, bone |
| IV | Book, 2 Torn Pages, phantom membrane, redstone |
| V | Book, 3 Torn Pages, Night Glass, ender pearl |

## Protecting your home from the Gallows

**Glass Ward:** a lantern in a cage of three glass panes. 3 Night Glass, 1 lantern, 3 iron ingots:
`_ glass _` / `glass lantern glass` / `iron iron iron`

- **What it does:** the Gallows never crushes blocks or grabs anybody within 24 blocks of it, and never comes up out of the ground within 40 blocks. It circles outside, goes for a friend who is not protected, or gives up after about 30 seconds.
- **It wears out:** every Gallows that comes up to it breaks one pane. The ward then holds for that Gallows' whole visit, also with its last pane. Without panes it is dark and does nothing.
- **Repair:** right-click it with Night Glass, one per pane.
- **See the border:** right-click it with an empty hand.
- It stops **only the Gallows**. All other monsters still come to your house.

## Places

They generate only in new parts of the world. The first time you read **part I of the diary** in the Overworld, a map to the nearest brothers' house falls out. In the chest of every place there is the next part of the diary and a map to the next place.

| Place | What happened there |
| --- | --- |
| **The brothers' house** | One room, two beds, broken windows |
| **The neighbour's house** | The door was broken from the inside |
| **The camp in the forest** | Four beds, a cold campfire, scratched trees |
| **The empty hill** | Six deep holes around an altar |
| **The closed mine** | A boarded-up hut, and two levels of narrow tunnels below it |

In the first three, something happens once, also by day. Whoever comes first sees it, and after that never again on this server.

**The closed mine is where the Listener lives.** The map to it is in the chest on the empty hill. Soon after you go down, it is almost sure to be there, also by day, and it comes back after it is gone. Do not step on the loose boards: they ring a bell. The last chest is at the very bottom, with the next part of the diary.

**The Altar of the Eye.** Put a **Glass Eye** in it (4 Night Glass around an ender pearl; one lies in the chest on the hill). At night the Gallows comes for somebody within 64 blocks: after a few seconds, or after minutes. Until then, you can take the eye back. By day the eye waits, and on Peaceful, in the Nether and in the End it does not work. The altar can be mined with a pickaxe and placed somewhere else.

**The Gallows rises.** It still comes at random, too, but always out of the ground: anywhere around you, sometimes only 24 blocks away. First the legs, then the rest. It never comes up within 24 blocks of your home.

To find a place with cheats: `/locate structure behindtheglass:brothers_house`, `neighbour_house`, `forest_camp`, `eye_altar` or `closed_mine`.

## Phases

The phase goes up every 2 nights (`nightsPerPhase` in the config).

1. **Signs:** steps on the roof, taps on glass, a figure far away, somebody next to a tree, heavy steps on one spot that get louder and louder until they suddenly end.
2. **Watching:** something at the windows, up to four of them between the trees, breathing behind you, knocks with nobody there.
3. **Knocking:** the Knocker comes, you may wake up at night, rare attacks. A friend between the trees may not be your friend.
4. **Attacks:** they come inside, and the Mauler hunts. Rarely, the Gallows comes. After an attack it gets quieter for a while.

**Was that you?** In multiplayer you sometimes hear a friend walk, dig, eat or open a chest nearby, while they are really far away. You and everybody next to you hear it. In caves it is only digging.

**Real voices.** With [Simple Voice Chat](https://modrinth.com/plugin/simple-voice-chat) on the server and on your computers, the monsters also use what your friends really said. You hear a friend's voice nearby, or outside the door after a knock, while the friend is far away. Not in caves, and every phrase is used only once. The mod works without the voice chat too.

**Last words.** If a monster kills somebody who was talking in the voice chat, it keeps the last thing they said. At least a minute later, at night, whoever comes near that place hears it from there, once.

**Silence.** Sometimes every sound fades away for 10 seconds, and you hear only yourself. Something may come after that, or nothing. Your sound settings are not changed, and the voice chat goes on.

What happens to your voice:

- The server remembers up to 8 phrases per player, and the last thing they said, each at most 5 seconds long. They stay in its memory, are never saved to disk, and are deleted when you leave or the server stops.
- Everybody in the voice chat gets a message about it first. Nothing is recorded before that, or while you are alone on the server.
- While a Listener is near you, the server also measures how loud you are. Only the loudness is used, and nothing of it is kept.
- Voice chat groups and whispering are never recorded or measured. Anything else you say in the voice chat may be played to other players, and your last words also to you.
- `/behindtheglass voice off` deletes your phrases and stops all of it for you, also after a restart. The Listener then does not hear your voice either. `voice on` allows it again. No cheats needed.
- The owner of the server can turn it off for everybody with `friendVoices = false`, or with `allow_recording=false` in the config of the voice chat.

**In caves** it starts quietly: somebody mines in the dark and stops when you stop to listen, torches behind you go out, something scratches inside the wall and keeps up with you, and eyes look at you out of a dark tunnel. The torches drop as items, and without light ordinary monsters can spawn there too.

**Caves are not safe.** From 10 blocks below the surface, the Tenant, the Bent, the Ripper, the Snatcher and most of all the Listener can come out of a dark part of the cave, 18 to 30 blocks away. This happens less often than on the surface, and only at night. Light and closed walls help, but the Ripper can also dig down from the surface to 45 blocks. The Mauler and the Gallows always start on the surface.

Players within 24 blocks of each other hear the same sounds. Only the breathing next to your bed is for you alone.

## How they find your home

You do not have to do anything. When you stop placing or breaking blocks for 10 seconds, they look at what you built.
It becomes your home if it has closed walls and a roof, a door to the outside, and a window, a bed or a chest inside.
If it is not finished, they look again after your next pause.

**Friends:** whoever stays in a friend's house for two minutes, or uses a bed there, lives there too. The monsters then come to its windows and door for them as well.

**Several homes:** they use the one you are in, not the oldest one.

Places without a door, such as caves, are still learned slowly from beds, chests and time spent there.

## Test commands (cheats needed)

Stand inside your house, under a roof.

| Command | What it does |
| --- | --- |
| `/behindtheglass sethome` | Only for testing: makes any place your home, even an unfinished one |
| `/behindtheglass home` | Shows what they know. Flames mark windows, blue flames mark doors |
| `/behindtheglass debug` | Turns the live view of the scan on or off. Look at a window or door to see why they use or ignore it |
| `/behindtheglass debug report` | Lists every window, door and ignored spot in chat |
| `/behindtheglass event watch_window` | The Tenant comes to a window you are not looking at |
| `/behindtheglass event watch_upper` | The Bent at an upper window |
| `/behindtheglass event watch_trees` | One of them next to a tree behind you. `watch_trees_group`: up to four. Needs trees 14 to 32 blocks away |
| `/behindtheglass event watch_gallows` | The Gallows stands about 80 blocks away. It leaves when you look at it |
| `/behindtheglass event knock` | Knocking (with a monster from phase 3) |
| `/behindtheglass event footsteps` | The steps that get louder on one spot |
| `/behindtheglass event friend` | Sounds of a friend. Needs another player at least 48 blocks away |
| `/behindtheglass event friend_voice` | A phrase of a friend. The friend must be at least 48 blocks away, must have talked in the voice chat outside of groups, and then be quiet for 5 seconds. By itself, the mod only uses phrases older than 2 minutes |
| `/behindtheglass event false_friend` | The False Friend. Needs another player at least 48 blocks away. If you are alone on the server, it looks like you |
| `/behindtheglass event last_words` | Last words, without waiting. Somebody must have been killed by a monster within 18 blocks of you while talking in the voice chat |
| `/behindtheglass event silence` | 10 seconds of silence |
| `/behindtheglass event pickaxe` | Mining in the dark. Also `wall_scratch`, `torches_out` and `cave_eyes`. All of them need a cave at least 10 blocks deep |
| `/behindtheglass event hunt_tenant` | Attack. Also `hunt_bent`, `hunt_knocker`, `hunt_ripper`, `hunt_mauler`, `hunt_snatcher`, `hunt_listener`, `hunt_gallows` |
| `/behindtheglass player_event <player> hunt_tenant` | The same as `event`, but for another player. Works with every event, also from the server console |
| `/behindtheglass phase 4` | Fixes the phase. `phase auto` returns to normal |
| `/behindtheglass wake` | The visitor next to your bed |
| `/behindtheglass clear` | Removes all monsters nearby |

If an event cannot start, the command says why. Hunts started by a command only avoid the eyes of the hunted player; other players may see the monster appear.
Monsters do not attack in creative mode, and nothing happens on Peaceful. By day a hunting monster leaves after a few seconds.

## Config

`config/behindtheglass-common.toml`, or Mods → Behind the Glass → Config.
Breaking windows, doors and other blocks also respects the `mobGriefing` gamerule.
`digBlocks = false` stops the Ripper and the Mauler from digging, the Gallows from crushing trees and houses, and the False Friend from felling trees and mining ores (then it only pretends). It never changes blocks in your home or within 6 blocks of it. **It really damages your house.** Broken blocks and the contents of chests drop as items.
`putOutTorches = false` keeps your torches in caves burning.
`friendVoices = false` stops the monsters from using the voices of players. The Listener then does not hear them either.
`cameraScares = false` turns off camera movement and the black background in jumpscares.

## Where things are

- `home/HomeTracker`: learns where home is. `home/HomeFinder`: notices a finished house. `home/HomeScanner`: finds windows and doors.
- `haunt/HauntDirector`: decides what happens and when.
- `entity/`: behaviour of the monsters. `client/model/`: animations.
- `tools/spec.py`: the 3D models. Change it, then run `python tools/build_models.py .` (needs numpy and pillow).
- `tools/build_items.py`: pictures, recipes and drops of the items. Run `python tools/build_items.py .`
- `tools/build_structures.py`: the buildings, their chests and maps, where they generate, and the altar block. Run `python tools/build_structures.py .`
- `tools/import_sounds.py`: cuts the recorded sounds (footsteps, wing beats, knocks, two jumpscares).
- `tools/make_sounds.py`: makes all other sounds. Run `python tools/make_sounds.py src/main/resources/assets/behindtheglass/sounds` (needs numpy, scipy and ffmpeg).

All models and textures, and most sounds, were made for this mod. These sounds are recordings by other people:

| Sound | Source file |
| --- | --- |
| Footsteps | `audiopapkin-monster-footsteps-on-gravel-295850` ([Pixabay](https://pixabay.com/sound-effects/)) |
| Tenant footsteps | Generated with [ElevenLabs](https://elevenlabs.io) |
| Ripper footsteps | `hund-footsteps` (source unknown) |
| Mauler footsteps | `mauler-footstep` (source unknown) |
| Snatcher wings | `sound-for-flying-enity` (source unknown) |
| Knocker jumpscare | `freesound_community-monster-scream-death-101123` |
| Tenant jumpscare | `entity-scream-horror` |
| Door knocks | "Door Knock Sound Effect", [Soundspace Sound Effects](https://www.youtube.com/shorts/iuYS5eQF0zM) |
| Window knocks | "Window Knock", [Myinstants](https://www.myinstants.com/en/instant/window-knock-14952/) |
