# Progress HUD (Fabric, Minecraft 26.4.1)

Client-side HUD showing Mining Contract and Treasure Map progress from your inventory,
with Blocks/Min, an ETA, a reminder of what is ready to claim, and a message and sound when one is completed.

## Install
Put the jar from the [latest release](https://github.com/GamblingAsian/progress-hud/releases/latest)
in `.minecraft/mods/` along with Fabric API. Needs Fabric Loader 0.20.1+ and Java 25.

The mod checks for a new version at launch and installs it when the game closes.

## Controls
- `H`: show or hide the HUD
- `J`: edit mode (drag to move, scroll to resize, Esc to save), with a button for the settings
- `M`: block finder. Type a block to see every mine that has it, the one with the most first. Also `/findblock <name>`.
  If you carry an Elder Treasure Map, it opens on the block that the map asks for
- `/updatetreasure`: check for an update now

All settings are also in the [MineBounds Mod Menu](https://github.com/GamblingAsian/minebounds-mod-menu) (F8), if you have that mod.

## Config (edit while the game is closed)
- `config/progress-hud.json`: everything on the settings screen, plus position and size
- `config/progress-hud-update.json`: `autoUpdate`; `token` is only needed if the repo is private

## Block finder
The blocks, their rarity, prices and mines come from the [MineBounds wiki](https://minebounds.com/wiki/mines). The wiki
gives no percentages. The mod's are worked out: with 70% Common, 25% Uncommon, 4.5% Rare and 0.5% Ultra Rare blocks,
split evenly between the blocks of one rarity, the average block prices that the wiki states come out right for 37 of the
43 mines that have one. The others, and the Mutation Mine, which has no average, are marked with `~`. The Echo Mine and
the Enigma Mine are left out, because their rock is found nowhere else.

To read the wiki again, run `python3 scripts/mines.py` in this folder. It writes `src/main/resources/progresshud/mines.json`.

## Build
With JDK 25 and Gradle 9.8.0+, run `gradle build` in this folder. The jar is in `build/libs/`.

Every push to `main` that changes more than `.md` files is tested, built and released,
and players' updaters then install it.
