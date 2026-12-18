package com.autoctm;

import com.autoctm.api.AutoCTMApi;
import com.autoctm.api.AutoCTMTags;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AutoCTMRules {
    public record BlockRule(
            String block,
            String texture,
            String archetype,
            String family,
            int priority,
            String faces,
            Integer tintIndex,
            String tintBlock,
            Set<String> canOverlayFamilies,
            boolean allowAlpha,
            String sideLipTexture,
            boolean sideLipAllowAlpha,
            Set<String> allowedTargets,
            Set<String> disabledTargets,
            boolean targetOnly
    ) {}

    public record GlassRule(String block, String texture) {}
    public record LogRule(String block, String topTexture) {}

    private record TagDefaults(TagKey<Block> tag, String archetype, String family, int priority, String faces) {}

    private static final List<TagDefaults> TAG_DEFAULTS = List.of(
            new TagDefaults(AutoCTMTags.ARCHETYPE_GRASS, "grass", "terrain", 85, "top"),
            new TagDefaults(AutoCTMTags.ARCHETYPE_SAND, "sand", "terrain", 70, "all"),
            new TagDefaults(AutoCTMTags.ARCHETYPE_STONE, "stone", "terrain", 40, "all"),
            new TagDefaults(AutoCTMTags.ARCHETYPE_DIRT, "dirt", "terrain", 55, "all"),
            new TagDefaults(AutoCTMTags.ARCHETYPE_ORGANIC, "organic_overhang", "terrain", 50, "all"),
            new TagDefaults(AutoCTMTags.ARCHETYPE_BRICK, "brick_large", "bricks", 50, "all"),
            new TagDefaults(AutoCTMTags.ARCHETYPE_PLANKS, "plank_stagger", "planks", 50, "all"),
            new TagDefaults(AutoCTMTags.ARCHETYPE_RUG_FRINGE, "rug_fringe", "wool", 500, "all"),
            new TagDefaults(AutoCTMTags.ARCHETYPE_POWDER_SCATTER, "powder_scatter", "terrain", 520, "all"),
            new TagDefaults(AutoCTMTags.WOOL, "rug_fringe", "wool", 500, "all"),
            new TagDefaults(AutoCTMTags.COPPER, "organic_overhang", "copper", 200, "all"),
            new TagDefaults(AutoCTMTags.LOGS, "organic_overhang", "logs", 500, "north south east west"),
            new TagDefaults(AutoCTMTags.STRIPPED_LOGS, "organic_overhang", "logs", 200, "all"),
            new TagDefaults(AutoCTMTags.TERRACOTTA, "clustered", "terrain", 190, "all"),
            new TagDefaults(AutoCTMTags.CONCRETE_POWDER, "powder_scatter", "terrain", 520, "all"),
            new TagDefaults(AutoCTMTags.TERRAIN, "organic_overhang", "terrain", 50, "all"),
            new TagDefaults(AutoCTMTags.BRICKS, "brick_large", "bricks", 50, "all"),
            new TagDefaults(AutoCTMTags.PLANKS, "plank_stagger", "planks", 50, "all")
    );

    public final List<BlockRule> blocks;
    public final List<GlassRule> glassBlocks;
    public final List<LogRule> logBlocks;
    public final Map<String, Set<String>> familyOverlays;
    public final byte[] rawJsonBytes;

    private AutoCTMRules(List<BlockRule> blocks, List<GlassRule> glassBlocks, List<LogRule> logBlocks, Map<String, Set<String>> familyOverlays, byte[] rawJsonBytes) {
        this.blocks = blocks;
        this.glassBlocks = glassBlocks;
        this.logBlocks = logBlocks;
        this.familyOverlays = familyOverlays;
        this.rawJsonBytes = rawJsonBytes;
    }

    public static AutoCTMRules load() throws Exception {
        return loadWithConfig(AutoCTMConfig.get());
    }

    public static AutoCTMRules loadWithConfig(AutoCTMConfig cfg) throws Exception {
        return loadInternal(cfg, false);
    }

    public static AutoCTMRules loadForUi(AutoCTMConfig cfg) throws Exception {
        return loadInternal(cfg, true);
    }

    private static AutoCTMRules loadInternal(AutoCTMConfig cfg, boolean includeDisabled) throws Exception {
        try (InputStream is = AutoCTMRules.class.getResourceAsStream("/assets/autoctm/block_rules.json")) {
            if (is == null) {
                throw new IllegalStateException("Missing /assets/autoctm/block_rules.json");
            }
            byte[] raw = is.readAllBytes();
            JsonObject root = JsonParser.parseReader(new InputStreamReader(new java.io.ByteArrayInputStream(raw), StandardCharsets.UTF_8)).getAsJsonObject();

            Map<String, Set<String>> fams = new HashMap<>();
            JsonObject famObj = root.getAsJsonObject("families");
            for (String famName : famObj.keySet()) {
                Set<String> allowed = new HashSet<>();
                for (JsonElement el : famObj.getAsJsonObject(famName).getAsJsonArray("can_overlay_families")) {
                    allowed.add(el.getAsString());
                }
                fams.put(famName, allowed);
            }
            for (Map.Entry<String, Set<String>> e : AutoCTMApi.getFamilyOverlays().entrySet()) {
                fams.computeIfAbsent(e.getKey(), k -> new HashSet<>()).addAll(e.getValue());
            }

            Map<String, BlockRule> byBlock = new LinkedHashMap<>();
            for (JsonElement el : root.getAsJsonArray("blocks")) {
                JsonObject o = el.getAsJsonObject();
                Set<String> overFams = null;
                if (o.has("can_overlay_families")) {
                    overFams = new HashSet<>();
                    for (JsonElement f : o.getAsJsonArray("can_overlay_families")) overFams.add(f.getAsString());
                }
                Set<String> allowedTargets = null;
                if (o.has("allowed_targets")) {
                    allowedTargets = new HashSet<>();
                    for (JsonElement t : o.getAsJsonArray("allowed_targets")) allowedTargets.add(t.getAsString());
                }
                String blkId = o.get("block").getAsString();
                byBlock.put(blkId, new BlockRule(
                        blkId,
                        o.get("texture").getAsString(),
                        o.get("archetype").getAsString(),
                        o.get("family").getAsString(),
                        o.get("priority").getAsInt(),
                        o.has("faces") ? o.get("faces").getAsString() : null,
                        o.has("tintIndex") ? o.get("tintIndex").getAsInt() : null,
                        o.has("tintBlock") ? o.get("tintBlock").getAsString() : null,
                        overFams,
                        o.has("allow_alpha") && o.get("allow_alpha").getAsBoolean(),
                        o.has("side_lip_texture") ? o.get("side_lip_texture").getAsString() : null,
                        o.has("side_lip_allow_alpha") && o.get("side_lip_allow_alpha").getAsBoolean(),
                        allowedTargets,
                        null,
                        o.has("target_only") && o.get("target_only").getAsBoolean()
                ));
            }

            Map<String, GlassRule> glassByBlock = new LinkedHashMap<>();
            if (root.has("connected_glass")) {
                JsonObject cg = root.getAsJsonObject("connected_glass");
                for (JsonElement ge : cg.getAsJsonArray("blocks")) {
                    JsonObject go = ge.getAsJsonObject();
                    String gb = go.get("block").getAsString();
                    glassByBlock.put(gb, new GlassRule(gb, go.get("texture").getAsString()));
                }
            }

            List<LogRule> logList = new ArrayList<>();
            if (root.has("connected_logs")) {
                for (JsonElement le : root.getAsJsonArray("connected_logs")) {
                    JsonObject lo = le.getAsJsonObject();
                    logList.add(new LogRule(lo.get("block").getAsString(), lo.get("top_texture").getAsString()));
                }
            }

            // grab excluded blocks from tag + api
            Set<String> excluded = new HashSet<>(AutoCTMApi.getExcludedBlocks());
            try {
                for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(AutoCTMTags.EXCLUDED)) {
                    excluded.add(BuiltInRegistries.BLOCK.getKey(holder.value()).toString());
                }
            } catch (Exception ignored) {
                // tag registry might not be bound yet before world/pack load
            }

            // pick up blocks added via autoctm tags
            StringBuilder dynamicFingerprint = new StringBuilder();
            try {
                for (TagDefaults td : TAG_DEFAULTS) {
                    for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(td.tag())) {
                        String blkId = BuiltInRegistries.BLOCK.getKey(holder.value()).toString();
                        if (excluded.contains(blkId) || byBlock.containsKey(blkId)) continue;
                        byBlock.put(blkId, new BlockRule(
                                blkId,
                                blkId,
                                td.archetype(),
                                td.family(),
                                td.priority(),
                                td.faces(),
                                null,
                                null,
                                null,
                                false,
                                null,
                                false,
                                null,
                                null,
                                false
                        ));
                        dynamicFingerprint.append(blkId).append(':').append(td.archetype()).append(';');
                    }
                }
                for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(AutoCTMTags.CONNECTED_GLASS)) {
                    String blkId = BuiltInRegistries.BLOCK.getKey(holder.value()).toString();
                    if (excluded.contains(blkId) || glassByBlock.containsKey(blkId)) continue;
                    glassByBlock.put(blkId, new GlassRule(blkId, blkId));
                    dynamicFingerprint.append("glass:").append(blkId).append(';');
                }
            } catch (Exception ignored) {
                // tag registry not bound yet, skip
            }

            // auto-discover solid modded blocks not already covered by json/tags
            if (cfg == null || cfg.autoDiscoverModded) {
                try {
                    for (Block block : BuiltInRegistries.BLOCK) {
                        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
                        if (id == null || "minecraft".equals(id.getNamespace())) continue;
                        String blkId = id.toString();
                        if (excluded.contains(blkId) || byBlock.containsKey(blkId) || glassByBlock.containsKey(blkId)) continue;
                        BlockState state = block.defaultBlockState();
                        if (state.isAir() || block instanceof EntityBlock || !state.canOcclude()) continue;

                        String path = id.getPath();
                        SoundType st = state.getSoundType();
                        if (st == SoundType.GLASS || path.contains("glass")) {
                            glassByBlock.put(blkId, new GlassRule(blkId, blkId));
                            dynamicFingerprint.append("modglass:").append(blkId).append(';');
                            continue;
                        }
                        if (path.endsWith("_slab") || path.endsWith("_stairs") || path.endsWith("_wall")
                                || path.endsWith("_fence") || path.endsWith("_door") || path.endsWith("_trapdoor")
                                || path.endsWith("_log") || path.endsWith("_wood") || path.endsWith("_stem") || path.endsWith("_hyphae")
                                || path.endsWith("_balloon") || path.endsWith("_present") || path.endsWith("_roof")
                                || path.endsWith("_pumpkin") || path.endsWith("_casing") || path.endsWith("_bookshelf")
                                || path.endsWith("_lamp") || path.endsWith("_light") || path.endsWith("_lantern")
                                || path.endsWith("_plate") || path.endsWith("_sheet") || path.endsWith("_blueprint_block")
                                || path.endsWith("_box") || path.endsWith("_table")) {
                            continue;
                        }

                        int h = Math.floorMod(blkId.hashCode(), 1000);
                        String fam = "terrain";
                        String arch = "stone_chip";
                        int prio = 230 + (h % 49);
                        String faces = null;
                        Set<String> canOverlay = null;

                        if (path.contains("brick") || path.contains("tile") || st == SoundType.DEEPSLATE_BRICKS || st == SoundType.NETHER_BRICKS) {
                            fam = "bricks";
                            arch = "brick_large";
                            prio = 450 + (h % 39);
                        } else if (st == SoundType.WOOD || path.contains("planks")) {
                            fam = "planks";
                            arch = "plank_stagger";
                            prio = 400 + (h % 39);
                        } else if (st == SoundType.WOOL || path.contains("wool") || path.contains("carpet")) {
                            fam = "wool";
                            arch = "rug_fringe";
                            prio = 880 + (h % 20);
                            faces = "top";
                            canOverlay = Set.of("planks", "bricks", "terrain", "wool");
                        } else if (st == SoundType.SCULK) {
                            arch = "veins";
                            prio = 970 + (h % 25);
                            canOverlay = Set.of("terrain");
                        } else if (st == SoundType.SNOW || path.contains("snow")) {
                            arch = "organic_overhang";
                            prio = 875 + (h % 20);
                            canOverlay = Set.of("terrain", "wool", "copper");
                        } else if ((st == SoundType.SAND || path.contains("sand")) && !path.contains("sandstone")) {
                            arch = "scatter";
                            prio = 821 + (h % 9);
                            canOverlay = Set.of("terrain", "wool", "copper");
                        } else if (st == SoundType.GRASS || st == SoundType.MOSS || path.contains("grass") || path.contains("overgrown") || path.contains("podzol") || (path.contains("moss") && !path.contains("mossy")) || path.contains("mycelium") || path.contains("nylium")) {
                            arch = "organic_overhang";
                            prio = 801 + (h % 19);
                            faces = "top";
                            canOverlay = Set.of("terrain", "wool", "copper");
                        } else if (st == SoundType.GRAVEL || st == SoundType.MUD || st == SoundType.ROOTED_DIRT || path.contains("dirt") || path.contains("mud") || path.contains("soil") || path.contains("peat")) {
                            arch = "scatter";
                            prio = 640 + (h % 39);
                            canOverlay = Set.of("terrain", "wool", "copper");
                        } else if (st == SoundType.COPPER || path.contains("copper")) {
                            fam = "copper";
                            arch = "stone_chip";
                            prio = 500 + (h % 19);
                        } else if (st == SoundType.STONE || st == SoundType.DEEPSLATE || st == SoundType.BASALT || st == SoundType.NETHERRACK || st == SoundType.TUFF || st == SoundType.CALCITE || path.contains("mossy")) {
                            arch = "stone_chip";
                            prio = 310 + (h % 49);
                        }

                        byBlock.put(blkId, new BlockRule(
                                blkId, blkId, arch, fam, prio, faces,
                                null, null, canOverlay, false, null, false, null, null, false
                        ));
                        dynamicFingerprint.append("mod:").append(blkId).append(':').append(arch).append(';');
                    }
                } catch (Exception ignored) {
                }
            }

            // apply java api registrations & overrides
            for (AutoCTMApi.RegisteredBlock rb : AutoCTMApi.getBlockEntries().values()) {
                if (rb.enabled() != null) {
                    if (rb.enabled()) excluded.remove(rb.blockId());
                    else excluded.add(rb.blockId());
                }
                if (excluded.contains(rb.blockId()) && (cfg == null || !cfg.enabledBlocks.contains(rb.blockId()))) continue;
                BlockRule existing = byBlock.get(rb.blockId());
                if (rb.isOverride() && existing != null) {
                    byBlock.put(rb.blockId(), new BlockRule(
                            existing.block(),
                            rb.texture() != null ? rb.texture() : existing.texture(),
                            rb.archetype() != null ? rb.archetype() : existing.archetype(),
                            rb.family() != null ? rb.family() : existing.family(),
                            rb.priority() != null ? rb.priority() : existing.priority(),
                            rb.faces() != null ? rb.faces() : existing.faces(),
                            rb.tintIndex() != null ? rb.tintIndex() : existing.tintIndex(),
                            rb.tintBlock() != null ? rb.tintBlock() : existing.tintBlock(),
                            rb.canOverlayFamilies() != null ? rb.canOverlayFamilies() : existing.canOverlayFamilies(),
                            rb.allowAlpha() != null ? rb.allowAlpha() : existing.allowAlpha(),
                            rb.sideLipTexture() != null ? rb.sideLipTexture() : existing.sideLipTexture(),
                            rb.sideLipAllowAlpha() != null ? rb.sideLipAllowAlpha() : existing.sideLipAllowAlpha(),
                            rb.allowedTargets() != null ? rb.allowedTargets() : existing.allowedTargets(),
                            rb.disabledTargets() != null ? rb.disabledTargets() : existing.disabledTargets(),
                            existing.targetOnly()
                    ));
                } else {
                    byBlock.put(rb.blockId(), new BlockRule(
                            rb.blockId(),
                            rb.texture() != null ? rb.texture() : rb.blockId(),
                            rb.archetype() != null ? rb.archetype() : "organic",
                            rb.family() != null ? rb.family() : "terrain",
                            rb.priority() != null ? rb.priority() : 50,
                            rb.faces(),
                            rb.tintIndex(),
                            rb.tintBlock(),
                            rb.canOverlayFamilies(),
                            rb.allowAlpha() != null && rb.allowAlpha(),
                            rb.sideLipTexture(),
                            rb.sideLipAllowAlpha() != null && rb.sideLipAllowAlpha(),
                            rb.allowedTargets(),
                            rb.disabledTargets(),
                            false
                    ));
                }
                dynamicFingerprint.append("api:").append(rb.blockId()).append(':').append(rb.priority()).append(';');
            }

            for (AutoCTMApi.RegisteredGlass rg : AutoCTMApi.getGlassEntries()) {
                if (excluded.contains(rg.blockId())) continue;
                glassByBlock.put(rg.blockId(), new GlassRule(rg.blockId(), rg.texture()));
                dynamicFingerprint.append("apiglass:").append(rg.blockId()).append(';');
            }

            // user config always wins last
            List<BlockRule> finalBlocks = new ArrayList<>();
            for (BlockRule r : byBlock.values()) {
                boolean userEnabled = cfg != null && cfg.enabledBlocks.contains(r.block());
                if (!userEnabled && excluded.contains(r.block())) continue;
                if (!includeDisabled && cfg != null && cfg.disabledBlocks.contains(r.block())) continue;
                if (cfg != null && !cfg.enableSlabsAndStairs && r.targetOnly()) continue;
                int prio = (cfg != null && cfg.priorityOverrides.containsKey(r.block()))
                        ? cfg.priorityOverrides.get(r.block())
                        : r.priority();
                String arch = r.archetype();
                if (cfg != null) {
                    if ("wool".equals(r.family()) && cfg.woolStyle != null) {
                        arch = cfg.woolStyle;
                    } else if (r.block().endsWith("_concrete_powder") && cfg.sandStyle != null) {
                        arch = cfg.sandStyle;
                    }
                    if (cfg.archetypeOverrides.containsKey(r.block())) {
                        arch = cfg.archetypeOverrides.get(r.block());
                    }
                }
                if (prio != r.priority() || !arch.equals(r.archetype())) {
                    finalBlocks.add(new BlockRule(
                            r.block(), r.texture(), arch, r.family(), prio,
                            r.faces(), r.tintIndex(), r.tintBlock(), r.canOverlayFamilies(),
                            r.allowAlpha(), r.sideLipTexture(), r.sideLipAllowAlpha(), r.allowedTargets(), r.disabledTargets(), r.targetOnly()
                    ));
                } else {
                    finalBlocks.add(r);
                }
            }

            List<GlassRule> finalGlass = new ArrayList<>();
            for (GlassRule gr : glassByBlock.values()) {
                boolean userEnabled = cfg != null && cfg.enabledBlocks.contains(gr.block());
                if (!userEnabled && excluded.contains(gr.block())) continue;
                if (!includeDisabled && cfg != null && cfg.disabledBlocks.contains(gr.block())) continue;
                finalGlass.add(gr);
            }

            List<LogRule> finalLogs = new ArrayList<>();
            for (LogRule lr : logList) {
                if (excluded.contains(lr.block())) continue;
                if (!includeDisabled && cfg != null && cfg.disabledBlocks.contains(lr.block())) continue;
                finalLogs.add(lr);
            }

            ByteArrayOutputStream combinedBytes = new ByteArrayOutputStream(raw.length + dynamicFingerprint.length());
            combinedBytes.write(raw);
            combinedBytes.write(dynamicFingerprint.toString().getBytes(StandardCharsets.UTF_8));
            return new AutoCTMRules(finalBlocks, finalGlass, finalLogs, fams, combinedBytes.toByteArray());
        }
    }

    public Map<String, List<BlockRule>> computeTargets() {
        return computeTargets(AutoCTMConfig.get());
    }

    public Map<String, List<BlockRule>> computeTargets(AutoCTMConfig cfg) {
        Map<String, List<BlockRule>> map = new LinkedHashMap<>();
        for (BlockRule src : blocks) {
            if (src.targetOnly()) continue;
            Set<String> allowedFams = src.canOverlayFamilies() != null
                    ? src.canOverlayFamilies()
                    : familyOverlays.getOrDefault(src.family(), Set.of(src.family()));
            List<BlockRule> targets = new ArrayList<>();
            for (BlockRule dst : blocks) {
                if (dst.block().equals(src.block())) continue;
                if (!allowedFams.contains(dst.family())) continue;
                if (dst.family().equals(src.family()) && src.priority() <= dst.priority()) continue;
                if (src.allowedTargets() != null && !src.allowedTargets().contains(dst.block())) continue;
                if (src.disabledTargets() != null && src.disabledTargets().contains(dst.block())) continue;
                if (cfg != null && cfg.disabledPairs.contains(src.block() + "->" + dst.block())) continue;
                targets.add(dst);
            }
            if (!targets.isEmpty()) {
                map.put(src.block(), targets);
            }
        }
        return map;
    }
}
