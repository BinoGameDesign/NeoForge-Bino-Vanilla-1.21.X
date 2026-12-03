package com.bino.binosnatural.ocean;

import com.bino.binosnatural.NaturalConfig;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

// A "formula do mar" (02/12). Servidor e cliente calculam exatamente as mesmas ondas a partir do que os dois ja sabem
// (relogio do mundo, chuva, trovao e o dia), entao o barco boia na mesma onda que o jogador ve - sem pacotes.
//
// Como o Sea of Thieves, o mar e' a soma de varias ondas; aqui sao ondas de Gerstner (a crista fica pontuda e o vale
// largo, como onda de verdade), baratas o bastante para a placa de video desenhar e para o processador saber a altura
// em qualquer ponto. O detalhe fino (a agua "picada") e' uma textura de FFT feita antes (client/ocean_detail).
//  - Tamanho com o clima (02/12, maior: o Bino achou "so marolinha"): sol ~1 bloco; chuva ~2,6; tempestade ~5.
//  - Calmo: mais energia nas ondas curtas. Tempestade: nas longas (vagalhoes) e as cristas ficam mais pontudas.
//  - Vento: cada dia do jogo tem uma direcao; na virada do dia as ondas de ontem somem devagar e as de hoje crescem.
//  - As velocidades sao arredondadas para o mar repetir exatamente a cada LOOP segundos (sem salto no relogio).
public final class Waves {
    private Waves() {}

    public static final int PER_SET = 8, COUNT = PER_SET * 2;
    public static final double LOOP = 1200.0;
    private static final double G = 9.81;
    // (02/12 v3) 8 ondas por vento, ate 2,9 blocos: a agua "picada" do SoT. Longe da camera as curtas somem no desenho.
    private static final double[] LEN = {62, 39, 25, 16, 10.5, 6.8, 4.4, 2.9};
    private static final double[] SPREAD = {0.0, 0.4, -0.35, 0.75, -0.8, 1.1, -1.25, 0.25};
    private static final double[] CALM = {0.06, 0.10, 0.15, 0.18, 0.17, 0.14, 0.11, 0.09};
    private static final double[] STORM = {0.34, 0.24, 0.15, 0.10, 0.07, 0.05, 0.03, 0.02};

    /** as ondas num instante */
    public static final class State {
        public final double[] dx = new double[COUNT], dz = new double[COUNT], k = new double[COUNT], amp = new double[COUNT],
                qa = new double[COUNT], omega = new double[COUNT], seed = new double[COUNT];
        /** segundos dentro do LOOP */
        public double t;
        /** 0 sol .. 1 tempestade */
        public float storm;
        /** soma das alturas (o "tamanho" do mar agora) */
        public double height;
        /** direcao do vento de hoje */
        public double windX = 1, windZ = 0;
        public boolean active;

        /** (v4) "conjuntos" de ondas: duas ondulacoes bem longas (~200 e ~330 blocos) por serie que aumentam e
         *  diminuem a altura das ondas por regioes - o mar deixa de parecer um padrao repetido. [serie][0..1] */
        public final double[][] gdx = new double[2][2], gdz = new double[2][2], gk = new double[2][2], gomega = new double[2][2], gseed = new double[2][2];
        /** quanto cada onda sente os conjuntos (as longas mais, as curtas menos) */
        public final double[] gweight = new double[COUNT];

        /** fase da onda i num ponto (mundo) */
        public double phase(int i, double x, double z) { return k[i] * (dx[i] * x + dz[i] * z) - omega[i] * t + seed[i]; }

        /** fase do conjunto g da serie sr */
        public double gphase(int sr, int g, double x, double z) { return gk[sr][g] * (gdx[sr][g] * x + gdz[sr][g] * z) - gomega[sr][g] * t + gseed[sr][g]; }

        /** forca dos conjuntos na serie sr neste ponto (0,15 .. 1,1) */
        public double group(int sr, double x, double z) {
            return Math.max(0.15, Math.min(1.1, 0.6 + 0.3 * Math.sin(gphase(sr, 0, x, z)) + 0.25 * Math.sin(gphase(sr, 1, x, z))));
        }

        /** multiplicador da onda i neste ponto (com os conjuntos ja calculados para as duas series) */
        public double mul(int i, double g0, double g1) {
            double g = i < PER_SET ? g0 : g1;
            return 1 + (g - 1) * gweight[i];
        }
    }

    private static final ThreadLocal<State> CACHE = ThreadLocal.withInitial(State::new);
    private static final ThreadLocal<long[]> KEY = ThreadLocal.withInitial(() -> new long[]{Long.MIN_VALUE, 0, 0});

