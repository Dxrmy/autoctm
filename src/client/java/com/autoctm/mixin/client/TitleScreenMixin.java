package com.autoctm.mixin.client;

import com.autoctm.AutoCTMPackGenerator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public class TitleScreenMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void autoctm$startBuildOnTitle(CallbackInfo ci) {
        AutoCTMPackGenerator.ensureBackgroundBuild();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void autoctm$renderStatusOverlay(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!AutoCTMPackGenerator.isGenerating()) return;
        Minecraft mc = Minecraft.getInstance();
        int sw = mc.getWindow().getGuiScaledWidth();
        int barW = Math.min(280, sw - 40);
        int x0 = (sw - barW) / 2;
        int y0 = 8;
        gfx.fill(x0 - 4, y0 - 2, x0 + barW + 4, y0 + 22, 0xCC10141A);
        gfx.fill(x0 - 4, y0 - 2, x0 + barW + 4, y0 - 1, 0xFF555555);
        gfx.fill(x0 - 4, y0 + 21, x0 + barW + 4, y0 + 22, 0xFF333333);
        int fillW = Math.max(2, Math.round(barW * AutoCTMPackGenerator.getProgress()));
        gfx.fill(x0, y0 + 13, x0 + barW, y0 + 18, 0xFF222832);
        gfx.fill(x0, y0 + 13, x0 + fillW, y0 + 18, 0xFF55D684);
        gfx.centeredText(mc.font, AutoCTMPackGenerator.getStatusText(), sw / 2, y0 + 2, 0xFFE6EDF3);
    }
}
