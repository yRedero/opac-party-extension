# OPaC Party Extension

A NeoForge 1.21.1 addon for **Open Parties and Claims (OPaC)** with optional **Xaero's World Map** and **Xaero's Minimap** integration, built for cooperative RPG play.

## Features

- **In-World & World Map Party Labels:**
  - Distance, role tag, combat (`⚔`), low-HP (`♥`), and biome labels integrated cleanly onto OPaC/Xaero's native player markers.
  - Hides party members in other dimensions by default (configurable).
- **XP-Scaled Party Teleports & 3rd-Person Animation:**
  - Request to teleport to a party member (`/ptp <player>`) or invite them to you (`/ptphere <player>`, configurable 2× cost).
  - Light XP-point scaling based on player level, distance, and cross-dimension travel (refreshed live on accept, free in Creative).
  - Configurable cast window where taking damage cancels, interactions are locked, and a custom 3rd-person Ender Pearl throw & landing animation plays with dynamic camera zoom.
  - Optional unvisited-dimension gate and strict combat blocker (passive animals do not trigger combat).
- **Expanded Party Menu:**
  - Docked toolbar inside OPaC's Party Screen (`Role`, `Pin Location`, `Poll`, `Clear Pins`).
  - Selected-member bar (`TP`, `Inv`, `Whisper`) and live sidebar HP bar + status badges.
  - Party polls announced in chat with clickable vote buttons and live voting inside the Party Screen.
  - Customizable party roles (create with name, 3-letter abbreviation, and color; delete built-in or custom roles, persisted per world).
- **Xaero's World Map Integration:**
  - Right-click `"Mark for party ▸"` submenu (`Ping`, `Danger`, `Loot`, `Gather`) synced as native temporary Xaero waypoints.
  - Right-click party members on the map to Request TP, Invite TP, or Whisper.
- **In-Game Configuration:**
  - Client & Server (singleplayer/LAN OP) config screen accessible via the NeoForge Mods menu.

## Requirements

- **Minecraft:** `1.21.1`
- **Mod Loader:** NeoForge `21.1.264+`
- **Required:** [Open Parties and Claims](https://modrinth.com/mod/open-parties-and-claims) (`0.34.1+`)
- **Optional (Recommended):** [Xaero's World Map](https://modrinth.com/mod/xaeros-world-map) & [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap)

## Building from Source

```bash
./gradlew build
```

The built jar is output to `build/libs/opac_party_extension-<version>.jar`.

## License

MIT License — see [LICENSE](LICENSE).
