# Progress HUD (Fabric, Minecraft 26.4.1)

Client-side HUD showing Mining Contract and Treasure Map progress from your inventory.

**Status: not yet compiled or run in game.**

## Requirements
- JDK 25 (26.x does not run on Java 21)
- Fabric Loader 0.20.1+ and Fabric API 0.170.0+26.4.1

## Build
This zip has no Gradle wrapper (it includes a binary file). Either:

- copy `gradlew`, `gradlew.bat` and `gradle/` from https://github.com/FabricMC/fabric-example-mod
  and set `distributionUrl` in `gradle/wrapper/gradle-wrapper.properties` to Gradle 9.8.0 or newer, or
- with Gradle 9.8.0+ installed, run `gradle wrapper --gradle-version 9.8.0`.

Then, with JDK 25 active:

    ./gradlew build        (Windows: gradlew.bat build)

The mod jar is in `build/libs/`. Put it in `.minecraft/mods/` along with Fabric API.

## Controls
- `H`: show or hide the HUD
- `J`: edit mode (drag to move, scroll to resize, Esc to save)

Both can be rebound under Controls.

## Config: `config/progress-hud.json`
    { "enabled": true, "x": 10, "y": 10, "scale": 0.85 }

Edit it while the game is closed.

## Behaviour notes
- Scans hotbar, main inventory and offhand every 5 ticks.
- A card needs a lore block of: a line with `%`, a bar line with no plain letters or digits,
  then a line with digits. A matching item without that block is skipped.
  If your server draws its bar with letters, change the check in `ProgressLines.java`.
