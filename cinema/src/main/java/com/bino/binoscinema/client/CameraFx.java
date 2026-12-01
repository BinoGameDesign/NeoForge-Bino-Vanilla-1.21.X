package com.bino.binoscinema.client;

import com.bino.binoscinema.BinosCinema;
import com.bino.binoscinema.CinemaConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

// Efeitos de filme do Cinema+ (30/11). Calcula no cliente o que o shader "cinema_post" usa:
//  - EXPOSICAO AUTOMATICA: o "olho" se acostuma com a luz do lugar (luz do ceu x dia e luz de bloco onde a camera esta).
//    Saindo da caverna a tela estoura de claro e vai baixando (~1 s); entrando, fica escura e vai clareando (~3 s).
//  - COR: estilo escolhido (Natural, Quente, Frio, Desbotado, Noir, Sepia) e, se ligado, um toque pelo bioma (deserto e
//    savana quentes, neve fria, pantano esverdeado, Nether avermelhado, End arroxeado) que muda devagar ao trocar de bioma.
//  - DESFOQUE DE MOVIMENTO: a posicao/rotacao da camera do quadro anterior (o shader calcula o rastro de cada pixel).
//  - REFLEXO DE LENTE: onde o sol esta na tela.
//  - CAMERA TREMENDO (com cuidado: o Movement ja mexe a camera com o corpo): so em eventos - levar dano, explosao
//    perto, queda forte. Nada parado ou andando.
@EventBusSubscriber(modid = BinosCinema.MOD_ID, value = Dist.CLIENT)
public final class CameraFx {
    private CameraFx() {}

    private static float adapted = -1f, exposure = 1f;
    private static float tr = 1f, tg = 1f, tb = 1f, sat = 1f, contrast = 1f, lift = 0f;   // cor (suave)
    private static final Matrix4f prevViewProj = new Matrix4f();
    private static Vec3 prevCam;
    private static boolean hasPrev;
    private static long lastNs;
    private static float dt;
    private static float trauma;
    private static float lastFall, scotopic, wet, frost, heartPhase, lowHealth;
    private static boolean wasUnder;
    private static int lastHurt;
    private static boolean wasOnGround = true;

