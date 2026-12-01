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
        if (!BlockSilhouette.draw(mc)) outline(g);   // (01/12) a silhueta de verdade (grama, flores...); senao o contorno da caixa
        draw(g, mc.font, info);
    }

    private static LookAtInfo collect(Minecraft mc) {
        HitResult hit = pick(mc);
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
            LookAtTarget.setBlock(pos, state);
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

    /** (01/12) o alvo: o do jogo, mas um mob/jogador/item atras de grama, flores e outras coisas sem colisao ganha da
     *  grama (e da para ver mobs ate 24 blocos) */
    private static HitResult pick(Minecraft mc) {
        HitResult hit = mc.hitResult;
        Entity cam = mc.getCameraEntity();
        if (cam == null || mc.level == null) return hit;
        if (hit instanceof EntityHitResult) return hit;
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
        net.minecraft.world.phys.Vec3 eye = cam.getEyePosition(pt), look = cam.getViewVector(pt);
        double max = 24.0;
        // ate onde a visao vai (so o que tem colisao para; grama nao)
        HitResult solid = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(look.scale(max)),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, cam));
        double reach = solid.getType() == HitResult.Type.MISS ? max : solid.getLocation().distanceTo(eye);
        net.minecraft.world.phys.Vec3 end = eye.add(look.scale(reach));
        EntityHitResult eh = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(cam, eye, end,
                cam.getBoundingBox().expandTowards(look.scale(reach)).inflate(1.0),
                e -> !e.isSpectator() && (e.isPickable() || e instanceof net.minecraft.world.entity.item.ItemEntity), reach * reach);
        if (eh == null) return hit;
        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            BlockState st = mc.level.getBlockState(bhr.getBlockPos());
            boolean thin = st.getCollisionShape(mc.level, bhr.getBlockPos()).isEmpty();
            double bd = bhr.getLocation().distanceTo(eye), ed = eh.getLocation().distanceTo(eye);
            if (!thin && bd < ed) return hit;   // um bloco de verdade na frente do mob
        }
        return eh;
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
        final int fExtraW = extraW;   // (usado dentro dos cartoes)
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

        // ---- cada cartao e' desenhado PLANO numa textura (como o resto do visor) e so a textura vai inclinada para a
        //      tela - assim nada "briga" de profundidade (eram as listras pretas/brancas no texto, no rosto e na gema)
        float angle = BASE_ANGLE + (1f - ap) * 50f;
        final int A24 = 0xFF << 24;
        final int io = (int) iconOut;
        if (!split) {
            int w = pad * 2 + io + Math.max(headW, extraW), h = Math.max(pad * 2 + headH + (extras > 0 ? extraH + 3 : 0), icon + 6);
            float px = Math.min(right + GAP + iconOut, gw - 8 - w * 1.3f), py = net.minecraft.util.Mth.clamp(cy, h / 2f + 6, gh - h / 2f - 6);
            final int fw = w, fh = h;
            // area desenhada: de -io (o icone sai pela borda esquerda) ate w; fundo de 0 a w
            card(g, px, py, -(angle + swayX * 0.5f), -io, -h / 2, w + io, h, 0, w, ap, () -> {
                int cx = io + (fw - io) / 2;
                int ty = -fh / 2 + pad + (extras == 0 ? (fh - pad * 2 - headH) / 2 : 0);
                ty = header(g, font, info, title, modName, cx, ty, lineH, gem, A24);
                if (extras > 0) extrasBlock(g, font, info, cx - fExtraW / 2, ty + 3, lineH, small, A24, hasBar);
                iconAt(g, info, -iconOut + 2, -icon / 2f, icon);
            });
        } else {
            int h = Math.max(pad * 2 + headH, pad * 2 + extraH);
            h = Math.max(h, icon + 6);
            float py = net.minecraft.util.Mth.clamp(Math.max(top, cy - h / 2f) + h / 2f, h / 2f + 6, gh - h / 2f - 6);
            final int fh = h;
            // esquerda (o comeco): area de -wl ate +io (o icone sai pela borda de dentro); fundo de -wl a 0
            int wl = pad * 2 + io + headW;
            float pxl = Math.max(left - GAP - iconOut, 8 + wl * 1.3f);
            final int fwl = wl;
            card(g, pxl, py, angle + swayX * 0.5f, -wl, -h / 2, wl + io, h, -wl, 0, ap, () -> {
                int cxl = -fwl + (fwl - io) / 2;
                header(g, font, info, title, modName, cxl, -fh / 2 + pad, lineH, gem, A24);
                iconAt(g, info, -icon + iconOut - 2, -fh / 2f + pad - 2, icon);
            });
            // direita (o resto)
            int wr = pad * 2 + extraW;
            float pxr = Math.min(right + GAP, gw - 8 - wr * 1.3f);
            card(g, pxr, py, -(angle + swayX * 0.5f), 0, -h / 2, wr, h, 0, wr, ap, () ->
                    extrasBlock(g, font, info, pad, -fh / 2 + pad, lineH, small, A24, hasBar));
        }
    }

    /** contorno branco da caixa do bloco (blocos sem modelo: bau, placa...): so a silhueta de fora, 1,2 px de interface */
    private static void outline(GuiGraphics g) {
        float[][] h = LookAtTarget.hull(g.guiWidth(), g.guiHeight());
        if (h == null || h.length < 3) return;
        final float th = 1.2f;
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

    private static com.mojang.blaze3d.pipeline.TextureTarget cardTex;

    /**
     * Um cartao: desenha o conteudo PLANO numa textura (area local x0..x0+w por y0..y0+h, fundo de bg0 a bg1) e poe a
     * textura inclinada na tela, girando em Y (graus) com o pivo no ponto (px, py) da tela.
     */
    private static void card(GuiGraphics g, float px, float py, float angleY, int x0, int y0, int w, int h, int bg0, int bg1,
                             float ap, Runnable content) {
        Minecraft mc = Minecraft.getInstance();
        var main = mc.getMainRenderTarget();
        double gs = mc.getWindow().getGuiScale();
        int tw = Math.max(1, (int) Math.ceil(w * gs)), th = Math.max(1, (int) Math.ceil(h * gs));
        g.flush();
        org.joml.Matrix4f oldProj = new org.joml.Matrix4f(RenderSystem.getProjectionMatrix());
        com.mojang.blaze3d.vertex.VertexSorting oldSort = RenderSystem.getVertexSorting();
        org.joml.Matrix4fStack mv = RenderSystem.getModelViewStack();
        // ---- 1) o conteudo, plano, na textura (como o visor normal: mesma projecao e mesmo "z")
        if (cardTex == null) cardTex = new com.mojang.blaze3d.pipeline.TextureTarget(tw, th, true, Minecraft.ON_OSX);
        else if (cardTex.width != tw || cardTex.height != th) cardTex.resize(tw, th, Minecraft.ON_OSX);
        cardTex.setClearColor(0f, 0f, 0f, 0f);
        cardTex.clear(Minecraft.ON_OSX);
        cardTex.bindWrite(true);
        RenderSystem.setProjectionMatrix(new org.joml.Matrix4f().setOrtho(0f, w, h, 0f, 1000f, 21000f), com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
        mv.pushMatrix();
        mv.translation(0f, 0f, -11000f);
        RenderSystem.applyModelViewMatrix();
        g.pose().pushPose();
        g.pose().setIdentity();
        g.pose().translate(-x0, -y0, 0f);
        try {
            g.fill(bg0, y0, bg1, y0 + h, BG);
            content.run();
            g.flush();
        } finally {
            g.pose().popPose();
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, oldSort);
            main.bindWrite(true);
        }
        // ---- 2) a textura inclinada na tela (perspectiva so para ela; o plano z = 0 continua sendo a tela)
        int gw = g.guiWidth(), gh = g.guiHeight();
        float fovy = (float) Math.toRadians(45), dist = (gh / 2f) / (float) Math.tan(fovy / 2f);
        // (01/12) a perspectiva vai na projecao (a placa de video divide por w); a posicao/giro do cartao vai nos vertices.
        // Antes tudo ia nos vertices e a divisao por w nao acontecia: o cartao ia parar fora da tela (sem texto nenhum)
        org.joml.Matrix4f proj = new org.joml.Matrix4f().perspective(fovy, gw / (float) gh, dist * 0.5f, dist * 2f)
                .scale(1f, -1f, 1f).translate(-gw / 2f, -gh / 2f, -dist);
        org.joml.Matrix4f m = new org.joml.Matrix4f()
                .translate(px + swayX * 0.4f, py + swayY * 0.4f, 0f)
                .rotateY((float) Math.toRadians(angleY))
                .rotateX((float) Math.toRadians(swayY * 0.4f));
        RenderSystem.setProjectionMatrix(proj, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, cardTex.getColorTextureId());
        RenderSystem.setShaderColor(1f, 1f, 1f, ap);
        try {
            var bb = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                    com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX);
            bb.addVertex(m, x0, y0, 0f).setUv(0f, 1f);
            bb.addVertex(m, x0, y0 + h, 0f).setUv(0f, 0f);
            bb.addVertex(m, x0 + w, y0 + h, 0f).setUv(1f, 0f);
            bb.addVertex(m, x0 + w, y0, 0f).setUv(1f, 1f);
            com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(bb.buildOrThrow());
        } finally {
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, oldSort);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
        }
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
