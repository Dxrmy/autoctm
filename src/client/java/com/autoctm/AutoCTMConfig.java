package com.autoctm;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class AutoCTMConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("autoctm.json");

    public boolean enabled = true;
    public boolean animatedOverlays = true;
    public boolean connectedGlass = true;
    public boolean glassGradients = true;
    public boolean connectedLogs = true;
    public boolean enableSlabsAndStairs = true;
    public boolean generateOnBoot = false;
    public boolean autoDiscoverModded = true;
    public boolean respectExistingCtm = true;
    public double overlayDistance = 1.0;
    public String woolStyle = "rug_fringe";
    public String sandStyle = "powder_scatter";
    public Set<String> disabledBlocks = new HashSet<>();
    public Set<String> enabledBlocks = new HashSet<>();
    public Set<String> disabledPairs = new HashSet<>();
    public Map<String, Integer> priorityOverrides = new HashMap<>();
    public Map<String, String> archetypeOverrides = new HashMap<>();
    public Set<String> excludedPacks = new HashSet<>();

    private static AutoCTMConfig instance;

    public static AutoCTMConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static AutoCTMConfig load() {
        if (Files.isRegularFile(CONFIG_PATH)) {
            try {
                String json = Files.readString(CONFIG_PATH, StandardCharsets.UTF_8);
                AutoCTMConfig cfg = GSON.fromJson(json, AutoCTMConfig.class);
                if (cfg != null) {
                    if (cfg.disabledBlocks == null) cfg.disabledBlocks = new HashSet<>();
                    if (cfg.enabledBlocks == null) cfg.enabledBlocks = new HashSet<>();
                    if (cfg.disabledPairs == null) cfg.disabledPairs = new HashSet<>();
                    if (cfg.priorityOverrides == null) cfg.priorityOverrides = new HashMap<>();
                    if (cfg.archetypeOverrides == null) cfg.archetypeOverrides = new HashMap<>();
                    if (cfg.excludedPacks == null) cfg.excludedPacks = new HashSet<>();
                    if (cfg.woolStyle == null) cfg.woolStyle = "rug_fringe";
                    if (cfg.sandStyle == null) cfg.sandStyle = "powder_scatter";
                    if (cfg.overlayDistance <= 0.0) cfg.overlayDistance = 1.0;
                    cfg.overlayDistance = Math.max(0.4, Math.min(3.5, cfg.overlayDistance));
                    return cfg;
                }
            } catch (Exception e) {
                AutoCTMClient.LOGGER.warn("Failed to read autoctm.json, using defaults", e);
            }
        }
        AutoCTMConfig def = new AutoCTMConfig();
        def.save();
        return def;
    }

    public void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (Exception e) {
            AutoCTMClient.LOGGER.warn("Failed to save autoctm.json", e);
        }
    }
}