    /** chama a cada quadro antes de desenhar */
    static void update(Minecraft mc, float pt) {
        long now = System.nanoTime();
        dt = lastNs == 0 ? 0f : Mth.clamp((now - lastNs) / 1e9f, 0f, 0.1f);
        lastNs = now;
        var lvl = mc.level;
        Camera cam = mc.gameRenderer.getMainCamera();
        BlockPos at = BlockPos.containing(cam.getPosition());
        // ---- exposicao
        float day = lvl.getSkyDarken(pt);   // brilho do ceu agora (0,2 noite ... 1 dia; chuva escurece)
        float sky = lvl.dimensionType().hasSkyLight() ? lvl.getBrightness(LightLayer.SKY, at) / 15f * day : 0f;
        float block = lvl.getBrightness(LightLayer.BLOCK, at) / 15f * 0.75f;
        float scene = Math.max(Math.max(sky, block), 0.02f);
        if (adapted < 0) adapted = scene;
        // (30/11) o olho de verdade: no claro a pupila fecha rapido (~1 s); no escuro abre devagar (varios segundos).
        // Entrando num lugar escuro, primeiro quase nao se ve nada e a visao vai melhorando; ja acostumado ao escuro,
        // enxerga mais que o normal (a imagem fica mais clara) e as cores somem (visao noturna). Saindo para o claro de
        // repente, a tela estoura de branco e vai voltando.
        float speed = scene > adapted ? 1.4f : 0.3f;
        adapted += (scene - adapted) * (1f - (float) Math.exp(-speed * dt));
        float target = 1f;
        if (CinemaConfig.autoExposure()) {
            float ratio = (float) Math.pow((scene + 0.04f) / (adapted + 0.04f), 0.65f);           // diferenca para o acostumado
            float darkBoost = 1f + 1.1f * (1f - Mth.clamp((adapted - 0.04f) / 0.4f, 0f, 1f));    // acostumado ao escuro: ve mais
            target = Mth.clamp(ratio * darkBoost, 0.25f, 3.2f);
        }
        exposure += (target - exposure) * (1f - (float) Math.exp(-10f * dt));
        scotopic = CinemaConfig.autoExposure() ? 1f - Mth.clamp((adapted - 0.03f) / 0.3f, 0f, 1f) : 0f;
        // ---- lente molhada / congelando
        var pl = mc.player;
        if (pl != null && CinemaConfig.lensWeather()) {
            boolean under = pl.isEyeInFluid(FluidTags.WATER);
            if (wasUnder && !under) wet = 1f;                                          // saiu da agua: lente cheia de gotas
            wasUnder = under;
            boolean rain = lvl.isRainingAt(BlockPos.containing(cam.getPosition()).above()) && cam.getXRot() < -15f;
            if (rain) wet = Math.min(0.55f, wet + dt * 0.15f);                         // chuva olhando para cima
            if (under) wet = 0f;
            wet = Math.max(0f, wet - dt * 0.22f);
            float cold = pl.getTicksFrozen() > 0 ? Mth.clamp(pl.getTicksFrozen() / 140f, 0f, 1f) : 0f;
            if (lvl.getBiome(at).value().coldEnoughToSnow(at) && lvl.isRaining() && sky > 0.3f) cold = Math.max(cold, 0.35f);
            frost += (cold - frost) * (1f - (float) Math.exp(-0.6f * dt));
        } else { wet = 0f; frost = 0f; }
        // ---- pouca vida: pulso com o coracao (mais rapido quanto menos vida)
        if (pl != null && CinemaConfig.lowHealth() && !pl.isCreative() && !pl.isSpectator()) {
            float hp = pl.getHealth() / Math.max(1f, pl.getMaxHealth());
            float low = Mth.clamp((0.35f - hp) / 0.3f, 0f, 1f);
            float bpm = 70f + 70f * low;
            heartPhase = (heartPhase + dt * bpm / 60f) % 1f;
            float beat = (float) (Math.exp(-heartPhase * 14f) + 0.6 * Math.exp(-Math.abs(heartPhase - 0.22f) * 18f));
            lowHealth = low * (0.55f + 0.45f * Math.min(1f, beat));
        } else lowHealth = 0f;
        // ---- cor (estilo + bioma)
        float r = 1, g = 1, b = 1, s = 1, c = 1, l = 0;
        switch (CinemaConfig.colorStyle()) {
            case WARM -> { r = 1.07f; g = 1.0f; b = 0.88f; s = 1.06f; }
            case COLD -> { r = 0.9f; g = 0.98f; b = 1.1f; s = 0.95f; }
            case FADED -> { s = 0.75f; c = 0.85f; l = 0.06f; }
            case NOIR -> { s = 0f; c = 1.3f; }
            case SEPIA -> { s = 0f; r = 1.08f; g = 0.94f; b = 0.74f; c = 1.05f; }
            default -> { }
        }
        if (CinemaConfig.biomeColor()) {
            float[] bt = biomeTint(mc, at);
            r *= bt[0]; g *= bt[1]; b *= bt[2];
        }
        float k = 1f - (float) Math.exp(-0.8f * dt);   // troca de cor devagar (alguns segundos)
        tr += (r - tr) * k; tg += (g - tg) * k; tb += (b - tb) * k;
        sat += (s - sat) * k * 3f; contrast += (c - contrast) * k * 3f; lift += (l - lift) * k * 3f;
        // ---- tremor por eventos
        var p = mc.player;
        if (p != null) {
            if (p.hurtTime > lastHurt) addTrauma(0.35f);   // levou dano agora
            lastHurt = p.hurtTime;
            if (!p.onGround()) lastFall = p.fallDistance;
            else if (!wasOnGround && lastFall > 4f) addTrauma(Math.min(0.6f, (lastFall - 3f) * 0.08f));
            wasOnGround = p.onGround();
        }
        trauma = Math.max(0f, trauma - dt * 0.9f);
    }

    /** algo forte aconteceu (dano, explosao, queda): a camera treme (0..1, soma) */
    public static void addTrauma(float t) { if (CinemaConfig.cameraShake()) trauma = Math.min(1f, trauma + t); }

    private static float[] biomeTint(Minecraft mc, BlockPos at) {
        var lvl = mc.level;
        if (!lvl.dimensionType().hasSkyLight()) {
            return lvl.dimensionType().ultraWarm() ? new float[]{1.08f, 0.95f, 0.88f} : new float[]{0.97f, 0.94f, 1.06f};
        }
        Holder<Biome> bio = lvl.getBiome(at);
        if (bio.is(Biomes.SWAMP) || bio.is(Biomes.MANGROVE_SWAMP)) return new float[]{0.97f, 1.03f, 0.95f};
        float t = bio.value().getBaseTemperature();
        if (t >= 1.5f) return new float[]{1.06f, 1.0f, 0.9f};       // deserto, badlands, savana
        if (t <= 0.15f) return new float[]{0.95f, 0.99f, 1.07f};     // neve, gelo
        if (bio.is(BiomeTags.IS_JUNGLE)) return new float[]{0.99f, 1.03f, 0.97f};
        return new float[]{1f, 1f, 1f};
    }

