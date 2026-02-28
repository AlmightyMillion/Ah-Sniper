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

- Minecraft `1.21.11`
- Fabric Loader `0.18.2+`
- Fabric API
- Java `21`

## Installation

1. Install Fabric Loader for Minecraft `1.21.11`.
2. Install Fabric API.
3. Download the latest AH-Sniper `.jar`.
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

- Run client (Windows): `gradlew.bat runClient`
- Build release jar: `gradlew.bat build`

## Notes

- Client-side only.
- Not affiliated with Hypixel.
- Uses public Hypixel API endpoints for market data.
- Discord webhook is optional and only used if you configure one.
- Informational helper only. Buying actions remain manual.

## License

This project is released under `CC0-1.0` (Public Domain equivalent).
