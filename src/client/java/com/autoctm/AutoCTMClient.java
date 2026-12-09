package com.autoctm;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AutoCTMClient implements ClientModInitializer {
    public static final String MOD_ID = "autoctm";
    public static final Logger LOGGER = LoggerFactory.getLogger("AutoCTM");

    @Override
    public void onInitializeClient() {
        LOGGER.info("AutoCTM initialized — procedural Continuity overlays will generate on resource reload.");
    }
}
