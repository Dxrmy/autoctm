<div align="center">
  <img width="100%" src="https://raw.githubusercontent.com/Dxrmy/autoctm/master/docs/banner.png" alt="AutoCTM Banner">
</div>

<div align="center">
  <img width="100%" src="https://raw.githubusercontent.com/Dxrmy/autoctm/master/docs/divider.png" alt="divider">
</div>

<div align="center">
  <img width="100%" src="https://raw.githubusercontent.com/Dxrmy/autoctm/master/docs/gifs/comparison_4packs.gif?v=4" alt="AutoCTM 8-Panel Live Showcase">
</div>

<div align="center">
  <p>
    <b>AutoCTM</b> generates Continuity connected-texture overlays on the fly from whatever resource packs you already have loaded.
    No hand-drawn CTM files needed. Works with <b>16x</b>, <b>32x</b>, and <b>64x</b> packs.
  </p>
  <p>
    <img src="https://img.shields.io/badge/Minecraft-1.20.1%20%7C%201.21.1%20%7C%2026.3-4CAF50?style=for-the-badge&logo=minecraft&logoColor=white" alt="Minecraft 1.20.1 | 1.21.1 | 26.3" />
    <img src="https://img.shields.io/badge/Loaders-Fabric%20%7C%20NeoForge%20%7C%20Forge-2196F3?style=for-the-badge" alt="Fabric | NeoForge | Forge" />
    <img src="https://img.shields.io/badge/Continuity%20%2F%20Fusion-Required-FF9800?style=for-the-badge" alt="Continuity or Fusion Required" />
    <img src="https://img.shields.io/badge/Recommended-Up%20to%2064x-9C27B0?style=for-the-badge" alt="Up to 64x" />
  </p>
</div>

<div align="center">
  <img width="100%" src="https://raw.githubusercontent.com/Dxrmy/autoctm/master/docs/divider.png" alt="divider">
</div>

<div align="center">
  <h2>Overlay Techniques</h2>
  <p>
    <img width="100%" src="https://raw.githubusercontent.com/Dxrmy/autoctm/master/docs/showcase_grid.png" alt="AutoCTM 3x4 Overlay Showcase">
  </p>
</div>

<div align="center">
  <h2>What It Does</h2>
  <p>
    <b>Ground &amp; Overgrowth</b>: grass (overgrowing onto dirt, stone, paths, and concrete), snowy grass, moss, pale moss, snow, mycelium, podzol, nylium, and copper oxidation stages.<br>
    <b>Veins</b>: sculk tendrils and magma veins.<br>
    <b>Dirt, Paths, Farmland, Sand &amp; Powder</b>: dirt, dirt paths, farmland, mud, muddy roots, sand (drifting onto grass &amp; terrain), suspicious sand/gravel, clay, terracotta, concrete, and concrete powder.<br>
    <b>Wool, Carpets, Logs &amp; Building Blocks</b>: wool &amp; carpet rug fringes over planks, connected log &amp; stripped log end-grain + bark, brick/tile/stone seams, staggered planks connected with matching slabs &amp; stairs.<br>
    <b>Connected Glass</b>: seamless glass blocks &amp; panes with optional color harmony and cross-color gradients.<br>
    <b>In-Game Menu (Mod Menu)</b>: drag-to-rotate 3D preview with tooltips, Overlay Reach slider (0.40x-3.50x), 1-click presets, block search, one-click Export to <code>resourcepacks/</code>, Save &amp; Apply, per-block enable/priority/target overrides, style toggles (<code>rug_fringe</code>, <code>wool_weave</code>, <code>powder_scatter</code>, etc.), background main-menu generation bar (or <code>Before Menu</code> boot toggle), and pack exclusions.<br>
    <b>Modded &amp; Pack Compatibility</b>: auto-discovers solid modded blocks by sound/ID (zero config needed), respects existing hand-drawn <code>optifine/ctm/</code> rules in loaded packs, auto-detects <b>Continuity</b> or <b>Fusion</b> (Fabric, NeoForge, Forge), and exposes <code>AutoCTMTags</code> / <code>AutoCTMApi</code>.
  </p>
</div>

<div align="center">
  <img width="100%" src="https://raw.githubusercontent.com/Dxrmy/autoctm/master/docs/divider.png" alt="divider">
</div>

<div align="center">
  <h2>Quick Install</h2>
  <p>
    Available for <b>Minecraft 1.20.1</b>, <b>1.21.1</b>, and <b>26.3</b> (<b>Fabric</b>, <b>NeoForge</b>, and <b>Forge</b>) - requires <b>Continuity / NeoContinuity</b> or <b>Fusion</b> (plus <b>Fabric API</b> on Fabric).<br>
    <i>(Optional: <b>Mod Menu</b> on Fabric for the in-game 3D block displayer &amp; settings.)</i><br><br>
    Drop the matching <code>autoctm-1.0.0*.jar</code> into <code>.minecraft/mods/</code> and launch, overlays get cached automatically.
  </p>
</div>

<div align="center">
  <img width="100%" src="https://raw.githubusercontent.com/Dxrmy/autoctm/master/docs/divider.png" alt="divider">
</div>

<details>
<summary><strong>Developer API &amp; Block Tags</strong></summary>

- **Zero-dependency block tags (`AutoCTMTags`):** add your mod's blocks to `data/autoctm/tags/block/*.json`:
  - Families &amp; Categories: `autoctm:terrain`, `autoctm:bricks`, `autoctm:planks`, `autoctm:wool`, `autoctm:copper`, `autoctm:logs`, `autoctm:stripped_logs`, `autoctm:terracotta`, `autoctm:concrete_powder`, `autoctm:slabs`, `autoctm:stairs`, `autoctm:connected_glass`
  - Archetypes: `autoctm:archetypes/grass`, `sand`, `stone`, `dirt`, `organic`, `brick`, `planks`, `rug_fringe`, `powder_scatter`
  - Exclusions: `autoctm:excluded`
- **Java API (`AutoCTMApi` / `AutoCTMPlugin`):** register custom blocks, connected glass, family overlays, or per-block overrides (`.enabled(...)`, `.priority(...)`, `.allowedTargets(...)`, `.disabledTargets(...)`, `.canOverlayFamilies(...)`, `.faces(...)`, `.tintBlock(...)`, `.tintIndex(...)`, `.allowAlpha(...)`, `.sideLipTexture(...)`) via `AutoCTMApi` or the `"autoctm"` entrypoint in `fabric.mod.json`.

</details>

<details>
<summary><strong>Technical Details &amp; Building from Source</strong></summary>

- `MultiPackResourceManagerMixin` hooks client resource reloads and mounts the generated pack before Continuity scans `assets/*/optifine/ctm/`.
- By default (`Boot: Main Menu`), `AutoCTMPackGenerator` builds missing/stale caches asynchronously after the title screen opens (showing a small status bar) and triggers a resource reload when done, or you can toggle `Boot: Before Menu` in the config screen.
- Samples `assets/minecraft/textures/block/*.png` from active `PackResources`, preserves animated strips + `.png.mcmeta`, runs `AutoCTMMaskLibrary` on `NativeImage`, caches the ZIP under `config/autoctm-cache/` by SHA-256, and mounts it as a virtual `FilePackResources`.
- Build: `.\gradlew.bat build` -> `build/libs/autoctm-1.0.0*.jar`

</details>