    /** as ondas agora (pt = fracao do tick, so no cliente; no servidor 0) */
    public static State state(Level level, float pt) {
        long gt = level.getGameTime();
        long[] key = KEY.get();
        long ptBits = Float.floatToIntBits(pt);
        int lvlId = System.identityHashCode(level);
        State s = CACHE.get();
        if (key[0] == gt && key[1] == ptBits && key[2] == lvlId) return s;
        key[0] = gt; key[1] = ptBits; key[2] = lvlId;
        compute(s, level, gt, pt);
        return s;
    }

    private static void compute(State s, Level level, long gt, float pt) {
        s.active = NaturalConfig.waves() && level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
        double rain = level.getRainLevel(pt), thunder = level.getThunderLevel(pt);
        double h = (1.0 + 1.6 * rain + 2.4 * thunder) * NaturalConfig.waveScale();
        s.height = s.active ? h : 0;
        s.storm = (float) Mth.clamp((h - 1.0) / 4.0, 0, 1);
        s.t = (Math.floorMod(gt, (long) (LOOP * 20)) + pt) / 20.0;
        long dayTime = level.getDayTime();
        long day = Math.floorDiv(dayTime, 24000L);
        double tod = Math.floorMod(dayTime, 24000L);
        double w = smooth(Mth.clamp(tod / 2400.0, 0, 1));   // 2 horas do jogo (~2 min) trocando o vento
        fill(s, 0, day, w);
        fill(s, PER_SET, day - 1, 1 - w);
        double wind = hash(day * 7919L + 13) * Math.PI * 2;
        s.windX = Math.cos(wind); s.windZ = Math.sin(wind);
    }

    private static final double[] GWEIGHT = {1.0, 1.0, 0.95, 0.85, 0.7, 0.55, 0.4, 0.3};

    private static void fill(State s, int o, long day, double weight) {
        double wind = hash(day * 7919L + 13) * Math.PI * 2;
        int sr = o == 0 ? 0 : 1;
        for (int g = 0; g < 2; g++) {   // conjuntos: quase na direcao do vento, bem longos e lentos
            double ga = wind + (hash(day * 389L + g * 7) - 0.5) * 1.2;
            double gl = (g == 0 ? 200 : 330) * (0.85 + 0.3 * hash(day * 211L + g));
            s.gdx[sr][g] = Math.cos(ga); s.gdz[sr][g] = Math.sin(ga);
            s.gk[sr][g] = Math.PI * 2 / gl;
            double n = Math.max(1, Math.round((g == 0 ? 0.07 : 0.045) * LOOP / (Math.PI * 2)));
            s.gomega[sr][g] = n * Math.PI * 2 / LOOP;
            s.gseed[sr][g] = hash(day * 613L + g * 17) * Math.PI * 2;
        }
        double sharp = 0.72 + 0.18 * s.storm;   // (03/12) cristas mais pontudas (SoT); a soma fica < 1, sem dobrar a malha (era 0,5 + 0,3)   // (v3) ponta moderada: perto de 1 a malha dobrava e ficava bugada; a "quebra" vem da espuma
        for (int i = 0; i < PER_SET; i++) {
            int j = o + i;
            // (v4) cada dia sorteia a direcao (bem mais espalhada) e o comprimento (+-20%) de cada onda: menos "padrao"
            double a = wind + SPREAD[i] * (0.6 + 0.8 * hash(day * 71L + i)) + (hash(day * 131L + i) - 0.5) * 0.9;
            s.dx[j] = Math.cos(a);
            s.dz[j] = Math.sin(a);
            s.k[j] = Math.PI * 2 / (LEN[i] * (0.8 + 0.4 * hash(day * 53L + i * 3)));
            s.gweight[j] = GWEIGHT[i];
            double om = Math.sqrt(G * s.k[j]);
            double n = Math.max(1, Math.round(om * LOOP / (Math.PI * 2)));
            s.omega[j] = n * Math.PI * 2 / LOOP;
            double full = s.height * Mth.lerp(s.storm, CALM[i], STORM[i]);
            s.amp[j] = full * weight;
            // a soma das pontas nunca passa de 'sharp' (nem na troca do vento, quando as duas series existem)
            s.qa[j] = Math.min(sharp / (s.k[j] * PER_SET), full) * weight;
            s.seed[j] = hash(day * 977L + i * 31L + 5) * Math.PI * 2;
        }
    }

    // ---------------------------------------------------------------- consultas (processador)

