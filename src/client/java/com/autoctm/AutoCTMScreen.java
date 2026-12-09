package com.autoctm;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Map;

public class AutoCTMScreen extends Screen {
    private final Screen parent;
    private final AutoCTMConfig cfg = AutoCTMConfig.get();
    private AutoCTMRules rules;
    private List<AutoCTMRules.BlockRule> displayBlocks = List.of();
    private Map<String, List<AutoCTMRules.BlockRule>> targetsMap;
    private int selectedIdx = 0;
    private int targetBIdx = 0;
    private int targetCIdx = 1;
    private int scrollOffset = 0;
    private boolean previewSupported = true;
    private boolean showPacksTab = false;
    private int packScroll = 0;
    private static final int ROWS_VISIBLE = 9;

    public AutoCTMScreen(Screen parent) {
        super(Component.literal("AutoCTM Configuration & Multi-Block Displayer"));
        this.parent = parent;
        reloadRulePreview();
    }

    private void reloadRulePreview() {
        try {
            this.rules = AutoCTMRules.loadForUi(cfg);
            this.displayBlocks = rules.blocks.stream().filter(r -> !r.targetOnly()).toList();
            this.targetsMap = rules.computeTargets(cfg);
            refreshPreviewTexture();
        } catch (Exception e) {
            AutoCTMClient.LOGGER.error("Failed to load AutoCTM rules for UI", e);
        }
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
        AutoCTMPreviewRenderer.renderMultiBlock(trio[0], trio[1], trio[2], previewSupported, ab, bc, ac);
    }

