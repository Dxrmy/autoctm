package com.autoctm;

import com.mojang.blaze3d.platform.NativeImage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

// 17-tile continuity overlay mask generator (java port of mask_library.py)
public final class AutoCTMMaskLibrary {
    private static final String[][] TILE_EDGES = {
            {}, {"B"}, {}, {"B", "R"}, {"L", "B"}, {"L", "B", "R"}, {"L", "B", "T"}, {"R"},
            {"T", "R", "B", "L"}, {"L"}, {"R", "T"}, {"T", "L"}, {"B", "R", "T"}, {"L", "R", "T"},
            {}, {"T"}, {}
    };
    private static final String[][] TILE_CORNERS = {
            {"BR"}, {}, {"BL"}, {}, {}, {}, {}, {},
            {}, {}, {}, {}, {}, {}, {"TR"}, {}, {"TL"}
    };

    public static int getArgb(NativeImage img, int x, int y) {
        int abgr = img.getPixelRGBA(x, y);
        return (abgr & 0xFF00FF00) | ((abgr & 0xFF) << 16) | ((abgr >> 16) & 0xFF);
    }

    public static void setArgb(NativeImage img, int x, int y, int argb) {
        int abgr = (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >> 16) & 0xFF);
        img.setPixelRGBA(x, y, abgr);
    }

    private static final Map<Integer, float[][]> DIST_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, short[]> BITMASK_16_CACHE = new ConcurrentHashMap<>();

    private AutoCTMMaskLibrary() {}

    private static float[] getCachedBaseDist(int w, int tileIdx) {
        float[][] table = DIST_CACHE.computeIfAbsent(w, res -> {
            float[][] t = new float[17][res * res];
            double scale = res / 16.0;
            for (int ti = 0; ti < 17; ti++) {
                String[] edges = TILE_EDGES[ti];
                String[] corners = TILE_CORNERS[ti];
                for (int y = 0; y < res; y++) {
                    float v = (float) ((y + 0.5) / scale);
                    for (int x = 0; x < res; x++) {
                        float u = (float) ((x + 0.5) / scale);
                        float d = 32.0f;
                        for (String e : edges) {
                            switch (e) {
                                case "T" -> d = Math.min(d, v);
                                case "B" -> d = Math.min(d, 16.0f - v);
                                case "L" -> d = Math.min(d, u);
                                case "R" -> d = Math.min(d, 16.0f - u);
                            }
                        }
                        for (String c : corners) {
                            switch (c) {
                                case "TL" -> d = Math.min(d, (float) Math.hypot(u, v));
                                case "TR" -> d = Math.min(d, (float) Math.hypot(16.0f - u, v));
                                case "BL" -> d = Math.min(d, (float) Math.hypot(u, 16.0f - v));
                                case "BR" -> d = Math.min(d, (float) Math.hypot(16.0f - u, 16.0f - v));
                            }
                        }
                        t[ti][y * res + x] = d;
                    }
                }
            }
            return t;
        });
        return table[tileIdx];
    }

    private static boolean isBitmaskEligible(String archetype) {
        return "overhang".equals(archetype) || "organic_overhang".equals(archetype)
                || "scatter".equals(archetype) || "stone_chip".equals(archetype)
                || "rug_fringe".equals(archetype);
    }

    private static long seedFor(String name, int salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest((name + ":" + salt).getBytes(StandardCharsets.UTF_8));
            long v = 0;
            for (int i = 0; i < 8; i++) v = (v << 8) | (h[i] & 0xFFL);
            return v;
        } catch (Exception e) {
            return name.hashCode() * 31L + salt;
        }
    }

    private static float[] smoothNoise(int w, int gridSize, long seed) {
        Random rng = new Random(seed);
        float[][] g = new float[gridSize][gridSize];
        for (int y = 0; y < gridSize; y++)
            for (int x = 0; x < gridSize; x++)
                g[y][x] = rng.nextFloat();

        float[] out = new float[w * w];
        for (int y = 0; y < w; y++) {
            float ys = (w == 1) ? 0 : (float) y * (gridSize - 1) / (w - 1);
            int y0 = (int) Math.floor(ys);
            int y1 = Math.min(y0 + 1, gridSize - 1);
            float fy = ys - y0;
            for (int x = 0; x < w; x++) {
                float xs = (w == 1) ? 0 : (float) x * (gridSize - 1) / (w - 1);
                int x0 = (int) Math.floor(xs);
                int x1 = Math.min(x0 + 1, gridSize - 1);
                float fx = xs - x0;
                float top = g[y0][x0] * (1 - fx) + g[y0][x1] * fx;
                float bot = g[y1][x0] * (1 - fx) + g[y1][x1] * fx;
                out[y * w + x] = top * (1 - fy) + bot * fy;
            }
        }
        return out;
    }

    private static float[] clusteredNoise(int w, int cellPx, long seed) {
        Random rng = new Random(seed);
        int gw = Math.max(1, (w + cellPx - 1) / cellPx);
        float[][] grid = new float[gw][gw];
        for (int y = 0; y < gw; y++)
            for (int x = 0; x < gw; x++)
                grid[y][x] = rng.nextFloat();
        float[] out = new float[w * w];
        for (int y = 0; y < w; y++)
            for (int x = 0; x < w; x++)
                out[y * w + x] = grid[y / cellPx][x / cellPx];
        return out;
    }

    private static int[] detectHorizontalBands(NativeImage img, double fallbackUnits) {
        int h = img.getHeight();
        int w = img.getWidth();
        double scale = h / 16.0;
        double[] lum = new double[h];
        for (int y = 0; y < h; y++) {
            double sum = 0;
            for (int x = 0; x < w; x++) {
                int argb = AutoCTMMaskLibrary.getArgb(img, x, y);
                int r = (argb >> 16) & 0xFF;
                int g = (argb >> 8) & 0xFF;
                int b = argb & 0xFF;
                sum += 0.299 * r + 0.587 * g + 0.114 * b;
            }
            lum[y] = sum / w;
        }
        double[] sorted = lum.clone();
        Arrays.sort(sorted);
        double med = sorted[h / 2];

        int minGap = Math.max(2, (int) Math.round(2.5 * scale));
        List<Integer> seams = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            double prev = lum[(y - 1 + h) % h];
            double next = lum[(y + 1) % h];
            if (lum[y] <= prev && lum[y] <= next && lum[y] < med * 0.94) {
                if (seams.isEmpty() || (y - seams.get(seams.size() - 1)) >= minGap) {
                    seams.add(y);
                }
            }
        }
        if (seams.size() >= 2 && (h - seams.get(seams.size() - 1) + seams.get(0)) < minGap) {
            seams.remove(seams.size() - 1);
        }
        int[] bands = new int[h];
        if (seams.size() < 2) {
            int bandPx = Math.max(1, (int) Math.round(fallbackUnits * scale));
            for (int y = 0; y < h; y++) bands[y] = y / bandPx;
            return bands;
        }
        for (int i = 0; i < seams.size(); i++) {
            int y0 = seams.get(i);
            int y1 = seams.get((i + 1) % seams.size());
            if (y1 > y0) {
                for (int y = y0; y < y1; y++) bands[y] = i;
            } else {
                for (int y = y0; y < h; y++) bands[y] = i;
                for (int y = 0; y < y1; y++) bands[y] = i;
            }
        }
        return bands;
    }

    private static boolean[] erode(boolean[] mask, int w, int rad) {
        boolean[] out = new boolean[w * w];
        for (int y = 0; y < w; y++) {
            for (int x = 0; x < w; x++) {
                boolean all = true;
                outer:
                for (int dy = -rad; dy <= rad; dy++) {
                    for (int dx = -rad; dx <= rad; dx++) {
                        int ny = y + dy, nx = x + dx;
                        if (ny >= 0 && ny < w && nx >= 0 && nx < w && !mask[ny * w + nx]) {
                            all = false;
                            break outer;
                        }
                    }
                }
                out[y * w + x] = all;
            }
        }
        return out;
    }

    private static int darkenRgb(int argb, double factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = (int) Math.round(((argb >> 16) & 0xFF) * factor);
        int g = (int) Math.round(((argb >> 8) & 0xFF) * factor);
        int b = (int) Math.round((argb & 0xFF) * factor);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static NativeImage generateTile(NativeImage src, String blockName, String archetype, int tileIdx) {
        return generateTile(src, blockName, archetype, tileIdx, AutoCTMConfig.get().overlayDistance);
    }

    public static NativeImage generateTile(NativeImage src, String blockName, String archetype, int tileIdx, double distanceScale) {
        int w = src.getWidth();
        double scale = w / 16.0;
        boolean darkenRim = "overhang".equals(archetype) || "organic_overhang".equals(archetype);
        boolean useBitmask16 = w == 16 && Math.abs(distanceScale - 1.0) < 1e-4 && isBitmaskEligible(archetype);
        String bitKey = useBitmask16 ? (blockName + "|" + archetype + "|" + tileIdx) : null;
        if (useBitmask16) {
            short[] cachedRows = BITMASK_16_CACHE.get(bitKey);
            if (cachedRows != null) {
                boolean[] mask = new boolean[256];
                for (int y = 0; y < 16; y++) {
                    int row = cachedRows[y] & 0xFFFF;
                    for (int x = 0; x < 16; x++) {
                        mask[y * 16 + x] = (row & (1 << x)) != 0;
                    }
                }
                boolean[] eroded = darkenRim ? erode(mask, 16, 1) : null;
                NativeImage out = new NativeImage(NativeImage.Format.RGBA, 16, 16, false);
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        int i = y * 16 + x;
                        int argb = AutoCTMMaskLibrary.getArgb(src, x, y);
                        if (!mask[i]) {
                            AutoCTMMaskLibrary.setArgb(out, x, y, argb & 0x00FFFFFF);
                        } else {
                            int solid = argb | 0xFF000000;
                            if (eroded != null && !eroded[i]) {
                                solid = darkenRgb(solid, 0.80);
                            }
                            AutoCTMMaskLibrary.setArgb(out, x, y, solid);
                        }
                    }
                }
                return out;
            }
        }

        float invDist = (float) (1.0 / Math.max(0.25, distanceScale));
        long seed = seedFor(blockName, tileIdx * 31 + 7);
        String[] edges = TILE_EDGES[tileIdx];
        String[] corners = TILE_CORNERS[tileIdx];
        boolean isCornerOnly = corners.length > 0 && edges.length == 0;

        float[] baseDist = getCachedBaseDist(w, tileIdx);
        float[] dist;
        if (Math.abs(invDist - 1.0f) < 1e-4f) {
            dist = baseDist;
        } else {
            dist = new float[w * w];
            for (int i = 0; i < dist.length; i++) {
                dist[i] = baseDist[i] * invDist;
            }
        }

        boolean[] mask = new boolean[w * w];
        int cell2 = Math.max(1, (int) Math.round(2.0 * scale));
        int cell3 = Math.max(1, (int) Math.round(3.0 * scale));

        if ("veins".equals(archetype)) {
            if (blockName.contains("sculk")) {
                float[] nWave = smoothNoise(w, 6, seed);
                boolean[] anchor = new boolean[w * w];
                boolean[] allowed = new boolean[w * w];
                for (int i = 0; i < w * w; i++) {
                    int x = i % w, y = i / w;
                    int argb = AutoCTMMaskLibrary.getArgb(src, x, y);
                    boolean srcAlpha = ((argb >>> 24) & 0xFF) > 127;
                    float reach = 2.4f + 1.4f * nWave[i];
                    boolean spatial = dist[i] < reach || (isCornerOnly && dist[i] < 2.6f);
                    anchor[i] = dist[i] < 0.85f;
                    allowed[i] = anchor[i] || (spatial && srcAlpha);
                }
                // 4-connected flood-fill from anchor
                boolean[] conn = anchor.clone();
                boolean changed = true;
                while (changed) {
                    changed = false;
                    for (int y = 0; y < w; y++) {
                        for (int x = 0; x < w; x++) {
                            int p = y * w + x;
                            if (conn[p] || !allowed[p]) continue;
                            if ((x > 0 && conn[p - 1]) || (x < w - 1 && conn[p + 1])
                                    || (y > 0 && conn[p - w]) || (y < w - 1 && conn[p + w])) {
                                conn[p] = true;
                                changed = true;
                            }
                        }
                    }
                }
                mask = conn;
            } else {
                float[] nLow = smoothNoise(w, 6, seed);
                float[] scores = new float[w * w];
                for (int i = 0; i < w * w; i++) {
                    int argb = AutoCTMMaskLibrary.getArgb(src, i % w, i / w);
                    float r = ((argb >> 16) & 0xFF) / 255f;
                    float g = ((argb >> 8) & 0xFF) / 255f;
                    float b = (argb & 0xFF) / 255f;
                    float cmax = Math.max(r, Math.max(g, b));
                    float cmin = Math.min(r, Math.min(g, b));
                    float sat = cmax > 1e-5f ? (cmax - cmin) / cmax : 0f;
                    scores[i] = 0.60f * cmax + 0.40f * sat;
                }
                float[] sorted = scores.clone();
                Arrays.sort(sorted);
                float p66 = sorted[(int) (sorted.length * 0.66)];
                for (int i = 0; i < w * w; i++) {
                    float ridge = 1.0f - Math.abs(2.0f * nLow[i] - 1.0f);
                    boolean baseCrust = dist[i] < (1.1f + 0.9f * nLow[i]);
                    boolean tendril = dist[i] < 5.4f && scores[i] >= p66 && ridge > (0.32f + 0.06f * dist[i]);
                    mask[i] = baseCrust || tendril || (isCornerOnly && dist[i] < 2.2f && (scores[i] >= p66 || dist[i] < 1.3f));
                }
            }
        } else if ("overhang".equals(archetype) || "organic_overhang".equals(archetype)) {
            darkenRim = true;
            float[] nWave = smoothNoise(w, 6, seed);
            float[] nStep = clusteredNoise(w, cell2, seed + 19);
            float[] nTuft = clusteredNoise(w, cell2, seed + 29);
            double phase = (Math.abs(seed) % 100) * 0.0628;
            for (int y = 0; y < w; y++) {
                double v = (y + 0.5) / scale;
                double envV = Math.sin(Math.PI * Math.min(16.0, Math.max(0.0, v)) / 16.0);
                for (int x = 0; x < w; x++) {
                    double u = (x + 0.5) / scale;
                    double envU = Math.sin(Math.PI * Math.min(16.0, Math.max(0.0, u)) / 16.0);
                    double env = (edges.length == 1 && (edges[0].equals("L") || edges[0].equals("R"))) ? envV
                            : (edges.length == 1 && (edges[0].equals("T") || edges[0].equals("B"))) ? envU
                            : Math.max(envU, envV);
                    int i = y * w + x;
                    if (isCornerOnly) {
                        mask[i] = dist[i] < 1.3f;
                    } else if (blockName.contains("snow")) {
                        double drift = 1.5 + 3.0 * env * (0.5 + 0.5 * Math.sin((u + v) * (2.0 * Math.PI / 16.0) + phase));
                        mask[i] = dist[i] < 1.0f || dist[i] < drift;
                    } else {
                        double lobe = Math.pow(0.60 * nWave[i] + 0.40 * nStep[i], 1.7);
                        double depth = 0.8 + 4.0 * env * lobe;
                        boolean tuft = env > 0.20 && dist[i] < depth + 1.3 && nTuft[i] > 0.60f;
                        mask[i] = dist[i] < 0.8f || dist[i] < depth || tuft;
                    }
                }
            }
        } else if ("scatter".equals(archetype)) {
            float[] nLobe = smoothNoise(w, 5, seed);
            float[] clump2 = clusteredNoise(w, cell2, seed + 3);
            float[] clump3 = clusteredNoise(w, cell3, seed + 41);
            for (int y = 0; y < w; y++) {
                double v = (y + 0.5) / scale;
                double envV = Math.sin(Math.PI * Math.min(16.0, Math.max(0.0, v)) / 16.0);
                for (int x = 0; x < w; x++) {
                    double u = (x + 0.5) / scale;
                    double envU = Math.sin(Math.PI * Math.min(16.0, Math.max(0.0, u)) / 16.0);
                    double env = (edges.length == 1 && (edges[0].equals("L") || edges[0].equals("R"))) ? envV
                            : (edges.length == 1 && (edges[0].equals("T") || edges[0].equals("B"))) ? envU
                            : Math.max(envU, envV);
                    int i = y * w + x;
                    if (isCornerOnly) {
                        mask[i] = dist[i] < 1.5f;
                    } else {
                        double maxR = 1.5 + env * (1.8 + 1.8 * nLobe[i]);
                        double t = Math.max(0.0, Math.min(1.0, (dist[i] - 1.5) / Math.max(0.5, maxR - 1.5)));
                        double density = Math.pow(1.0 - t, 1.05);
                        double clump = 0.55 * clump2[i] + 0.45 * clump3[i];
                        mask[i] = dist[i] < 1.5f || (dist[i] < maxR && clump < density * 0.94);
                    }
                }
            }
        } else if ("rug_fringe".equals(archetype)) {
            long s16 = seed & 0xFFFFL;
            for (int y = 0; y < w; y++) {
                double v = (y + 0.5) / scale;
                long iv = (long) Math.floor(v);
                for (int x = 0; x < w; x++) {
                    double u = (x + 0.5) / scale;
                    long iu = (long) Math.floor(u);
                    boolean hit = false;
                    for (String e : edges) {
                        if (e.equals("L") && u < 1.0 + ((iv & 1) == 0 ? 1.4 + (Math.floorMod(iv * 7 + s16, 3) * 0.6) : 0.0)) hit = true;
                        if (e.equals("R") && (16.0 - u) < 1.0 + ((iv & 1) == 0 ? 1.4 + (Math.floorMod(iv * 11 + s16, 3) * 0.6) : 0.0)) hit = true;
                        if (e.equals("T") && v < 1.0 + ((iu & 1) == 0 ? 1.4 + (Math.floorMod(iu * 13 + s16, 3) * 0.6) : 0.0)) hit = true;
                        if (e.equals("B") && (16.0 - v) < 1.0 + ((iu & 1) == 0 ? 1.4 + (Math.floorMod(iu * 17 + s16, 3) * 0.6) : 0.0)) hit = true;
                    }
                    if (isCornerOnly && dist[y * w + x] < 1.5f) hit = true;
                    mask[y * w + x] = hit;
                }
            }
        } else if ("wool_weave".equals(archetype)) {
            long s16 = seed & 0xFFFFL;
            for (int y = 0; y < w; y++) {
                double v = (y + 0.5) / scale;
                long iv = (long) Math.floor(v);
                for (int x = 0; x < w; x++) {
                    double u = (x + 0.5) / scale;
                    long iu = (long) Math.floor(u);
                    int i = y * w + x;
                    if (isCornerOnly) {
                        mask[i] = dist[i] < 1.5f;
                    } else {
                        boolean stitch = ((Math.floorDiv(iu, 2) + iv) & 1) == 0 && Math.floorMod(iu * 3 + iv * 5 + s16, 5) != 0;
                        mask[i] = dist[i] < 1.1f || (dist[i] < 2.6f && stitch);
                    }
                }
            }
        } else if ("powder_scatter".equals(archetype)) {
            long s16 = seed & 0xFFFFL;
            double phase = (s16 % 360) * 0.01745;
            double tau = 2.0 * Math.PI / 16.0;
            for (int y = 0; y < w; y++) {
                double v = (y + 0.5) / scale;
                long iv = (long) Math.floor(v);
                double envV = Math.sin(Math.PI * Math.min(16.0, Math.max(0.0, v)) / 16.0);
                for (int x = 0; x < w; x++) {
                    double u = (x + 0.5) / scale;
                    long iu = (long) Math.floor(u);
                    double envU = Math.sin(Math.PI * Math.min(16.0, Math.max(0.0, u)) / 16.0);
                    double env = (edges.length == 1 && (edges[0].equals("L") || edges[0].equals("R"))) ? envV
                            : (edges.length == 1 && (edges[0].equals("T") || edges[0].equals("B"))) ? envU
                            : Math.max(envU, envV);
                    double rnd = ((iu * 73856093L ^ iv * 19349663L ^ s16 * 83492791L) & 0xFFFL) / 4095.0;
                    int i = y * w + x;
                    if (isCornerOnly) {
                        double cp = Math.max(0.0, Math.min(1.0, 1.0 - (dist[i] - 1.2) / 1.4));
                        mask[i] = dist[i] < 1.2f || (dist[i] < 2.6f && rnd < cp * 0.65);
                    } else {
                        double drift = 1.0 + env * 1.8 * (0.5 + 0.5 * Math.sin(u * tau * 2.0 - v * tau * 1.5 + phase));
                        double p = Math.max(0.0, Math.min(1.0, 1.0 - (dist[i] - drift) / 2.2));
                        mask[i] = dist[i] < drift || (dist[i] < drift + 2.2 && rnd < Math.pow(p, 1.4) * 0.72);
                    }
                }
            }
        } else if ("brick_large".equals(archetype) || "brick_small".equals(archetype)) {
            darkenRim = true;
            double fallback = "brick_large".equals(archetype) ? 8.0 : 4.0;
            int[] bands = detectHorizontalBands(src, fallback);
            for (int y = 0; y < w; y++) {
                int bh = (int) (((bands[y] * 73856093L) ^ seed) & 0xFF);
                double hReach = "brick_large".equals(archetype) ? 2.5 + (bh % 4) : 2.0 + (bh % 3);
                double v = (y + 0.5) / scale;
                for (int x = 0; x < w; x++) {
                    double u = (x + 0.5) / scale;
                    boolean hit = false;
                    for (String e : edges) {
                        if (e.equals("L") && u < hReach) hit = true;
                        if (e.equals("R") && (16.0 - u) < hReach) hit = true;
                        if (e.equals("T") && v < 1.0) hit = true;
                        if (e.equals("B") && (16.0 - v) < 1.0) hit = true;
                    }
                    for (String c : corners) {
                        if (c.equals("TL") && u < hReach * 0.6 && v < 2.0) hit = true;
                        if (c.equals("TR") && (16.0 - u) < hReach * 0.6 && v < 2.0) hit = true;
                        if (c.equals("BL") && u < hReach * 0.6 && (16.0 - v) < 2.0) hit = true;
                        if (c.equals("BR") && (16.0 - u) < hReach * 0.6 && (16.0 - v) < 2.0) hit = true;
                    }
                    mask[y * w + x] = hit;
                }
            }
        } else if ("plank_stagger".equals(archetype)) {
            darkenRim = true;
            int[] bands = detectHorizontalBands(src, 4.0);
            int maxBand = Arrays.stream(bands).max().orElse(3);
            double tStart = ((Math.abs(seed) >> 4) % 2) * 8.0;
            double bStart = (((Math.abs(seed) >> 5) + 1) % 2) * 8.0;
            for (int y = 0; y < w; y++) {
                int rh = (int) (((bands[y] * 83492791L) ^ seed) & 0xFF);
                double hReach = 1.5 + (rh % 4) * 1.1;
                for (int x = 0; x < w; x++) {
                    double u = (x + 0.5) / scale;
                    boolean hit = false;
                    for (String e : edges) {
                        if (e.equals("L") && u < hReach) hit = true;
                        if (e.equals("R") && (16.0 - u) < hReach) hit = true;
                        if (e.equals("T") && bands[y] == 0 && u >= tStart && u < tStart + 8.0) hit = true;
                        if (e.equals("B") && bands[y] == maxBand && u >= bStart && u < bStart + 8.0) hit = true;
                    }
                    mask[y * w + x] = hit;
                }
            }
        } else {
            darkenRim = true;
            float[] facet = clusteredNoise(w, cell2, seed + 7);
            float[] wave = smoothNoise(w, 5, seed + 11);
            for (int i = 0; i < w * w; i++) {
                double reach = 1.2 + 2.8 * (0.5 * facet[i] + 0.5 * wave[i]);
                mask[i] = dist[i] < 1.0f || dist[i] < reach || (isCornerOnly && dist[i] < 2.2f);
            }
        }

        if (useBitmask16) {
            short[] rows = new short[16];
            for (int y = 0; y < 16; y++) {
                int r = 0;
                for (int x = 0; x < 16; x++) {
                    if (mask[y * 16 + x]) r |= (1 << x);
                }
                rows[y] = (short) r;
            }
            BITMASK_16_CACHE.putIfAbsent(bitKey, rows);
        }

        boolean[] eroded = darkenRim ? erode(mask, w, Math.max(1, (int) Math.round(0.8 * scale))) : null;
        NativeImage out = new NativeImage(NativeImage.Format.RGBA, w, w, false);
        for (int y = 0; y < w; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                int argb = AutoCTMMaskLibrary.getArgb(src, x, y);
                if (!mask[i]) {
                    AutoCTMMaskLibrary.setArgb(out, x, y, argb & 0x00FFFFFF);
                } else {
                    int solid = argb | 0xFF000000;
                    if (eroded != null && !eroded[i]) {
                        solid = darkenRgb(solid, 0.80);
                    }
                    AutoCTMMaskLibrary.setArgb(out, x, y, solid);
                }
            }
        }
        return out;
    }

    public static NativeImage generateSideLipTile(NativeImage sideImg, String blockName, int tileIdx) {
        int w = sideImg.getWidth();
        double scale = w / 16.0;
        long seed = seedFor(blockName + "_side", tileIdx * 31 + 7);
        String[] edges = TILE_EDGES[tileIdx];
        float[] nWave = smoothNoise(w, 6, seed);
        boolean[] mask = new boolean[w * w];
        for (int y = 0; y < w; y++) {
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / scale;
                double d = 32.0;
                for (String e : edges) {
                    if (e.equals("L")) d = Math.min(d, u);
                    if (e.equals("R")) d = Math.min(d, 16.0 - u);
                }
                int argb = AutoCTMMaskLibrary.getArgb(sideImg, x, y);
                boolean alpha = ((argb >>> 24) & 0xFF) > 127;
                double reach = 1.6 + 2.4 * nWave[y * w + x];
                mask[y * w + x] = d < reach && alpha;
            }
        }
        boolean[] eroded = erode(mask, w, Math.max(1, (int) Math.round(0.8 * scale)));
        NativeImage out = new NativeImage(NativeImage.Format.RGBA, w, w, false);
        for (int y = 0; y < w; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                int argb = AutoCTMMaskLibrary.getArgb(sideImg, x, y);
                if (!mask[i]) {
                    AutoCTMMaskLibrary.setArgb(out, x, y, argb & 0x00FFFFFF);
                } else {
                    int solid = argb | 0xFF000000;
                    if (!eroded[i]) solid = darkenRgb(solid, 0.80);
                    AutoCTMMaskLibrary.setArgb(out, x, y, solid);
                }
            }
        }
        return out;
    }

    // 5 tiles (0..4) for continuity ctm_compact: all, none, top+bot, left+right, inner corners
    public static NativeImage generateCompactGlassTile(NativeImage src, int tileIdx) {
        int w = src.getWidth();
        int rim = Math.max(1, (int) Math.round(w / 16.0));
        NativeImage out = new NativeImage(NativeImage.Format.RGBA, w, w, false);
        for (int y = 0; y < w; y++) {
            boolean onT = y < rim, onB = y >= w - rim;
            int sy = Math.min(w - rim - 1, Math.max(rim, y));
            for (int x = 0; x < w; x++) {
                boolean onL = x < rim, onR = x >= w - rim;
                int sx = Math.min(w - rim - 1, Math.max(rim, x));
                boolean keepBorder = switch (tileIdx) {
                    case 0 -> onL || onR || onT || onB;
                    case 2 -> onT || onB;
                    case 3 -> onL || onR;
                    case 4 -> (onL || onR) && (onT || onB);
                    default -> false;
                };
                AutoCTMMaskLibrary.setArgb(out, x, y, keepBorder ? AutoCTMMaskLibrary.getArgb(src, x, y) : AutoCTMMaskLibrary.getArgb(src, sx, sy));
            }
        }
        return out;
    }

    // 5 tiles (0..4) for ctm_compact log end grain (2x2, 3x3, L-shapes) with vanilla-style perimeter rings
    public static NativeImage generateCompactLogEndTile(NativeImage src, int tileIdx) {
        int w = src.getWidth();
        double scale = w / 16.0;
        int rim = Math.max(2, (int) Math.round(2.0 * scale));
        int coreMin = Math.min(w / 2 - 1, rim + Math.max(2, w / 8));
        int coreMax = w - coreMin - 1;
        int lightSample = AutoCTMMaskLibrary.getArgb(src, Math.min(w - 1, (int) Math.round(3.0 * scale)), w / 2);
        int darkSample = AutoCTMMaskLibrary.getArgb(src, Math.min(w - 1, (int) Math.round(5.0 * scale)), w / 2);

        NativeImage out = new NativeImage(NativeImage.Format.RGBA, w, w, false);
        for (int y = 0; y < w; y++) {
            double v = (y + 0.5) / scale;
            boolean onT = y < rim, onB = y >= w - rim;
            int sy = Math.max(coreMin, Math.min(coreMax, y));
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / scale;
                boolean onL = x < rim, onR = x >= w - rim;
                int sx = Math.max(coreMin, Math.min(coreMax, x));
                boolean keepBorder = switch (tileIdx) {
                    case 0 -> onL || onR || onT || onB;
                    case 2 -> onT || onB;
                    case 3 -> onL || onR;
                    case 4 -> (onL || onR) && (onT || onB);
                    default -> false;
                };
                if (keepBorder) {
                    AutoCTMMaskLibrary.setArgb(out, x, y, AutoCTMMaskLibrary.getArgb(src, x, y));
                    continue;
                }
                double d = switch (tileIdx) {
                    case 0 -> Math.min(Math.min(u, 16.0 - u), Math.min(v, 16.0 - v));
                    case 2 -> Math.min(v, 16.0 - v);
                    case 3 -> Math.min(u, 16.0 - u);
                    case 4 -> Math.min(
                            Math.min(Math.hypot(u, v), Math.hypot(16.0 - u, v)),
                            Math.min(Math.hypot(u, 16.0 - v), Math.hypot(16.0 - u, 16.0 - v))
                    );
                    default -> 99.0;
                };
                int grainPx = AutoCTMMaskLibrary.getArgb(src, sx, sy);
                if (tileIdx == 1 || d >= 16.0) {
                    AutoCTMMaskLibrary.setArgb(out, x, y, grainPx);
                } else {
                    int ringBand = (int) Math.floor((d - 2.0) / 1.25);
                    int ringColor = (ringBand % 2 == 0) ? lightSample : darkSample;
                    AutoCTMMaskLibrary.setArgb(out, x, y, blendRgb(grainPx, ringColor, 0.70));
                }
            }
        }
        return out;
    }

    private static int blendRgb(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1.0 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1.0 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) Math.round((a & 0xFF) * (1.0 - t) + (b & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    // 0% -> 50% translucent gradient tile for cross-color stained glass
    public static NativeImage generateGlassGradientTile(NativeImage src, int tileIdx) {
        int w = src.getWidth();
        double scale = w / 16.0;
        String[] edges = TILE_EDGES[tileIdx];
        String[] corners = TILE_CORNERS[tileIdx];
        int centerArgb = AutoCTMMaskLibrary.getArgb(src, w / 2, w / 2);
        int baseA = (centerArgb >>> 24) & 0xFF;
        if (baseA < 20) baseA = 110;
        int rgb = centerArgb & 0x00FFFFFF;

        NativeImage out = new NativeImage(NativeImage.Format.RGBA, w, w, false);
        for (int y = 0; y < w; y++) {
            double v = (y + 0.5) / scale;
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / scale;
                double d = 32.0;
                for (String e : edges) {
                    switch (e) {
                        case "T" -> d = Math.min(d, v);
                        case "B" -> d = Math.min(d, 16.0 - v);
                        case "L" -> d = Math.min(d, u);
                        case "R" -> d = Math.min(d, 16.0 - u);
                    }
                }
                for (String c : corners) {
                    switch (c) {
                        case "TL" -> d = Math.min(d, Math.hypot(u, v));
                        case "TR" -> d = Math.min(d, Math.hypot(16.0 - u, v));
                        case "BL" -> d = Math.min(d, Math.hypot(u, 16.0 - v));
                        case "BR" -> d = Math.min(d, Math.hypot(16.0 - u, 16.0 - v));
                    }
                }
                double t = Math.max(0.0, 1.0 - d / 5.0);
                int a = (int) Math.round(baseA * 0.55 * t);
                AutoCTMMaskLibrary.setArgb(out, x, y, (a << 24) | rgb);
            }
        }
        return out;
    }
}
