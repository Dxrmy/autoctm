package com.autoctm;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(value = AutoCTMClient.MOD_ID, dist = Dist.CLIENT)
public class AutoCTMClient {
    public static final String MOD_ID = "autoctm";
    public static final Logger LOGGER = LoggerFactory.getLogger("AutoCTM");

    public AutoCTMClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mc, parent) -> new AutoCTMScreen(parent));
        LOGGER.info("autoctm (neoforge) ready, overlays will build on resource reload.");
    }
}
