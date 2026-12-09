package com.autoctm.api;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

// java api for registering blocks, glass, families, exclusions, and overrides.
// call during mod init or use an AutoCTMPlugin entrypoint.
public final class AutoCTMApi {
    private AutoCTMApi() {}

    public record RegisteredBlock(
            String blockId,
            String texture,
            String archetype,
            String family,
            Integer priority,
            String faces,
            Integer tintIndex,
            String tintBlock,
            Set<String> canOverlayFamilies,
            Boolean allowAlpha,
            String sideLipTexture,
            Boolean sideLipAllowAlpha,
            Set<String> allowedTargets,
            Set<String> disabledTargets,
            Boolean enabled,
            boolean isOverride
    ) {}

    public record RegisteredGlass(String blockId, String texture) {}

    private static final Map<String, RegisteredBlock> BLOCK_ENTRIES = new LinkedHashMap<>();
    private static final List<RegisteredGlass> GLASS_ENTRIES = new ArrayList<>();
    private static final Map<String, Set<String>> FAMILY_OVERLAYS = new HashMap<>();
    private static final Set<String> EXCLUDED_BLOCKS = new HashSet<>();

    private static final Registrar SHARED_REGISTRAR = new Registrar();

    public static void registerBlock(Block block, Consumer<BlockRuleBuilder> config) {
        registerBlock(BuiltInRegistries.BLOCK.getKey(block), config);
    }

    public static void registerBlock(ResourceLocation blockId, Consumer<BlockRuleBuilder> config) {
        BlockRuleBuilder builder = new BlockRuleBuilder(blockId.toString(), false);
        config.accept(builder);
        RegisteredBlock built = builder.build();
        BLOCK_ENTRIES.put(built.blockId(), built);
    }

    // override an existing rule, only fields you set get replaced
    public static void overrideBlock(Block block, Consumer<BlockRuleBuilder> config) {
        overrideBlock(BuiltInRegistries.BLOCK.getKey(block), config);
    }

    public static void overrideBlock(ResourceLocation blockId, Consumer<BlockRuleBuilder> config) {
        BlockRuleBuilder builder = new BlockRuleBuilder(blockId.toString(), true);
        config.accept(builder);
        RegisteredBlock built = builder.build();
        BLOCK_ENTRIES.put(built.blockId(), built);
    }

    public static void registerGlass(Block block, String texture) {
        registerGlass(BuiltInRegistries.BLOCK.getKey(block), texture);
    }

    public static void registerGlass(ResourceLocation blockId, String texture) {
        GLASS_ENTRIES.add(new RegisteredGlass(blockId.toString(), texture));
    }

    public static void registerFamilyOverlay(String sourceFamily, String... targetFamilies) {
        FAMILY_OVERLAYS
                .computeIfAbsent(sourceFamily, k -> new HashSet<>())
                .addAll(Arrays.asList(targetFamilies));
    }

    public static void excludeBlock(Block block) {
        excludeBlock(BuiltInRegistries.BLOCK.getKey(block));
    }

    public static void excludeBlock(ResourceLocation blockId) {
        EXCLUDED_BLOCKS.add(blockId.toString());
    }

    public static Registrar registrar() {
        return SHARED_REGISTRAR;
    }

    public static Map<String, RegisteredBlock> getBlockEntries() {
        return Collections.unmodifiableMap(BLOCK_ENTRIES);
    }

    public static List<RegisteredGlass> getGlassEntries() {
        return Collections.unmodifiableList(GLASS_ENTRIES);
    }

    public static Map<String, Set<String>> getFamilyOverlays() {
        return Collections.unmodifiableMap(FAMILY_OVERLAYS);
    }

    public static Set<String> getExcludedBlocks() {
        return Collections.unmodifiableSet(EXCLUDED_BLOCKS);
    }

    public static final class Registrar {
        public void registerBlock(Block block, Consumer<BlockRuleBuilder> config) {
            AutoCTMApi.registerBlock(block, config);
        }

