package com.bino.binoschristmas.mixin.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.client.SecretsClient;
import com.bino.binoschristmas.missions.Missions;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

// Aba "Natal" do Christmas+ (23/12, desenho do Bino):
//  - missoes das fases com visto (feita) ou X (falta); fase aberta com visto;
//  - secretas com o pergaminho e "?" ate sair (titulo "???"), visto verde quando sai;
//  - as linhas das 4 missoes de uma fase se juntam na fase seguinte (o jogo so liga cada conquista a um pai).
// require = 0: se a Mojang mudar a tela, a aba so fica como a do jogo, sem derrubar nada.
@Mixin(AdvancementWidget.class)
public abstract class AdvancementWidgetSecretMixin {
    @Unique private static final ResourceLocation CHECK = BinosChristmas.id("textures/gui/mission_check.png"),
            CROSS = BinosChristmas.id("textures/gui/mission_x.png"), QUESTION = BinosChristmas.id("textures/gui/mission_question.png");

    @Shadow @Final private AdvancementTab tab;
    @Shadow @Final private AdvancementNode advancementNode;
    @Shadow @Final private DisplayInfo display;
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private int width;
    @Shadow @Final private int x;
    @Shadow @Final private int y;
    @Shadow @Final @Mutable private FormattedCharSequence title;
    @Shadow @Final @Mutable private List<FormattedCharSequence> description;
    @Shadow @Nullable private AdvancementWidget parent;
    @Shadow @Nullable private AdvancementProgress progress;
    @Unique private FormattedCharSequence binoschristmas$title;
    @Unique private List<FormattedCharSequence> binoschristmas$description;

    /** caminho da conquista se for do Christmas+, senao null */
    @Unique
    private String binoschristmas$path() {
        ResourceLocation id = advancementNode.holder().id();
        return id.getNamespace().equals(BinosChristmas.MOD_ID) ? id.getPath() : null;
    }

    @Unique private boolean binoschristmas$done() { return progress != null && progress.isDone(); }

    @Inject(method = "setProgress", at = @At("TAIL"), require = 0)
    private void binoschristmas$secret(AdvancementProgress p, CallbackInfo ci) {
        String path = binoschristmas$path();
        if (path == null || !SecretsClient.isSecret(path)) return;
        if (binoschristmas$title == null) { binoschristmas$title = title; binoschristmas$description = description; }
        boolean hidden = !binoschristmas$done();
        title = hidden ? Component.literal("???").getVisualOrderText() : binoschristmas$title;
        description = hidden ? minecraft.font.split(Component.translatable("advancements.binoschristmas.secret.locked").withStyle(ChatFormatting.GRAY),
                Math.max(120, width - 30)) : binoschristmas$description;
    }

    @Inject(method = "drawHover", at = @At("HEAD"), require = 0)
    private void binoschristmas$hover(GuiGraphics g, int x, int y, float fade, int w, int h, CallbackInfo ci) {
        String path = binoschristmas$path();
        if (path != null && SecretsClient.isSecret(path) && !binoschristmas$done()) SecretsClient.hovered(path);
    }

    // marquinha no canto de baixo do quadro, por cima do icone
    @Inject(method = "draw", at = @At("TAIL"), require = 0)
    private void binoschristmas$mark(GuiGraphics g, int ox, int oy, CallbackInfo ci) {
        String path = binoschristmas$path();
        if (path == null || display.isHidden() && !binoschristmas$done()) return;
        String name = path.startsWith("christmas/") ? path.substring("christmas/".length()) : path;
        ResourceLocation mark = null;
        if (SecretsClient.isSecret(path)) mark = binoschristmas$done() ? CHECK : QUESTION;
        else if (name.startsWith("phase_")) mark = binoschristmas$done() ? CHECK : null;
        else for (List<String> ch : Missions.CHAPTERS) if (ch.contains(name)) mark = binoschristmas$done() ? CHECK : CROSS;
        if (mark == null) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);   // acima do item
        g.blit(mark, ox + x + 20, oy + y + 16, 0, 0, 9, 9, 9, 9);
        g.pose().popPose();
    }

    // as outras 3 missoes da fase anterior tambem ligam nesta fase (ou na Noite Feliz)
    @Inject(method = "drawConnectivity", at = @At("TAIL"), require = 0)
    private void binoschristmas$join(GuiGraphics g, int ox, int oy, boolean shadow, CallbackInfo ci) {
        String path = binoschristmas$path();
        if (path == null) return;
        int from = -1;
        for (int i = 2; i <= Missions.CHAPTERS.size(); i++) if (path.equals("christmas/" + Missions.chapter(i))) from = i - 1;
        if (path.equals("christmas/" + Missions.FINAL)) from = Missions.CHAPTERS.size();
        if (from < 1 || minecraft.getConnection() == null) return;
        for (String m : Missions.CHAPTERS.get(from - 1)) {
            AdvancementHolder h = minecraft.getConnection().getAdvancements().get(BinosChristmas.id("christmas/" + m));
            AdvancementWidget w = h == null ? null : tab.getWidget(h);
            if (w == null || w == parent) continue;
            AdvancementWidgetAccessor a = (AdvancementWidgetAccessor) w;
            // mesmo desenho da linha do jogo (AdvancementWidget.drawConnectivity), com essa missao no lugar do pai
            int i = ox + a.binoschristmas$x() + 13, j = ox + a.binoschristmas$x() + 26 + 4, k = oy + a.binoschristmas$y() + 13;
            int l = ox + x + 13, i1 = oy + y + 13, c = shadow ? -16777216 : -1;
            if (shadow) {
                g.hLine(j, i, k - 1, c); g.hLine(j + 1, i, k, c); g.hLine(j, i, k + 1, c);
                g.hLine(l, j - 1, i1 - 1, c); g.hLine(l, j - 1, i1, c); g.hLine(l, j - 1, i1 + 1, c);
                g.vLine(j - 1, i1, k, c); g.vLine(j + 1, i1, k, c);
            } else {
                g.hLine(j, i, k, c); g.hLine(l, j, i1, c); g.vLine(j, i1, k, c);
            }
        }
    }
}
