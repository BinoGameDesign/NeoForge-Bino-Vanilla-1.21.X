package com.bino.binosvanillaplus.client.lookat;

import com.bino.binosvanillaplus.BinosVanillaMod;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.ModList;

// Painel "olhando para": mostra nome, mod e detalhes do bloco/entidade sob a mira.
public class LookAtHud {
    // (01/12) modo: 0 = so segurando o "Mostrar visor" (Alt esquerdo), 1 = sempre, 2 = desligado. A tecla J troca.
    public static int mode = 0;
    public static boolean enabled = true;   // (antigo; continua valendo como "nao desligado")

    public static boolean visibleNow() {
        if (mode == 2) return false;
        if (mode == 1) return true;
        return com.bino.binosvanillaplus.client.hud.BinoHud.SHOW.isDown();
    }

    // Se o jogador usa Jade/WTHIT/The One Probe, o painel deles mostra tudo (inclusive o nosso, via plugin)
    // e o nosso some para nao ficar um em cima do outro.
    private static Boolean otherHud;
    public static boolean otherHudLoaded() {
        if (otherHud == null) {
            ModList ml = ModList.get();
            otherHud = ml.isLoaded("jade") || ml.isLoaded("wthit") || ml.isLoaded("waila") || ml.isLoaded("hwyla") || ml.isLoaded("theoneprobe");
        }
        return otherHud;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || !visibleNow() || otherHudLoaded() || mc.player == null || mc.level == null || mc.options.hideGui
                || mc.screen != null || mc.getDebugOverlay().showDebugScreen()) { LookAtTarget.clear(); return; }

