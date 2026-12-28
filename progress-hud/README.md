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
- `/updatetreasure`: check for an update now

## Config (edit while the game is closed)
- `config/progress-hud.json`: everything on the settings screen, plus position and size
- `config/progress-hud-update.json`: `autoUpdate`; `token` is only needed if the repo is private

## Build
With JDK 25 and Gradle 9.8.0+, run `gradle build` in this folder. The jar is in `build/libs/`.

Every push to `main` that changes more than `.md` files is tested, built and released,
and players' updaters then install it.