        public void registerBlock(ResourceLocation blockId, Consumer<BlockRuleBuilder> config) {
            AutoCTMApi.registerBlock(blockId, config);
        }

        public void overrideBlock(Block block, Consumer<BlockRuleBuilder> config) {
            AutoCTMApi.overrideBlock(block, config);
        }

        public void overrideBlock(ResourceLocation blockId, Consumer<BlockRuleBuilder> config) {
            AutoCTMApi.overrideBlock(blockId, config);
        }

        public void registerGlass(Block block, String texture) {
            AutoCTMApi.registerGlass(block, texture);
        }

        public void registerGlass(ResourceLocation blockId, String texture) {
            AutoCTMApi.registerGlass(blockId, texture);
        }

        public void registerFamilyOverlay(String sourceFamily, String... targetFamilies) {
            AutoCTMApi.registerFamilyOverlay(sourceFamily, targetFamilies);
        }

        public void excludeBlock(Block block) {
            AutoCTMApi.excludeBlock(block);
        }

        public void excludeBlock(ResourceLocation blockId) {
            AutoCTMApi.excludeBlock(blockId);
        }
    }

    public static final class BlockRuleBuilder {
        private final String blockId;
        private final boolean isOverride;
        private String texture;
        private String archetype;
        private String family;
        private Integer priority;
        private String faces;
        private Integer tintIndex;
        private String tintBlock;
        private Set<String> canOverlayFamilies;
        private Boolean allowAlpha;
        private String sideLipTexture;
        private Boolean sideLipAllowAlpha;
        private Set<String> allowedTargets;
        private Set<String> disabledTargets;
        private Boolean enabled;

        private BlockRuleBuilder(String blockId, boolean isOverride) {
            this.blockId = blockId;
            this.isOverride = isOverride;
        }

        public BlockRuleBuilder texture(String texture) {
            this.texture = texture;
            return this;
        }

        public BlockRuleBuilder archetype(String archetype) {
            this.archetype = archetype;
            return this;
        }

        public BlockRuleBuilder family(String family) {
            this.family = family;
            return this;
        }

        public BlockRuleBuilder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public BlockRuleBuilder faces(String faces) {
            this.faces = faces;
            return this;
        }

        public BlockRuleBuilder tintIndex(int tintIndex) {
            this.tintIndex = tintIndex;
            return this;
        }

        public BlockRuleBuilder tintBlock(String tintBlock) {
            this.tintBlock = tintBlock;
            return this;
        }

        public BlockRuleBuilder canOverlayFamilies(String... families) {
            this.canOverlayFamilies = new HashSet<>(Arrays.asList(families));
            return this;
        }

        public BlockRuleBuilder allowAlpha(boolean allowAlpha) {
            this.allowAlpha = allowAlpha;
            return this;
        }

        public BlockRuleBuilder sideLipTexture(String sideLipTexture, boolean allowAlpha) {
            this.sideLipTexture = sideLipTexture;
            this.sideLipAllowAlpha = allowAlpha;
            return this;
        }

        public BlockRuleBuilder allowedTargets(String... targetBlockIds) {
            this.allowedTargets = new HashSet<>(Arrays.asList(targetBlockIds));
            return this;
        }

        public BlockRuleBuilder disabledTargets(String... targetBlockIds) {
            this.disabledTargets = new HashSet<>(Arrays.asList(targetBlockIds));
            return this;
        }

        public BlockRuleBuilder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        private RegisteredBlock build() {
            if (!isOverride) {
                if (texture == null) texture = blockId;
                if (archetype == null) archetype = "organic";
                if (family == null) family = "terrain";
                if (priority == null) priority = 50;
            }
            return new RegisteredBlock(
                    blockId,
                    texture,
                    archetype,
                    family,
                    priority,
                    faces,
                    tintIndex,
                    tintBlock,
                    canOverlayFamilies,
                    allowAlpha,
                    sideLipTexture,
                    sideLipAllowAlpha,
                    allowedTargets,
                    disabledTargets,
                    enabled,
                    isOverride
            );
        }
    }
}
