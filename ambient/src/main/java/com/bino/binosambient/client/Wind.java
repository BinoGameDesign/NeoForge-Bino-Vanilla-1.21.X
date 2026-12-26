package com.bino.binosambient.client;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// Vento pela hora do mundo. Mesma conta da grama do Natural+ e dos flocos do Christmas+: tudo vai para o mesmo lado.
final class Wind {
    private Wind() {}

    /** direcao com tamanho 1 */
    static Vec3 dir = new Vec3(1, 0, 0);
    /** 0,1 = calmo, 1 = tempestade */
    static float strength;

    static void tick(Level level) {
        float t = level.getGameTime(), thunder = level.getThunderLevel(1f);
        double ang = Math.sin(t * 0.00031) * 2.4 + Math.sin(t * 0.00007) * 1.7;
        float gust = 0.5f + 0.5f * (float) (Math.sin(t * 0.021) * Math.sin(t * 0.0137 + 1.3));
        strength = 0.12f + 0.3f * level.getRainLevel(1f) + 0.6f * thunder + gust * (0.08f + 0.35f * thunder);
        dir = new Vec3(Mth.cos((float) ang), 0, Mth.sin((float) ang));
    }
}
