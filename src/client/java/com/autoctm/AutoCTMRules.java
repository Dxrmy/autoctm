package com.autoctm;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
            Set<String> allowedTargets
    ) {}

    public record GlassRule(String block, String texture) {}

    public final List<BlockRule> blocks;
    public final List<GlassRule> glassBlocks;
    public final Map<String, Set<String>> familyOverlays;
    public final byte[] rawJsonBytes;

    private AutoCTMRules(List<BlockRule> blocks, List<GlassRule> glassBlocks, Map<String, Set<String>> familyOverlays, byte[] rawJsonBytes) {
        this.blocks = blocks;
        this.glassBlocks = glassBlocks;
        this.familyOverlays = familyOverlays;
        this.rawJsonBytes = rawJsonBytes;
    }

    public static AutoCTMRules load() throws Exception {
        return loadWithConfig(AutoCTMConfig.get());
    }

    public static AutoCTMRules loadWithConfig(AutoCTMConfig cfg) throws Exception {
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

            List<BlockRule> list = new ArrayList<>();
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
                if (cfg != null && cfg.disabledBlocks.contains(blkId)) continue;
                int prio = (cfg != null && cfg.priorityOverrides.containsKey(blkId))
                        ? cfg.priorityOverrides.get(blkId)
                        : o.get("priority").getAsInt();
                list.add(new BlockRule(
                        blkId,
                        o.get("texture").getAsString(),
                        o.get("archetype").getAsString(),
                        o.get("family").getAsString(),
                        prio,
                        o.has("faces") ? o.get("faces").getAsString() : null,
                        o.has("tintIndex") ? o.get("tintIndex").getAsInt() : null,
                        o.has("tintBlock") ? o.get("tintBlock").getAsString() : null,
                        overFams,
                        o.has("allow_alpha") && o.get("allow_alpha").getAsBoolean(),
                        o.has("side_lip_texture") ? o.get("side_lip_texture").getAsString() : null,
                        o.has("side_lip_allow_alpha") && o.get("side_lip_allow_alpha").getAsBoolean(),
                        allowedTargets
                ));
            }
            List<GlassRule> glassList = new ArrayList<>();
            if (root.has("connected_glass")) {
                JsonObject cg = root.getAsJsonObject("connected_glass");
                for (JsonElement ge : cg.getAsJsonArray("blocks")) {
                    JsonObject go = ge.getAsJsonObject();
                    glassList.add(new GlassRule(go.get("block").getAsString(), go.get("texture").getAsString()));
                }
            }
            return new AutoCTMRules(list, glassList, fams, raw);
        }
    }

    public Map<String, List<BlockRule>> computeTargets() {
        Map<String, List<BlockRule>> map = new LinkedHashMap<>();
        for (BlockRule src : blocks) {
            Set<String> allowedFams = src.canOverlayFamilies() != null
                    ? src.canOverlayFamilies()
                    : familyOverlays.getOrDefault(src.family(), Set.of(src.family()));
            List<BlockRule> targets = new ArrayList<>();
            for (BlockRule dst : blocks) {
                if (dst.block().equals(src.block())) continue;
                if (!allowedFams.contains(dst.family())) continue;
                if (dst.family().equals(src.family()) && src.priority() <= dst.priority()) continue;
                if (src.allowedTargets() != null && !src.allowedTargets().contains(dst.block())) continue;
                targets.add(dst);
            }
            if (!targets.isEmpty()) {
                map.put(src.block(), targets);
            }
        }
        return map;
    }
}
