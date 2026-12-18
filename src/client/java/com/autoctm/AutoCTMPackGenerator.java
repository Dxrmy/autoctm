package com.autoctm;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class AutoCTMPackGenerator {
    private static final String PACK_ID = "autoctm:generated";
    private static volatile List<String> lastSeenPackIds = List.of();
    private static volatile int lastMaxResolution = 16;
    private static volatile int lastHighResCount = 0;

    private static volatile boolean allowBlockingBuild = false;
    private static volatile boolean generating = false;
    private static volatile float progress = 0.0f;
    private static volatile String statusText = "";
    private static volatile List<PackResources> pendingPacks;
    private static volatile AutoCTMRules pendingRules;
    private static volatile AutoCTMConfig pendingCfg;
    private static volatile Path pendingZipPath;
    private static volatile Path lastGeneratedZipPath;

    private AutoCTMPackGenerator() {}

    public static List<String> getLastSeenPackIds() {
        return lastSeenPackIds;
    }

    public static int getLastMaxResolution() {
        return lastMaxResolution;
    }

    public static int getLastHighResCount() {
        return lastHighResCount;
    }

    public static boolean isGenerating() {
        return generating;
    }

    public static float getProgress() {
        return progress;
    }

    public static String getStatusText() {
        return statusText;
    }

    public static synchronized void ensureBackgroundBuild() {
        if (generating || pendingZipPath == null || Files.isRegularFile(pendingZipPath)) {
            return;
        }
        final List<PackResources> packs = pendingPacks;
        final AutoCTMRules rules = pendingRules;
        final AutoCTMConfig cfg = pendingCfg;
        final Path zipPath = pendingZipPath;
        generating = true;
        progress = 0.0f;
        statusText = "AutoCTM: Preparing overlays...";
        Thread t = new Thread(() -> {
            try {
                buildPackZip(packs, rules, cfg, zipPath);
                lastGeneratedZipPath = zipPath;
                allowBlockingBuild = true;
                pendingZipPath = null;
                statusText = "AutoCTM: Applying overlays...";
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                if (mc != null) {
                    mc.execute(mc::reloadResourcePacks);
                }
            } catch (Exception e) {
                AutoCTMClient.LOGGER.error("Background AutoCTM build failed", e);
            } finally {
                generating = false;
            }
        }, "AutoCTM-Builder");
        t.setDaemon(true);
        t.start();
    }

    public static void clearCache() {
        try {
            Path cacheDir = FMLPaths.CONFIGDIR.get().resolve("autoctm-cache");
            if (Files.isDirectory(cacheDir)) {
                try (var s = Files.list(cacheDir)) {
                    for (Path p : s.toList()) Files.deleteIfExists(p);
                }
            }
        } catch (IOException e) {
            AutoCTMClient.LOGGER.warn("Failed to clear AutoCTM cache", e);
        }
    }

    public static PackResources generateAndOpen(List<PackResources> activePacks) {
        lastSeenPackIds = activePacks.stream().map(PackResources::packId).toList();
        AutoCTMConfig cfg = AutoCTMConfig.get();
        if (!cfg.enabled) {
            return null;
        }
        List<PackResources> filteredPacks = activePacks.stream()
                .filter(p -> !cfg.excludedPacks.contains(p.packId()))
                .toList();
        if (filteredPacks.isEmpty()) {
            return null;
        }
        try {
            AutoCTMRules rules = AutoCTMRules.loadWithConfig(cfg);
            String cacheKey = computeCacheKey(filteredPacks, rules.rawJsonBytes, cfg);
            Path cacheDir = FMLPaths.CONFIGDIR.get().resolve("autoctm-cache");
            Files.createDirectories(cacheDir);
            Path zipPath = cacheDir.resolve("autoctm_" + cacheKey + ".zip");

            if (!Files.isRegularFile(zipPath)) {
                if (!cfg.generateOnBoot && !allowBlockingBuild) {
                    pendingPacks = filteredPacks;
                    pendingRules = rules;
                    pendingCfg = cfg;
                    pendingZipPath = zipPath;
                    return null;
                }
                buildPackZip(filteredPacks, rules, cfg, zipPath);
            }
            lastGeneratedZipPath = zipPath;

            return new FilePackResources(PACK_ID, zipPath.toFile(), true);
        } catch (Exception e) {
            AutoCTMClient.LOGGER.error("Failed to generate AutoCTM virtual resource pack", e);
            return null;
        }
    }

    public static Path exportLatestPack() {
        Path src = lastGeneratedZipPath;
        if (src == null || !Files.isRegularFile(src)) {
            return null;
        }
        try {
            Path rpDir = FMLPaths.GAMEDIR.get().resolve("resourcepacks");
            Files.createDirectories(rpDir);
            Path out = rpDir.resolve("AutoCTM-Export.zip");
            Files.copy(src, out, StandardCopyOption.REPLACE_EXISTING);
            return out;
        } catch (IOException e) {
            AutoCTMClient.LOGGER.error("Failed to export AutoCTM resource pack", e);
            return null;
        }
    }

    private static final int[][] FUSION_OVERLAY_POS = {
            {0, 0}, {1, 0}, {2, 0}, {3, 0}, {5, 0}, {4, 0}, {5, 1}, {0, 1},
            {4, 1}, {2, 1}, {3, 2}, {5, 2}, {3, 1}, {4, 2}, {0, 2}, {1, 2}, {2, 2}
    };

    private static boolean isRegisteredBlock(String blockId) {
        String[] parts = blockId.split(":");
        ResourceLocation id = (parts.length >= 2 && !parts[1].contains("="))
                ? new ResourceLocation(parts[0], parts[1])
                : new ResourceLocation(parts[0]);
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id);
    }

    private static boolean isModLoaded(String id) {
        return net.minecraftforge.fml.ModList.get().isLoaded(id);
    }

    private static boolean useFusionEngine() {
        return isModLoaded("fusion")
                && !isModLoaded("continuity")
                && !isModLoaded("neocontinuity")
                && !isModLoaded("optifabric");
    }

    private static String computeCacheKey(List<PackResources> packs, byte[] rulesBytes, AutoCTMConfig cfg) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update(rulesBytes);
        md.update((useFusionEngine() + ":" + cfg.animatedOverlays + ":" + cfg.connectedGlass + ":" + cfg.glassGradients + ":" + cfg.connectedLogs + ":" + cfg.enableSlabsAndStairs + ":" + cfg.autoDiscoverModded + ":" + cfg.respectExistingCtm + ":" + cfg.overlayDistance + ":" + cfg.woolStyle + ":" + cfg.sandStyle + ":" + cfg.disabledBlocks + ":" + cfg.enabledBlocks + ":" + cfg.disabledPairs + ":" + cfg.priorityOverrides + ":" + cfg.archetypeOverrides).getBytes(StandardCharsets.UTF_8));
        for (PackResources p : packs) {
            md.update(p.packId().getBytes(StandardCharsets.UTF_8));
        }
        return HexFormat.of().formatHex(md.digest()).substring(0, 16);
    }

    private record LoadedAnimTexture(NativeImage fullStrip, int frameWidth, int frameCount, byte[] mcmetaBytes) implements AutoCloseable {
        @Override
        public void close() {
            fullStrip.close();
        }
    }

    private static ResourceLocation resolveBlockTextureId(String texName, String suffix) {
        String ns = "minecraft";
        String path = texName;
        int colon = texName.indexOf(':');
        if (colon >= 0) {
            ns = texName.substring(0, colon);
            path = texName.substring(colon + 1);
        }
        if (path.startsWith("textures/")) {
            return new ResourceLocation(ns, path + suffix + ".png");
        }
        if (path.startsWith("block/")) {
            return new ResourceLocation(ns, "textures/" + path + suffix + ".png");
        }
        return new ResourceLocation(ns, "textures/block/" + path + suffix + ".png");
    }

    private static LoadedAnimTexture loadTextureStrip(List<PackResources> packs, String texName, boolean allowAlpha, boolean keepAnim) {
        ResourceLocation exact = resolveBlockTextureId(texName, "");
        ResourceLocation top = resolveBlockTextureId(texName, "_top");

        for (int i = packs.size() - 1; i >= 0; i--) {
            PackResources p = packs.get(i);
            ResourceLocation chosen = exact;
            IoSupplier<InputStream> sup = p.getResource(PackType.CLIENT_RESOURCES, exact);
            if (sup == null && !texName.endsWith("_top")) {
                chosen = top;
                sup = p.getResource(PackType.CLIENT_RESOURCES, top);
            }
            if (sup == null) continue;
            try (InputStream is = sup.get(); NativeImage raw = NativeImage.read(is)) {
                int w = raw.getWidth();
                int h = raw.getHeight();
                if (h < w) return null;
                int frames = (keepAnim && h > w && h % w == 0) ? (h / w) : 1;
                int outH = w * frames;
                NativeImage img = new NativeImage(NativeImage.Format.RGBA, w, outH, false);
                for (int y = 0; y < outH; y++)
                    for (int x = 0; x < w; x++)
                        AutoCTMMaskLibrary.setArgb(img, x, y, AutoCTMMaskLibrary.getArgb(raw, x, y));

                if (!allowAlpha) {
                    for (int y = 0; y < outH; y++) {
                        for (int x = 0; x < w; x++) {
                            if (((AutoCTMMaskLibrary.getArgb(img, x, y) >>> 24) & 0xFF) < 255) {
                                img.close();
                                return null;
                            }
                        }
                    }
                }
                byte[] mcmeta = null;
                if (frames > 1) {
                    ResourceLocation mcId = new ResourceLocation(chosen.getNamespace(), chosen.getPath() + ".mcmeta");
                    IoSupplier<InputStream> mcSup = p.getResource(PackType.CLIENT_RESOURCES, mcId);
                    if (mcSup != null) {
                        try (InputStream mis = mcSup.get()) { mcmeta = mis.readAllBytes(); }
                    }
                }
                return new LoadedAnimTexture(img, w, frames, mcmeta);
            } catch (IOException ignored) {
                return null;
            }
        }
        return null;
    }

    private static NativeImage extractFrame(NativeImage strip, int w, int frameIdx) {
        NativeImage f = new NativeImage(NativeImage.Format.RGBA, w, w, false);
        int yOff = frameIdx * w;
        for (int y = 0; y < w; y++)
            for (int x = 0; x < w; x++)
                AutoCTMMaskLibrary.setArgb(f, x, y, AutoCTMMaskLibrary.getArgb(strip, x, yOff + y));
        return f;
    }

    private static NativeImage loadSolidTexture(List<PackResources> packs, String texName, boolean allowAlpha) {
        LoadedAnimTexture lat = loadTextureStrip(packs, texName, allowAlpha, false);
        return lat != null ? lat.fullStrip() : null;
    }

    private static final byte[] PNG_SIG = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};

    private static void writePngChunk(ByteArrayOutputStream out, int type, byte[] data) throws IOException {
        byte[] lenBytes = {
                (byte) (data.length >>> 24), (byte) (data.length >>> 16),
                (byte) (data.length >>> 8), (byte) data.length
        };
        byte[] typeBytes = {
                (byte) (type >>> 24), (byte) (type >>> 16),
                (byte) (type >>> 8), (byte) type
        };
        out.write(lenBytes);
        out.write(typeBytes);
        out.write(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        long c = crc.getValue();
        out.write((int) (c >>> 24));
        out.write((int) (c >>> 16));
        out.write((int) (c >>> 8));
        out.write((int) c);
    }

    private static byte[] encodePngInMemory(NativeImage img) throws IOException {
        int w = img.getWidth();
        int h = img.getHeight();
        ByteArrayOutputStream png = new ByteArrayOutputStream(w * h * 4 + 128);
        png.write(PNG_SIG);

        ByteBuffer ihdr = ByteBuffer.allocate(13);
        ihdr.putInt(w).putInt(h).put((byte) 8).put((byte) 6).put((byte) 0).put((byte) 0).put((byte) 0);
        writePngChunk(png, 0x49484452, ihdr.array());

        byte[] raw = new byte[h * (1 + w * 4)];
        int pos = 0;
        for (int y = 0; y < h; y++) {
            raw[pos++] = 0;
            for (int x = 0; x < w; x++) {
                int argb = AutoCTMMaskLibrary.getArgb(img, x, y);
                raw[pos++] = (byte) ((argb >> 16) & 0xFF);
                raw[pos++] = (byte) ((argb >> 8) & 0xFF);
                raw[pos++] = (byte) (argb & 0xFF);
                raw[pos++] = (byte) ((argb >>> 24) & 0xFF);
            }
        }
        ByteArrayOutputStream idat = new ByteArrayOutputStream(raw.length / 2);
        Deflater def = new Deflater(Deflater.BEST_SPEED);
        try (DeflaterOutputStream dos = new DeflaterOutputStream(idat, def)) {
            dos.write(raw);
        } finally {
            def.end();
        }
        writePngChunk(png, 0x49444154, idat.toByteArray());
        writePngChunk(png, 0x49454E44, new byte[0]);
        return png.toByteArray();
    }

    private static void writeTextEntry(ZipOutputStream zos, String entryName, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(entryName));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static void writeImageEntry(ZipOutputStream zos, String entryName, NativeImage img, Path unusedTmp) throws IOException {
        byte[] bytes = encodePngInMemory(img);
        zos.putNextEntry(new ZipEntry(entryName));
        zos.write(bytes);
        zos.closeEntry();
    }

    private static void collectExistingCtm(List<PackResources> packs, Set<String> coveredBlocks, Set<String> coveredTiles) {
        for (PackResources p : packs) {
            if (PACK_ID.equals(p.packId())) continue;
            for (String ns : p.getNamespaces(PackType.CLIENT_RESOURCES)) {
                try {
                    p.listResources(PackType.CLIENT_RESOURCES, ns, "optifine/ctm", (id, sup) -> {
                        if (!id.getPath().endsWith(".properties")) return;
                        try (InputStream is = sup.get()) {
                            String text = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                            for (String line : text.split("\\r?\\n")) {
                                String trimmed = line.trim();
                                if (trimmed.startsWith("matchBlocks=")) {
                                    for (String tok : trimmed.substring("matchBlocks=".length()).trim().split("\\s+")) {
                                        if (tok.isEmpty()) continue;
                                        String base = tok.split("\\[", 2)[0];
                                        coveredBlocks.add(base.contains(":") ? base : "minecraft:" + base);
                                    }
                                } else if (trimmed.startsWith("matchTiles=")) {
                                    for (String tok : trimmed.substring("matchTiles=".length()).trim().split("\\s+")) {
                                        if (tok.isEmpty()) continue;
                                        String t = tok.contains("/") ? tok.substring(tok.lastIndexOf('/') + 1) : tok;
                                        if (t.endsWith(".png")) t = t.substring(0, t.length() - 4);
                                        coveredTiles.add(t);
                                    }
                                }
                            }
                        } catch (Exception ignored) {
                        }
                    });
                    p.listResources(PackType.CLIENT_RESOURCES, ns, "fusion/model_modifiers/blocks", (id, sup) -> {
                        if (!id.getPath().endsWith(".json")) return;
                        try (InputStream is = sup.get()) {
                            String text = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                            var obj = com.google.gson.JsonParser.parseString(text).getAsJsonObject();
                            if (obj.has("targets") && obj.get("targets").isJsonArray()) {
                                for (var el : obj.getAsJsonArray("targets")) {
                                    String tok = el.isJsonPrimitive() ? el.getAsString()
                                            : (el.isJsonObject() && el.getAsJsonObject().has("block") ? el.getAsJsonObject().get("block").getAsString() : "");
                                    if (!tok.isEmpty()) coveredBlocks.add(tok.contains(":") ? tok : "minecraft:" + tok);
                                }
                            }
                        } catch (Exception ignored) {
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static void buildPackZip(List<PackResources> packs, AutoCTMRules rules, AutoCTMConfig cfg, Path targetZip) throws IOException {
        Path tmpZip = targetZip.resolveSibling(targetZip.getFileName() + ".tmp");
        Path tmpPng = targetZip.resolveSibling("tile_tmp.png");
        Map<String, List<AutoCTMRules.BlockRule>> targetsMap = rules.computeTargets();
        Set<String> coveredBlocks = new HashSet<>();
        Set<String> coveredTiles = new HashSet<>();
        if (cfg.respectExistingCtm) {
            collectExistingCtm(packs, coveredBlocks, coveredTiles);
        }
        int sources = 0;
        int maxRes = 16;
        int highResCount = 0;

        boolean useFusion = useFusionEngine();
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tmpZip))) {
            zos.setLevel(Deflater.BEST_SPEED);
            String mcmeta = "{\"pack\":{\"pack_format\":15,\"description\":\"AutoCTM Runtime Procedural Overlays\"}}";
            zos.putNextEntry(new ZipEntry("pack.mcmeta"));
            zos.write(mcmeta.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            int totalWork = Math.max(1, rules.blocks.size() + (cfg.connectedGlass ? rules.glassBlocks.size() : 0) + (cfg.connectedLogs ? rules.logBlocks.size() : 0));
            int doneWork = 0;
            for (AutoCTMRules.BlockRule src : rules.blocks) {
                doneWork++;
                progress = Math.min(0.95f, doneWork / (float) totalWork);
                statusText = "AutoCTM: Building overlays (" + doneWork + "/" + totalWork + ") - " + src.block().replace("minecraft:", "");
                if (coveredBlocks.contains(src.block()) || coveredTiles.contains(src.texture())) continue;
                List<AutoCTMRules.BlockRule> targets = targetsMap.get(src.block());
                if (targets == null || targets.isEmpty()) continue;

                try (LoadedAnimTexture srcTex = loadTextureStrip(packs, src.texture(), src.allowAlpha(), cfg.animatedOverlays)) {
                    if (srcTex == null) continue;
                    List<String> validTargets = new ArrayList<>();
                    for (AutoCTMRules.BlockRule dst : targets) {
                        if (!isRegisteredBlock(dst.block())) continue;
                        try (NativeImage dt = loadSolidTexture(packs, dst.texture(), dst.allowAlpha())) {
                            if (dt != null) validTargets.add(dst.block());
                        }
                    }
                    if (validTargets.isEmpty()) continue;

                    String folder = src.block().replace(':', '_').replace('=', '_');
                    String base = "assets/minecraft/optifine/ctm/universal/" + folder;
                    int w = srcTex.frameWidth();
                    if (w > maxRes) maxRes = w;
                    if (w > 64) highResCount++;
                    int frames = srcTex.frameCount();
                    if (useFusion) {
                        List<String> fullCubeTargets = validTargets.stream()
                                .filter(t -> !t.endsWith("_slab") && !t.endsWith("_stairs"))
                                .toList();
                        if (!fullCubeTargets.isEmpty()) {
                            String texId = "ov_" + folder;
                            try (NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, w * 6, w * 3 * frames, false)) {
                                for (int f = 0; f < frames; f++) {
                                    try (NativeImage frameIn = extractFrame(srcTex.fullStrip(), w, f)) {
                                        for (int i = 0; i < 17; i++) {
                                            int gx = FUSION_OVERLAY_POS[i][0] * w;
                                            int gy = (f * 3 + FUSION_OVERLAY_POS[i][1]) * w;
                                            try (NativeImage tile = AutoCTMMaskLibrary.generateTile(frameIn, src.block(), src.archetype(), i, cfg.overlayDistance)) {
                                                for (int y = 0; y < w; y++)
                                                    for (int x = 0; x < w; x++)
                                                        AutoCTMMaskLibrary.setArgb(sheet, gx + x, gy + y, AutoCTMMaskLibrary.getArgb(tile, x, y));
                                            }
                                        }
                                    }
                                }
                                writeImageEntry(zos, "assets/autoctm/textures/block/" + texId + ".png", sheet, tmpPng);
                            }
                            String tintJson = (src.tintBlock() != null && src.tintBlock().contains("grass"))
                                    ? "\"tinting\":\"biome_grass\"," : "";
                            String mcmetaJson = "{\"fusion\":{\"type\":\"connecting\",\"layout\":\"overlay\",\"render_type\":\"cutout\","
                                    + tintJson
                                    + "\"connections\":{\"type\":\"and\",\"predicates\":[{\"type\":\"match_block\",\"block\":\""
                                    + src.block() + "\"},{\"type\":\"is_face_visible\"}]}}}";
                            writeTextEntry(zos, "assets/autoctm/textures/block/" + texId + ".png.mcmeta", mcmetaJson);
                            String tintFace = !tintJson.isEmpty() ? ",\"tintindex\":0" : "";
                            boolean topOnly = "top".equals(src.faces());
                            StringBuilder facesJson = new StringBuilder();
                            facesJson.append("\"up\":{\"texture\":\"#ov\",\"cullface\":\"up\"").append(tintFace).append("}");
                            if (!topOnly) {
                                for (String dir : new String[]{"down", "north", "south", "west", "east"}) {
                                    facesJson.append(",\"").append(dir).append("\":{\"texture\":\"#ov\",\"cullface\":\"").append(dir).append("\"").append(tintFace).append("}");
                                }
                            }
                            String modelJson = "{\"textures\":{\"ov\":\"autoctm:block/" + texId + "\"},\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16],\"faces\":{" + facesJson + "}}]}";
                            writeTextEntry(zos, "assets/autoctm/models/block/" + texId + ".json", modelJson);
                            StringBuilder tArr = new StringBuilder("[");
                            for (int ti = 0; ti < fullCubeTargets.size(); ti++) {
                                if (ti > 0) tArr.append(',');
                                tArr.append('"').append(fullCubeTargets.get(ti)).append('"');
                            }
                            tArr.append(']');
                            String modJson = "{\"targets\":" + tArr + ",\"append_models\":[\"autoctm:block/" + texId + "\"],\"ignore_missing_targets\":true}";
                            writeTextEntry(zos, "assets/autoctm/fusion/model_modifiers/blocks/" + texId + ".json", modJson);
                            sources++;
                        }
                        continue;
                    }
                    StringBuilder props = new StringBuilder();
                    props.append("matchBlocks=").append(String.join(" ", validTargets)).append('\n');
                    props.append("method=overlay\ntiles=0-16\n");
                    String connectBlocks = src.block();
                    if (cfg.enableSlabsAndStairs && "planks".equals(src.family()) && src.block().endsWith("_planks")) {
                        String stem = src.block().substring(0, src.block().length() - "_planks".length());
                        if (isRegisteredBlock(stem + "_slab")) connectBlocks += " " + stem + "_slab";
                        if (isRegisteredBlock(stem + "_stairs")) connectBlocks += " " + stem + "_stairs";
                    }
                    props.append("connectBlocks=").append(connectBlocks).append('\n');
                    props.append("connect=block\nlayer=cutout\n");
                    if (src.faces() != null && !src.faces().equals("all")) {
                        props.append("faces=").append(src.faces()).append('\n');
                    }
                    if (src.tintIndex() != null) props.append("tintIndex=").append(src.tintIndex()).append('\n');
                    if (src.tintBlock() != null) props.append("tintBlock=").append(src.tintBlock()).append('\n');

                    zos.putNextEntry(new ZipEntry(base + "/overlay.properties"));
                    zos.write(props.toString().getBytes(StandardCharsets.UTF_8));
                    zos.closeEntry();

                    for (int i = 0; i < 17; i++) {
                        try (NativeImage outStrip = new NativeImage(NativeImage.Format.RGBA, w, w * frames, false)) {
                            for (int f = 0; f < frames; f++) {
                                try (NativeImage frameIn = extractFrame(srcTex.fullStrip(), w, f);
                                     NativeImage tile = AutoCTMMaskLibrary.generateTile(frameIn, src.block(), src.archetype(), i, cfg.overlayDistance)) {
                                    int yOff = f * w;
                                    for (int y = 0; y < w; y++)
                                        for (int x = 0; x < w; x++)
                                            AutoCTMMaskLibrary.setArgb(outStrip, x, yOff + y, AutoCTMMaskLibrary.getArgb(tile, x, y));
                                }
                            }
                            writeImageEntry(zos, base + "/" + i + ".png", outStrip, tmpPng);
                        }
                        if (srcTex.mcmetaBytes() != null) {
                            zos.putNextEntry(new ZipEntry(base + "/" + i + ".png.mcmeta"));
                            zos.write(srcTex.mcmetaBytes());
                            zos.closeEntry();
                        }
                    }
                    sources++;

                    if (src.sideLipTexture() != null) {
                        try (NativeImage lipImg = loadSolidTexture(packs, src.sideLipTexture(), src.sideLipAllowAlpha())) {
                            if (lipImg != null) {
                                String lipBase = base + "_sides";
                                StringBuilder lipProps = new StringBuilder();
                                lipProps.append("matchBlocks=").append(String.join(" ", validTargets)).append('\n');
                                lipProps.append("method=overlay\ntiles=0-16\n");
                                lipProps.append("connectBlocks=").append(src.block()).append('\n');
                                lipProps.append("connect=block\nlayer=cutout\nfaces=north south east west\n");
                                if (src.tintIndex() != null) lipProps.append("tintIndex=").append(src.tintIndex()).append('\n');
                                if (src.tintBlock() != null) lipProps.append("tintBlock=").append(src.tintBlock()).append('\n');

                                zos.putNextEntry(new ZipEntry(lipBase + "/overlay.properties"));
                                zos.write(lipProps.toString().getBytes(StandardCharsets.UTF_8));
                                zos.closeEntry();

                                for (int i = 0; i < 17; i++) {
                                    try (NativeImage tile = AutoCTMMaskLibrary.generateSideLipTile(lipImg, src.block(), i)) {
                                        writeImageEntry(zos, lipBase + "/" + i + ".png", tile, tmpPng);
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (cfg.connectedGlass && !rules.glassBlocks.isEmpty()) {
                List<String> stainedBlocks = rules.glassBlocks.stream()
                        .map(AutoCTMRules.GlassRule::block)
                        .filter(b -> b.endsWith("_stained_glass"))
                        .toList();

                for (AutoCTMRules.GlassRule gr : rules.glassBlocks) {
                    if (coveredBlocks.contains(gr.block()) || coveredTiles.contains(gr.texture())) continue;
                    try (NativeImage gImg = loadSolidTexture(packs, gr.texture(), true)) {
                        if (gImg == null) continue;
                        String folder = gr.block().replace(':', '_');
                        String gBase = "assets/minecraft/optifine/ctm/universal_glass/" + folder;
                        String layer = (gr.block().equals("minecraft:glass") || gr.block().equals("minecraft:glass_pane")) ? "cutout" : "translucent";
                        if (useFusion) {
                            int gw = gImg.getWidth();
                            int[] order = {0, 1, 3, 2, 4};
                            try (NativeImage strip = new NativeImage(NativeImage.Format.RGBA, gw * 5, gw, false)) {
                                for (int idx5 = 0; idx5 < 5; idx5++) {
                                    try (NativeImage tile = AutoCTMMaskLibrary.generateCompactGlassTile(gImg, order[idx5])) {
                                        for (int y = 0; y < gw; y++)
                                            for (int x = 0; x < gw; x++)
                                                AutoCTMMaskLibrary.setArgb(strip, idx5 * gw + x, y, AutoCTMMaskLibrary.getArgb(tile, x, y));
                                    }
                                }
                                writeImageEntry(zos, "assets/minecraft/textures/block/" + gr.texture() + ".png", strip, tmpPng);
                            }
                            writeTextEntry(zos, "assets/minecraft/textures/block/" + gr.texture() + ".png.mcmeta",
                                    "{\"fusion\":{\"type\":\"connecting\",\"layout\":\"pieced\",\"render_type\":\"" + layer + "\",\"connections\":[{\"type\":\"is_same_block\"}]}}");
                            if (gr.block().endsWith("_pane")) {
                                writeTextEntry(zos, "assets/autoctm/fusion/model_modifiers/blocks/" + folder + ".json",
                                        "{\"targets\":[\"" + gr.block() + "\"],\"pane_culling_fix\":true}");
                            }
                            continue;
                        }
                        String gProps = "matchBlocks=" + gr.block() + "\nmethod=ctm_compact\ntiles=0-4\nconnect=block\nlayer=" + layer + "\n";
                        zos.putNextEntry(new ZipEntry(gBase + "/glass.properties"));
                        zos.write(gProps.getBytes(StandardCharsets.UTF_8));
                        zos.closeEntry();
                        for (int i = 0; i < 5; i++) {
                            try (NativeImage tile = AutoCTMMaskLibrary.generateCompactGlassTile(gImg, i)) {
                                writeImageEntry(zos, gBase + "/" + i + ".png", tile, tmpPng);
                            }
                        }

                        if (cfg.glassGradients && gr.block().endsWith("_stained_glass") && stainedBlocks.size() > 1) {
                            List<String> otherStained = stainedBlocks.stream().filter(b -> !b.equals(gr.block())).toList();
                            String gradBase = "assets/minecraft/optifine/ctm/universal_glass/" + folder + "_grad";
                            String gradProps = "matchBlocks=" + String.join(" ", otherStained)
                                    + "\nmethod=overlay\ntiles=0-16\nconnectBlocks=" + gr.block()
                                    + "\nconnect=block\nlayer=translucent\n";
                            zos.putNextEntry(new ZipEntry(gradBase + "/overlay.properties"));
                            zos.write(gradProps.getBytes(StandardCharsets.UTF_8));
                            zos.closeEntry();
                            for (int i = 0; i < 17; i++) {
                                try (NativeImage tile = AutoCTMMaskLibrary.generateGlassGradientTile(gImg, i)) {
                                    writeImageEntry(zos, gradBase + "/" + i + ".png", tile, tmpPng);
                                }
                            }
                        }
                    }
                }
            }
            if (cfg.connectedLogs && !rules.logBlocks.isEmpty()) {
                for (AutoCTMRules.LogRule lr : rules.logBlocks) {
                    if (coveredBlocks.contains(lr.block()) || coveredTiles.contains(lr.topTexture())) continue;
                    try (NativeImage topImg = loadSolidTexture(packs, lr.topTexture(), false)) {
                        if (topImg == null) continue;
                        String folder = lr.block().replace(':', '_');
                        if (useFusion) {
                            int lw = topImg.getWidth();
                            int[] order = {0, 1, 3, 2, 4};
                            try (NativeImage strip = new NativeImage(NativeImage.Format.RGBA, lw * 5, lw, false)) {
                                for (int idx5 = 0; idx5 < 5; idx5++) {
                                    try (NativeImage tile = AutoCTMMaskLibrary.generateCompactLogEndTile(topImg, order[idx5])) {
                                        for (int y = 0; y < lw; y++)
                                            for (int x = 0; x < lw; x++)
                                                AutoCTMMaskLibrary.setArgb(strip, idx5 * lw + x, y, AutoCTMMaskLibrary.getArgb(tile, x, y));
                                    }
                                }
                                writeImageEntry(zos, "assets/minecraft/textures/block/" + lr.topTexture() + ".png", strip, tmpPng);
                            }
                            writeTextEntry(zos, "assets/minecraft/textures/block/" + lr.topTexture() + ".png.mcmeta",
                                    "{\"fusion\":{\"type\":\"connecting\",\"layout\":\"pieced\",\"connections\":[{\"type\":\"is_same_block\"}]}}");
                            continue;
                        }
                        String lBase = "assets/minecraft/optifine/ctm/universal_logs/" + folder;
                        String lProps = "matchTiles=minecraft:block/" + lr.topTexture()
                                + "\nmethod=ctm_compact\ntiles=0-4\nconnect=block\n";
                        zos.putNextEntry(new ZipEntry(lBase + "/log_end.properties"));
                        zos.write(lProps.getBytes(StandardCharsets.UTF_8));
                        zos.closeEntry();
                        for (int i = 0; i < 5; i++) {
                            try (NativeImage tile = AutoCTMMaskLibrary.generateCompactLogEndTile(topImg, i)) {
                                writeImageEntry(zos, lBase + "/" + i + ".png", tile, tmpPng);
                            }
                        }
                    }
                }
            }
        } finally {
            Files.deleteIfExists(tmpPng);
        }

        Files.move(tmpZip, targetZip, StandardCopyOption.REPLACE_EXISTING);
        lastMaxResolution = maxRes;
        lastHighResCount = highResCount;
        if (maxRes > 64) {
            AutoCTMClient.LOGGER.warn("AutoCTM detected {} block textures above 64x (max {}x). Packs up to 64x are recommended.", highResCount, maxRes);
        }
        AutoCTMClient.LOGGER.info("AutoCTM generated {} overlay sources -> {}", sources, targetZip.getFileName());
    }
}
