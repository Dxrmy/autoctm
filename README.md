<div align="center">

<img src="docs/autoctm_logo.png" alt="AutoCTM" width="140" />

# AutoCTM

### **Zero-Config Connected Textures for *Every* Resource Pack.**

*Grass creeps over dirt. Magma scorches stone. Snow drifts across bricks. Stained glass melts together — automatically generated from whatever pack you're running.*

<p>
  <img src="https://img.shields.io/badge/Minecraft-26.3-4CAF50?style=for-the-badge&logo=minecraft&logoColor=white" alt="Minecraft 26.3" />
  <img src="https://img.shields.io/badge/Fabric-0.20.1-2196F3?style=for-the-badge" alt="Fabric 0.20.1" />
  <img src="https://img.shields.io/badge/Continuity-Required-FF9800?style=for-the-badge" alt="Continuity" />
  <img src="https://img.shields.io/badge/Packs-16x%20to%2064x-9C27B0?style=for-the-badge" alt="16x to 64x" />
</p>

---

![AutoCTM Multi-Pack & Glass Showcase](docs/gifs/comparison_4packs.gif)

*One mod. Zero manual CTM packs. Live-generated from **Vanilla**, **Excalibur**, **Quadral**, **JICKLUS**, and **Connected Glass**.*

</div>

---

## Why AutoCTM?

Most connected-texture packs only work for **Vanilla** or a single resource pack — and break the moment you switch styles. **AutoCTM** reads your active resource packs at reload time, analyzes each texture's own colors, mortar lines, and borders, and builds a tailored Continuity pack on the fly.

> **Recommended Resolution:** Packs up to **64×64** are recommended for the sharpest pixel alignment and instant reloads.

| Material Style | What It Does |
| :--- | :--- |
| **Overgrowth & Drifts** | Organic **Grass**, **Snowy Grass**, **Moss**, **Pale Moss**, **Snow**, **Mycelium**, **Podzol**, and **Nylium** overhangs with natural depth. |
| **Creeping Veins** | **Sculk** tendrils and glowing **Magma** veins that branch across stone, deepslate, and nether terrain. |
| **Granular Ground** | Clustered **Dirt**, **Mud**, **Sand**, **Gravel**, and **Clay** transitions — zero ugly 1px static noise. |
| **Smart Architecture** | Auto-detects plank & mortar seams for **Bricks**, **Tiles**, **Chipped Stone**, and **Staggered Wood Planks**. |
| **Connected Glass** | Seamless **Glass Blocks** & **Panes** with optional **Color Harmony** and **Cross-Color Gradients**. |
| **Animated Overlays** | Preserves multi-frame animations (`.png.mcmeta`) for magma, sculk, and nylium. |

---

## In-Game Mod Menu

Open **Mod Menu → AutoCTM** anytime to customize everything without touching a file:

- **3+ Block Isometric Displayer** — Preview multi-block transitions (`A → B → C`) using your active pack's real textures.
- **Per-Block Controls** — Toggle any block on/off, shift its overlay priority (`±10`), or regenerate a single block.
- **Glass & Animation Toggles** — Switch **Connected Glass**, **Glass Gradients**, and **Animated Overlays** on or off.
- **Pack Exclusions** — Exclude specific resource packs from AutoCTM sampling with one click.

---

## Quick Start

1. Install **Fabric Loader** (`>= 0.20.1`), **Fabric API**, and **Continuity** for Minecraft **26.3**.
2. *(Optional)* Install **Mod Menu** to access the in-game config & 3D block displayer.
3. Drop `autoctm-1.0.0.jar` into `.minecraft/mods/` and launch — **AutoCTM** handles the rest and caches the result for instant startups.

---

<details>
<summary><strong>Under the Hood & Building from Source</strong></summary>

- **Runtime Injection:** `MultiPackResourceManagerMixin` hooks client resource reloads before Continuity scans `assets/*/optifine/ctm/`.
- **Pixel Pipeline:** `AutoCTMPackGenerator` samples `assets/minecraft/textures/block/*.png` from active `PackResources` (highest priority first), crops/splits animated strips, runs `AutoCTMMaskLibrary` on `NativeImage`, caches the ZIP in `config/autoctm-cache/` by SHA-256, and mounts it as a virtual `FilePackResources`.
- **Conflict-Free Rules:** `AutoCTMRules` enforces strict one-way priorities, isolated `planks` / `bricks` families, and `bottom_derivative` awareness (`dirt` / `netherrack`).

```powershell
.\gradlew.bat build
```
Output: `build/libs/autoctm-1.0.0.jar`

</details>
