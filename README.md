# Imperial Client

A client-side Fabric mod for Minecraft 1.21.11 that connects Wynncraft guild chat with the guild's Discord bridge.

## What it does

- Automatically relays matching guild chat lines to the guild's Discord bridge.
- Shows bridged Discord messages in Minecraft chat without ever sending them to the server.
- Lets each player toggle Discord chat in game and set the name and text/badge colours (hex) from `/bridge config`.
- Draws guild titles above player nametags.
- Provides in-game mail for guild members.

## Safety

- Discord messages are display-only: the mod never sends them to Wynncraft.
- Guild chat is read locally from lines Wynncraft already shows the player.
- `/bridge join` accepts only the guild-issued secure bridge link.
- Bridge endpoints, linking details, and access credentials are shared privately by guild staff and are intentionally not published here.

## Requirements

- Minecraft 1.21.11 for the main build, or Minecraft 26.4.x for the separate compatibility build
- Fabric Loader and Fabric API
- Java 21 for 1.21.11; Java 25 for 26.4.x
- Guild-provided bridge access

## Installation

Install the latest release jar into your Fabric `mods` folder. Guild staff provide bridge setup details separately.

## Development

```bash
./gradlew test
./gradlew build
```

The 1.21.11 jar is written to `build/libs/`.

### Minecraft 26.4.x

A separate Mojang-mapped source set and Gradle project lives in `versions/26.4`; it builds its own jar and does not change the 1.21.11 artifact. Run from the `mod` directory:

```bash
./gradlew -p versions/26.4 clean build
```

The 26.4.x jar is written to `versions/26.4/build/libs/`. It requires Java 25.
