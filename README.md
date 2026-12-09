<div align="center">
  <img width="100%" src="docs/banner.png" alt="AutoCTM Banner">
</div>

<div align="center">
  <img width="100%" src="docs/divider.png" alt="divider">
</div>

<div align="center">
  <img width="100%" src="docs/gifs/comparison_4packs.gif" alt="AutoCTM 5-Panel Live Showcase">
</div>

<div align="center">
  <p>
    <b>AutoCTM</b> brings every resource pack to life without hand-drawn CTM files.
    It reads your active packs in real time, learns each texture's colors, mortar lines, and seams,
    and weaves natural transitions across <b>16x</b>, <b>32x</b>, and <b>64x</b> packs automatically.
  </p>
  <p>
    <img src="https://img.shields.io/badge/Minecraft-26.3-4CAF50?style=for-the-badge&logo=minecraft&logoColor=white" alt="Minecraft 26.3" />
    <img src="https://img.shields.io/badge/Fabric-0.20.1-2196F3?style=for-the-badge" alt="Fabric 0.20.1" />
    <img src="https://img.shields.io/badge/Continuity-Required-FF9800?style=for-the-badge" alt="Continuity" />
    <img src="https://img.shields.io/badge/Recommended-Up%20to%2064x-9C27B0?style=for-the-badge" alt="Up to 64x" />
  </p>
</div>

<div align="center">
  <img width="100%" src="docs/divider.png" alt="divider">
</div>

<div align="center">
  <h2>What It Does</h2>
  <p>
    <b>Organic Overgrowth &amp; Drifts</b> — Grass, Snowy Grass, Moss, Pale Moss, Snow, Mycelium, Podzol, and Nylium.<br>
    <b>Creeping Veins</b> — Sculk tendrils and glowing Magma veins.<br>
    <b>Clustered Ground</b> — Dirt, Mud, Sand, Gravel, and Clay with zero 1px static noise.<br>
    <b>Smart Architecture</b> — Auto-detected Brick, Tile, Chipped Stone, and Staggered Wood Plank seams.<br>
    <b>Connected Glass</b> — Seamless Glass Blocks &amp; Panes with optional Color Harmony &amp; Cross-Color Gradients.<br>
    <b>In-Game Mod Menu</b> — Live 3+ block isometric displayer, per-block priority &amp; regen, animations, and pack exclusions.
  </p>
</div>

<div align="center">
  <img width="100%" src="docs/divider.png" alt="divider">
</div>

<div align="center">
  <h2>Quick Install</h2>
  <p>
    Requires <b>Minecraft 26.3</b>, <b>Fabric Loader (&gt;= 0.20.1)</b>, <b>Fabric API</b>, and <b>Continuity</b>.<br>
    <i>(Optional: <b>Mod Menu</b> for the in-game 3D block displayer &amp; settings.)</i><br><br>
    Drop <code>autoctm-1.0.0.jar</code> into <code>.minecraft/mods/</code> and launch — overlays are cached automatically.
  </p>
</div>

<div align="center">
  <img width="100%" src="docs/divider.png" alt="divider">
</div>

<details>
<summary><strong>Technical Details &amp; Building from Source</strong></summary>

- `MultiPackResourceManagerMixin` hooks client resource reloads before Continuity scans `assets/*/optifine/ctm/`.
- `AutoCTMPackGenerator` samples `assets/minecraft/textures/block/*.png` from active `PackResources`, preserves animated strips + `.png.mcmeta`, runs `AutoCTMMaskLibrary` on `NativeImage`, caches the ZIP under `config/autoctm-cache/` by SHA-256, and mounts it as a virtual `FilePackResources`.
- Build: `.\gradlew.bat build` → `build/libs/autoctm-1.0.0.jar`

</details>
