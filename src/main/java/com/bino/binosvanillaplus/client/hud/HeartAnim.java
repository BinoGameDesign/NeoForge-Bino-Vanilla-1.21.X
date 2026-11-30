package com.bino.binosvanillaplus.client.hud;

import net.minecraft.util.Mth;

// Animacoes dos coracoes do HUD (30/11, desenhos do Bino no Piskel - tools/ui/coracao_*.png -> hearts_anim.png).
// Cada coracao guarda o que mostra (0 vazio, 1 metade, 2 cheio) e toca:
//  - PERDA (17 quadros): cheio = quadro 1, metade = 12, vazio = 17 (contando do 1). Perdeu meio coracao: 1->12 ou 12->17; um inteiro: 1->17.
//    Antes, o coracao pisca em branco (quadro branco da folha "pisca") por um instante.
//  - GANHAR (14 quadros): vazio = 1, metade = 8, cheio = 14.
//  - BATIMENTO (pouca vida, 2 coracoes ou menos): alterna o normal e o menor de cada estado (cheio 1/2, metade 3/4,
//    vazio 5/6), mais rapido quanto menos vida.
//  - REGENERACAO (com o efeito): uma onda de brilho passa pelos coracoes cheios, um depois do outro.
//  - CHEIO (de vez em quando): o ultimo coracao cheio solta um brilho.
final class HeartAnim {
    private HeartAnim() {}

    static final int LOSS = 0, GAIN = 1, FLASH = 2, BEAT = 3, REGEN = 4, IDLE = 5;
    private static final int LOSS_FULL = 0, LOSS_HALF = 11, LOSS_EMPTY = 16;   // (30/11) metade = quadro 12 do Bino (o 11 tem um pixel solto)
    private static final int GAIN_EMPTY = 0, GAIN_HALF = 7, GAIN_FULL = 13;
    private static final float LOSS_FPS = 24f, GAIN_FPS = 20f, REGEN_FPS = 18f, IDLE_FPS = 14f;
    private static final long FLASH_MS = 90;

    private static final int MAX = 60;
    private static final int[] shown = new int[MAX];         // 0..2 que o coracao mostra
    private static final int[] animType = new int[MAX];      // -1 nenhuma, LOSS ou GAIN
    private static final int[] animFrom = new int[MAX], animTo = new int[MAX];
    private static final long[] animAt = new long[MAX];
    private static boolean init;
    private static long nextIdle = 0, idleAt = -100000, regenWave = -100000;
    private static int idleHeart = -1;

    /** um quadro para desenhar: animacao (linha) e quadro (coluna) */
    record Frame(int anim, int frame) {}

    static void reset() { init = false; }

    /** atualiza com a vida atual (em meios coracoes) e devolve o quadro de cada coracao (n coracoes) */
    static Frame[] update(int halves, int n, boolean regen, long now) {
        n = Math.min(n, MAX);
        Frame[] out = new Frame[n];
        for (int i = 0; i < n; i++) {
            int want = Mth.clamp(halves - i * 2, 0, 2);
            if (!init) { shown[i] = want; animType[i] = -1; }
            if (want != shown[i]) {
                if (want < shown[i]) { animType[i] = LOSS; animFrom[i] = lossFrame(shown[i]); animTo[i] = lossFrame(want); }
                else { animType[i] = GAIN; animFrom[i] = gainFrame(shown[i]); animTo[i] = gainFrame(want); }
                animAt[i] = now;
                shown[i] = want;
            }
        }
        init = true;
        // batimento com pouca vida (2 coracoes ou menos): mais rapido quanto menos vida
        boolean beat = halves <= 4 && halves > 0;
        long period = halves <= 2 ? 320 : 520;
        boolean small = beat && (now % period) < period * 0.35f;
        // regeneracao: uma onda a cada 1,6 s
        if (regen && now - regenWave > 1600) regenWave = now;
        // brilho de vez em quando no ultimo coracao cheio
        int lastFull = -1;
        for (int i = 0; i < n; i++) if (shown[i] == 2) lastFull = i;
        if (nextIdle == 0) nextIdle = now + 4000;
        if (now > nextIdle && lastFull >= 0 && !regen && !beat) {
            idleAt = now; idleHeart = lastFull; nextIdle = now + 5000 + (long) (Math.random() * 4000);
        }
        for (int i = 0; i < n; i++) {
            long t = now - animAt[i];
            if (animType[i] == LOSS) {
                if (t < FLASH_MS) { out[i] = new Frame(FLASH, 1); continue; }   // pisca branco antes de quebrar
                int f = animFrom[i] + (int) ((t - FLASH_MS) * LOSS_FPS / 1000f);
                if (f < animTo[i]) { out[i] = new Frame(LOSS, f); continue; }
                animType[i] = -1;
            } else if (animType[i] == GAIN) {
                int f = animFrom[i] + (int) (t * GAIN_FPS / 1000f);
                if (f < animTo[i]) { out[i] = new Frame(GAIN, f); continue; }
                animType[i] = -1;
            }
            if (beat) { out[i] = new Frame(BEAT, (2 - shown[i]) * 2 + (small ? 1 : 0)); continue; }
            if (regen && shown[i] == 2) {
                int f = (int) ((now - regenWave - i * 70L) * REGEN_FPS / 1000f);
                if (f >= 0 && f < 9) { out[i] = new Frame(REGEN, f); continue; }
            }
            if (i == idleHeart && shown[i] == 2) {
                int f = (int) ((now - idleAt) * IDLE_FPS / 1000f);
                if (f >= 0 && f < 8) { out[i] = new Frame(IDLE, f); continue; }
            }
            out[i] = new Frame(LOSS, lossFrame(shown[i]));   // parado: cheio/metade/vazio
        }
        return out;
    }

    private static int lossFrame(int v) { return v == 2 ? LOSS_FULL : v == 1 ? LOSS_HALF : LOSS_EMPTY; }
    private static int gainFrame(int v) { return v == 2 ? GAIN_FULL : v == 1 ? GAIN_HALF : GAIN_EMPTY; }
}