        LookAtInfo info = collect(mc);
        if (info == null) { LookAtTarget.clear(); return; }
        outline(g);
        draw(g, mc.font, info);
    }

    private static LookAtInfo collect(Minecraft mc) {
        HitResult hit = mc.hitResult;
        if (hit == null) return null;
        LookAtInfo info = new LookAtInfo();

        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = bhr.getBlockPos();
            BlockState state = mc.level.getBlockState(pos);
            if (state.isAir()) return null;
            ItemStack icon = state.getBlock().getCloneItemStack(mc.level, pos, state);
            if (icon.isEmpty()) icon = new ItemStack(state.getBlock());
            info.icon = icon;
            info.title = state.getBlock().getName();
            info.modName = modName(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace());
            for (LookAtProvider p : LookAtRegistry.PROVIDERS) p.appendBlock(info, mc.level, pos, state, mc.player);
            var shape = state.getShape(mc.level, pos);
            LookAtTarget.set(shape.isEmpty() ? new net.minecraft.world.phys.AABB(pos) : shape.bounds().move(pos), null);
            return info;
        }
        if (hit instanceof EntityHitResult ehr && hit.getType() == HitResult.Type.ENTITY) {
            Entity e = ehr.getEntity();
            if (com.bino.binosvanillaplus.client.map.MobIcons.hasFace(e)) info.entity = e;
            SpawnEggItem egg = SpawnEggItem.byId(e.getType());
            if (egg != null) info.icon = new ItemStack(egg);
            info.title = e.getDisplayName();
            info.modName = modName(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace());
            for (LookAtProvider p : LookAtRegistry.PROVIDERS) p.appendEntity(info, mc.level, e, mc.player);
            float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
            net.minecraft.world.phys.Vec3 lerp = e.getPosition(pt).subtract(e.position());
            LookAtTarget.set(e.getBoundingBox().move(lerp), e);
            return info;
        }
        return null;
    }

    private static Component modName(String ns) {
        String name = ns.equals("minecraft") ? "Minecraft"
                : ModList.get().getModContainerById(ns).map(c -> c.getModInfo().getDisplayName()).orElse(ns);
        return Component.literal(name).withStyle(net.minecraft.ChatFormatting.BLUE, net.minecraft.ChatFormatting.ITALIC);
    }

    // gema colorida por faixa (1-20 verde, 21-40 ciano, 41-60 azul, 61-80 laranja, 81-99 vermelha, 100 roxa) com o nivel dentro
    public static void levelGem(GuiGraphics g, Font font, int level, int x, int y, int size) {
        String c = level >= 100 ? "purple" : level > 80 ? "red" : level > 60 ? "orange" : level > 40 ? "blue" : level > 20 ? "cyan" : "green";
        g.blit(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("binosvanillaplus", "textures/gui/level/gem_" + c + ".png"),
                x, y, size, size, 0, 0, 9, 9, 9, 9);
        String t = String.valueOf(level);
        float k = t.length() >= 3 ? 0.55f : 0.7f;
        g.pose().pushPose();
        g.pose().translate(x + size / 2f - font.width(t) * k / 2f, y + size / 2f - 3.5f * k, 0);
        g.pose().scale(k, k, 1f);
        g.drawString(font, t, 0, 0, 0xFFFFFFFF, true);
        g.pose().popPose();
    }

    // ================================================================ painel novo (01/12, modelo do Bino no Figma)
    // Cartao escuro ao lado do alvo (a direita do contorno branco), com o icone, o nome em branco e o mod em laranja,
    // vida em coracoes do HUD + gema de nivel, aliado/inimigo e as linhas dos providers. O cartao fica INCLINADO em
    // perspectiva (como os menus do Spatial GUI; codigo proprio): o lado de fora (direita) mais perto, e balanca atrasado
    // quando a camera gira, voltando com mola.
    private static final int BG = 0x4D000000, ORANGE = 0xFFFF8A1F;   // (01/12) fundo igual aos circulos das maos
    private static final net.minecraft.resources.ResourceLocation INTER =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "inter");
    private static final float BASE_ANGLE = 34f;   // inclinacao (graus) - (01/12) mais forte, a de 24 quase nao aparecia
    private static float swayX, swayY, lastYaw = Float.NaN, lastPitch, appear;
    private static float[] smooth;
    private static long lastMs;
    private static Object lastKey;

    // (01/12, segundo modelo do Bino) Pouca informacao: UM cartao a direita do alvo, o icone saindo pela borda esquerda,
    // nome e mod centralizados. Muita informacao: DOIS cartoes, um de cada lado do alvo - o da esquerda com o comeco
    // (icone na borda de dentro, nome e mod) e o da direita com o resto (vida, nivel, linhas). Os dois inclinados como
    // espelho: o lado de FORA de cada um vem para perto.
    private static final int SPLIT_AT = 3;   // a partir de quantas linhas extras (vida conta como uma) divide em dois

    private static void draw(GuiGraphics g, Font font, LookAtInfo info) {
        Minecraft mc = Minecraft.getInstance();
        int gw = g.guiWidth(), gh = g.guiHeight();
        long now = net.minecraft.Util.getMillis();
        float dt = lastMs == 0 ? 0f : net.minecraft.util.Mth.clamp((now - lastMs) / 1000f, 0f, 0.1f);
        lastMs = now;
        Object key = info.entity != null ? info.entity : info.title.getString();
        if (!java.util.Objects.equals(key, lastKey)) { appear = 0f; lastKey = key; }
        appear = Math.min(1f, appear + dt / 0.22f);
        float ap = 1f - (1f - appear) * (1f - appear) * (1f - appear);
        var cam = mc.gameRenderer.getMainCamera();
        float yaw = cam.getYRot(), pitch = cam.getXRot();
        if (Float.isNaN(lastYaw) || dt <= 0f) { lastYaw = yaw; lastPitch = pitch; }
        float dy = net.minecraft.util.Mth.wrapDegrees(yaw - lastYaw), dp = pitch - lastPitch;
        lastYaw = yaw; lastPitch = pitch;
        // (01/12) balanco simples e estavel (a mola antiga oscilava e o cartao "pulava" de um lado para o outro):
        // segue suave a velocidade de giro da camera, com limite
        float yawRate = dt > 0f ? dy / dt : 0f, pitchRate = dt > 0f ? dp / dt : 0f;
        float k = 1f - (float) Math.exp(-6f * dt);
        swayX += (net.minecraft.util.Mth.clamp(-yawRate * 0.04f, -10f, 10f) - swayX) * k;
        swayY += (net.minecraft.util.Mth.clamp(-pitchRate * 0.03f, -6f, 6f) - swayY) * k;

        // ---- medidas
        final int pad = 7, icon = 26, lineH = font.lineHeight + 3, gem = 12;
        final float small = 0.85f;
        Component title = info.title;   // (01/12) fonte do Minecraft
        Component modName = Component.literal(info.modName.getString());
        boolean hasBar = info.health >= 0 && info.maxHealth > 0;
        int extras = info.lines.size() + (hasBar ? 1 : 0);
        boolean split = extras >= SPLIT_AT;
        int headW = Math.max(font.width(title) + (info.level > 0 ? gem + 4 : 0), font.width(modName));
        int headH = lineH * 2 - 3;
        int extraW = hasBar ? (int) (10 * 9 + 4 + font.width(hpText(info)) * small) : 0;   // (01/12) os coracoes nao encolhem
        for (Component c : info.lines) extraW = Math.max(extraW, (int) (font.width(c) * small));
        int extraH = (hasBar ? 10 : 0) + Math.round(info.lines.size() * lineH * small);

        float[] r = LookAtTarget.rect(gw, gh);
        if (r != null) {
            if (smooth == null || appear < 0.05f) smooth = r.clone();
            else { float kk = 1f - (float) Math.exp(-25f * dt); for (int i = 0; i < 4; i++) smooth[i] += (r[i] - smooth[i]) * kk; }
            r = smooth;
        }
        float left, right, cy, top;
        if (r != null) { left = r[0]; right = r[2]; cy = (r[1] + r[3]) / 2f; top = r[1]; }
        else { left = gw / 2f - 30f; right = gw / 2f + 30f; cy = gh / 2f; top = cy - 20f; }
        final float GAP = 8f;   // (01/12) mais perto do alvo
        float iconOut = icon / 2f;   // quanto o icone sai pela borda do cartao

        // ---- perspectiva so para os cartoes: o plano z = 0 continua sendo a tela
        g.flush();
        org.joml.Matrix4f oldProj = new org.joml.Matrix4f(RenderSystem.getProjectionMatrix());
        com.mojang.blaze3d.vertex.VertexSorting oldSort = RenderSystem.getVertexSorting();
        float fovy = (float) Math.toRadians(45), dist = (gh / 2f) / (float) Math.tan(fovy / 2f);
        org.joml.Matrix4f proj = new org.joml.Matrix4f().perspective(fovy, gw / (float) gh, dist * 0.5f, dist * 2f)   // (01/12) perto/longe justos: mais precisao de profundidade
                .scale(1f, -1f, 1f).translate(-gw / 2f, -gh / 2f, -dist);
        RenderSystem.setProjectionMatrix(proj, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        org.joml.Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        int alpha = Math.round(ap * 255f), a24 = Math.max(4, alpha) << 24;
        float angle = BASE_ANGLE + (1f - ap) * 50f;
        // (01/12) o visor empilha as camadas subindo o "z" (200 por camada): na perspectiva isso jogava os cartoes para
        // tras da camera (nao apareciam). Comeca do zero.
        g.pose().pushPose();
        g.pose().setIdentity();
        try {
            if (!split) {
                // um cartao: icone saindo pela borda esquerda, nome/mod e linhas centralizados
                int w = pad * 2 + (int) iconOut + Math.max(headW, extraW), h = Math.max(pad * 2 + headH + (extras > 0 ? extraH + 3 : 0), icon + 6);
                float px = Math.min(right + GAP + iconOut, gw - 8 - w * 1.3f), py = net.minecraft.util.Mth.clamp(cy, h / 2f + 6, gh - h / 2f - 6);
                card(g, px, py, -(angle + swayX * 0.5f), 0, -h / 2, w, h, ap);
                int cx = (int) (iconOut + (w - iconOut) / 2f);
                int ty = -h / 2 + pad + (extras == 0 ? (h - pad * 2 - headH) / 2 : 0);
                ty = header(g, font, info, title, modName, cx, ty, lineH, gem, a24);
                if (extras > 0) extrasBlock(g, font, info, cx - extraW / 2, ty + 3, lineH, small, a24, hasBar);
                iconAt(g, info, -iconOut + 2, -icon / 2f, icon);
                endCard(g);
            } else {
                // dois cartoes da mesma altura, alinhados pelo topo do alvo
                int h = Math.max(pad * 2 + headH, pad * 2 + extraH);
                h = Math.max(h, icon + 6);
                float py = net.minecraft.util.Mth.clamp(Math.max(top, cy - h / 2f) + h / 2f, h / 2f + 6, gh - h / 2f - 6);
                // esquerda (o comeco): pivo na borda de dentro (direita), o lado de fora vem para perto
                int wl = pad * 2 + (int) iconOut + headW;
                float pxl = Math.max(left - GAP - iconOut, 8 + wl * 1.3f);
                card(g, pxl, py, angle + swayX * 0.5f, -wl, -h / 2, wl, h, ap);
                int cxl = (int) (-wl + (wl - iconOut) / 2f);
                header(g, font, info, title, modName, cxl, -h / 2 + pad, lineH, gem, a24);
                iconAt(g, info, -icon + iconOut - 2, -h / 2f + pad - 2, icon);
                endCard(g);
                // direita (o resto)
                int wr = pad * 2 + extraW;
                float pxr = Math.min(right + GAP, gw - 8 - wr * 1.3f);
                card(g, pxr, py, -(angle + swayX * 0.5f), 0, -h / 2, wr, h, ap);
                extrasBlock(g, font, info, pad, -h / 2 + pad, lineH, small, a24, hasBar);
                endCard(g);
            }
        } finally {
            g.pose().popPose();
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, oldSort);
            RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        }
    }

    /** contorno branco do bloco: so a silhueta de fora (sem as linhas de dentro), 1,6 px de interface */
    private static void outline(GuiGraphics g) {
        float[][] h = LookAtTarget.hull(g.guiWidth(), g.guiHeight());
        if (h == null || h.length < 3) return;
        final float th = 1.6f;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        org.joml.Matrix4f m = g.pose().last().pose();
        var buf = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < h.length; i++) {
            float[] a = h[i], b = h[(i + 1) % h.length];
            float dx = b[0] - a[0], dy = b[1] - a[1], l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l < 1e-3f) continue;
            // estende meio traco nas pontas (as quinas fecham sem buraco)
            float ux = dx / l * th / 2f, uy = dy / l * th / 2f, nx = -uy, ny = ux;
            buf.addVertex(m, a[0] - ux + nx, a[1] - uy + ny, 0).setColor(255, 255, 255, 242);
            buf.addVertex(m, a[0] - ux - nx, a[1] - uy - ny, 0).setColor(255, 255, 255, 242);
            buf.addVertex(m, b[0] + ux - nx, b[1] + uy - ny, 0).setColor(255, 255, 255, 242);
            buf.addVertex(m, b[0] + ux + nx, b[1] + uy + ny, 0).setColor(255, 255, 255, 242);
        }
        var mesh = buf.build();
        if (mesh != null) com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
    }

    /** comeca um cartao: posiciona, inclina (graus em Y, pivo no ponto px,py) e pinta o fundo de (x0,y0) w x h */
    private static void card(GuiGraphics g, float px, float py, float angleY, int x0, int y0, int w, int h, float ap) {
        g.pose().pushPose();
        g.pose().translate(px + swayX * 0.4f, py + swayY * 0.4f, 0f);
        g.pose().mulPose(com.mojang.math.Axis.YP.rotationDegrees(angleY));
        g.pose().mulPose(com.mojang.math.Axis.XP.rotationDegrees(swayY * 0.4f));
        g.pose().scale(1f, 1f, 0.1f);   // achata o "z" do visor (itens nao saltam do cartao)
        g.fill(x0, y0, x0 + w, y0 + h, (Math.round(((BG >>> 24) & 255) * ap) << 24) | (BG & 0xFFFFFF));
        // (01/12) o conteudo um pouco a frente do fundo: na mesma profundidade o texto e a sombra dele "brigavam" com o
        // fundo (listras pretas se mexendo)
        g.pose().translate(0f, 0f, 10f);
    }

    private static void endCard(GuiGraphics g) {
        g.flush();
        g.pose().popPose();
    }

    /** nome (com a gema) e mod, centralizados em cx; devolve o y de baixo */
    private static int header(GuiGraphics g, Font font, LookAtInfo info, Component title, Component modName, int cx, int ty,
                              int lineH, int gem, int a24) {
        int tw = font.width(title) + (info.level > 0 ? gem + 4 : 0);
        int x = cx - tw / 2;
        g.drawString(font, title, x, ty, a24 | 0xFFFFFF, true);
        if (info.level > 0) levelGem(g, font, info.level, x + font.width(title) + 4, ty + font.lineHeight / 2 - gem / 2, gem);
        ty += lineH;
        g.drawString(font, modName, cx - font.width(modName) / 2, ty, a24 | (ORANGE & 0xFFFFFF), true);
        return ty + lineH;
    }

    /** vida (coracoes) e as linhas extras, a partir de (x, y) */
    private static void extrasBlock(GuiGraphics g, Font font, LookAtInfo info, int x, int y, int lineH, float small, int a24, boolean hasBar) {
        if (hasBar) { hearts(g, font, info, x, y, small, a24); y += 10; }
        for (Component c : info.lines) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(small, small, 1f);
            g.drawString(font, c, 0, 0, a24 | 0xFFFFFF, true);
            g.pose().popPose();
            y += Math.round(lineH * small);
        }
    }

    /** o icone (rosto do mob ou item) com o canto de cima-esquerda em (x, y) */
    private static void iconAt(GuiGraphics g, LookAtInfo info, float x, float y, int icon) {
        if (info.entity != null) com.bino.binosvanillaplus.client.map.MobIcons.drawOpaque(g, info.entity, x + icon / 2f, y + icon / 2f, icon * 0.8f);
        else if (!info.icon.isEmpty()) {
            float ic = icon / 16f;
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(ic, ic, 1f);
            g.renderItem(info.icon, 0, 0);
            g.pose().popPose();
        }
    }

    private static final net.minecraft.resources.ResourceLocation HEARTS =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "textures/gui/hud/hearts.png");

    private static String hpText(LookAtInfo info) {
        return Math.round(info.health) + "/" + Math.round(info.maxHealth);
    }

    /** 10 coracoes do HUD (a vida em proporcao) + "vida/maxima" */
    private static void hearts(GuiGraphics g, Font font, LookAtInfo info, int x, int y, float small, int a24) {
        float frac = net.minecraft.util.Mth.clamp(info.health / info.maxHealth, 0f, 1f);
        int halves = Math.round(frac * 20f);
        if (info.health > 0 && halves == 0) halves = 1;
        for (int i = 0; i < 10; i++) {
            int col = halves >= i * 2 + 2 ? 0 : halves == i * 2 + 1 ? 1 : 2;
            g.pose().pushPose();
            g.pose().translate(x + i * 9, y, 0);
            g.pose().scale(8f / 29f, 8f / 29f, 1f);
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.blit(HEARTS, 0, 0, col * 29, 0, 29, 24, 87, 144);
            g.pose().popPose();
        }
        g.pose().pushPose();
        g.pose().translate(x + 10 * 9 + 3, y, 0);
        g.pose().scale(small, small, 1f);
        g.drawString(font, hpText(info), 0, 0, a24 | 0xFFC8C8, true);
        g.pose().popPose();
    }
}
