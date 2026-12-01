package com.bino.binoscinema.client.cam;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Onde a camera de cinema esta e o que aparece por cima (barras, cores, palpebras...). As cenas (Shot) preenchem isto
// a cada quadro; o CineCam mistura com a camera normal nas entradas e saidas.
public final class CamPose {
    public double x, y, z;
    public float yaw, pitch, roll;
    /** false = a camera fica a do jogo (so os efeitos por cima: palpebras, barras...) */
    public boolean override = true;
    public float fov = 1f;          // multiplica o campo de visao
    public float focus = -1f;       // distancia do foco forcada (-1 = o foco normal)
    public float blur;              // desfoque extra (0..1), ex.: acordando
    public float letterbox;         // barras de cinema (0..1)
    public float desat;             // cores somem (0..1)
    public float black;             // tela preta por cima (0..1)
    public float lids = 1f;         // palpebras: 1 = abertas, 0 = fechadas
    public boolean hideHud = true;
    public String title;            // texto grande embaixo (ex.: nome da regiao)
    public float titleAlpha;

    public CamPose reset() {
        override = true; fov = 1f; focus = -1f; blur = 0f; letterbox = 0f; desat = 0f; black = 0f; lids = 1f;
        hideHud = true; title = null; titleAlpha = 0f; roll = 0f;
        return this;
    }

    public CamPose set(CamPose o) {
        x = o.x; y = o.y; z = o.z; yaw = o.yaw; pitch = o.pitch; roll = o.roll; override = o.override; fov = o.fov;
        focus = o.focus; blur = o.blur; letterbox = o.letterbox; desat = o.desat; black = o.black; lids = o.lids;
        hideHud = o.hideHud; title = o.title; titleAlpha = o.titleAlpha;
        return this;
    }

    public CamPose pos(Vec3 p) { x = p.x; y = p.y; z = p.z; return this; }
    public Vec3 pos() { return new Vec3(x, y, z); }

    /** olha de onde esta para o ponto 'to' */
    public CamPose lookAt(Vec3 to) {
        double dx = to.x - x, dy = to.y - y, dz = to.z - z;
        double h = Math.sqrt(dx * dx + dz * dz);
        yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        pitch = (float) (-(Mth.atan2(dy, h) * Mth.RAD_TO_DEG));
        return this;
    }

    /** this = a ate b (k de 0 a 1); os angulos pelo caminho mais curto */
    public CamPose lerp(CamPose a, CamPose b, float k) {
        x = Mth.lerp(k, a.x, b.x); y = Mth.lerp(k, a.y, b.y); z = Mth.lerp(k, a.z, b.z);
        yaw = a.yaw + Mth.wrapDegrees(b.yaw - a.yaw) * k;
        pitch = Mth.lerp(k, a.pitch, b.pitch);
        roll = Mth.lerp(k, a.roll, b.roll);
        fov = Mth.lerp(k, a.fov, b.fov);
        focus = b.focus < 0 ? (k < 1f ? -1f : b.focus) : (a.focus < 0 ? b.focus : Mth.lerp(k, a.focus, b.focus));
        blur = Mth.lerp(k, a.blur, b.blur);
        letterbox = Mth.lerp(k, a.letterbox, b.letterbox);
        desat = Mth.lerp(k, a.desat, b.desat);
        black = Mth.lerp(k, a.black, b.black);
        lids = Mth.lerp(k, a.lids, b.lids);
        override = a.override || b.override;
        hideHud = b.hideHud;
        title = b.title; titleAlpha = b.titleAlpha * k;
        return this;
    }

    // ---- suavizacoes
    public static float smooth(float k) { k = Mth.clamp(k, 0f, 1f); return k * k * (3f - 2f * k); }
    public static float inOut(float k) { k = Mth.clamp(k, 0f, 1f); return k < 0.5f ? 4f * k * k * k : 1f - (float) Math.pow(-2f * k + 2f, 3) / 2f; }
    public static float out(float k) { k = Mth.clamp(k, 0f, 1f); return 1f - (1f - k) * (1f - k) * (1f - k); }
    /** 0 -> 1 entre a e b (segundos) */
    public static float ramp(float t, float a, float b) { return Mth.clamp((t - a) / (b - a), 0f, 1f); }
}