    /** quanto da onda existe nesta posicao (0..1, mistura das 4 colunas em volta, como na placa de video); -1 fora do mar */
    public static double columnAmp(Level level, double x, double z) {
        int sea = level.getSeaLevel();
        double fx = x - 0.5, fz = z - 0.5;
        int x0 = Mth.floor(fx), z0 = Mth.floor(fz);
        double tx = fx - x0, tz = fz - z0;
        double a00 = amp(level, x0, z0, sea), a10 = amp(level, x0 + 1, z0, sea), a01 = amp(level, x0, z0 + 1, sea), a11 = amp(level, x0 + 1, z0 + 1, sea);
        if (OceanColumn.depth(level, Mth.floor(x), Mth.floor(z), sea) < 0) return -1;
        return Mth.lerp(tz, Mth.lerp(tx, a00, a10), Mth.lerp(tx, a01, a11));
    }

    private static double amp(Level level, int x, int z, int sea) {
        if (!level.hasChunk(x >> 4, z >> 4)) return 0;
        return OceanColumn.ampOf(OceanColumn.depth(level, x, z, sea));
    }

    /** Y da superficie do mar nesta posicao; NaN fora do mar aberto */
    public static double surface(Level level, double x, double z, float pt) {
        State s = state(level, pt);
        double base = level.getSeaLevel() - 1 + OceanColumn.SURFACE;
        double ca = columnAmp(level, x, z);
        if (ca < 0) return Double.NaN;
        if (!s.active || ca <= 0) return base;
        return base + ca * height(s, x, z, ca);
    }

    /** altura da onda (sem o nivel do mar) no ponto do MUNDO x,z: desfaz o empurrao de lado das ondas de Gerstner */
    public static double height(State s, double x, double z, double ca) {
        double px = x, pz = z;
        for (int it = 0; it < 3; it++) {
            double ox = 0, oz = 0;
            double g0 = s.group(0, px, pz), g1 = s.group(1, px, pz);
            for (int i = 0; i < COUNT; i++) {
                if (s.amp[i] <= 1e-5) continue;
                double c = Math.cos(s.phase(i, px, pz)) * s.mul(i, g0, g1);
                ox += s.dx[i] * s.qa[i] * c;
                oz += s.dz[i] * s.qa[i] * c;
            }
            px = x - ox * ca;
            pz = z - oz * ca;
        }
        double g0 = s.group(0, px, pz), g1 = s.group(1, px, pz);
        double y = 0;
        for (int i = 0; i < COUNT; i++) if (s.amp[i] > 1e-5) y += s.amp[i] * s.mul(i, g0, g1) * Math.sin(s.phase(i, px, pz));
        return y;
    }

    /** velocidade da agua na superficie (blocos/s, so de lado): o que empurra quem boia */
    public static double[] flow(State s, double x, double z, double ca) {
        double vx = 0, vz = 0;
        double g0 = s.group(0, x, z), g1 = s.group(1, x, z);
        for (int i = 0; i < COUNT; i++) {
            if (s.amp[i] <= 1e-5) continue;
            double sn = Math.sin(s.phase(i, x, z)) * s.mul(i, g0, g1);
            vx += s.dx[i] * s.qa[i] * s.omega[i] * sn;
            vz += s.dz[i] * s.qa[i] * s.omega[i] * sn;
        }
        return new double[]{vx * ca, vz * ca};
    }

    /** quanto a crista "aperta" neste ponto (0 = agua lisa; perto de 1 = crista quase quebrando: espuma e respingo) */
    public static double crest(State s, double x, double z, double ca) {
        double j = 0;
        double g0 = s.group(0, x, z), g1 = s.group(1, x, z);
        for (int i = 0; i < COUNT; i++) {
            if (s.amp[i] <= 1e-5) continue;
            j += s.k[i] * s.qa[i] * s.mul(i, g0, g1) * Math.sin(s.phase(i, x, z));
        }
        return j * ca;
    }

    /** o maior aperto possivel agora (todas as cristas juntas): para comparar com crest() */
    public static double crestMax(State s) {
        double m = 1e-4;
        for (int i = 0; i < COUNT; i++) m += s.k[i] * s.qa[i];
        return m;
    }

    // ---------------------------------------------------------------- utilidades
    public static double smooth(double k) { return k * k * (3 - 2 * k); }

    /** numero "aleatorio" fixo de 0 a 1 para um valor (igual no servidor e no cliente) */
    public static double hash(long v) {
        long z = v + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z = z ^ (z >>> 31);
        return (z >>> 11) * 0x1.0p-53;
    }
}
