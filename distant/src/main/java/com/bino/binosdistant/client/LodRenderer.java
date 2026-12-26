package com.bino.binosdistant.client;

import com.bino.binosdistant.BinosDistant;
import com.bino.binosdistant.DistantConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.List;

// Abre e fecha o LodWorld e desenha o que ele escolheu, no meio do desenho do proprio jogo (LevelRendererMixin): o solido
// logo depois do terreno solido, a agua logo antes da agua. O shader e' o do jogo; com shaderpack, o Iris troca pelo dele
// como faz com qualquer terreno, entao funciona com qualquer pack, mesmo os que nao conhecem terreno distante.
@EventBusSubscriber(modid = BinosDistant.MOD_ID, value = Dist.CLIENT)
public final class LodRenderer {
    private LodRenderer() {}

    private static LodWorld world;
    private static boolean broken;

    // ------------------------------------------------------------------ vida

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (world != null && (world.level != mc.level || !DistantConfig.on())) stop();
        open(mc);
        if (world != null) world.tick(mc);
    }

    private static void open(Minecraft mc) {
        ClientLevel level = mc.level;
        // gameMode null = saindo do mundo; overlay = as texturas ainda estao carregando
        if (world != null || broken || level == null || mc.gameMode == null || mc.getOverlay() != null || !DistantConfig.on() || !LodWorld.supports(level)) return;
        try { world = new LodWorld(mc, level); } catch (Throwable t) { fail(t); }
    }

    private static void stop() {
        LodWorld w = world;
        world = null;
        if (w != null) w.close();
    }

    private static void fail(Throwable t) {
        broken = true;
        BinosDistant.LOGGER.error("Distant+: erro; o terreno distante fica desligado ate sair do mundo", t);
        stop();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        stop();
        broken = false;
    }

    @SubscribeEvent
    public static void onReload(RegisterShadersEvent e) { stop(); }   // texturas novas: reabre com as cores e o atlas novos

    @SubscribeEvent
    public static void onLoad(ChunkEvent.Load e) { chunk(e); }

    @SubscribeEvent
    public static void onUnload(ChunkEvent.Unload e) { chunk(e); }

    private static void chunk(ChunkEvent e) {
        if (!e.getLevel().isClientSide()) return;
        open(Minecraft.getInstance());
        if (world != null && e.getLevel() == world.level) world.chunk(e.getChunk());
    }

    // ------------------------------------------------------------------ desenho

    /** mapa de alturas para as sombras distantes (Shadows), ou -1 */
    static int heights() { return world == null ? -1 : world.shadows.texture(); }

    /** o terreno distante aparece neste quadro? (dentro da agua, da lava ou da neve fofa nao se ve longe) */
    public static boolean active() {
        return world != null && Minecraft.getInstance().gameRenderer.getMainCamera().getFluidInCamera() == FogType.NONE;
    }

    /** LevelRendererMixin: o jogo vai desenhar esta camada do terreno */
    public static void beforeLayer(RenderType layer, Matrix4f view, Matrix4f projection) {
        boolean water = layer == RenderType.translucent();
        if (!water && layer != RenderType.cutoutMipped() || !active() || Link.shadowPass()) return;
        try {
            // a posicao da camera do quadro, e nao a que veio na chamada: e' a mesma do frustum
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (!water) world.update(cam);
            draw(water ? layer : RenderType.solid(), water, cam, view, projection);
        } catch (Throwable t) { fail(t); }
    }

    private static void draw(RenderType layer, boolean water, Vec3 cam, Matrix4f view, Matrix4f projection) {
        Minecraft mc = Minecraft.getInstance();
        List<LodWorld.Node> nodes = world.visible;
        if (nodes.isEmpty()) return;
        layer.setupRenderState();
        ShaderInstance s = RenderSystem.getShader();
        if (s == null || s.CHUNK_OFFSET == null) {
            layer.clearRenderState();
            return;
        }
        s.setDefaultUniforms(VertexFormat.Mode.QUADS, view, projection, mc.getWindow());
        s.apply();
        var frustum = mc.levelRenderer.getFrustum();
        for (int i = 0; i < nodes.size(); i++) {
            LodWorld.Node n = nodes.get(water ? nodes.size() - 1 - i : i);   // solido da frente para tras, agua de tras para a frente
            VertexBuffer vbo = (water ? n.mesh.water : n.mesh.solid).vbo;
            if (vbo == null) continue;
            double x = (double) n.x * n.size(), z = (double) n.z * n.size();
            if (!frustum.isVisible(new AABB(x, n.mesh.low, z, x + n.size(), n.mesh.high, z + n.size()))) continue;
            world.ranges(n);
            int from = water ? n.solidRanges : 0, to = water ? n.ranges.length : n.solidRanges;
            if (from == to) continue;
            s.CHUNK_OFFSET.set((float) (x - cam.x), (float) -cam.y, (float) (z - cam.z));
            s.CHUNK_OFFSET.upload();
            vbo.bind();
            VertexFormat.IndexType type = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type();
            for (int k = from; k < to; k += 2)
                GlStateManager._drawElements(GL11.GL_TRIANGLES, n.ranges[k + 1] * 6, type.asGLType, (long) n.ranges[k] * 6 * type.bytes);
        }
        s.CHUNK_OFFSET.set(0f, 0f, 0f);
        s.clear();
        VertexBuffer.unbind();
        layer.clearRenderState();
    }
}
