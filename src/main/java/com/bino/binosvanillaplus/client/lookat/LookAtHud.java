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
    private static final int BG = 0xA0141818, ORANGE = 0xFFFF8A1F;
    private static final net.minecraft.resources.ResourceLocation INTER =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "inter");
    private static final float BASE_ANGLE = 34f;   // inclinacao (graus) - (01/12) mais forte, a de 24 quase nao aparecia
    private static float swayX, swayY, swayVX, swayVY, lastYaw = Float.NaN, lastPitch, appear;
    private static long lastMs;
    private static Object lastKey;

    private static void draw(GuiGraphics g, Font font, LookAtInfo info) {
        Minecraft mc = Minecraft.getInstance();
        int gw = g.guiWidth(), gh = g.guiHeight();
        long now = net.minecraft.Util.getMillis();
        float dt = lastMs == 0 ? 0f : net.minecraft.util.Mth.clamp((now - lastMs) / 1000f, 0f, 0.1f);
        lastMs = now;
        // aparece girando para a inclinacao (e de novo quando troca de alvo)
        Object key = info.entity != null ? info.entity : info.title.getString();
        if (!java.util.Objects.equals(key, lastKey)) { appear = 0f; lastKey = key; }
        appear = Math.min(1f, appear + dt / 0.22f);
        float ap = 1f - (1f - appear) * (1f - appear) * (1f - appear);
        // balanco atrasado (mola): girar a camera empurra o cartao para o lado contrario
        var cam = mc.gameRenderer.getMainCamera();
        float yaw = cam.getYRot(), pitch = cam.getXRot();
        if (Float.isNaN(lastYaw) || dt <= 0f) { lastYaw = yaw; lastPitch = pitch; }
        float dy = net.minecraft.util.Mth.wrapDegrees(yaw - lastYaw), dp = pitch - lastPitch;
        lastYaw = yaw; lastPitch = pitch;
        swayVX += (-dy * 1.6f - swayX * 90f * dt) - swayVX * 12f * dt;
        swayVY += (-dp * 1.2f - swayY * 90f * dt) - swayVY * 12f * dt;
        swayX = net.minecraft.util.Mth.clamp(swayX + swayVX * dt * 8f, -30f, 30f);
        swayY = net.minecraft.util.Mth.clamp(swayY + swayVY * dt * 8f, -20f, 20f);

        // ---- tamanho do conteudo
        final int pad = 7, icon = 26, gap = 7, lineH = font.lineHeight + 3;
        final float small = 0.85f;
        boolean hasBar = info.health >= 0 && info.maxHealth > 0;
        final int gem = 12;
        // titulo e mod na fonte Inter (a mesma do "Lvl" do HUD), como no modelo do Bino
        Component title = info.title.copy().withStyle(st -> st.withFont(INTER));
        Component modName = Component.literal(info.modName.getString()).withStyle(st -> st.withFont(INTER));
        int titleW = font.width(title) + (info.level > 0 ? gem + 4 : 0);
        int textW = Math.max(titleW, font.width(modName));
        int heartsW = hasBar ? 10 * 9 + 4 + font.width(hpText(info)) : 0;
        textW = Math.max(textW, (int) (heartsW * small));
        for (Component c : info.lines) textW = Math.max(textW, (int) (font.width(c) * small));
        int w = pad * 2 + icon + gap + textW;
        int h = pad * 2 + lineH * 2 - 3 + (hasBar ? 10 : 0) + Math.round(info.lines.size() * lineH * small);
        h = Math.max(h, pad * 2 + icon);

        // ---- onde: a direita do alvo (contorno), no meio da altura dele
        float[] r = LookAtTarget.rect(gw, gh);
        float px, py;
        if (r != null) { px = r[2] + 22f; py = (r[1] + r[3]) / 2f; }   // (01/12) um espaco entre o alvo e o cartao
        else { px = gw / 2f + 40f; py = gh / 2f; }
        if (px + w * 0.9f > gw - 6) px = gw - 6 - w * 0.9f;
        py = net.minecraft.util.Mth.clamp(py, h / 2f + 6, gh - h / 2f - 6);

        // ---- perspectiva so para o cartao: o plano z = 0 continua sendo a tela (mesmos pixels)
        g.flush();
        org.joml.Matrix4f oldProj = new org.joml.Matrix4f(RenderSystem.getProjectionMatrix());
        com.mojang.blaze3d.vertex.VertexSorting oldSort = RenderSystem.getVertexSorting();
        float fovy = (float) Math.toRadians(45), dist = (gh / 2f) / (float) Math.tan(fovy / 2f);
        org.joml.Matrix4f proj = new org.joml.Matrix4f().perspective(fovy, gw / (float) gh, 1f, dist * 4f)
                .scale(1f, -1f, 1f).translate(-gw / 2f, -gh / 2f, -dist);
        RenderSystem.setProjectionMatrix(proj, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        org.joml.Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        g.pose().pushPose();
        try {
            g.pose().translate(px + swayX * 0.4f, py + swayY * 0.4f, 0f);
            float angle = BASE_ANGLE + (1f - ap) * 50f + swayX * 0.5f;
            g.pose().mulPose(com.mojang.math.Axis.YP.rotationDegrees(-angle));   // (01/12, Bino) o lado de fora (direita) vem para perto
            g.pose().mulPose(com.mojang.math.Axis.XP.rotationDegrees(swayY * 0.4f));
            g.pose().scale(1f, 1f, 0.002f);   // achata o "z" do visor (itens/texto nao saltam do cartao)
            int alpha = Math.round(ap * 255f);
            int y0 = -h / 2;
            g.fill(0, y0, w, y0 + h, (Math.round(((BG >>> 24) & 255) * ap) << 24) | (BG & 0xFFFFFF));
            // icone (rosto do mob ou o item, maior)
            float ic = icon / 16f;
            if (info.entity != null) com.bino.binosvanillaplus.client.map.MobIcons.drawOpaque(g, info.entity, pad + icon / 2f, y0 + pad + icon / 2f, icon * 0.8f);
            else if (!info.icon.isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(pad, y0 + pad, 0);
                g.pose().scale(ic, ic, 1f);
                g.renderItem(info.icon, 0, 0);
                g.pose().popPose();
            }
            int tx = pad + icon + gap, ty = y0 + pad + 1;
            int a24 = Math.max(4, alpha) << 24;
            g.drawString(font, title, tx, ty, a24 | 0xFFFFFF, true);
            if (info.level > 0) levelGem(g, font, info.level, tx + font.width(title) + 4, ty + font.lineHeight / 2 - gem / 2, gem);
            ty += lineH;
            g.drawString(font, modName, tx, ty, a24 | (ORANGE & 0xFFFFFF), true);
            ty += lineH;
            if (hasBar) { hearts(g, font, info, tx, ty, small, a24); ty += 10; }
            for (Component c : info.lines) {
                g.pose().pushPose();
                g.pose().translate(tx, ty, 0);
                g.pose().scale(small, small, 1f);
                g.drawString(font, c, 0, 0, a24 | 0xFFFFFF, true);
                g.pose().popPose();
                ty += Math.round(lineH * small);
            }
            g.flush();
        } finally {
            g.pose().popPose();
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, oldSort);
            RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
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
