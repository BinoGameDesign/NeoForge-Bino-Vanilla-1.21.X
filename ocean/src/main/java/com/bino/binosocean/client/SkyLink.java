package com.bino.binosocean.client;

import com.bino.binosocean.BinosOcean;
import net.minecraft.client.renderer.ShaderInstance;

import java.lang.reflect.Method;

// Com o Natural+ junto, o mar reflete o ceu de anime dele. Lido por reflexao: nenhum dos dois mods depende do outro.
final class SkyLink {
    private SkyLink() {}

    private static final Method MIRROR = find();

    private static Method find() {
        try { return Class.forName("com.bino.binosnatural.client.AnimeSky").getMethod("mirrorUniforms", ShaderInstance.class); }
        catch (ReflectiveOperationException e) { return null; }
    }

    static void apply(ShaderInstance s) {
        s.safeGetUniform("MirrorOn").set(0f);
        if (MIRROR == null) return;
        try { MIRROR.invoke(null, s); }
        catch (ReflectiveOperationException e) { BinosOcean.LOGGER.debug("Ceu do Natural+ nao respondeu", e); }
    }
}
