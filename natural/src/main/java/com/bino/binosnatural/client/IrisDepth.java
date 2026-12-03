package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

// A profundidade do mundo que o Iris (shaderpack) guarda, lida sem depender do Iris (02/12 v3). Com ela o mar e'
// desenhado por cima da imagem pronta do shaderpack e some atras do terreno, do barco e da mao.
//  main()   = profundidade de tudo (depthtex0)     noHand() = antes da mao (depthtex2)
// Se o Iris mudar por dentro e nada for achado, devolve -1 (o mar novo fica desligado com shaderpack).
final class IrisDepth {
    private IrisDepth() {}

    private static Object lastPipe;
    private static Object targets;
    private static boolean warned;

    static int main() { return id("getDepthTexture"); }
    static int noHand() { return id("getDepthTextureNoHand"); }
    /** depthtex1: sem os translucidos (sem a agua do jogo, que fica embaixo do mar novo com shaderpack) */
    static int noTranslucents() { return id("getDepthTextureNoTranslucents"); }
    static boolean available() { return main() >= 0 || noHand() >= 0; }

    private static int id(String method) {
        try {
            Object rt = targets();
            if (rt == null) return -1;
            Method m = find(rt.getClass(), method);
            if (m == null) return -1;
            Object r = m.invoke(rt);
            if (r instanceof Integer i) return i;
            if (r == null) return -1;
            Method g = find(r.getClass(), "getTextureId");
            return g == null ? -1 : (Integer) g.invoke(r);
        } catch (Throwable t) {
            warn(t);
            return -1;
        }
    }

    private static Object targets() throws Exception {
        Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
        Object pm = iris.getMethod("getPipelineManager").invoke(null);
        if (pm == null) return null;
        Object pipe = pm.getClass().getMethod("getPipelineNullable").invoke(pm);
        if (pipe == null) return null;
        if (pipe != lastPipe) {
            lastPipe = pipe;
            targets = null;
            for (Class<?> c = pipe.getClass(); c != null && targets == null; c = c.getSuperclass())
                for (Field f : c.getDeclaredFields())
                    if (f.getType().getSimpleName().equals("RenderTargets")) {
                        f.setAccessible(true);
                        targets = f.get(pipe);
                        break;
                    }
        }
        return targets;
    }

    private static Method find(Class<?> c, String name) {
        for (Class<?> k = c; k != null; k = k.getSuperclass())
            for (Method m : k.getDeclaredMethods())
                if (m.getName().equals(name) && m.getParameterCount() == 0) { m.setAccessible(true); return m; }
        return null;
    }

    private static void warn(Throwable t) {
        if (warned) return;
        warned = true;
        BinosNatural.LOGGER.warn("Natural+: nao achei a profundidade do Iris; o mar novo fica desligado com shaderpack", t);
    }
}
