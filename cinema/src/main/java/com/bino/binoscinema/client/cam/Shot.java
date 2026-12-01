package com.bino.binoscinema.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Uma cena de camera (morte, renascer, dormir, mirante, conversa, AFK...). O CineCam chama frame() a cada quadro com o
// tempo desde o comeco; a cena escreve onde a camera fica. A entrada (saindo da camera atual) e a saida (voltando para
// a camera do jogo) sao misturadas pelo CineCam, nos tempos introTime() e outroTime().
public abstract class Shot {
    /** segundos desde o comeco */
    protected float t;
    boolean ending;

    /** quem pode interromper quem: maior ganha (morte 100, renascer/teleporte 90, dormir 60, conversa 50, mirante 40, AFK 10) */
    public abstract int priority();

    /** escreve a camera; devolve false quando a cena acabou */
    public abstract boolean frame(Minecraft mc, float pt, CamPose o);

    public float introTime() { return 0.8f; }
    public float outroTime() { return 0.6f; }
    /** uma tecla pula a cena? */
    public boolean skippable() { return false; }
    /** qualquer tecla/mouse termina na hora (AFK) */
    public boolean endsOnInput() { return false; }
    public void onEnd() {}

    // ---- ajudas
    /** de 'from' ate 'to', parando antes de um bloco (a camera nao entra na parede) */
    public static Vec3 clip(Minecraft mc, Entity e, Vec3 from, Vec3 to) {
        HitResult hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
        if (hit.getType() == HitResult.Type.MISS) return to;
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 1e-4) return to;
        double free = Math.max(0.2, hit.getLocation().distanceTo(from) - 0.3);
        return from.add(d.scale(free / len));
    }
}
