package com.autoctm;

import com.autoctm.api.AutoCTMApi;
import com.autoctm.api.AutoCTMPlugin;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AutoCTMClient implements ClientModInitializer {
    public static final String MOD_ID = "autoctm";
    public static final Logger LOGGER = LoggerFactory.getLogger("AutoCTM");

    @Override
    public void onInitializeClient() {
        var plugins = FabricLoader.getInstance().getEntrypoints("autoctm", AutoCTMPlugin.class);
        for (AutoCTMPlugin plugin : plugins) {
            try {
                plugin.register(AutoCTMApi.registrar());
            } catch (Exception e) {
                LOGGER.error("Failed to invoke AutoCTMPlugin entrypoint {}", plugin.getClass().getName(), e);
            }
        }
        LOGGER.info("autoctm ready ({} plugin(s)), overlays will build on resource reload.", plugins.size());
    }
}
