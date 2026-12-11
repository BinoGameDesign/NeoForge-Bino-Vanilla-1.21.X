package com.bino.binoschristmas.hat;

import net.minecraft.Util;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;

// (10/12) "Pulinhos" da toca (pedido do Bino): a ponta da toca e o pompom balancam numa mola atrasada conforme quem a
// usa anda, pula e cai; a toca da um pulinho em cada passo. So visual, no cliente. A animacao "bounce" no
// santa_hat.bbmodel mostra o mesmo movimento no Blockbench.
public final class HatSpring {
    private HatSpring() {}

    private static final class State {
        double a1, v1, a2, v2, lastClock = -1;
        long seen;
    }
    private static final Map<Integer, State> STATES = new HashMap<>();

    /** mesh = a raiz do modelo (bakeLayer(SantaHatModel.HAT)) */
    public static void apply(ModelPart mesh, LivingEntity e, float pt) {
        ModelPart hat = mesh.getChild("hat"), tip = hat.getChild("tip"), tip2 = tip.getChild("tip2");
        hat.resetPose(); tip.resetPose(); tip2.resetPose();
        hat.y += 1.5f;   // (10/12) toca um pouco mais baixa na cabeca (y para baixo e positivo)
        if (e == null) return;
        State s = STATES.computeIfAbsent(e.getId(), k -> new State());
        double now = Util.getMillis() / 1000.0;
        double dt = s.lastClock < 0 ? 0 : Mth.clamp(now - s.lastClock, 0, 0.05);
        s.lastClock = now;
        s.seen = e.level().getGameTime();
        double vy = e.getY() - e.yo;                                   // blocos por tick (sobe +)
        float speed = Math.min(1f, e.walkAnimation.speed(pt));
        float phase = e.walkAnimation.position(pt) * 0.6662f;
        // alvo em graus (+ = ponta caindo para tras): subir faz a ponta cair, cair faz a ponta levantar; cada passo da um tranco
        double target = Mth.clamp(vy * 55, -22, 28) + Math.sin(phase * 2) * speed * 9;
        int n = Math.max(1, (int) Math.ceil(dt / (1 / 240.0)));
        double h = dt / n;
        for (int i = 0; i < n; i++) {
            s.v1 += (-170 * (s.a1 - target) - 7 * s.v1) * h;  s.a1 += s.v1 * h;
            s.v2 += (-230 * (s.a2 - s.a1 * 1.35) - 8 * s.v2) * h;  s.a2 += s.v2 * h;
        }
        s.a1 = Mth.clamp(s.a1, -40, 45); s.a2 = Mth.clamp(s.a2, -50, 55);
        tip.xRot -= (float) Math.toRadians(s.a1);              // no jogo o X do Blockbench vem com o sinal trocado
        tip2.xRot -= (float) Math.toRadians(s.a2 - s.a1);
        hat.y -= (float) (Math.abs(Math.sin(phase)) * speed * 0.6);   // pulinho a cada passo (y para cima e negativo)
        if (STATES.size() > 256) STATES.values().removeIf(st -> e.level().getGameTime() - st.seen > 200);
    }
}
