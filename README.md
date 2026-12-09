<div align="center">

<img src="docs/autoctm_logo.png" alt="AutoCTM Logo" width="128" />

# AutoCTM

**Seamless, natural block transitions for *any* Minecraft resource pack — automatically.**

[![Minecraft](https://img.shields.io/badge/Minecraft-26.3-brightgreen.svg)](#requirements)
[![Mod Loader](https://img.shields.io/badge/Loader-Fabric%200.20.1-blue.svg)](#requirements)
[![License](https://img.shields.io/badge/License-MIT-lightgrey.svg)](LICENSE)

</div>

---

**AutoCTM** brings your worlds to life by automatically blending neighboring blocks together — grass creeping onto dirt, magma veins scorching stone, snow drifting across bricks, and planks staggering naturally — **without needing a custom CTM pack for every resource pack you use.**

Just drop **AutoCTM** into your mods folder alongside **Continuity**, and it adapts on the fly to whatever resource pack you have enabled (`16x`, `32x`, `64x`, or mixed).

> **Note:** Right now, resource packs up to **64×64** are recommended for the best visual consistency and generation speed.

## Showcase

<div align="center">

![AutoCTM Multi-Pack Showcase](docs/gifs/comparison_4packs.gif)

*Synced transitions across **Vanilla 26.3**, **Excalibur**, **Quadral**, and **JICKLUS** — generated automatically from each pack's own textures.*

</div>

## Features

- **Works With Any Resource Pack:** Automatically reads your active resource packs and scales transitions to match (`16x` up to `128x+`).
- **Material-Aware Transitions:**
  - **Overgrowth & Drifts:** Organic grass, moss, snow, mycelium, podzol, and nylium overhangs.
  - **Veins:** Glowing magma and creeping sculk tendrils.
  - **Natural Ground:** Clustered dirt, mud, sand, gravel, and clay edges.
  - **Architecture:** Interlocking stone bricks, tiles, chipped stone, and staggered wood planks.
- **In-Game Mod Menu Settings:**
  - **Live 3D Multi-Block Previewer:** Inspect how 3+ blocks blend together before even leaving the menu.
  - **Per-Block Controls:** Toggle individual blocks on/off, adjust overlay priority, or regenerate a single block.
  - **Animated Overlays:** Optional support for animated textures like magma, sculk, and nylium.
  - **Pack Exclusions:** Exclude specific resource packs from AutoCTM sampling with one click.
- **Fast Caching:** Generates once per resource pack setup and caches locally so reloads stay instant.

## Requirements

- **Minecraft** `26.3`
- **Fabric Loader** `>= 0.20.1`
- **Fabric API**
- **Continuity** (required for rendering connected overlays)
- **Mod Menu** *(optional, for the in-game configuration screen)*

## Installation

1. Install **Fabric Loader**, **Fabric API**, and **Continuity** for Minecraft `26.3`.
2. Download `autoctm-1.0.0.jar` and place it in your `.minecraft/mods` folder.
3. Launch the game — **AutoCTM** will automatically generate overlays for your active resource packs on startup.

---

<details>
<summary><strong>Technical Details & Building from Source</strong></summary>

- **How it works:** `MultiPackResourceManagerMixin` hooks client resource reloads before Continuity scans `assets/*/optifine/ctm/`. `AutoCTMPackGenerator` samples `assets/minecraft/textures/block/*.png` from the active `PackResources` stack (highest priority first), crops/splits animated vertical strips, filters non-solid cutout blocks, generates 17-tile `method=overlay` (`layer=cutout`, `pack_format: 97`) assets via `NativeImage` (`AutoCTMMaskLibrary`), caches the resulting ZIP under `config/autoctm-cache/` keyed by SHA-256, and injects it as a virtual `FilePackResources`.
- **Conflict safety:** Strict one-way priority hierarchy (`AutoCTMRules`) with family isolation (`planks` ↔ `planks`, `bricks` ↔ `bricks`, organic creepers → `terrain`/`bricks`) and `bottom_derivative` awareness.

### Build from Source
```powershell
.\gradlew.bat build
```
Output JAR: `build/libs/autoctm-1.0.0.jar`

</details>
