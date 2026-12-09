package com.autoctm.api;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

// block tags autoctm watches. drop your blocks in data/autoctm/tags/block/*.json
// and they connect with zero java dependency. use AutoCTMApi if you need custom overrides.
public final class AutoCTMTags {
    private AutoCTMTags() {}

    // family tags
    public static final TagKey<Block> TERRAIN = blockTag("terrain");
    public static final TagKey<Block> BRICKS = blockTag("bricks");
    public static final TagKey<Block> PLANKS = blockTag("planks");
    public static final TagKey<Block> WOOL = blockTag("wool");
    public static final TagKey<Block> COPPER = blockTag("copper");
    public static final TagKey<Block> LOGS = blockTag("logs");
    public static final TagKey<Block> STRIPPED_LOGS = blockTag("stripped_logs");
    public static final TagKey<Block> TERRACOTTA = blockTag("terracotta");
    public static final TagKey<Block> CONCRETE_POWDER = blockTag("concrete_powder");
    public static final TagKey<Block> SLABS = blockTag("slabs");
    public static final TagKey<Block> STAIRS = blockTag("stairs");
    public static final TagKey<Block> CONNECTED_GLASS = blockTag("connected_glass");

    // per-archetype tags
    public static final TagKey<Block> ARCHETYPE_GRASS = blockTag("archetypes/grass");
    public static final TagKey<Block> ARCHETYPE_SAND = blockTag("archetypes/sand");
    public static final TagKey<Block> ARCHETYPE_STONE = blockTag("archetypes/stone");
    public static final TagKey<Block> ARCHETYPE_DIRT = blockTag("archetypes/dirt");
    public static final TagKey<Block> ARCHETYPE_ORGANIC = blockTag("archetypes/organic");
    public static final TagKey<Block> ARCHETYPE_BRICK = blockTag("archetypes/brick");
    public static final TagKey<Block> ARCHETYPE_PLANKS = blockTag("archetypes/planks");
    public static final TagKey<Block> ARCHETYPE_RUG_FRINGE = blockTag("archetypes/rug_fringe");
    public static final TagKey<Block> ARCHETYPE_POWDER_SCATTER = blockTag("archetypes/powder_scatter");

    // never connect or overlay these
    public static final TagKey<Block> EXCLUDED = blockTag("excluded");

    private static TagKey<Block> blockTag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("autoctm", path));
    }
}
