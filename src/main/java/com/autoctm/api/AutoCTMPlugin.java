package com.autoctm.api;

// optional fabric entrypoint for mods registering custom autoctm rules/overrides.
// hook it up in fabric.mod.json under "entrypoints": { "autoctm": ["..."] }.
@FunctionalInterface
public interface AutoCTMPlugin {
    void register(AutoCTMApi.Registrar registrar);
}
