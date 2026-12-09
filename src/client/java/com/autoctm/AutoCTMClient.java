package com.autoctm;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(AutoCTMClient.MOD_ID)
public class AutoCTMClient {
    public static final String MOD_ID = "autoctm";
    public static final Logger LOGGER = LoggerFactory.getLogger("AutoCTM");

    public AutoCTMClient() {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            ModLoadingContext.get().registerExtensionPoint(
                    ConfigScreenHandler.ConfigScreenFactory.class,
                    () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new AutoCTMScreen(parent))
            );
            LOGGER.info("autoctm (forge 1.20.1) ready, overlays will build on resource reload.");
        });
    }
}
