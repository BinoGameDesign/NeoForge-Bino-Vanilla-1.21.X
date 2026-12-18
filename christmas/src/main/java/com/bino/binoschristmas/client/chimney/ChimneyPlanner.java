package com.bino.binoschristmas.client.chimney;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.chimney.ChimneyBuild;
import com.bino.binoschristmas.chimney.FireplaceBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.network.PacketDistributor;

// (15/12, pedido do Bino) Projeto da chamine: depois de colocar a lareira (ou agachado + mao vazia nela), aparece em
// cima o "schematic" dos tubos e do topo: pecas azul-claro bem transparentes, contorno branco de cada peca e a caixa
// azul em volta de tudo. Rodinha do mouse sobe/desce a altura; botao direito monta; botao esquerdo cancela e tira a
// lareira do lugar (volta para o inventario); se afastar so fecha o projeto. Peca que bateria em algum bloco fica vermelha (e nao deixa montar). Painel de teclas: ChimneyPlannerHud.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class ChimneyPlanner {
    private ChimneyPlanner() {}

    private static BlockPos fireplace;
    private static int height = ChimneyBuild.DEFAULT;
    private static boolean wasSneaking;
    private static boolean armed;   // so aceita o botao direito depois de soltar o clique que colocou a lareira

    public static void start(BlockPos pos) {
        fireplace = pos.immutable();
        armed = false;
        var p = Minecraft.getInstance().player;
        wasSneaking = p != null && p.isShiftKeyDown();
        hint();
    }

    public static void stop() { fireplace = null; }

    private static boolean blocked() {
        var level = Minecraft.getInstance().level;
        for (int i = 1; i <= height + 1; i++) if (!ChimneyBuild.free(level, fireplace.above(i))) return true;
        return false;
    }

    private static void hint() { }   // (15/12) o texto agora e o painel ChimneyPlannerHud

    public static boolean active() { return fireplace != null; }
    public static int height() { return height; }
    public static boolean isBlocked() { return fireplace != null && blocked(); }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (fireplace == null) return;
        if (mc.player == null || mc.level == null || !(mc.level.getBlockState(fireplace).getBlock() instanceof FireplaceBlock)
                || ChimneyBuild.hasChimney(mc.level, fireplace) || mc.player.distanceToSqr(fireplace.getCenter()) > 16 * 16) { stop(); return; }
        wasSneaking = mc.player.isShiftKeyDown();
        if (!mc.options.keyUse.isDown()) armed = true;
    }

    // rodinha do mouse: altura
    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent e) {
        var mc = Minecraft.getInstance();
        if (fireplace == null || mc.screen != null || mc.player == null) return;
        int d = e.getScrollDeltaY() > 0 ? 1 : e.getScrollDeltaY() < 0 ? -1 : 0;
        if (d == 0) return;
        height = Math.max(ChimneyBuild.MIN, Math.min(ChimneyBuild.MAX, height + d));
        e.setCanceled(true);   // nao troca o item da mao
        hint();
    }

    // botao esquerdo: cancela (sem bater/quebrar nada); botao direito: monta (de qualquer lugar perto)
    @SubscribeEvent
    public static void onUse(InputEvent.InteractionKeyMappingTriggered e) {
        var mc = Minecraft.getInstance();
        if (fireplace == null) return;
        if (e.isAttack()) {
            e.setCanceled(true);
            e.setSwingHand(false);
            PacketDistributor.sendToServer(new ChimneyBuild.Cancel(fireplace));   // (15/12) a lareira sai do lugar e volta
            stop();
            if (mc.player != null) mc.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.4f, 0.8f);
            return;
        }
        if (!e.isUseItem()) return;
        e.setCanceled(true);
        if (!armed) { e.setSwingHand(false); return; }
        e.setSwingHand(true);
        if (blocked()) { hint(); return; }
        if (!mc.player.getAbilities().instabuild && ChimneyBuild.bricks(mc.player) < ChimneyBuild.cost(height)) {
            mc.player.displayClientMessage(Component.translatable("chimney.binoschristmas.no_bricks", ChimneyBuild.cost(height)), true);
            return;
        }
        PacketDistributor.sendToServer(new ChimneyBuild.Build(fireplace, height));
        stop();
    }

    // desenho: pecas azul-claro bem transparentes + contorno branco de cada peca + caixa azul em volta de tudo
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (fireplace == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        PoseStack ps = e.getPoseStack();
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        // (15/12) entityTranslucent no atlas dos blocos: respeita a transparencia tambem com shaders (o "translucent"
        // dos blocos ficava quase opaco no Iris)
        RenderType ghost = RenderType.entityTranslucent(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
        VertexConsumer base = buf.getBuffer(ghost);
        boolean anyBad = false;
        for (int i = 1; i <= height + 1; i++) {
            BlockPos p = fireplace.above(i);
            BlockState st = (i <= height ? ChristmasRegistry.CHIMNEY_PIPE.get() : ChristmasRegistry.CHIMNEY_TOP.get()).defaultBlockState();
            boolean bad = !ChimneyBuild.free(mc.level, p);
            anyBad |= bad;
            BakedModel model = mc.getBlockRenderer().getBlockModel(st);
            ps.pushPose();
            ps.translate(p.getX() - cam.x, p.getY() - cam.y, p.getZ() - cam.z);
            VertexConsumer vc = new Tint(base, bad ? 255 : 40, bad ? 60 : 125, bad ? 60 : 255, bad ? 130 : 105);
            mc.getBlockRenderer().getModelRenderer().renderModel(ps.last(), vc, st, model, 1f, 1f, 1f, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    ModelData.EMPTY, RenderType.cutout());
            ps.popPose();
        }
        buf.endBatch(ghost);
        // linhas
        VertexConsumer lines = buf.getBuffer(RenderType.lines());
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        for (int i = 1; i <= height + 1; i++) {
            BlockPos p = fireplace.above(i);
            BlockState st = (i <= height ? ChristmasRegistry.CHIMNEY_PIPE.get() : ChristmasRegistry.CHIMNEY_TOP.get()).defaultBlockState();
            boolean bad = !ChimneyBuild.free(mc.level, p);
            net.minecraft.world.phys.AABB box = st.getShape(mc.level, p).bounds().move(p);
            net.minecraft.client.renderer.LevelRenderer.renderLineBox(ps, lines, box, 1f, bad ? 0.35f : 1f, bad ? 0.35f : 1f, bad ? 0.9f : 0.45f);
        }
        net.minecraft.world.phys.AABB all = new net.minecraft.world.phys.AABB(fireplace.above()).expandTowards(0, height, 0).inflate(0.02);
        net.minecraft.client.renderer.LevelRenderer.renderLineBox(ps, lines, all, anyBad ? 1f : 0.3f, anyBad ? 0.3f : 0.62f, anyBad ? 0.3f : 1f, 1f);
        ps.popPose();
        buf.endBatch(RenderType.lines());
    }

    // (15/12) o papel fica sempre por cima dos blocos: desenhado no fim do mundo, depois de limpar a profundidade
    @SubscribeEvent
    public static void onRenderPaper(RenderLevelStageEvent e) {
        if (fireplace == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var mc = Minecraft.getInstance();
        com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        // AFTER_LEVEL roda depois do renderLevel, quando a rotacao da camera ja saiu do model-view: sem isto o papel
        // aparecia torto e cortado num canto da tela. Poe a rotacao de volta na pose.
        PoseStack ps = new PoseStack();
        ps.mulPose(e.getModelViewMatrix());
        paper(ps, e.getCamera(), mc.renderBuffers().bufferSource(), blocked());
    }

    private static final net.minecraft.resources.ResourceLocation WHITE = BinosChristmas.id("textures/misc/white.png");

    // "papel de projeto" flutuando a direita da chamine, virado para quem olha: papel azul liso, borda branca dupla,
    // texto branco (como planta baixa). Mostra a altura, os tijolos que precisa (e quantos tem) e os 3 botoes.
    private static void paper(PoseStack ps, net.minecraft.client.Camera camera, MultiBufferSource.BufferSource buf, boolean bad) {
        var mc = Minecraft.getInstance();
        var font = mc.font;
        Vec3 cam = camera.getPosition();
        org.joml.Vector3f left = camera.getLeftVector();
        double midY = fireplace.getY() + 1 + Math.min(height + 1, 5) * 0.5;
        Vec3 at = new Vec3(fireplace.getX() + 0.5 - left.x() * 1.35, Math.min(midY, cam.y + 1.2), fireplace.getZ() + 0.5 - left.z() * 1.35);
        int need = ChimneyBuild.cost(height), have = mc.player.getAbilities().instabuild ? need : ChimneyBuild.bricks(mc.player);
        boolean poor = have < need;
        Component[] lines = {
                Component.translatable("chimney.binoschristmas.paper.title"),
                Component.translatable(bad ? "chimney.binoschristmas.paper.blocked" : "chimney.binoschristmas.paper.height", height),
                mc.player.getAbilities().instabuild ? Component.translatable("chimney.binoschristmas.paper.bricks_creative", need)
                        : Component.translatable("chimney.binoschristmas.paper.bricks", need, have),
                Component.translatable("chimney.binoschristmas.paper.scroll"),
                Component.translatable("chimney.binoschristmas.paper.right"),
                Component.translatable("chimney.binoschristmas.paper.left")};
        int w = 0;
        for (int i = 0; i < lines.length; i++) w = Math.max(w, font.width(lines[i]) + (i == 2 ? 12 : 0));   // linha dos tijolos tem o icone
        int pad = 7, W = w + pad * 2, H = pad * 2 + 12 + 11 + 13 + 3 * 10 + 6;
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.mulPose(camera.rotation());
        float sc = 0.016f;
        ps.scale(sc, -sc, sc);
        ps.translate(0, -H / 2f, 0);   // canto esquerdo do papel encostado do lado da chamine, centrado na altura
        var pose = ps.last();
        RenderType bgType = RenderType.entityTranslucent(WHITE);   // (15/12) desenhado como entidade: aparece com shaders
        VertexConsumer bg = buf.getBuffer(bgType);
        int light = 0xF000F0;
        // papel azul + quadriculado + borda branca dupla
        quad(bg, pose, 0, 0, W, H, bad ? 0xF0802A2A : 0xF02456A6, light, 0f);
        int lc = 0xE6FFFFFF;
        quad(bg, pose, 0, 0, W, 0.8f, lc, light, 0.8f); quad(bg, pose, 0, H - 0.8f, W, H, lc, light, 0.8f);
        quad(bg, pose, 0, 0, 0.8f, H, lc, light, 0.8f); quad(bg, pose, W - 0.8f, 0, W, H, lc, light, 0.8f);
        quad(bg, pose, 2.5f, 2.5f, W - 2.5f, 2.9f, 0x99FFFFFF, light, 0.8f);
        quad(bg, pose, 2.5f, H - 2.9f, W - 2.5f, H - 2.5f, 0x99FFFFFF, light, 0.8f);
        quad(bg, pose, pad, pad + 11, W - pad, pad + 11.5f, 0xCCFFFFFF, light, 0.8f);   // linha embaixo do titulo
        buf.endBatch(bgType);
        // texto (um pouco a frente do papel: +z aponta para a camera)
        ps.translate(0, 0, 1.5f);
        var m = ps.last().pose();
        int y = pad;
        for (int i = 0; i < lines.length; i++) {
            Component c = lines[i];
            int x = i == 0 ? (W - font.width(c)) / 2 : pad + (i == 2 ? 12 : 0);
            if (i == 2) {   // icone do tijolo, como no painel do Alt
                ps.pushPose();
                ps.translate(pad + 4.5f, y + 3.5f, 1f);
                ps.scale(10f, -10f, 0.5f);
                mc.getItemRenderer().renderStatic(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BRICK),
                        net.minecraft.world.item.ItemDisplayContext.GUI, light, OverlayTexture.NO_OVERLAY, ps, buf, mc.level, 0);
                ps.popPose();
                m = ps.last().pose();
            }
            int col = i == 0 ? 0xFFFFFFFF : i == 1 ? (bad ? 0xFFFFD0D0 : 0xFFDDEEFF) : i == 2 ? (poor ? 0xFFFF9090 : 0xFFFFE6A0) : 0xFFFFFFFF;
            font.drawInBatch(c, x, y, col, false, m, buf, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, light);
            y += i == 0 ? 15 : i == 1 ? 11 : i == 2 ? 13 : 10;
        }
        buf.endBatch();
        ps.popPose();
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float x1, float y1, int argb, int light, float z) {
        float[][] v = {{x0, y0}, {x0, y1}, {x1, y1}, {x1, y0}};
        for (int pass = 0; pass < 2; pass++)   // os dois lados
            for (int i = 0; i < 4; i++) {
                float[] q = v[pass == 0 ? i : 3 - i];
                vc.addVertex(p.pose(), q[0], q[1], z).setColor(argb).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light).setNormal(p, 0f, 0f, pass == 0 ? 1f : -1f);
            }
    }

    // pinta tudo de uma cor so, meio transparente (o "papel azul" do projeto)
    record Tint(VertexConsumer d, int r, int g, int b, int a) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { d.addVertex(x, y, z); return this; }
        @Override public VertexConsumer setColor(int r0, int g0, int b0, int a0) { d.setColor(r * r0 / 255, g * g0 / 255, b * b0 / 255, a); return this; }
        @Override public VertexConsumer setUv(float u, float v) { d.setUv(u, v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { d.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { d.setUv2(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { d.setNormal(x, y, z); return this; }
    }
}
