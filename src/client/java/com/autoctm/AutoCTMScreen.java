package com.autoctm;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Map;

public class AutoCTMScreen extends Screen {
    private final Screen parent;
    private final AutoCTMConfig cfg = AutoCTMConfig.get();
    private AutoCTMRules rules;
    private List<AutoCTMRules.BlockRule> allDisplayBlocks = List.of();
    private List<AutoCTMRules.BlockRule> displayBlocks = List.of();
    private Map<String, List<AutoCTMRules.BlockRule>> targetsMap;
    private String searchQuery = "";
    private EditBox searchBox;
    private int selectedIdx = 0;
    private int targetBIdx = 0;
    private int targetCIdx = 1;
    private int scrollOffset = 0;
    private boolean previewSupported = true;
    private boolean showPacksTab = false;
    private int packScroll = 0;

    private double previewYaw = 45.0;
    private double previewPitch = 35.26;
    private boolean draggingPreview = false;
    private String exportNotice = null;
    private long exportNoticeUntil = 0L;

    public AutoCTMScreen(Screen parent) {
        super(Component.literal("AutoCTM Settings"));
        this.parent = parent;
        reloadRulePreview();
    }

    private int rowsVisible() {
        return Math.max(5, Math.min(14, (this.height - 90) / 21));
    }

    private void reloadRulePreview() {
        try {
            this.rules = AutoCTMRules.loadForUi(cfg);
            this.allDisplayBlocks = rules.blocks.stream().filter(r -> !r.targetOnly()).toList();
            applySearchFilter(false);
            this.targetsMap = rules.computeTargets(cfg);
            refreshPreviewTexture();
        } catch (Exception e) {
            AutoCTMClient.LOGGER.error("Failed to load AutoCTM rules for UI", e);
        }
    }

    private void applySearchFilter(boolean resetSelection) {
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase();
        if (q.isEmpty()) {
            this.displayBlocks = allDisplayBlocks;
        } else {
            this.displayBlocks = allDisplayBlocks.stream()
                    .filter(r -> r.block().toLowerCase().contains(q) || r.archetype().toLowerCase().contains(q))
                    .toList();
        }
        if (resetSelection) {
            scrollOffset = 0;
            selectedIdx = 0;
            targetBIdx = 0;
            targetCIdx = 1;
            refreshPreviewTexture();
        }
    }

    private String currentPresetName() {
        if (cfg.overlayDistance <= 0.75) return "Subtle";
        if (cfg.overlayDistance >= 1.35) return "Overgrown";
        return "Default";
    }

    private AutoCTMRules.BlockRule[] getTrio() {
        AutoCTMRules.BlockRule a = displayBlocks.get(Math.min(selectedIdx, displayBlocks.size() - 1));
        List<AutoCTMRules.BlockRule> targs = targetsMap.getOrDefault(a.block(), List.of());
        AutoCTMRules.BlockRule b = !targs.isEmpty() ? targs.get(targetBIdx % targs.size()) : a;
        List<AutoCTMRules.BlockRule> targsB = targetsMap.getOrDefault(b.block(), targs);
        AutoCTMRules.BlockRule c = !targsB.isEmpty() ? targsB.get(targetCIdx % targsB.size()) : b;
        return new AutoCTMRules.BlockRule[]{a, b, c};
    }

    private void refreshPreviewTexture() {
        if (rules == null || displayBlocks.isEmpty()) return;
        AutoCTMRules.BlockRule[] trio = getTrio();
        boolean ab = targetsMap.getOrDefault(trio[0].block(), List.of()).stream().anyMatch(r -> r.block().equals(trio[1].block()));
        boolean bc = targetsMap.getOrDefault(trio[1].block(), List.of()).stream().anyMatch(r -> r.block().equals(trio[2].block()));
        boolean ac = targetsMap.getOrDefault(trio[0].block(), List.of()).stream().anyMatch(r -> r.block().equals(trio[2].block()));
        AutoCTMPreviewRenderer.renderMultiBlock(
                trio[0], trio[1], trio[2], previewSupported, ab, bc, ac, previewYaw, previewPitch
        );
    }

