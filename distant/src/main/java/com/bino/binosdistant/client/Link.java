package com.bino.binosdistant.client;

import com.bino.binosdistant.BinosDistant;
import com.mojang.blaze3d.vertex.BufferBuilder;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Method;

// Conversa com o Iris (shaderpack) e com o Natural+ sem depender deles. Se um deles mudar por dentro, avisa uma vez no log
// e o Distant+ segue sem aquela parte.
final class Link {
    private Link() {}

    private static boolean ready;
    private static Object irisApi, irisSettings;
    private static Method packInUse, shadowPass, blockIds, beginBlock, moodEnd;

    private static void init() {
        ready = true;
        try {
            Class<?> a = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            irisApi = a.getMethod("getInstance").invoke(null);
            packInUse = a.getMethod("isShaderPackInUse");
            shadowPass = a.getMethod("isRenderingShadowPass");
            Class<?> s = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings");
            irisSettings = s.getField("INSTANCE").get(null);
            blockIds = s.getMethod("getBlockStateIds");
            beginBlock = Class.forName("net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder")
                    .getMethod("beginBlock", int.class, byte.class, byte.class, int.class, int.class, int.class);
        } catch (ClassNotFoundException noIris) {
            if (irisApi != null) warn("o Iris", noIris);
        } catch (Throwable t) { warn("o Iris", t); }
        try {
            moodEnd = Class.forName("com.bino.binosnatural.client.AnimeSky").getMethod("hazeEnd");
        } catch (ClassNotFoundException noNatural) {
        } catch (Throwable t) { warn("o Natural+", t); }
    }

    private static <T> T call(Method m, Object on, T otherwise, Object... args) {
        if (!ready) init();
        if (m == null) return otherwise;
        try {
            @SuppressWarnings("unchecked") T r = (T) m.invoke(on, args);
            return r == null ? otherwise : r;
        } catch (Throwable t) {
            warn(m.getName(), t);
            return otherwise;
        }
    }

    private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void warn(String what, Throwable t) {
        if (WARNED.add(what)) BinosDistant.LOGGER.warn("Distant+: {} mudou por dentro; uma parte da integracao fica desligada", what, t);
    }

    static boolean pack() { if (!ready) init(); return call(packInUse, irisApi, false); }

    static boolean shadowPass() { if (!ready) init(); return call(shadowPass, irisApi, false); }

    /** os numeros que o shaderpack da a cada bloco; muda de objeto quando o pack e' trocado ou recarregado */
    static Object2IntMap<?> ids() { if (!ready) init(); return call(blockIds, irisSettings, null); }

    /** os proximos vertices sao deste bloco: o shaderpack da a eles o brilho, a sombra e a agua certos */
    static void block(BufferBuilder bb, BlockState state, Object2IntMap<?> ids) {
        call(beginBlock, bb, null, ids == null ? -1 : ids.getOrDefault((Object) state, -1), (byte) 0, (byte) 0, 0, 0, 0);
    }

    /** onde termina a nevoa do bioma no Natural+, em blocos (110 a 480); 0 = sem o ceu do Natural+ */
    static float moodEnd() { if (!ready) init(); return call(moodEnd, null, 0f); }
}
