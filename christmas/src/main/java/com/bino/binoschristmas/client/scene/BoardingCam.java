package com.bino.binoschristmas.client.scene;

import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// (09/12) Micro cinematica ao entrar no treno: a camera sai para fora, do lado do banco escolhido, mostra o personagem
// subindo e pegando as redeas (~2,5 s) e volta para a visao normal. So para quem entrou (cliente).
public final class BoardingCam {
    private BoardingCam() {}
    static final double IN = 0.45, HOLD = 1.9, OUT = 0.6;
    @Nullable private static SleighEntity sleigh;
    private static double startAt = -100, side = 1;
    private static boolean wasRiding;
    public static double weight;

    public static boolean active() { return sleigh != null; }

    public static void tick() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) { sleigh = null; return; }
        boolean riding = p.getVehicle() instanceof SleighEntity;
        if (riding && !wasRiding) {
            sleigh = (SleighEntity) p.getVehicle();
            startAt = SceneKit.clock();
            double x = sleigh.localOffset(p).x;
            side = x >= 0 ? 1 : -1;
        }
        wasRiding = riding;
        // (24/12) zera o peso junto: saindo do treno no meio da cena (para atrelar as renas), o peso ficava parado e o
        // HUD e a mao sumiam de vez (SceneEvents esconde os dois enquanto ha peso)
        if (sleigh != null && (!riding || SceneKit.clock() - startAt > IN + HOLD + OUT)) { sleigh = null; weight = 0; }
    }

    public record Pose(Vec3 pos, float yaw, float pitch) {}

    @Nullable
    public static Pose override(Vec3 live, float liveYaw, float livePitch, float pt) {
        SleighEntity s = sleigh;
        LocalPlayer p = Minecraft.getInstance().player;
        if (s == null || p == null) { weight = 0; return null; }
        double t = SceneKit.clock() - startAt;
        double w = t < IN ? SceneKit.inOutCubic(t / IN) : t < IN + HOLD ? 1 : 1 - SceneKit.inOutCubic((t - IN - HOLD) / OUT);
        weight = w;
        if (w <= 0.0001) return null;
        // do lado de fora do banco, um pouco a frente e acima, deslizando devagar (travelling)
        if (t < 0.3) side = s.localOffset(p).x >= 0 ? 1 : -1;   // o banco chega do servidor logo depois de sentar
        double drift = SceneKit.window(t, 0, IN + HOLD + OUT);
        Vec3 eye = s.getPosition(pt).add(s.rot(new Vec3(side * (3.1 - 0.35 * drift), 2.0 + 0.2 * drift, 1.9 - 0.9 * drift), pt));
        Vec3 target = p.getPosition(pt).add(0, 1.1, 0);
        Vec3 look = target.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z)));
        Vec3 pos = live.add(eye.subtract(live).scale(w));
        return new Pose(pos, liveYaw + Mth.wrapDegrees(yaw - liveYaw) * (float) w, Mth.lerp((float) w, livePitch, pitch));
    }
}
