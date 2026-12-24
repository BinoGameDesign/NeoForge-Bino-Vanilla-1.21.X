package com.bino.binosnatural.client.foliage;

import com.bino.binosnatural.BinosNatural;
import com.mojang.blaze3d.vertex.BufferBuilder;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.lang.reflect.Method;
import net.minecraft.world.level.block.state.BlockState;

// Folhagem com shaderpack, sem depender do Iris (24/12). Dizendo ao Iris "este pedaco e' grama baixa", o proprio
// shaderpack faz o vento, a luz e a sombra, igual as plantas do jogo. Se o Iris mudar por dentro: desenha sem o vento.
final class IrisTerrain {
    private IrisTerrain() {}

    private static boolean ready;
    private static Method begin, blockIds, shadowPass;
    private static Object settings, api;

    private static void init() {
        ready = true;
        try {
            Class<?> a = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            api = a.getMethod("getInstance").invoke(null);
            shadowPass = a.getMethod("isRenderingShadowPass");
            Class<?> s = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings");
            settings = s.getField("INSTANCE").get(null);
            blockIds = s.getMethod("getBlockStateIds");
            begin = Class.forName("net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder")
                    .getMethod("beginBlock", int.class, byte.class, byte.class, int.class, int.class, int.class);
        } catch (Throwable t) { warn(t); }
    }

    static boolean shadowPass() {
        if (!ready) init();
        if (shadowPass == null) return false;
        try { return (Boolean) shadowPass.invoke(api); } catch (Throwable t) { shadowPass = null; warn(t); return false; }
    }

    /** os proximos vertices sao deste bloco (x, y, z = canto do bloco dentro do pedaco) */
    static void block(BufferBuilder bb, BlockState state, int x, int y, int z) {
        if (!ready) init();
        if (begin == null) return;
        try {
            Object2IntMap<?> ids = (Object2IntMap<?>) blockIds.invoke(settings);
            begin.invoke(bb, ids == null ? -1 : ids.getOrDefault((Object) state, -1), (byte) 0, (byte) 0, x, y, z);
        } catch (Throwable t) { begin = null; warn(t); }
    }

    private static void warn(Throwable t) {
        BinosNatural.LOGGER.warn("Natural+: esta versao do Iris mudou por dentro; a folhagem pode ficar sem o vento do shaderpack", t);
    }
}
