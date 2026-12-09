package com.autoctm;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// renders the 3+ block isometric preview using the active pack's textures
public final class AutoCTMPreviewRenderer {
    public static final ResourceLocation PREVIEW_TEX_ID = ResourceLocation.fromNamespaceAndPath("autoctm", "preview_iso");
    public static final int WIDTH = 180;
    public static final int HEIGHT = 148;

    private static DynamicTexture previewTex;

    private AutoCTMPreviewRenderer() {}

    public static void renderMultiBlock(
            AutoCTMRules.BlockRule blkA,
            AutoCTMRules.BlockRule blkB,
            AutoCTMRules.BlockRule blkC,
            boolean supported,
            boolean canAtoB,
            boolean canBtoC,
            boolean canAtoC
    ) {
        renderMultiBlock(blkA, blkB, blkC, supported, canAtoB, canBtoC, canAtoC, 45.0, 35.26);
    }

    public static void renderMultiBlock(
            AutoCTMRules.BlockRule blkA,
            AutoCTMRules.BlockRule blkB,
            AutoCTMRules.BlockRule blkC,
            boolean supported,
            boolean canAtoB,
            boolean canBtoC,
            boolean canAtoC,
            double yawDeg,
            double pitchDeg
    ) {
        ResourceManager rm = Minecraft.getInstance().getResourceManager();
        NativeImage canvas = new NativeImage(NativeImage.Format.RGBA, WIDTH, HEIGHT, false);
        try (NativeImage bgTile = loadFirstSquare(rm, "deepslate_bricks", "")) {
            int tileSize = 32;
            int bgW = bgTile != null ? bgTile.getWidth() : 0;
            for (int y = 0; y < HEIGHT; y++) {
                double ny = (y / (double) HEIGHT - 0.5) * 2.0;
                for (int x = 0; x < WIDTH; x++) {
                    double nx = (x / (double) WIDTH - 0.5) * 2.0;
                    double vig = Math.max(0.45, Math.min(1.0, 1.0 - 0.35 * (nx * nx + ny * ny)));
                    if (bgTile != null && bgW > 0) {
                        int sx = ((x % tileSize) * bgW) / tileSize;
                        int sy = ((y % tileSize) * bgW) / tileSize;
                        int argb = AutoCTMMaskLibrary.getArgb(bgTile, sx, sy);
                        double mul = 0.26 * vig;
                        int r = Math.min(255, (int) (((argb >> 16) & 0xFF) * mul));
                        int g = Math.min(255, (int) (((argb >> 8) & 0xFF) * mul));
                        int b = Math.min(255, (int) ((argb & 0xFF) * mul));
                        AutoCTMMaskLibrary.setArgb(canvas, x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
                    } else {
                        AutoCTMMaskLibrary.setArgb(canvas, x, y, 0xFF181A20);
                    }
                }
            }
        }
        try (NativeImage imgA = loadFirstSquare(rm, blkA.texture(), blkA.block());
             NativeImage imgASide = loadSide(rm, blkA);
             NativeImage imgB = loadFirstSquare(rm, blkB.texture(), blkB.block());
             NativeImage imgBSide = loadSide(rm, blkB);
             NativeImage imgC = loadFirstSquare(rm, blkC.texture(), blkC.block());
             NativeImage imgCSide = loadSide(rm, blkC)) {

            if (imgA == null || imgB == null || imgC == null) {
                upload(canvas);
                return;
            }

            // 3+ block Y/L cluster:
            // top layer (0,1,0)=A, (1,1,0)=B; bottom y=0: (0,0,0)=B/under, (1,0,0)=B, (0,0,1)=C, (1,0,1)=C, (2,0,0)=C, (0,0,2)=C
            Map<String, String> vox = new HashMap<>();
            vox.put("0,1,0", "A");
            vox.put("1,1,0", "B");
            vox.put("0,0,0", supported ? "B" : "C");
            vox.put("1,0,0", "B");
            vox.put("2,0,0", "C");
            vox.put("0,0,1", "C");
            vox.put("1,0,1", "C");
            vox.put("0,0,2", "C");
            if (supported) {
                vox.put("0,-1,0", "C");
                vox.put("1,-1,0", "C");
                vox.put("0,-1,1", "C");
                vox.put("1,-1,1", "C");
            }

            double yaw = Math.toRadians(yawDeg);
            double pitch = Math.toRadians(pitchDeg);
            double cy = Math.cos(yaw), sy = Math.sin(yaw);
            double cp = Math.cos(pitch), sp = Math.sin(pitch);
            double scalePx = 28.0;
            double ox = WIDTH * 0.48;
            double oy = HEIGHT * 0.50;

            record FaceQuad(NativeImage tex, double[] p0, double[] p1, double[] p2, double depth, double shade) implements AutoCloseable {
                @Override
                public void close() {
                    tex.close();
                }
            }
            List<FaceQuad> quads = new ArrayList<>();

            java.util.function.Function<double[], double[]> proj = (pt) -> {
                double x = pt[0] - 0.9, y = pt[1] - 0.1, z = pt[2] - 0.9;
                double x1 = x * cy - z * sy;
                double z1 = x * sy + z * cy;
                double y2 = y * cp - z1 * sp;
                double z2 = y * sp + z1 * cp;
                return new double[]{ox + x1 * scalePx, oy - y2 * scalePx, z2};
            };

            for (Map.Entry<String, String> entry : vox.entrySet()) {
                String[] p = entry.getKey().split(",");
                int bx = Integer.parseInt(p[0]);
                int by = Integer.parseInt(p[1]);
                int bz = Integer.parseInt(p[2]);
                String kind = entry.getValue();

                NativeImage baseTop = kind.equals("A") ? imgA : (kind.equals("B") ? imgB : imgC);
                NativeImage baseSide = kind.equals("A") ? (imgASide != null ? imgASide : imgA)
                        : (kind.equals("B") ? (imgBSide != null ? imgBSide : imgB)
                        : (imgCSide != null ? imgCSide : imgC));

                try (NativeImage fTop = cloneImg(baseTop);
                     NativeImage fBot = cloneImg(baseSide);
                     NativeImage fPX = cloneImg(baseSide);
                     NativeImage fNX = cloneImg(baseSide);
                     NativeImage fPZ = cloneImg(baseSide);
                     NativeImage fNZ = cloneImg(baseSide)) {

                    if (!kind.equals("A")) {
                        String nNX = vox.get((bx - 1) + "," + by + "," + bz);
                        String nPX = vox.get((bx + 1) + "," + by + "," + bz);
                        String nNZ = vox.get(bx + "," + by + "," + (bz - 1));
                        String nPZ = vox.get(bx + "," + by + "," + (bz + 1));
                        String nPY = vox.get(bx + "," + (by + 1) + "," + bz);

                        if (kind.equals("C") && canBtoC) {
                            applyFaceOverlays(fTop, imgB, blkB, "B".equals(nNX), "B".equals(nPX), "B".equals(nNZ), "B".equals(nPZ));
                            if (!"top".equals(blkB.faces())) {
                                applyFaceOverlays(fPZ, imgB, blkB, "B".equals(nNX), "B".equals(nPX), "B".equals(nPY), false);
                                applyFaceOverlays(fNX, imgB, blkB, "B".equals(nNZ), "B".equals(nPZ), "B".equals(nPY), false);
                                applyFaceOverlays(fPX, imgB, blkB, "B".equals(nPZ), "B".equals(nNZ), "B".equals(nPY), false);
                                applyFaceOverlays(fNZ, imgB, blkB, "B".equals(nPX), "B".equals(nNX), "B".equals(nPY), false);
                                applyFaceOverlays(fBot, imgB, blkB, "B".equals(nNX), "B".equals(nPX), "B".equals(nPZ), "B".equals(nNZ));
                            }
                        }
                        boolean allowA = kind.equals("B") ? canAtoB : canAtoC;
                        if (allowA) {
                            applyFaceOverlays(fTop, imgA, blkA, "A".equals(nNX), "A".equals(nPX), "A".equals(nNZ), "A".equals(nPZ));
                            if (!"top".equals(blkA.faces())) {
                                applyFaceOverlays(fPZ, imgA, blkA, "A".equals(nNX), "A".equals(nPX), "A".equals(nPY), false);
                                applyFaceOverlays(fNX, imgA, blkA, "A".equals(nNZ), "A".equals(nPZ), "A".equals(nPY), false);
                                applyFaceOverlays(fPX, imgA, blkA, "A".equals(nPZ), "A".equals(nNZ), "A".equals(nPY), false);
                                applyFaceOverlays(fNZ, imgA, blkA, "A".equals(nPX), "A".equals(nNX), "A".equals(nPY), false);
                                applyFaceOverlays(fBot, imgA, blkA, "A".equals(nNX), "A".equals(nPX), "A".equals(nPZ), "A".equals(nNZ));
                            } else if (blkA.sideLipTexture() != null && imgASide != null) {
                                applySideLip(fPZ, imgASide, blkA, "A".equals(nNX), "A".equals(nPX));
                                applySideLip(fNX, imgASide, blkA, "A".equals(nNZ), "A".equals(nPZ));
                                applySideLip(fPX, imgASide, blkA, "A".equals(nPZ), "A".equals(nNZ));
                                applySideLip(fNZ, imgASide, blkA, "A".equals(nPX), "A".equals(nNX));
                            }
                        }
                    }

                    double[] c000 = proj.apply(new double[]{bx, by, bz});
                    double[] c100 = proj.apply(new double[]{bx + 1, by, bz});
                    double[] c010 = proj.apply(new double[]{bx, by + 1, bz});
                    double[] c110 = proj.apply(new double[]{bx + 1, by + 1, bz});
                    double[] c001 = proj.apply(new double[]{bx, by, bz + 1});
                    double[] c101 = proj.apply(new double[]{bx + 1, by, bz + 1});
                    double[] c011 = proj.apply(new double[]{bx, by + 1, bz + 1});
                    double[] c111 = proj.apply(new double[]{bx + 1, by + 1, bz + 1});

                    Object[][] specs = new Object[][]{
                        {!vox.containsKey(bx + "," + (by + 1) + "," + bz), fTop, c010, c110, c011, 1.00},
                        {!vox.containsKey(bx + "," + (by - 1) + "," + bz), fBot, c001, c101, c000, 0.55},
                        {!vox.containsKey(bx + "," + by + "," + (bz + 1)), fPZ,  c011, c111, c001, 0.85},
                        {!vox.containsKey(bx + "," + by + "," + (bz - 1)), fNZ,  c110, c010, c100, 0.80},
                        {!vox.containsKey((bx + 1) + "," + by + "," + bz), fPX,  c111, c110, c101, 0.72},
                        {!vox.containsKey((bx - 1) + "," + by + "," + bz), fNX,  c010, c011, c000, 0.76},
                    };
                    for (Object[] faceSpec : specs) {
                        if (!(boolean) faceSpec[0]) continue;
                        double[] p0 = (double[]) faceSpec[2], p1 = (double[]) faceSpec[3], p2 = (double[]) faceSpec[4];
                        double cross = (p1[0] - p0[0]) * (p2[1] - p0[1]) - (p1[1] - p0[1]) * (p2[0] - p0[0]);
                        if (cross <= 0.0) continue;
                        double avgZ = (p0[2] + p1[2] + p2[2] + (p1[2] + p2[2] - p0[2])) * 0.25;
                        quads.add(new FaceQuad(cloneImg((NativeImage) faceSpec[1]), p0, p1, p2, avgZ, (double) faceSpec[5]));
                    }
                }
            }
            quads.sort(Comparator.comparingDouble(FaceQuad::depth));
            for (FaceQuad q : quads) {
                drawQuad(canvas, q.tex(), q.p0(), q.p1(), q.p2(), q.shade());
                q.close();
            }
            upload(canvas);
        }
    }

    private static void applyFaceOverlays(NativeImage dst, NativeImage src, AutoCTMRules.BlockRule rule,
                                          boolean l, boolean r, boolean t, boolean b) {
        int tile = -1;
        if (l && !r && !t && !b) tile = 9;
        else if (r && !l && !t && !b) tile = 7;
        else if (t && !l && !r && !b) tile = 15;
        else if (b && !l && !r && !t) tile = 1;
        else if (l && t && !r && !b) tile = 11;
        else if (r && t && !l && !b) tile = 10;
        else if (l && b && !r && !t) tile = 4;
        else if (r && b && !l && !t) tile = 3;
        if (tile < 0) return;
        try (NativeImage ov = AutoCTMMaskLibrary.generateTile(src, rule.block(), rule.archetype(), tile)) {
            compositeScaled(dst, ov);
        }
    }

    private static void applySideLip(NativeImage dst, NativeImage sideSrc, AutoCTMRules.BlockRule rule, boolean l, boolean r) {
        int tile = l ? 9 : (r ? 7 : -1);
        if (tile < 0) return;
        try (NativeImage ov = AutoCTMMaskLibrary.generateSideLipTile(sideSrc, rule.block(), tile)) {
            compositeScaled(dst, ov);
        }
    }

    private static void compositeScaled(NativeImage dst, NativeImage ov) {
        int dw = dst.getWidth(), ow = ov.getWidth();
        for (int y = 0; y < dw; y++) {
            int sy = Math.min(ow - 1, y * ow / dw);
            for (int x = 0; x < dw; x++) {
                int sx = Math.min(ow - 1, x * ow / dw);
                int p = AutoCTMMaskLibrary.getArgb(ov, sx, sy);
                if (((p >>> 24) & 0xFF) > 127) {
                    AutoCTMMaskLibrary.setArgb(dst, x, y, p | 0xFF000000);
                }
            }
        }
    }

    private static double[] iso(int bx, int by, int bz, double ox, double oy, double r, double dx, double dy) {
        return new double[]{ox + (bx - bz) * dx, oy + (bx + bz) * dy - by * r};
    }

    private static void drawQuad(NativeImage dst, NativeImage src, double[] p0, double[] p1, double[] p2, double shade) {
        int sw = src.getWidth();
        double ax = p1[0] - p0[0], ay = p1[1] - p0[1];
        double bx = p2[0] - p0[0], by = p2[1] - p0[1];
        double det = ax * by - bx * ay;
        if (Math.abs(det) < 1e-6) return;

        int minX = Math.max(0, (int) Math.floor(Math.min(Math.min(p0[0], p1[0]), Math.min(p2[0], p1[0] + bx))));
        int maxX = Math.min(WIDTH - 1, (int) Math.ceil(Math.max(Math.max(p0[0], p1[0]), Math.max(p2[0], p1[0] + bx))));
        int minY = Math.max(0, (int) Math.floor(Math.min(Math.min(p0[1], p1[1]), Math.min(p2[1], p1[1] + by))));
        int maxY = Math.min(HEIGHT - 1, (int) Math.ceil(Math.max(Math.max(p0[1], p1[1]), Math.max(p2[1], p1[1] + by))));

        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                double rx = x + 0.5 - p0[0], ry = y + 0.5 - p0[1];
                double u = (rx * by - bx * ry) / det;
                double v = (ax * ry - rx * ay) / det;
                if (u >= 0 && u < 1 && v >= 0 && v < 1) {
                    int sx = Math.min(sw - 1, (int) (u * sw));
                    int sy = Math.min(sw - 1, (int) (v * sw));
                    int argb = AutoCTMMaskLibrary.getArgb(src, sx, sy);
                    int rC = (int) (((argb >> 16) & 0xFF) * shade);
                    int gC = (int) (((argb >> 8) & 0xFF) * shade);
                    int bC = (int) ((argb & 0xFF) * shade);
                    AutoCTMMaskLibrary.setArgb(dst, x, y, 0xFF000000 | (rC << 16) | (gC << 8) | bC);
                }
            }
        }
    }

    private static NativeImage cloneImg(NativeImage src) {
        int w = src.getWidth();
        NativeImage out = new NativeImage(NativeImage.Format.RGBA, w, w, false);
        out.copyFrom(src);
        return out;
    }

    private static NativeImage loadFirstSquare(ResourceManager rm, String texName, String blockId) {
        String ns = "minecraft";
        String path = texName;
        int colon = texName.indexOf(':');
        if (colon >= 0) {
            ns = texName.substring(0, colon);
            path = texName.substring(colon + 1);
        }
        String fullPath = path.startsWith("textures/") ? path + ".png"
                : path.startsWith("block/") ? "textures/" + path + ".png"
                : "textures/block/" + path + ".png";
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ns, fullPath);
        Optional<Resource> res = rm.getResource(id);
        if (res.isEmpty()) return null;
        try (InputStream is = res.get().open(); NativeImage raw = NativeImage.read(is)) {
            int w = raw.getWidth();
            NativeImage out = new NativeImage(NativeImage.Format.RGBA, w, w, false);
            for (int y = 0; y < w; y++)
                for (int x = 0; x < w; x++) {
                    int p = AutoCTMMaskLibrary.getArgb(raw, x, y);
                    if (blockId.equals("minecraft:grass_block")) {
                        int r = (int) (((p >> 16) & 0xFF) * 0.57);
                        int g = (int) (((p >> 8) & 0xFF) * 0.74);
                        int b = (int) ((p & 0xFF) * 0.35);
                        p = (p & 0xFF000000) | (r << 16) | (g << 8) | b;
                    }
                    AutoCTMMaskLibrary.setArgb(out, x, y, p);
                }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private static NativeImage loadSide(ResourceManager rm, AutoCTMRules.BlockRule rule) {
        if (rule.sideLipTexture() == null) return null;
        if (rule.block().equals("minecraft:grass_block")) {
            try (NativeImage base = loadFirstSquare(rm, "grass_block_side", "");
                 NativeImage ov = loadFirstSquare(rm, "grass_block_side_overlay", "minecraft:grass_block")) {
                if (base == null) return null;
                if (ov != null) compositeScaled(base, ov);
                return cloneImg(base);
            }
        }
        return loadFirstSquare(rm, rule.sideLipTexture(), "");
    }

    private static void upload(NativeImage img) {
        if (previewTex != null) {
            previewTex.close();
        }
        previewTex = new DynamicTexture(img);
        previewTex.upload();
        Minecraft.getInstance().getTextureManager().register(PREVIEW_TEX_ID, previewTex);
    }
}
