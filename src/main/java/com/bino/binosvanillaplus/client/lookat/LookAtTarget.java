package com.bino.binosvanillaplus.client.lookat;

import com.bino.binosvanillaplus.BinosVanillaMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;


// Alvo do painel "olhando para" (01/12, modelo do Bino):
//  - CONTORNO BRANCO no que se esta olhando enquanto o painel aparece: bloco = so a silhueta de fora, em branco e
//    grossa (desenhada no visor; as linhas de dentro nao aparecem); mob/item/entidade = a silhueta brilhando em branco (o brilho do jogo, MinecraftGlowMixin);
//  - onde o alvo esta na tela (retangulo), para o cartao ficar logo a direita dele.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID, value = Dist.CLIENT)
public final class LookAtTarget {
    private LookAtTarget() {}

    private static final Matrix4f PROJ = new Matrix4f(), VIEW = new Matrix4f();
    private static Vec3 camPos = Vec3.ZERO;
    private static boolean haveMats;
    private static AABB box;
    /** a entidade que brilha em branco agora (null = nenhuma) */
    public static Entity glow;

    static net.minecraft.core.BlockPos blockPos;
    static net.minecraft.world.level.block.state.BlockState blockState;

    static void set(AABB b, Entity e) { box = b; glow = e; if (e != null) blockState = null; }
    static void setBlock(net.minecraft.core.BlockPos p, net.minecraft.world.level.block.state.BlockState st) { blockPos = p; blockState = st; }
    static void clear() { box = null; glow = null; blockState = null; }

    static Matrix4f proj() { updateMats(); return PROJ; }
    static Matrix4f view() { return VIEW; }
    static Vec3 cam() { return camPos; }

    // (01/12) as matrizes saem da propria camera a cada quadro (antes vinham do evento de desenho do mundo, que com
    // shaderpack pode vir de outra passada - o cartao pulava de um lado para o outro)
    private static double fov = 70;

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov e) {
        if (e.usedConfiguredFov()) fov = e.getFOV();
    }

    private static void updateMats() {
        Minecraft mc = Minecraft.getInstance();
        var cam = mc.gameRenderer.getMainCamera();
        PROJ.set(mc.gameRenderer.getProjectionMatrix(fov));
        VIEW.rotation(cam.rotation().conjugate(new org.joml.Quaternionf()));
        camPos = cam.getPosition();
        haveMats = true;
    }

    /** retangulo do alvo na tela (gui): {x0, y0, x1, y1}, ou null */
    static float[] rect(int gw, int gh) {
        if (box == null) return null;
        updateMats();
        float x0 = 1e9f, y0 = 1e9f, x1 = -1e9f, y1 = -1e9f;
        Matrix4f m = new Matrix4f(PROJ).mul(VIEW);
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? box.minX : box.maxX, y = (i & 2) == 0 ? box.minY : box.maxY, z = (i & 4) == 0 ? box.minZ : box.maxZ;
            Vector4f v = m.transform(new Vector4f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z), 1f));
            if (v.w <= 0.05f) return null;   // atras da camera
            float sx = (v.x / v.w * 0.5f + 0.5f) * gw, sy = (1f - (v.y / v.w * 0.5f + 0.5f)) * gh;
            x0 = Math.min(x0, sx); y0 = Math.min(y0, sy); x1 = Math.max(x1, sx); y1 = Math.max(y1, sy);
        }
        return new float[]{x0, y0, x1, y1};
    }

    // ---- bloco: o contorno preto do jogo some; o branco (so a silhueta de fora, sem as linhas de dentro) e' desenhado
    //      no visor pelo LookAtHud (hull)
    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Block e) {
        if (box != null && glow == null && LookAtHud.visibleNow()) e.setCanceled(true);
    }

    /** silhueta de fora do alvo na tela (gui): os cantos projetados e o "envoltorio" deles, em ordem; ou null */
    static float[][] hull(int gw, int gh) {
        if (box == null || glow != null) return null;
        updateMats();
        Matrix4f m = new Matrix4f(PROJ).mul(VIEW);
        float[][] p = new float[8][];
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? box.minX : box.maxX, y = (i & 2) == 0 ? box.minY : box.maxY, z = (i & 4) == 0 ? box.minZ : box.maxZ;
            Vector4f v = m.transform(new Vector4f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z), 1f));
            if (v.w <= 0.05f) return null;
            p[i] = new float[]{(v.x / v.w * 0.5f + 0.5f) * gw, (1f - (v.y / v.w * 0.5f + 0.5f)) * gh};
        }
        java.util.Arrays.sort(p, (a, b) -> a[0] != b[0] ? Float.compare(a[0], b[0]) : Float.compare(a[1], b[1]));
        float[][] h = new float[16][];
        int k = 0;
        for (int i = 0; i < 8; i++) {   // cadeia monotona (de baixo)
            while (k >= 2 && cross(h[k - 2], h[k - 1], p[i]) <= 0) k--;
            h[k++] = p[i];
        }
        for (int i = 6, t = k + 1; i >= 0; i--) {   // (de cima)
            while (k >= t && cross(h[k - 2], h[k - 1], p[i]) <= 0) k--;
            h[k++] = p[i];
        }
        return java.util.Arrays.copyOf(h, Math.max(0, k - 1));
    }

    private static float cross(float[] o, float[] a, float[] b) { return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]); }
}
