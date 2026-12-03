package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import com.bino.binosnatural.ocean.OceanState;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.io.IOException;
import java.lang.reflect.Method;

// Liga tudo do mar no cliente (02/12): decide se o mar novo e' desenhado (sem shaderpack, opcao ligada, mundo com ceu),
// avisa as threads dos chunks (esconder a face de cima da agua do jogo), refaz os chunks quando isso muda, mantem a
// mascara e desenha depois da agua do jogo.
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT)
public final class OceanClient {
    private OceanClient() {}

    static {
        com.bino.binosnatural.ocean.OceanPhysics.wantsUp = p -> p instanceof net.minecraft.client.player.LocalPlayer lp && lp.input.jumping;
    }

    /** o mar novo esta sendo desenhado neste quadro */
    public static boolean drawing;
    public static float pt;
    private static boolean lastHide;
    public static boolean iris;   // shaderpack ligado neste quadro

    @SubscribeEvent
    public static void registerParticles(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(com.bino.binosnatural.NaturalParticles.SEA_SPRAY.get(), com.bino.binosnatural.client.fx.SprayParticle.Provider::new);
    }

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent e) throws IOException {
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "natural_ocean"), DefaultVertexFormat.POSITION), s -> OceanRenderer.shader = s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "natural_caustics"), DefaultVertexFormat.POSITION), s -> OceanRenderer.caustics = s);
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            iris = irisShaders();
            boolean hide = NaturalConfig.oceanRender() && NaturalConfig.waves() && (!iris || (NaturalConfig.oceanWithShaders() && IrisDepth.available()))
                    && level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
            OceanState.seaLevel = level.getSeaLevel();
            // (02/12 noite) com shaderpack a agua do jogo FICA: o shaderpack usa ela para a vista de baixo d'agua (raios
            // de sol, a superficie vista de baixo, cor). O mar novo e' desenhado por cima dela, so acima d'agua.
            boolean hideTop = hide && !iris;
            OceanState.hideVanillaTop = hideTop;
            if (hideTop != lastHide) {
                lastHide = hideTop;
                mc.levelRenderer.allChanged();   // refaz os chunks: a face da agua some/volta
            }
            drawing = hide;
            if (hide) OceanMask.frame(level, mc.gameRenderer.getMainCamera().getBlockPosition().getX() >> 4,
                    mc.gameRenderer.getMainCamera().getBlockPosition().getZ() >> 4);
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS && drawing) {
            OceanRenderer.capture(e, pt);
            if (!iris) { draw(level, false); caustics(level, false); }
        }
    }

    private static void caustics(ClientLevel level, boolean withIris) {
        if (Minecraft.getInstance().gameRenderer.getMainCamera().getFluidInCamera() != net.minecraft.world.level.material.FogType.WATER) return;
        try { OceanRenderer.drawCaustics(level, withIris); }
        catch (Throwable t) { BinosNatural.LOGGER.error("Luz do fundo do Natural+ falhou; desligando ate reiniciar", t); OceanRenderer.caustics = null; }
    }

    private static void draw(ClientLevel level, boolean withIris) {
        try { OceanRenderer.draw(level, withIris); }
        catch (Throwable t) { BinosNatural.LOGGER.error("Mar do Natural+ falhou ao desenhar; desligando ate reiniciar", t); OceanRenderer.shader = null; }
    }

    /** fim do desenho do mundo (GameRendererOceanMixin): com shaderpack, o mar entra por cima da imagem pronta */
    public static void afterLevel() {
        ClientLevel level = Minecraft.getInstance().level;
        // (03/12) com shaderpack, embaixo d'agua (pelo bloco de agua do jogo) quem desenha e' so o shaderpack
        if (level != null && drawing && iris
                && Minecraft.getInstance().gameRenderer.getMainCamera().getFluidInCamera() != net.minecraft.world.level.material.FogType.WATER)
            draw(level, true);
        else if (level != null && drawing && iris) caustics(level, true);   // (03/12) embaixo d'agua: luz do sol no fundo
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load e) {
        if (e.getLevel().isClientSide()) OceanMask.chunkLoaded(e.getChunk().getPos().x, e.getChunk().getPos().z);
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload e) {
        if (e.getLevel().isClientSide()) OceanMask.chunkUnloaded(e.getChunk().getPos().x, e.getChunk().getPos().z);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) OceanMask.clear();
    }

    // ---- shaderpack ligado? (Iris, sem depender dele)
    private static boolean irisChecked;
    private static Object irisApi;
    private static Method irisInUse;

    public static boolean irisShaders() {
        if (!irisChecked) {
            irisChecked = true;
            try {
                Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi = c.getMethod("getInstance").invoke(null);
                irisInUse = c.getMethod("isShaderPackInUse");
            } catch (Throwable ignored) { irisInUse = null; }
        }
        if (irisInUse == null) return false;
        try { return (Boolean) irisInUse.invoke(irisApi); } catch (Throwable t) { return false; }
    }
}
