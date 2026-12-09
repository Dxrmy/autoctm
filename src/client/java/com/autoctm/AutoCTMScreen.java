package com.autoctm;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public class AutoCTMScreen extends Screen {
    private enum Page {
        BLOCKS("Blocks"),
        GENERAL("General"),
        PACKS("Packs");

        final String label;
        Page(String label) { this.label = label; }
    }

    private final Screen parent;
    private final AutoCTMConfig cfg = AutoCTMConfig.get();
    private AutoCTMRules rules;
    private List<AutoCTMRules.BlockRule> allDisplayBlocks = List.of();
    private List<AutoCTMRules.BlockRule> displayBlocks = List.of();
    private Map<String, List<AutoCTMRules.BlockRule>> targetsMap;

    private Page page = Page.BLOCKS;
    private String searchQuery = "";
    private EditBox searchBox;
    private int selectedIdx = 0;
    private int targetBIdx = 0;
    private int targetCIdx = 1;
    private int scrollOffset = 0;
    private int packScroll = 0;
    private boolean previewSupported = true;

    private double previewYaw = 45.0;
    private double previewPitch = 35.26;
    private boolean draggingPreview = false;
    private int previewBoxX, previewBoxY, previewBoxW, previewBoxH;
    private String exportNotice = null;
    private long exportNoticeUntil = 0L;

    public AutoCTMScreen(Screen parent) {
        super(Component.literal("AutoCTM"));
        this.parent = parent;
        reloadRulePreview();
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

    private int blockRowsVisible() {
        return Math.max(4, (this.height - 102) / 19);
    }

    private int packRowsVisible() {
        return Math.max(4, (this.height - 82) / 19);
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();

        int leftW = Math.min(220, Math.max(170, this.width / 2 - 36));
        int leftX = Math.max(18, this.width / 4 - leftW / 2);
        int h = 17;
        int step = 19;
        int y = 24;

        addRenderableWidget(
                CycleButton.<Page>builder(p -> Component.literal(p.label))
                        .withValues(Page.values())
                        .withInitialValue(this.page)
                        .withTooltip(p -> Tooltip.create(Component.literal("Switch between Block list, General settings, and Resource Packs.")))
                        .create(leftX, y, leftW, h, Component.literal("Page"), (btn, val) -> {
                            this.page = val;
                            init();
                        })
        );
        y += step + 3;

        if (page == Page.GENERAL) {
            addRenderableWidget(CycleButton.onOffBuilder(cfg.enabled)
                    .withTooltip(v -> Tooltip.create(Component.literal("Turn all AutoCTM overlays on or off.")))
                    .create(leftX, y, leftW, h, Component.literal("AutoCTM"), (b, v) -> { cfg.enabled = v; cfg.save(); AutoCTMPackGenerator.clearCache(); }));
            y += step;

            addRenderableWidget(CycleButton.onOffBuilder(cfg.animatedOverlays)
                    .withTooltip(v -> Tooltip.create(Component.literal("Keep animated textures (like magma) animated.")))
                    .create(leftX, y, leftW, h, Component.literal("Animations"), (b, v) -> { cfg.animatedOverlays = v; cfg.save(); AutoCTMPackGenerator.clearCache(); }));
            y += step;

            addRenderableWidget(CycleButton.onOffBuilder(cfg.connectedGlass)
                    .withTooltip(v -> Tooltip.create(Component.literal("Connect glass blocks seamlessly.")))
                    .create(leftX, y, leftW, h, Component.literal("Connected Glass"), (b, v) -> { cfg.connectedGlass = v; cfg.save(); AutoCTMPackGenerator.clearCache(); }));
            y += step;

            addRenderableWidget(CycleButton.onOffBuilder(cfg.glassGradients)
                    .withTooltip(v -> Tooltip.create(Component.literal("Fade stained glass colors into neighboring glass.")))
                    .create(leftX, y, leftW, h, Component.literal("Glass Fade"), (b, v) -> { cfg.glassGradients = v; cfg.save(); AutoCTMPackGenerator.clearCache(); }));
            y += step;

            addRenderableWidget(CycleButton.onOffBuilder(cfg.enableSlabsAndStairs)
                    .withTooltip(v -> Tooltip.create(Component.literal("Allow overlays onto matching slabs and stairs.")))
                    .create(leftX, y, leftW, h, Component.literal("Slabs & Stairs"), (b, v) -> { cfg.enableSlabsAndStairs = v; cfg.save(); AutoCTMPackGenerator.clearCache(); reloadRulePreview(); }));
            y += step;

            addRenderableWidget(CycleButton.onOffBuilder(cfg.autoDiscoverModded)
                    .withTooltip(v -> Tooltip.create(Component.literal("Auto-discover solid modded blocks by SoundType and ID.")))
                    .create(leftX, y, leftW, h, Component.literal("Auto-Mod"), (b, v) -> { cfg.autoDiscoverModded = v; cfg.save(); AutoCTMPackGenerator.clearCache(); reloadRulePreview(); }));
            y += step;

            addRenderableWidget(CycleButton.onOffBuilder(cfg.respectExistingCtm)
                    .withTooltip(v -> Tooltip.create(Component.literal("Skip blocks already styled by hand-drawn CTM or Fusion packs.")))
                    .create(leftX, y, leftW, h, Component.literal("Respect CTM"), (b, v) -> { cfg.respectExistingCtm = v; cfg.save(); AutoCTMPackGenerator.clearCache(); }));
            y += step;

            addRenderableWidget(CycleButton.<Boolean>builder(v -> Component.literal(v ? "Before Menu" : "Main Menu"))
                    .withValues(Boolean.FALSE, Boolean.TRUE)
                    .withInitialValue(cfg.generateOnBoot)
                    .withTooltip(v -> Tooltip.create(Component.literal("Main Menu builds after startup; Before Menu builds during boot.")))
                    .create(leftX, y, leftW, h, Component.literal("Boot"), (b, v) -> { cfg.generateOnBoot = v; cfg.save(); }));
            y += step;

            addRenderableWidget(CycleButton.<String>builder(Component::literal)
                    .withValues("rug_fringe", "wool_weave", "clustered")
                    .withInitialValue(cfg.woolStyle)
                    .withTooltip(v -> Tooltip.create(Component.literal("Global edge style for wool and carpet blocks.")))
                    .create(leftX, y, leftW, h, Component.literal("Wool"), (b, v) -> { cfg.woolStyle = v; cfg.save(); AutoCTMPackGenerator.clearCache(); reloadRulePreview(); }));
            y += step;

            addRenderableWidget(CycleButton.<String>builder(Component::literal)
                    .withValues("powder_scatter", "sand", "scatter")
                    .withInitialValue(cfg.sandStyle)
                    .withTooltip(v -> Tooltip.create(Component.literal("Global edge style for concrete powder blocks.")))
                    .create(leftX, y, leftW, h, Component.literal("Powder"), (b, v) -> { cfg.sandStyle = v; cfg.save(); AutoCTMPackGenerator.clearCache(); reloadRulePreview(); }));
            y += step;

            double normDist = Math.max(0.0, Math.min(1.0, (cfg.overlayDistance - 0.4) / 3.1));
            AbstractSliderButton distSlider = new AbstractSliderButton(leftX, y, leftW, h,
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
                public void onRelease(double mouseX, double mouseY) {
                    super.onRelease(mouseX, mouseY);
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    refreshPreviewTexture();
                }
            };
            distSlider.setTooltip(Tooltip.create(Component.literal("Adjust how far overlays reach across adjacent blocks (0.40x to 3.50x).")));
            addRenderableWidget(distSlider);
            y += step + 2;

            int halfW = (leftW - 4) / 2;
            tipBtn(leftX, y, halfW, h,
                    "Preset: " + currentPresetName(),
                    "Cycle Subtle (0.65x), Default (1.00x), and Overgrown (1.55x).",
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
            tipBtn(leftX + halfW + 4, y, halfW, h,
                    "Export Pack",
                    "Export generated pack to .minecraft/resourcepacks/AutoCTM-Export.zip.",
                    b -> {
                        Path out = AutoCTMPackGenerator.exportLatestPack();
                        exportNotice = out != null
                                ? "Exported: resourcepacks/" + out.getFileName()
                                : "Build overlays first (click Save & Apply or return to Title Screen).";
                        exportNoticeUntil = System.currentTimeMillis() + 4500L;
                    });
        } else if (page == Page.PACKS) {
            List<String> packs = AutoCTMPackGenerator.getLastSeenPackIds();
            int pRows = packRowsVisible();
            int maxPackOff = Math.max(0, packs.size() - pRows);
            if (packScroll > maxPackOff) packScroll = maxPackOff;
            for (int r = 0; r < pRows; r++) {
                int idx = packScroll + r;
                if (idx >= packs.size()) break;
                String pid = packs.get(idx);
                boolean excl = cfg.excludedPacks.contains(pid);
                String label = (excl ? "[OFF] " : "[ON] ") + pid;
                tipBtn(leftX, y + r * step, leftW, h, label,
                        "Click to include or exclude this resource pack.",
                        b -> {
                            if (excl) cfg.excludedPacks.remove(pid);
                            else cfg.excludedPacks.add(pid);
                            cfg.save();
                            AutoCTMPackGenerator.clearCache();
                            init();
                        });
            }
            int navY = y + pRows * step + 2;
            tipBtn(leftX, navY, 50, h, "< Prev", "Previous page of packs.", b -> {
                if (packScroll > 0) { packScroll = Math.max(0, packScroll - pRows); init(); }
            });
            tipBtn(leftX + 54, navY, 50, h, "Next >", "Next page of packs.", b -> {
                if (packScroll < maxPackOff) { packScroll = Math.min(maxPackOff, packScroll + pRows); init(); }
            });
        } else if (rules != null) {
            searchBox = new EditBox(this.font, leftX, y, leftW, h, Component.literal("Search blocks"));
            searchBox.setHint(Component.literal("Search blocks..."));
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
            y += step + 2;

            int bRows = blockRowsVisible();
            int maxOff = Math.max(0, displayBlocks.size() - bRows);
            if (scrollOffset > maxOff) scrollOffset = maxOff;

            for (int r = 0; r < bRows; r++) {
                int idx = scrollOffset + r;
                if (idx >= displayBlocks.size()) break;
                AutoCTMRules.BlockRule br = displayBlocks.get(idx);
                String shortName = br.block().replace("minecraft:", "");
                boolean dis = cfg.disabledBlocks.contains(br.block());
                String label = (idx == selectedIdx ? "> " : "") + shortName + " [" + br.priority() + "]" + (dis ? " (OFF)" : "");
                final int pick = idx;
                tipBtn(leftX, y + r * step, leftW, h, label,
                        "Select " + shortName + " to preview and edit its rules.",
                        b -> {
                            selectedIdx = pick;
                            targetBIdx = 0;
                            targetCIdx = 1;
                            refreshPreviewTexture();
                            init();
                        });
            }
            int navY = y + bRows * step + 2;
            tipBtn(leftX, navY, 50, h, "< Prev", "Previous page of blocks.", b -> {
                if (scrollOffset > 0) { scrollOffset = Math.max(0, scrollOffset - bRows); init(); }
            });
            tipBtn(leftX + 54, navY, 50, h, "Next >", "Next page of blocks.", b -> {
                if (scrollOffset < maxOff) { scrollOffset = Math.min(maxOff, scrollOffset + bRows); init(); }
            });
        }

        // Right side: open 3D preview + compact 2-column block controls underneath (3D Skin Layers / VoxelArmor style)
        int rightStart = this.width / 2 + 12;
        int availRight = this.width - rightStart - 20;
        if (rules != null && !displayBlocks.isEmpty() && availRight >= 140) {
            int pw = Math.min(210, availRight);
            int px = rightStart + (availRight - pw) / 2;
            int ph = Math.max(110, Math.min(164, this.height - 178));
            int py = 26;
            previewBoxX = px;
            previewBoxY = py;
            previewBoxW = pw;
            previewBoxH = ph;

            AutoCTMRules.BlockRule sel = displayBlocks.get(Math.min(selectedIdx, displayBlocks.size() - 1));
            AutoCTMRules.BlockRule[] trio = getTrio();
            String pairKey = trio[0].block() + "->" + trio[1].block();
            boolean selDisabled = cfg.disabledBlocks.contains(sel.block());
            boolean pairOff = cfg.disabledPairs.contains(pairKey);

            int halfW = (pw - 4) / 2;
            int ry = py + ph + 36;

            tipBtn(px, ry, halfW, h, "Next Target", "Cycle target blocks (B and C) in the preview.", b -> {
                targetBIdx++;
                targetCIdx++;
                refreshPreviewTexture();
                init();
            });
            tipBtn(px + halfW + 4, ry, halfW, h, previewSupported ? "Floor: ON" : "Floor: OFF", "Toggle ground blocks under the preview.", b -> {
                previewSupported = !previewSupported;
                refreshPreviewTexture();
                init();
            });
            ry += step;

            tipBtn(px, ry, halfW, h, selDisabled ? "Block: OFF" : "Block: ON", "Enable or disable overlays for this block.", b -> {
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
            tipBtn(px + halfW + 4, ry, halfW, h, "Pair A->B: " + (pairOff ? "OFF" : "ON"), "Toggle just this A -> B overlay pair.", b -> {
                if (pairOff) cfg.disabledPairs.remove(pairKey);
                else cfg.disabledPairs.add(pairKey);
                cfg.save();
                AutoCTMPackGenerator.clearCache();
                reloadRulePreview();
                init();
            });
            ry += step;

            tipBtn(px, ry, halfW, h, "Priority -", "Lower priority so other blocks overlay onto it.", b -> {
                cfg.priorityOverrides.put(sel.block(), sel.priority() - 10);
                cfg.save();
                AutoCTMPackGenerator.clearCache();
                reloadRulePreview();
                init();
            });
            tipBtn(px + halfW + 4, ry, halfW, h, "Priority +", "Raise priority so it overlays onto more blocks.", b -> {
                cfg.priorityOverrides.put(sel.block(), sel.priority() + 10);
                cfg.save();
                AutoCTMPackGenerator.clearCache();
                reloadRulePreview();
                init();
            });
            ry += step;

            final String[] styles = {
                    "rug_fringe", "wool_weave", "clustered",
                    "powder_scatter", "sand", "scatter",
                    "organic_overhang", "veins", "stone_chip",
                    "brick_large", "brick_small", "plank_stagger"
            };
            tipBtn(px, ry, halfW, h, "Style: " + sel.archetype(), "Cycle edge pattern for this block.", b -> {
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
            tipBtn(px + halfW + 4, ry, halfW, h, "Reset Block", "Clear overrides for this block.", b -> {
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
        }

        // Vanilla bottom-center footer (Save & Apply + Done)
        int footY = this.height - 26;
        int footW = 104;
        int midX = this.width / 2;
        tipBtn(midX - footW - 6, footY, footW, 20, "Save & Apply", "Save settings, clear cache, and reload resources.", b -> {
            cfg.save();
            AutoCTMPackGenerator.clearCache();
            Minecraft.getInstance().reloadResourcePacks();
        });
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
                .bounds(midX + 6, footY, footW, 20).build());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (rules != null && !displayBlocks.isEmpty() && previewBoxW > 0) {
            if (mouseX >= previewBoxX && mouseX <= previewBoxX + previewBoxW
                    && mouseY >= previewBoxY && mouseY <= previewBoxY + previewBoxH) {
                draggingPreview = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingPreview) {
            previewYaw = (previewYaw - dragX * 0.8) % 360.0;
            previewPitch = Math.max(-85.0, Math.min(85.0, previewPitch + dragY * 0.8));
            refreshPreviewTexture();
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingPreview) {
            draggingPreview = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        int step = (int) -Math.signum(scrollY) * 2;
        if (step != 0 && mouseX < this.width / 2.0) {
            if (page == Page.PACKS) {
                int pRows = packRowsVisible();
                int maxOff = Math.max(0, AutoCTMPackGenerator.getLastSeenPackIds().size() - pRows);
                packScroll = Math.max(0, Math.min(maxOff, packScroll + step));
                init();
                return true;
            } else if (page == Page.BLOCKS && !displayBlocks.isEmpty()) {
                int bRows = blockRowsVisible();
                int maxOff = Math.max(0, displayBlocks.size() - bRows);
                scrollOffset = Math.max(0, Math.min(maxOff, scrollOffset + step));
                init();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollY);
    }

    @Override
    public void onClose() {
        cfg.save();
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float delta) {
        this.renderBackground(gfx);
        super.render(gfx, mouseX, mouseY, delta);
        gfx.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFFFFFFF);

        if (exportNotice != null && System.currentTimeMillis() < exportNoticeUntil) {
            gfx.drawCenteredString(this.font, Component.literal(exportNotice), this.width / 2, this.height - 38, 0xFF80FF90);
        } else if (AutoCTMPackGenerator.getLastMaxResolution() > 64) {
            String warn = "heads up: " + AutoCTMPackGenerator.getLastMaxResolution() + "x textures detected, 64x or lower works best";
            gfx.drawCenteredString(this.font, Component.literal(warn), this.width / 2, this.height - 38, 0xFFFFB84D);
        }

        int leftW = Math.min(220, Math.max(170, this.width / 2 - 36));
        int leftX = Math.max(18, this.width / 4 - leftW / 2);
        if (page == Page.PACKS) {
            int pRows = packRowsVisible();
            int total = AutoCTMPackGenerator.getLastSeenPackIds().size();
            int maxPackOff = Math.max(0, total - pRows);
            int pages = Math.max(1, (total + pRows - 1) / pRows);
            int curPage = (packScroll >= maxPackOff) ? pages : Math.min(pages, (packScroll / pRows) + 1);
            gfx.drawString(this.font, "Page " + curPage + "/" + pages, leftX + 110, 24 + 22 + pRows * 19 + 6, 0xFFCCCCCC);
        } else if (page == Page.BLOCKS && rules != null) {
            int bRows = blockRowsVisible();
            int total = displayBlocks.size();
            int maxOff = Math.max(0, total - bRows);
            int pages = Math.max(1, (total + bRows - 1) / bRows);
            int curPage = (scrollOffset >= maxOff) ? pages : Math.min(pages, (scrollOffset / bRows) + 1);
            gfx.drawString(this.font, "Page " + curPage + "/" + pages, leftX + 110, 24 + 22 + 21 + bRows * 19 + 6, 0xFFCCCCCC);
            if (displayBlocks.isEmpty()) {
                gfx.drawString(this.font, "No matching blocks", leftX + 6, 74, 0xFF9AA3B2);
            }
        }

        if (rules != null && !displayBlocks.isEmpty() && previewBoxW > 0) {
            gfx.fill(previewBoxX - 1, previewBoxY - 1, previewBoxX + previewBoxW + 1, previewBoxY + previewBoxH + 1, 0xFF3A3E48);
            gfx.blit(
                    AutoCTMPreviewRenderer.PREVIEW_TEX_ID,
                    previewBoxX, previewBoxY, 0.0f, 0.0f,
                    previewBoxW, previewBoxH, previewBoxW, previewBoxH
            );
            AutoCTMRules.BlockRule[] trio = getTrio();
            String aName = trio[0].block().replace("minecraft:", "");
            String bName = trio[1].block().replace("minecraft:", "");
            String cName = trio[2].block().replace("minecraft:", "");
            int infoY = previewBoxY + previewBoxH + 5;
            gfx.drawString(this.font, "A: " + aName + "  [" + trio[0].priority() + "]", previewBoxX, infoY, 0xFF9EE09E);
            gfx.drawString(this.font, "B: " + bName + "   C: " + cName, previewBoxX, infoY + 11, 0xFF8CE0FF);
            gfx.drawString(this.font, trio[0].archetype() + "  (drag preview to rotate)", previewBoxX, infoY + 22, 0xFF8892A4);
        }
    }
}