    // ---------------------------------------------------------------- uniformes do shader
    static void setUniforms(ShaderInstance sh, Minecraft mc, float pt, Matrix4f proj, int w, int h) {
        Camera cam = mc.gameRenderer.getMainCamera();
        Matrix4f rot = new Matrix4f().rotation(cam.rotation().conjugate(new Quaternionf()));
        Matrix4f viewProj = new Matrix4f(proj).mul(rot);
        Vec3 pos = cam.getPosition();
        // anterior: rotacao/projecao do quadro passado, deslocada pelo quanto a camera andou
        Matrix4f prev = new Matrix4f(prevViewProj);
        float blur = CinemaConfig.motionBlur();
        if (!hasPrev || prevCam == null || prevCam.distanceToSqr(pos) > 16 || mc.isPaused()) { prev.set(viewProj); blur = 0; }
        else {
            Vector3f d = new Vector3f((float) (pos.x - prevCam.x), (float) (pos.y - prevCam.y), (float) (pos.z - prevCam.z));
            prev.translate(d);
        }
        prevViewProj.set(viewProj);
        prevCam = pos;
        hasPrev = true;

        sh.safeGetUniform("InvProj").set(new Matrix4f(proj).invert());
        sh.safeGetUniform("InvRot").set(new Matrix4f(rot).invert());
        sh.safeGetUniform("PrevViewProj").set(prev);
        sh.safeGetUniform("ScreenSize").set((float) w, (float) h);
        sh.safeGetUniform("Time").set((System.nanoTime() / 1e9f) % 1000f);
        sh.safeGetUniform("MotionBlur").set(blur);
        sh.safeGetUniform("Exposure").set(exposure);
        sh.safeGetUniform("Tint").set(tr, tg, tb);
        sh.safeGetUniform("Grade").set(sat, contrast, lift);
        sh.safeGetUniform("Grain").set(CinemaConfig.grain());
        sh.safeGetUniform("Vignette").set(CinemaConfig.vignette());
        sh.safeGetUniform("Chromatic").set(CinemaConfig.chromatic() * 4f * h / 1080f);
        // sol na tela (reflexo de lente)
        float flare = 0f, sx = -10f, sy = -10f;
        var lvl = mc.level;
        if (CinemaConfig.lensFlare() && lvl.dimensionType().hasSkyLight() && !mc.player.isEyeInFluid(FluidTags.WATER)) {
            float a = lvl.getTimeOfDay(pt) * Mth.TWO_PI;
            Vector4f dir = new Vector4f(-Mth.sin(a), Mth.cos(a), 0f, 0f);
            float up = dir.y;
            Vector4f clip = new Matrix4f(viewProj).transform(new Vector4f(dir.x, dir.y, dir.z, 0f));
            if (clip.w > 0.01f && up > -0.05f) {
                sx = (clip.x / clip.w) * 0.5f + 0.5f;
                sy = (clip.y / clip.w) * 0.5f + 0.5f;
                flare = Mth.clamp((up + 0.05f) * 6f, 0f, 1f) * (1f - lvl.getRainLevel(pt) * 0.9f);
            }
        }
        sh.safeGetUniform("Sun").set(sx, sy, flare);
        sh.safeGetUniform("Lens").set(wet, frost, lowHealth);
        sh.safeGetUniform("Scotopic").set(scotopic);
    }

    // ---------------------------------------------------------------- camera tremendo
    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles e) {
        if (trauma <= 0.001f || !CinemaConfig.cameraShake()) return;
        float t = (float) (System.nanoTime() / 1e9 % 1000.0);
        float k = trauma * trauma;
        e.setYaw(e.getYaw() + noise(t * 18f, 1f) * 2.2f * k);
        e.setPitch(e.getPitch() + noise(t * 18f, 7f) * 1.8f * k);
        e.setRoll(e.getRoll() + noise(t * 15f, 13f) * 2.6f * k);
    }

    private static float noise(float t, float seed) {
        return (Mth.sin(t + seed) * 0.6f + Mth.sin(t * 1.7f + seed * 3f) * 0.3f + Mth.sin(t * 3.1f + seed * 5f) * 0.1f);
    }
}