    private Button tipBtn(int x, int y, int w, int h, String label, String tooltip, Button.OnPress onPress) {
        return addRenderableWidget(
                Button.builder(Component.literal(label), onPress)
                        .bounds(x, y, w, h)
                        .tooltip(Tooltip.create(Component.literal(tooltip)))
                        .build()
        );
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        int topY = 20;
        int rows = rowsVisible();

        int topW = Math.max(540, this.width - 28);
        int tx0 = 14;
        int doneW = 50;
        int availTop = topW - doneW - 8;
        int b1 = Math.min(78, availTop * 12 / 100);
        int b2 = Math.min(76, availTop * 12 / 100);
        int b3 = Math.min(70, availTop * 11 / 100);
        int b4 = Math.min(90, availTop * 15 / 100);
        int b5 = Math.min(82, availTop * 14 / 100);
        int b6 = Math.min(104, availTop * 18 / 100);
        int b7 = Math.min(88, Math.max(64, availTop - (b1 + b2 + b3 + b4 + b5 + b6 + 24)));

        tipBtn(tx0, topY, b1, 18,
                "Mod: " + (cfg.enabled ? "ON" : "OFF"),
                "Turn all AutoCTM connected overlays on or off.",
                b -> { cfg.enabled = !cfg.enabled; cfg.save(); AutoCTMPackGenerator.clearCache(); init(); });
        tx0 += b1 + 4;

        tipBtn(tx0, topY, b2, 18,
                "Anim: " + (cfg.animatedOverlays ? "ON" : "OFF"),
                "Keep animated textures (like magma) animated in overlays.",
                b -> { cfg.animatedOverlays = !cfg.animatedOverlays; cfg.save(); AutoCTMPackGenerator.clearCache(); init(); });
        tx0 += b2 + 4;

        tipBtn(tx0, topY, b3, 18,
                "Glass: " + (cfg.connectedGlass ? "ON" : "OFF"),
                "Connect glass blocks seamlessly without inner borders.",
                b -> { cfg.connectedGlass = !cfg.connectedGlass; cfg.save(); AutoCTMPackGenerator.clearCache(); init(); });
        tx0 += b3 + 4;

        tipBtn(tx0, topY, b4, 18,
                "Glass Fade: " + (cfg.glassGradients ? "ON" : "OFF"),
                "Fade stained glass colors smoothly into neighboring glass colors.",
                b -> { cfg.glassGradients = !cfg.glassGradients; cfg.save(); AutoCTMPackGenerator.clearCache(); init(); });
        tx0 += b4 + 4;

        tipBtn(tx0, topY, b5, 18,
                showPacksTab ? "View: Packs" : "View: Blocks",
                "Switch between per-block settings and resource pack exclusions.",
                b -> { showPacksTab = !showPacksTab; init(); });
        tx0 += b5 + 4;

        tipBtn(tx0, topY, b6, 18,
                "Boot: " + (cfg.generateOnBoot ? "Before Menu" : "Main Menu"),
                "Main Menu (safe): builds overlays after startup with a progress bar.\nBefore Menu (unsafe): builds during boot and may freeze startup if uncached.",
                b -> { cfg.generateOnBoot = !cfg.generateOnBoot; cfg.save(); init(); });
        tx0 += b6 + 4;

        tipBtn(tx0, topY, b7, 18,
                "Save & Apply",
                "Save settings, clear cached overlays, and reload resource packs now.",
                b -> { cfg.save(); AutoCTMPackGenerator.clearCache(); Minecraft.getInstance().reloadResourcePacks(); });

        tipBtn(this.width - 14 - doneW, topY, doneW, 18,
                "Done",
                "Save settings and return.",
                b -> this.onClose());

        if (showPacksTab) {
            List<String> packs = AutoCTMPackGenerator.getLastSeenPackIds();
            int listX = 14;
            int listY = 48;
            int listW = this.width - 28;
            int maxPackOff = Math.max(0, packs.size() - rows);
            if (packScroll > maxPackOff) packScroll = maxPackOff;

            for (int r = 0; r < rows; r++) {
                int idx = packScroll + r;
                if (idx >= packs.size()) break;
                String pid = packs.get(idx);
                boolean excl = cfg.excludedPacks.contains(pid);
                String label = (excl ? "[EXCLUDED] " : "[INCLUDED] ") + pid;
                tipBtn(listX + 4, listY + 4 + r * 21, listW - 8, 19, label,
                        "Click to include or exclude this resource pack from AutoCTM generation.",
                        b -> {
                            if (excl) cfg.excludedPacks.remove(pid);
                            else cfg.excludedPacks.add(pid);
                            cfg.save();
                            AutoCTMPackGenerator.clearCache();
                            init();
                        });
            }

            int navY = listY + rows * 21 + 8;
            tipBtn(listX, navY, 56, 18, "< Prev", "Previous page of packs.", b -> {
                if (packScroll > 0) { packScroll = Math.max(0, packScroll - rows); init(); }
            });
            tipBtn(listX + 60, navY, 56, 18, "Next >", "Next page of packs.", b -> {
                if (packScroll + rows < packs.size()) { packScroll = Math.min(maxPackOff, packScroll + rows); init(); }
            });
            return;
        }

        if (rules == null) return;

        int listX = 14;
        int listW = Math.min(200, Math.max(150, this.width / 4));
        searchBox = new EditBox(this.font, listX, 48, listW, 18, Component.literal("Search blocks"));
        searchBox.setHint(Component.literal("Search blocks (e.g. brick, modid:)..."));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(val -> {
            if (!val.equals(searchQuery)) {
                searchQuery = val;
                applySearchFilter(true);
                boolean hadFocus = searchBox.isFocused();
                init();
                if (hadFocus && searchBox != null) searchBox.setFocused(true);
            }
        });
        addRenderableWidget(searchBox);

        int listY = 70;
        int blockRows = Math.max(4, (this.height - 114) / 21);
        int maxOff = Math.max(0, displayBlocks.size() - blockRows);
        if (scrollOffset > maxOff) scrollOffset = maxOff;

        for (int r = 0; r < blockRows; r++) {
            int idx = scrollOffset + r;
            if (idx >= displayBlocks.size()) break;
            AutoCTMRules.BlockRule br = displayBlocks.get(idx);
            String shortName = br.block().replace("minecraft:", "");
            boolean dis = cfg.disabledBlocks.contains(br.block());
            String label = (idx == selectedIdx ? "> " : "") + shortName + " [" + br.priority() + "]" + (dis ? " (OFF)" : "");
            final int pick = idx;
            tipBtn(listX + 4, listY + 4 + r * 21, listW - 8, 19, label,
                    "Select " + shortName + " to preview and edit its overlay rules.",
                    b -> {
                        selectedIdx = pick;
                        targetBIdx = 0;
                        targetCIdx = 1;
                        refreshPreviewTexture();
                        init();
                    });
        }

        int navY = listY + blockRows * 21 + 8;
        tipBtn(listX, navY, 52, 18, "< Prev", "Previous page of blocks.", b -> {
            if (scrollOffset > 0) { scrollOffset = Math.max(0, scrollOffset - blockRows); init(); }
        });
        tipBtn(listX + 56, navY, 52, 18, "Next >", "Next page of blocks.", b -> {
            if (scrollOffset + blockRows < displayBlocks.size()) { scrollOffset = Math.min(maxOff, scrollOffset + blockRows); init(); }
        });

        if (displayBlocks.isEmpty()) return;

        int rx = listX + listW + 14;
        int rightW = Math.max(330, this.width - rx - 14);
        AutoCTMRules.BlockRule sel = displayBlocks.get(Math.min(selectedIdx, displayBlocks.size() - 1));
        boolean selDisabled = cfg.disabledBlocks.contains(sel.block());

        // Top-right 2x2 Preview & Pair controls
        AutoCTMRules.BlockRule[] trio = getTrio();
        String pairKey = trio[0].block() + "->" + trio[1].block();
        boolean pairOff = cfg.disabledPairs.contains(pairKey);
        int pBtnW = Math.min(92, Math.max(64, (rightW - AutoCTMPreviewRenderer.WIDTH - 120) / 2));
        int pGridX = rx + rightW - (pBtnW * 2 + 4) - 6;
        if (pGridX >= rx + AutoCTMPreviewRenderer.WIDTH + 90) {
            tipBtn(pGridX, 66, pBtnW, 18,
                    "Next Target",
                    "Cycle which target blocks (B and C) are shown in the 3D preview.",
                    b -> { targetBIdx++; targetCIdx++; refreshPreviewTexture(); init(); });
            tipBtn(pGridX + pBtnW + 4, 66, pBtnW, 18,
                    previewSupported ? "Floor: ON" : "Floor: OFF",
                    "Toggle supporting ground blocks under the preview cluster.",
                    b -> { previewSupported = !previewSupported; refreshPreviewTexture(); init(); });
            tipBtn(pGridX, 88, pBtnW, 18,
                    "Pair A->B: " + (pairOff ? "OFF" : "ON"),
                    "Enable or disable just this specific A -> B overlay pair.",
                    b -> {
                        if (pairOff) cfg.disabledPairs.remove(pairKey);
                        else cfg.disabledPairs.add(pairKey);
                        cfg.save();
                        AutoCTMPackGenerator.clearCache();
                        reloadRulePreview();
                        init();
                    });
            tipBtn(pGridX + pBtnW + 4, 88, pBtnW, 18,
                    "Reset Cam",
                    "Reset the 3D preview camera back to default isometric angle.",
                    b -> { previewYaw = 45.0; previewPitch = 35.26; refreshPreviewTexture(); });
        }

        // Bottom-right horizontal 2-column split
        int cy = 48 + AutoCTMPreviewRenderer.HEIGHT + 12;
        int colW = (rightW - 22) / 2;
        int halfW = (colW - 4) / 2;
        int col1X = rx + 4;
        int col2X = col1X + colW + 14;

        // Left column: Selected Block + Reach slider + Preset/Export
        tipBtn(col1X, cy + 16, halfW, 18,
                selDisabled ? "Block: OFF" : "Block: ON",
                "Enable or disable all overlays for this block.",
                b -> {
                    if (selDisabled) {
                        cfg.disabledBlocks.remove(sel.block());
                        cfg.enabledBlocks.add(sel.block());
                    } else {
                        cfg.disabledBlocks.add(sel.block());
                        cfg.enabledBlocks.remove(sel.block());
                    }
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                });

        tipBtn(col1X + halfW + 4, cy + 16, halfW, 18,
                "Reset",
                "Clear all custom priority, style, and pair overrides for this block.",
                b -> {
                    cfg.disabledBlocks.remove(sel.block());
                    cfg.enabledBlocks.remove(sel.block());
                    cfg.priorityOverrides.remove(sel.block());
                    cfg.archetypeOverrides.remove(sel.block());
                    cfg.disabledPairs.removeIf(p -> p.startsWith(sel.block() + "->"));
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                });

        tipBtn(col1X, cy + 38, halfW, 18,
                "Priority -",
                "Lower this block's priority so other blocks overlay onto it instead.",
                b -> {
                    cfg.priorityOverrides.put(sel.block(), sel.priority() - 10);
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                });

        tipBtn(col1X + halfW + 4, cy + 38, halfW, 18,
                "Priority +",
                "Raise this block's priority so it overlays onto more blocks.",
                b -> {
                    cfg.priorityOverrides.put(sel.block(), sel.priority() + 10);
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                });

        double normDist = Math.max(0.0, Math.min(1.0, (cfg.overlayDistance - 0.4) / 3.1));
        AbstractSliderButton distSlider = new AbstractSliderButton(col1X, cy + 60, colW, 18,
                Component.literal(String.format("Reach: %.2fx", cfg.overlayDistance)), normDist) {
            private long lastPreviewMs = 0L;

            @Override
            protected void updateMessage() {
                setMessage(Component.literal(String.format("Reach: %.2fx", cfg.overlayDistance)));
            }

            @Override
            protected void applyValue() {
                double raw = 0.4 + this.value * 3.1;
                double snapped = Math.round(raw * 20.0) / 20.0;
                if (snapped != cfg.overlayDistance) {
                    cfg.overlayDistance = snapped;
                    long now = System.currentTimeMillis();
                    if (now - lastPreviewMs > 120L) {
                        lastPreviewMs = now;
                        refreshPreviewTexture();
                    }
                }
            }

            @Override
            public void onRelease(MouseButtonEvent event) {
                super.onRelease(event);
                cfg.save();
                AutoCTMPackGenerator.clearCache();
                refreshPreviewTexture();
            }
        };
        distSlider.setTooltip(Tooltip.create(Component.literal("Adjust how far overlays reach across adjacent blocks (0.40x to 3.50x).")));
        addRenderableWidget(distSlider);

        tipBtn(col1X, cy + 82, halfW, 18,
                currentPresetName(),
                "1-click style preset: cycles Subtle (0.65x), Default (1.00x), and Overgrown (1.55x).",
                b -> {
                    String cur = currentPresetName();
                    if ("Subtle".equals(cur)) {
                        cfg.overlayDistance = 1.00;
                        cfg.woolStyle = "rug_fringe";
                        cfg.sandStyle = "powder_scatter";
                        cfg.glassGradients = true;
                    } else if ("Default".equals(cur)) {
                        cfg.overlayDistance = 1.55;
                        cfg.woolStyle = "rug_fringe";
                        cfg.sandStyle = "powder_scatter";
                        cfg.glassGradients = true;
                    } else {
                        cfg.overlayDistance = 0.65;
                        cfg.woolStyle = "wool_weave";
                        cfg.sandStyle = "sand";
                        cfg.glassGradients = false;
                    }
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                });

        tipBtn(col1X + halfW + 4, cy + 82, halfW, 18,
                "Export",
                "Export the generated pack to .minecraft/resourcepacks/AutoCTM-Export.zip.",
                b -> {
                    java.nio.file.Path out = AutoCTMPackGenerator.exportLatestPack();
                    exportNotice = out != null
                            ? "Exported: resourcepacks/" + out.getFileName()
                            : "Build overlays first (click Save & Apply or return to Title Screen).";
                    exportNoticeUntil = System.currentTimeMillis() + 4500L;
                });

        // Right column: Overlay Styles & Global Options
        final String[] styles = {
                "rug_fringe", "wool_weave", "clustered",
                "powder_scatter", "sand", "scatter",
                "organic_overhang", "veins", "stone_chip",
                "brick_large", "brick_small", "plank_stagger"
        };
        tipBtn(col2X, cy + 16, halfW, 18,
                "Style: " + sel.archetype(),
                "Cycle the overlay edge pattern used for this specific block.",
                b -> {
                    int cur = 0;
                    for (int i = 0; i < styles.length; i++) {
                        if (styles[i].equals(sel.archetype())) { cur = i; break; }
                    }
                    cfg.archetypeOverrides.put(sel.block(), styles[(cur + 1) % styles.length]);
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                });

        final String[] woolStyles = {"rug_fringe", "wool_weave", "clustered"};
        tipBtn(col2X + halfW + 4, cy + 16, halfW, 18,
                "Wool: " + cfg.woolStyle,
                "Global edge style for all wool & carpet blocks.",
                b -> {
                    int cur = 0;
                    for (int i = 0; i < woolStyles.length; i++) {
                        if (woolStyles[i].equals(cfg.woolStyle)) { cur = i; break; }
                    }
                    cfg.woolStyle = woolStyles[(cur + 1) % woolStyles.length];
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                });

        final String[] sandStyles = {"powder_scatter", "sand", "scatter"};
        tipBtn(col2X, cy + 38, halfW, 18,
                "Powder: " + cfg.sandStyle,
                "Global edge style for all concrete powder blocks.",
                b -> {
                    int cur = 0;
                    for (int i = 0; i < sandStyles.length; i++) {
                        if (sandStyles[i].equals(cfg.sandStyle)) { cur = i; break; }
                    }
                    cfg.sandStyle = sandStyles[(cur + 1) % sandStyles.length];
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                });

        tipBtn(col2X + halfW + 4, cy + 38, halfW, 18,
                "Slabs/Stairs: " + (cfg.enableSlabsAndStairs ? "ON" : "OFF"),
                "Allow full blocks to overlay onto matching slabs and stairs.",
                b -> {
                    cfg.enableSlabsAndStairs = !cfg.enableSlabsAndStairs;
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                });

        tipBtn(col2X, cy + 60, halfW, 18,
                "Auto-Mod: " + (cfg.autoDiscoverModded ? "ON" : "OFF"),
                "Automatically discover solid modded blocks by SoundType and ID.",
                b -> {
                    cfg.autoDiscoverModded = !cfg.autoDiscoverModded;
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                });

        tipBtn(col2X + halfW + 4, cy + 60, halfW, 18,
                "Respect CTM: " + (cfg.respectExistingCtm ? "ON" : "OFF"),
                "Skip blocks already styled by hand-drawn CTM or Fusion packs.",
                b -> {
                    cfg.respectExistingCtm = !cfg.respectExistingCtm;
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    init();
                });

        tipBtn(col2X, cy + 82, colW, 18,
                "Save & Apply Overlays",
                "Save all changes, clear cached packs, and reload resources immediately.",
                b -> {
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    Minecraft.getInstance().reloadResourcePacks();
                });
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!showPacksTab && rules != null && !displayBlocks.isEmpty()) {
            int listW = Math.min(200, Math.max(150, this.width / 4));
            int rx = 14 + listW + 14;
            int py = 48;
            if (event.x() >= rx && event.x() <= rx + AutoCTMPreviewRenderer.WIDTH
                    && event.y() >= py && event.y() <= py + AutoCTMPreviewRenderer.HEIGHT) {
                draggingPreview = true;
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingPreview) {
            previewYaw = (previewYaw - dragX * 0.8) % 360.0;
            previewPitch = Math.max(-85.0, Math.min(85.0, previewPitch + dragY * 0.8));
            refreshPreviewTexture();
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingPreview) {
            draggingPreview = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int rows = rowsVisible();
        int step = (int) -Math.signum(scrollY) * 2;
        if (step != 0) {
            if (showPacksTab) {
                int maxOff = Math.max(0, AutoCTMPackGenerator.getLastSeenPackIds().size() - rows);
                packScroll = Math.max(0, Math.min(maxOff, packScroll + step));
                init();
                return true;
            } else if (!displayBlocks.isEmpty()) {
                int listW = Math.min(200, Math.max(150, this.width / 4));
                int blockRows = Math.max(4, (this.height - 114) / 21);
                if (mouseX <= 14 + listW + 8) {
                    int maxOff = Math.max(0, displayBlocks.size() - blockRows);
                    scrollOffset = Math.max(0, Math.min(maxOff, scrollOffset + step));
                    init();
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }

    private void drawPanel(GuiGraphicsExtractor gfx, int x, int y, int w, int h) {
        extractMenuBackground(gfx, x, y, w, h);
        gfx.fill(x, y, x + w, y + h, 0x66000000);
        gfx.fill(x, y, x + w, y + 1, 0xFF5A5A5A);
        gfx.fill(x, y + h - 1, x + w, y + h, 0xFF3A3A3A);
        gfx.fill(x, y, x + 1, y + h, 0xFF5A5A5A);
        gfx.fill(x + w - 1, y, x + w, y + h, 0xFF3A3A3A);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        super.extractBackground(gfx, mouseX, mouseY, delta);
        int rows = rowsVisible();
        int listX = 14;
        int listY = 48;
        int listH = rows * 21 + 6;

        gfx.fill(0, 0, this.width, 43, 0x70000000);
        gfx.fill(0, 42, this.width, 43, 0xFF4A4A4A);

        if (showPacksTab) {
            drawPanel(gfx, listX, listY, this.width - 28, listH);
        } else {
            int listW = Math.min(200, Math.max(150, this.width / 4));
            int blockRows = Math.max(4, (this.height - 114) / 21);
            int listBottom = 70 + blockRows * 21 + 26;
            drawPanel(gfx, listX, 70, listW, blockRows * 21 + 6);

            int rx = listX + listW + 14;
            int rightW = Math.max(330, this.width - rx - 14);
            drawPanel(gfx, rx - 4, listY - 2, rightW + 4, AutoCTMPreviewRenderer.HEIGHT + 6);
            int cy = listY + AutoCTMPreviewRenderer.HEIGHT + 10;
            int botH = Math.max(116, listBottom - cy);
            drawPanel(gfx, rx - 4, cy, rightW + 4, botH);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        super.extractRenderState(gfx, mouseX, mouseY, delta);
        gfx.centeredText(this.font, this.title, this.width / 2, 6, 0xFFFFFFFF);
        if (exportNotice != null && System.currentTimeMillis() < exportNoticeUntil) {
            gfx.centeredText(this.font, Component.literal(exportNotice), this.width / 2, this.height - 24, 0xFF80FF90);
        }
        if (AutoCTMPackGenerator.getLastMaxResolution() > 64) {
            String warn = "heads up: " + AutoCTMPackGenerator.getLastMaxResolution() + "x textures detected, 64x or lower works best";
            gfx.centeredText(this.font, Component.literal(warn), this.width / 2, this.height - 13, 0xFFFFB84D);
        }

        int rows = rowsVisible();
        int navY = 48 + rows * 21 + 12;

        if (showPacksTab) {
            int total = AutoCTMPackGenerator.getLastSeenPackIds().size();
            int maxPackOff = Math.max(0, total - rows);
            int pages = Math.max(1, (total + rows - 1) / rows);
            int curPage = (packScroll >= maxPackOff) ? pages : Math.min(pages, (packScroll / rows) + 1);
            gfx.text(this.font, "Page " + curPage + "/" + pages, 134, navY, 0xFFCCCCCC);
            return;
        }

        if (rules != null) {
            int blockRows = Math.max(4, (this.height - 114) / 21);
            int bNavY = 70 + blockRows * 21 + 12;
            int total = displayBlocks.size();
            int maxOff = Math.max(0, total - blockRows);
            int pages = Math.max(1, (total + blockRows - 1) / blockRows);
            int curPage = (scrollOffset >= maxOff) ? pages : Math.min(pages, (scrollOffset / blockRows) + 1);
            gfx.text(this.font, "Page " + curPage + "/" + pages, 128, bNavY, 0xFFCCCCCC);
            if (displayBlocks.isEmpty()) {
                gfx.text(this.font, "No matching blocks", 24, 82, 0xFF9AA3B2);
                return;
            }

            int listW = Math.min(200, Math.max(150, this.width / 4));
            int rx = 14 + listW + 14;
            int rightW = Math.max(330, this.width - rx - 14);
            AutoCTMRules.BlockRule[] trio = getTrio();

            gfx.blit(
                    AutoCTMPreviewRenderer.PREVIEW_TEX_ID,
                    rx, 49, rx + AutoCTMPreviewRenderer.WIDTH, 49 + AutoCTMPreviewRenderer.HEIGHT,
                    0.0f, 1.0f, 0.0f, 1.0f
            );
            gfx.text(this.font, "Drag 3D preview to rotate", rx + 4, 49 + AutoCTMPreviewRenderer.HEIGHT - 11, 0xFF8892A4);

            int tx = rx + AutoCTMPreviewRenderer.WIDTH + 10;
            if (tx + 90 < this.width) {
                gfx.text(this.font, "Source (A): " + trio[0].block().replace("minecraft:", ""), tx, 54, 0xFF9EE09E);
                gfx.text(this.font, "Target (B): " + trio[1].block().replace("minecraft:", ""), tx, 68, 0xFF8CE0FF);
                gfx.text(this.font, "Target (C): " + trio[2].block().replace("minecraft:", ""), tx, 82, 0xFFFFD580);
                gfx.text(this.font, "Pattern: " + trio[0].archetype(), tx, 102, 0xFFB5BCCB);
                gfx.text(this.font, "Priority: " + trio[0].priority(), tx, 116, 0xFFB5BCCB);
                gfx.text(this.font, "Faces: " + (trio[0].faces() == null ? "all" : trio[0].faces()), tx, 130, 0xFFB5BCCB);
            }

            int pBtnW = Math.min(92, Math.max(64, (rightW - AutoCTMPreviewRenderer.WIDTH - 120) / 2));
            int pGridX = rx + rightW - (pBtnW * 2 + 4) - 6;
            if (pGridX >= rx + AutoCTMPreviewRenderer.WIDTH + 90) {
                gfx.text(this.font, "Preview & Pair", pGridX, 54, 0xFFD0D7E2);
            }

            int cy = 48 + AutoCTMPreviewRenderer.HEIGHT + 12;
            int colW = (rightW - 22) / 2;
            int col1X = rx + 4;
            int col2X = col1X + colW + 14;
            gfx.text(this.font, "Selected Block", col1X, cy + 4, 0xFFD0D7E2);
            gfx.text(this.font, "Overlay Styles & Global", col2X, cy + 4, 0xFFD0D7E2);
        }
    }
}
