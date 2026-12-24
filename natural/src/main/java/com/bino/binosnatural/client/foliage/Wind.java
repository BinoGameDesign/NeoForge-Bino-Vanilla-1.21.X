package com.bino.binosnatural.client.foliage;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

// Vento da folhagem (24/12). Mesma conta de direcao e forca do inverno (WinterClient), tirada da hora do mundo: a grama
// deita para o lado em que os flocos voam, com qualquer um dos dois mods cuidando do inverno.
// scroll = quanto o desenho das rajadas ja andou. E' somado aos poucos: assim mudar de direcao nao faz a grama pular.
final class Wind {
    private Wind() {}

    static float dirX = 1, dirZ, strength;
    static double scrollX, scrollZ, oldX, oldZ;

    static void tick(Level level) {
        float t = level.getGameTime(), rain = level.getRainLevel(1f), thunder = level.getThunderLevel(1f);
        float ang = (float) (Math.sin(t * 0.00031) * 2.4 + Math.sin(t * 0.00007) * 1.7);
        float gust = 0.5f + 0.5f * (float) (Math.sin(t * 0.021) * Math.sin(t * 0.0137 + 1.3));
        strength = 0.12f + 0.3f * rain + 0.6f * thunder + gust * (0.08f + 0.35f * thunder);
        dirX = Mth.cos(ang);
        dirZ = Mth.sin(ang);
        oldX = scrollX; oldZ = scrollZ;
        double step = 0.10 + 0.25 * strength;
        scrollX += dirX * step;
        scrollZ += dirZ * step;
    }

    /** o desenho das rajadas repete a cada 4096 blocos (igual no shader) */
    static float wrap(double v) { return (float) (v - Math.floor(v / 4096) * 4096); }
}
