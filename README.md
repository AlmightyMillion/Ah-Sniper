# AH-Sniper

AH-Sniper is a client-side Fabric mod for Hypixel SkyBlock Auction House monitoring.
It scans newly listed BIN auctions in real time and highlights potential opportunities with configurable filters and alerts.

## Features

- Live Hypixel AH polling (`/v2/skyblock/auctions?page=*`)
- BIN opportunity detection against previous cheapest listings per item variant
- Variant-aware matching (stars/master stars, tier, category, ability/enchant signatures)
- In-game live HUD panel
- In-game configuration panel (`/ahsniper panel` or `P`)
- Alerts: chat + sound
- Optional Discord webhook notifications
- Anti-spam alert cooldown

## Requirements

Built with [Stonecutter](https://stonecutter.kikugie.dev/) against three Minecraft versions:

| Minecraft | Fabric Loader | Java | Notes |
|---|---|---|---|
| `1.21.11` | `0.18.2+` | `21` | Obfuscated, remapped via Mojang mappings |
| `26.1.2`  | `0.19.3+` | `25` | Unobfuscated |
| `26.2`    | `0.19.3+` | `25` | Unobfuscated |

Fabric API is required on every version (get the build matching your Minecraft version from Modrinth/CurseForge).

## Installation

1. Install Fabric Loader for your Minecraft version.
2. Install the matching Fabric API build.
3. Download the AH-Sniper `.jar` built for your Minecraft version.
4. Place the `.jar` in your Minecraft `mods` folder.
5. Launch the game.

## Commands

- `/ahsniper`
- `/ahsniper status`
- `/ahsniper panel`
- `/ahsniper toggle`
- `/ahsniper on`
- `/ahsniper off`
- `/ahsniper hud toggle`
- `/ahsniper hud on|off`
- `/ahsniper minprofit <millions>`
- `/ahsniper mingap <millions>`
- `/ahsniper maxbuy <millions>`
- `/ahsniper interval <ms>`
- `/ahsniper alerts`
- `/ahsniper alerts chat on|off`
- `/ahsniper alerts sound on|off`
- `/ahsniper alerts cooldown <seconds>`
- `/ahsniper webhook show`
- `/ahsniper webhook set <url>`
- `/ahsniper webhook clear`
- `/ahsniper reload`

## Local Development

The project is split by [Stonecutter](https://stonecutter.kikugie.dev/) into one Gradle subproject per Minecraft version, under `versions/<mc_version>`. Shared code lives in the root `src/` directory; version-specific differences are marked inline with `//? if <condition>` comments.

- Build every version: `gradlew.bat build`
- Build a single version: `gradlew.bat :1.21.11:build` (or `:26.1.2:build`, `:26.2:build`)
- Run the client for a single version: `gradlew.bat :1.21.11:runClient`
- Switch the version shown to your IDE: `gradlew.bat "Set active project to 26.1.2"` (also available as a Gradle task group in IntelliJ)
- Before committing, run `gradlew.bat "Reset active project"` to put the shared `src/` back into the tracked `1.21.11` state, so diffs don't include preprocessor noise.

## Notes

- Client-side only.
- Not affiliated with Hypixel.
- Uses public Hypixel API endpoints for market data.
- Discord webhook is optional and only used if you configure one.
- Informational helper only. Buying actions remain manual.

## License

This project is released under `CC0-1.0` (Public Domain equivalent).
