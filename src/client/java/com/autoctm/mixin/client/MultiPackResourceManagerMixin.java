package com.autoctm.mixin.client;

import com.autoctm.AutoCTMPackGenerator;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.ArrayList;
import java.util.List;

@Mixin(MultiPackResourceManager.class)
public class MultiPackResourceManagerMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static List<PackResources> autoctm$injectVirtualPack(List<PackResources> packs, PackType type) {
        if (type != PackType.CLIENT_RESOURCES || packs == null || packs.isEmpty()) {
            return packs;
        }
        PackResources generated = AutoCTMPackGenerator.generateAndOpen(packs);
        if (generated == null) {
            return packs;
        }
        List<PackResources> out = new ArrayList<>(packs.size() + 1);
        out.addAll(packs);
        out.add(generated);
        return out;
    }
}
