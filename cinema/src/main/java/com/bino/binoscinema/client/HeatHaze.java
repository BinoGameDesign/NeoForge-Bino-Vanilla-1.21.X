package com.bino.binoscinema.client;

import com.bino.binoscinema.CinemaConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

// Distorcao de calor do Cinema+ (30/11): o ar quente ondula a imagem.
//  - Fontes perto da camera (ate 12 blocos): superficie de lava, fogo (normal e de alma), fogueira acesa, bloco de magma.
//    A cada meio segundo procura os blocos quentes em volta, junta os vizinhos (um lago de lava vira poucas fontes
//    espalhadas) e guarda as 8 mais perto. A cada quadro cada fonte vira um ponto na tela + tamanho + forca; o shader
//    ondula so o que esta ATRAS e ACIMA do calor (o ar quente sobe), mais forte perto da fonte.
//  - Deserto (e badlands/savana) ao meio-dia, sem chuva, a ceu aberto: o horizonte ao longe tremula. No Nether, sempre
//    um pouco.
final class HeatHaze {
    private HeatHaze() {}

    private static final int MAX = 8, RANGE = 12, UP = 6, DOWN = 8;
    private record Src(double x, double y, double z, float power) {}
    private static final List<Src> sources = new ArrayList<>();
    private static long lastScan = Long.MIN_VALUE;
    private static BlockPos lastScanAt = BlockPos.ZERO;
    private static float desert;

    static void setUniforms(ShaderInstance sh, Minecraft mc, float pt, Matrix4f viewProj, Matrix4f proj, int h) {
        Level lvl = mc.level;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        boolean on = CinemaConfig.heatHaze() && lvl != null && mc.player != null && !mc.player.isEyeInFluid(FluidTags.WATER)
                && !mc.player.isEyeInFluid(FluidTags.LAVA);
        float[][] heat = new float[MAX][4];
        float[] z = new float[MAX];
        float desertTarget = 0f;
        if (on) {
            BlockPos at = BlockPos.containing(cam);
            long t = lvl.getGameTime();
            if (t - lastScan >= 10 || t < lastScan || at.distManhattan(lastScanAt) > 3) { scan(lvl, at); lastScan = t; lastScanAt = at; }
            float aspectH = proj.m11();   // 1/tan(fov/2): converte tamanho no mundo para tamanho na tela
            int n = 0;
            for (Src s : sources) {
                if (n >= MAX) break;
                Vector4f c = new Matrix4f(viewProj).transform(new Vector4f((float) (s.x - cam.x), (float) (s.y - cam.y), (float) (s.z - cam.z), 1f));
                if (c.w < 0.3f) continue;                                   // atras da camera
                float sx = c.x / c.w * 0.5f + 0.5f, sy = c.y / c.w * 0.5f + 0.5f;
                float r = 0.9f * aspectH / c.w * 0.5f;                      // ~1 bloco de largura, em fracao da altura da tela
                if (sx < -r * 3 || sx > 1 + r * 3 || sy < -r * 6 || sy > 1 + r * 2) continue;   // fora da tela
                float dist = (float) Math.sqrt((s.x - cam.x) * (s.x - cam.x) + (s.y - cam.y) * (s.y - cam.y) + (s.z - cam.z) * (s.z - cam.z));
                float fade = 1f - Mth.clamp((dist - 7f) / 6f, 0f, 1f);     // some suave ao se afastar
                heat[n][0] = sx; heat[n][1] = sy; heat[n][2] = Math.min(r, 0.5f); heat[n][3] = s.power * fade;
                z[n] = c.w;
                n++;
            }
            // deserto ao meio-dia
            if (!lvl.dimensionType().hasSkyLight()) desertTarget = lvl.dimensionType().ultraWarm() ? 0.45f : 0f;
            else {
                float temp = lvl.getBiome(at).value().getBaseTemperature();
                long day = lvl.getDayTime() % 24000L;   // 6000 = meio-dia
                float noon = 1f - Mth.clamp(Math.abs(day - 6000L) / 4500f, 0f, 1f);
                float open = lvl.getBrightness(LightLayer.SKY, at) >= 12 ? 1f : 0f;
                desertTarget = temp >= 1.5f ? noon * open * (1f - lvl.getRainLevel(pt)) : 0f;
            }
        }
        desert += (desertTarget - desert) * 0.02f;   // muda devagar
        for (int i = 0; i < MAX; i++) sh.safeGetUniform("Heat" + i).set(heat[i][0], heat[i][1], heat[i][2], heat[i][3]);
        sh.safeGetUniform("HeatZ0").set(z[0], z[1], z[2], z[3]);
        sh.safeGetUniform("HeatZ1").set(z[4], z[5], z[6], z[7]);
        sh.safeGetUniform("DesertHaze").set(on ? desert : 0f);
    }

    /** procura os blocos quentes em volta e escolhe fontes espalhadas (as mais perto primeiro) */
    private static void scan(Level lvl, BlockPos at) {
        List<Src> found = new ArrayList<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = -DOWN; dy <= UP; dy++)
            for (int dx = -RANGE; dx <= RANGE; dx++)
                for (int dz = -RANGE; dz <= RANGE; dz++) {
                    p.set(at.getX() + dx, at.getY() + dy, at.getZ() + dz);
                    BlockState st = lvl.getBlockState(p);
                    float power; double top;
                    if (st.is(Blocks.FIRE) || st.is(Blocks.SOUL_FIRE)) { power = 0.8f; top = 0.4; }
                    else if (CampfireBlock.isLitCampfire(st)) { power = 0.6f; top = 0.7; }
                    else if (st.is(Blocks.MAGMA_BLOCK)) { power = 0.3f; top = 1.05; }
                    else if (st.getFluidState().is(FluidTags.LAVA)) {
                        // so a superficie (com ar em cima) esquenta o ar que se ve
                        if (!lvl.getBlockState(p.above()).isAir()) continue;
                        power = 1f; top = 0.95;
                    } else continue;
                    found.add(new Src(p.getX() + 0.5, p.getY() + top, p.getZ() + 0.5, power));
                }
        double cx = at.getX() + 0.5, cy = at.getY() + 0.5, cz = at.getZ() + 0.5;
        found.sort((a, b) -> Double.compare(d2(a, cx, cy, cz), d2(b, cx, cy, cz)));
        sources.clear();
        for (Src s : found) {
            boolean near = false;
            for (Src o : sources) if (d2(o, s.x, s.y, s.z) < 2.6 * 2.6) { near = true; break; }
            if (near) continue;
            sources.add(s);
            if (sources.size() >= MAX * 2) break;   // sobra para as que estiverem fora da tela
        }
    }

    private static double d2(Src s, double x, double y, double z) {
        return (s.x - x) * (s.x - x) + (s.y - y) * (s.y - y) + (s.z - z) * (s.z - z);
    }
}
