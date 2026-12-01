package com.bino.binosvanillaplus.client.lookat;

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

    static boolean visibleNow() {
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
                || mc.screen != null || mc.getDebugOverlay().showDebugScreen()) return;

        LookAtInfo info = collect(mc);
        if (info == null) return;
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

    private static void draw(GuiGraphics g, Font font, LookAtInfo info) {
        final int pad = 5, iconSize = 18, lineH = font.lineHeight + 2;
        boolean hasIcon = !info.icon.isEmpty() || info.entity != null;
        boolean hasBar = info.health >= 0;

        final int gem = 14;   // gema do nivel (textura 9x9 ampliada)
        int titleW = font.width(info.title) + (info.level > 0 ? gem + 3 : 0);
        int textW = Math.max(titleW, font.width(info.modName));
        for (Component c : info.lines) textW = Math.max(textW, font.width(c));
        int w = pad * 2 + textW + (hasIcon ? iconSize + 4 : 0);
        int h = pad * 2 + lineH * (2 + info.lines.size()) - 2 + (hasBar ? 6 : 0);
        h = Math.max(h, pad * 2 + iconSize);

        // Tamanho do painel: 0.5 = metade. Mude aqui para ajustar.
        final float scale = 0.5f;
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1.0f);
        int x = (int) ((g.guiWidth() / scale - w) / 2), y = (int) (4 / scale);
        g.fill(x, y, x + w, y + h, 0x99000000);                         // fundo preto, 60% de opacidade

        int tx = x + pad + (hasIcon ? iconSize + 4 : 0), ty = y + pad;
        if (info.entity != null) com.bino.binosvanillaplus.client.map.MobIcons.drawOpaque(g, info.entity, x + pad + iconSize / 2f, y + pad + iconSize / 2f, 14f);
        else if (hasIcon) g.renderItem(info.icon, x + pad, y + pad);
        g.drawString(font, info.title, tx, ty, 0xFFFFFFFF);
        if (info.level > 0) levelGem(g, font, info.level, tx + font.width(info.title) + 3, ty + font.lineHeight / 2 - gem / 2, gem);
        ty += lineH;
        g.drawString(font, info.modName, tx, ty, 0xFFFFFFFF);
        ty += lineH;
        for (Component c : info.lines) {
            g.drawString(font, c, tx, ty, 0xFFFFFFFF);
            ty += lineH;
        }
        if (hasBar) {
            int bw = w - pad * 2;
            float frac = info.maxHealth <= 0 ? 0 : Math.min(1f, info.health / info.maxHealth);
            g.fill(x + pad, y + h - pad - 2, x + pad + bw, y + h - pad + 2, 0xFF3A0A0A);
            g.fill(x + pad, y + h - pad - 2, x + pad + (int) (bw * frac), y + h - pad + 2, 0xFFE03030);
        }
        g.pose().popPose();
    }
}