    @Override
    protected void init() {
        clearWidgets();
        int topY = 26;
        addRenderableWidget(Button.builder(
                Component.literal("AutoCTM: " + (cfg.enabled ? "ON" : "OFF")),
                b -> {
                    cfg.enabled = !cfg.enabled;
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    init();
                }
        ).bounds(14, topY, 105, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal("Animated: " + (cfg.animatedOverlays ? "ON" : "OFF")),
                b -> {
                    cfg.animatedOverlays = !cfg.animatedOverlays;
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    init();
                }
        ).bounds(124, topY, 105, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal("Regenerate All"),
                b -> {
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    Minecraft.getInstance().reloadResourcePacks();
                }
        ).bounds(234, topY, 96, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal(showPacksTab ? "View: Packs" : "View: Blocks"),
                b -> {
                    showPacksTab = !showPacksTab;
                    init();
                }
        ).bounds(334, topY, 84, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal("Glass: " + (cfg.connectedGlass ? "ON" : "OFF")),
                b -> {
                    cfg.connectedGlass = !cfg.connectedGlass;
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    init();
                }
        ).bounds(422, topY, 72, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal("Grad: " + (cfg.glassGradients ? "ON" : "OFF")),
                b -> {
                    cfg.glassGradients = !cfg.glassGradients;
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    init();
                }
        ).bounds(498, topY, 68, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal("Done"),
                b -> this.onClose()
        ).bounds(this.width - 74, topY, 60, 20).build());

        if (showPacksTab) {
            List<String> packs = AutoCTMPackGenerator.getLastSeenPackIds();
            int listX = 14;
            int listY = 56;
            int listW = this.width - 28;
            for (int r = 0; r < ROWS_VISIBLE; r++) {
                int idx = packScroll + r;
                if (idx >= packs.size()) break;
                String pid = packs.get(idx);
                boolean excl = cfg.excludedPacks.contains(pid);
                String label = (excl ? "[EXCLUDED] " : "[INCLUDED] ") + pid;
                addRenderableWidget(Button.builder(Component.literal(label), b -> {
                    if (excl) cfg.excludedPacks.remove(pid);
                    else cfg.excludedPacks.add(pid);
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    init();
                }).bounds(listX, listY + r * 21, listW, 19).build());
            }
            addRenderableWidget(Button.builder(Component.literal("▲"), b -> {
                if (packScroll > 0) { packScroll = Math.max(0, packScroll - 4); init(); }
            }).bounds(listX, listY + ROWS_VISIBLE * 21 + 4, 40, 18).build());
            addRenderableWidget(Button.builder(Component.literal("▼"), b -> {
                if (packScroll + ROWS_VISIBLE < packs.size()) { packScroll = Math.min(packs.size() - ROWS_VISIBLE, packScroll + 4); init(); }
            }).bounds(listX + 46, listY + ROWS_VISIBLE * 21 + 4, 40, 18).build());
            return;
        }

        if (rules == null || displayBlocks.isEmpty()) return;

        int listX = 14;
        int listY = 56;
        int listW = Math.min(200, this.width / 2 - 20);
        for (int r = 0; r < ROWS_VISIBLE; r++) {
            int idx = scrollOffset + r;
            if (idx >= displayBlocks.size()) break;
            AutoCTMRules.BlockRule br = displayBlocks.get(idx);
            String shortName = br.block().replace("minecraft:", "");
            boolean dis = cfg.disabledBlocks.contains(br.block());
            String label = (idx == selectedIdx ? "> " : "") + shortName + " [" + br.priority() + "]" + (dis ? " (OFF)" : "");
            final int pick = idx;
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                selectedIdx = pick;
                targetBIdx = 0;
                targetCIdx = 1;
                refreshPreviewTexture();
                init();
            }).bounds(listX, listY + r * 21, listW, 19).build());
        }

        addRenderableWidget(Button.builder(Component.literal("▲"), b -> {
            if (scrollOffset > 0) {
                scrollOffset = Math.max(0, scrollOffset - 4);
                init();
            }
        }).bounds(listX, listY + ROWS_VISIBLE * 21 + 4, 40, 18).build());

        addRenderableWidget(Button.builder(Component.literal("▼"), b -> {
            if (scrollOffset + ROWS_VISIBLE < displayBlocks.size()) {
                scrollOffset = Math.min(displayBlocks.size() - ROWS_VISIBLE, scrollOffset + 4);
                init();
            }
        }).bounds(listX + 46, listY + ROWS_VISIBLE * 21 + 4, 40, 18).build());

        int rx = listX + listW + 16;
        AutoCTMRules.BlockRule sel = displayBlocks.get(Math.min(selectedIdx, displayBlocks.size() - 1));
        boolean selDisabled = cfg.disabledBlocks.contains(sel.block());

        addRenderableWidget(Button.builder(
                Component.literal(selDisabled ? "Enable" : "Disable"),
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
                }
        ).bounds(rx, 212, 74, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Prio -10"), b -> {
            cfg.priorityOverrides.put(sel.block(), sel.priority() - 10);
            cfg.save();
            AutoCTMPackGenerator.clearCache();
            reloadRulePreview();
            init();
        }).bounds(rx + 78, 212, 66, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Prio +10"), b -> {
            cfg.priorityOverrides.put(sel.block(), sel.priority() + 10);
            cfg.save();
            AutoCTMPackGenerator.clearCache();
            reloadRulePreview();
            init();
        }).bounds(rx + 148, 212, 66, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Regen Block"), b -> {
            cfg.save();
            AutoCTMPackGenerator.clearCache();
            Minecraft.getInstance().reloadResourcePacks();
        }).bounds(rx, 236, 86, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Cycle B/C"), b -> {
            targetBIdx++;
            targetCIdx++;
            refreshPreviewTexture();
            init();
        }).bounds(rx + 90, 236, 68, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal(previewSupported ? "Supported" : "Open Air"),
                b -> {
                    previewSupported = !previewSupported;
                    refreshPreviewTexture();
                    init();
                }
        ).bounds(rx + 162, 236, 68, 20).build());

        final String[] styles = {
                "rug_fringe", "wool_weave", "clustered",
                "powder_scatter", "sand", "scatter",
                "organic_overhang", "veins", "stone_chip",
                "brick_large", "brick_small", "plank_stagger"
        };
        addRenderableWidget(Button.builder(
                Component.literal("Style: " + sel.archetype()),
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
                }
        ).bounds(rx, 260, 126, 20).build());

        final String[] woolStyles = {"rug_fringe", "wool_weave", "clustered"};
        addRenderableWidget(Button.builder(
                Component.literal("Wool: " + cfg.woolStyle),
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
                }
        ).bounds(rx + 130, 260, 100, 20).build());

        final String[] sandStyles = {"powder_scatter", "sand", "scatter"};
        addRenderableWidget(Button.builder(
                Component.literal("Sand: " + cfg.sandStyle),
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
                }
        ).bounds(rx, 284, 126, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal("Slabs/Stairs: " + (cfg.enableSlabsAndStairs ? "ON" : "OFF")),
                b -> {
                    cfg.enableSlabsAndStairs = !cfg.enableSlabsAndStairs;
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                }
        ).bounds(rx + 130, 284, 114, 20).build());

        AutoCTMRules.BlockRule[] trio = getTrio();
        String pairKey = trio[0].block() + "->" + trio[1].block();
        boolean pairOff = cfg.disabledPairs.contains(pairKey);
        addRenderableWidget(Button.builder(
                Component.literal("A->B: " + (pairOff ? "OFF" : "ON")),
                b -> {
                    if (pairOff) cfg.disabledPairs.remove(pairKey);
                    else cfg.disabledPairs.add(pairKey);
                    cfg.save();
                    AutoCTMPackGenerator.clearCache();
                    reloadRulePreview();
                    init();
                }
        ).bounds(rx, 308, 126, 20).build());

        addRenderableWidget(Button.builder(
                Component.literal("Reset Block"),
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
                }
        ).bounds(rx + 130, 308, 114, 20).build());
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        super.extractRenderState(gfx, mouseX, mouseY, delta);
        gfx.centeredText(this.font, this.title, this.width / 2, 10, 0xFFFFFFFF);
        if (AutoCTMPackGenerator.getLastMaxResolution() > 64) {
            String warn = "heads up: " + AutoCTMPackGenerator.getLastMaxResolution() + "x textures detected, 64x or lower works best";
            gfx.centeredText(this.font, Component.literal(warn), this.width / 2, this.height - 16, 0xFFFFB84D);
        }

        if (!showPacksTab && rules != null && !rules.blocks.isEmpty()) {
            int listW = Math.min(200, this.width / 2 - 20);
            int rx = 14 + listW + 16;
            AutoCTMRules.BlockRule[] trio = getTrio();

            gfx.blit(
                    AutoCTMPreviewRenderer.PREVIEW_TEX_ID,
                    rx, 56, rx + AutoCTMPreviewRenderer.WIDTH, 56 + AutoCTMPreviewRenderer.HEIGHT,
                    0.0f, 1.0f, 0.0f, 1.0f
            );

            int tx = rx + AutoCTMPreviewRenderer.WIDTH + 10;
            if (tx + 90 < this.width) {
                gfx.text(this.font, "A: " + trio[0].block().replace("minecraft:", ""), tx, 62, 0xFF9EE09E);
                gfx.text(this.font, "B: " + trio[1].block().replace("minecraft:", ""), tx, 76, 0xFF8CE0FF);
                gfx.text(this.font, "C: " + trio[2].block().replace("minecraft:", ""), tx, 90, 0xFFFFD580);
                gfx.text(this.font, "Arch: " + trio[0].archetype(), tx, 110, 0xFFB5BCCB);
                gfx.text(this.font, "Prio: " + trio[0].priority(), tx, 124, 0xFFB5BCCB);
                gfx.text(this.font, "Faces: " + (trio[0].faces() == null ? "all" : trio[0].faces()), tx, 138, 0xFFB5BCCB);
            }
        }
    }
}
