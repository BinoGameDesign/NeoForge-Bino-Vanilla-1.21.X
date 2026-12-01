package com.bino.binosvanillaplus.client.hud;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.bino.binosvanillaplus.client.stats.ClientStats;
import com.bino.binosvanillaplus.client.thirst.ClientTemperature;
import com.bino.binosvanillaplus.client.thirst.ClientThirst;
import com.bino.binosvanillaplus.client.ui.RoundRect;
import com.bino.binoscombat.client.combat.Stamina;
import com.bino.binosmovement.client.FirstPersonBody;
import com.bino.binosmovement.client.HudScale;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.Set;

// HUD novo do Bino (30/11, desenho "Frame 1"). Substitui a hotbar, vida, fome, sede, ar, armadura, experiencia,
// temperatura e estamina do jogo/antigos por dois cantos:
//  ESQUERDA (cresce a partir do canto de baixo a esquerda):
//   - busto 3D do personagem (desenhado pelo proprio renderizador do jogo: armaduras, capacete, as 3D do Mining,
//     o vermelho do dano e mods de rosto que piscam/olham funcionam nele). A cabeca acompanha para onde voce olha.
//   - "Lvl.N" (fonte Inter) numa caixa escura em cima do busto;
//   - anel verde liso = estamina unica; ao lado, fome e sede em numero (0-100) com 11 desenhos cada;
//   - coracoes (cores diferentes = o vermelho repintado), absorcao em amarelo, bolhas de ar a direita deles;
//     montado: a vida da montaria no lugar, com cenouras;
//   - barra de experiencia fina em toda a base, a partir do busto.
//  DIREITA (cresce a partir do canto de baixo a direita):
//   - o item da mao num circulo grande, setinhas (a rodinha e as teclas 1-9 trocam como sempre), o numero do slot;
//   - a mao esquerda num circulo menor; temperatura (numero e o termometro do Bino) e as barras de XP em verde.
// Medidas: o desenho do Bino tem 1600x900, aqui tudo esta em pixels de interface = metade (escala 2), e o
// "Tamanho do visor" (HudScale) aumenta/diminui cada canto.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID, value = Dist.CLIENT)
public final class BinoHud {
    private BinoHud() {}

    private static ResourceLocation tex(String n) { return ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "textures/gui/hud/" + n + ".png"); }
    private static final ResourceLocation HEARTS = tex("hearts"), CARROTS = tex("carrots"), FOOD = tex("food"), THIRST = tex("thirst"), THIRST_ANIM = tex("thirst_anim"), FOOD_ANIM = tex("food_anim"),
            THERMO = tex("thermo"), DISK = tex("disk"), RING = tex("ring"), ARROW = tex("arrow");
    private static final ResourceLocation AIR = ResourceLocation.withDefaultNamespace("hud/air"),
            AIR_BURSTING = ResourceLocation.withDefaultNamespace("hud/air_bursting"), AIR_EMPTY = ResourceLocation.withDefaultNamespace("hud/air_empty");
    private static final ResourceLocation INTER = ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "inter");

    // camadas do jogo (e as antigas do Vanilla+) que saem
    private static final Set<String> REPLACED = Set.of("minecraft:hotbar", "minecraft:player_health", "minecraft:armor_level",
            "minecraft:food_level", "minecraft:vehicle_health", "minecraft:air_level", "minecraft:experience_bar",
            "minecraft:experience_level", "minecraft:selected_item_name", "minecraft:jump_meter", "binosvanillaplus:thirst", "binosvanillaplus:temperature");

    // ---------------------------------------------------------------- medidas (pixels de interface, escala 1)
    // (30/11) vida, estamina, fome e sede mais para a direita (o busto inteiro, com armadura, chega ate ~160)
    private static final float DX = 24;   // (30/11) 48 era demais
    private static final float BUST_W = 114 + DX;                  // a barra de XP comeca aqui
    private static final float HEAD_X = 62, HEAD_Y = 72, HEAD = 73;   // (30/11) busto 10 px mais alto // centro e tamanho da cabeca
    private static final float LVL_X = 26.5f, LVL_TOP = 143.5f, LVL_H = 28.5f, LVL_TEXT = 2.6f;
    private static final float RING_X = 143 + DX, RING_Y = 57.5f, RING_R = 23.25f;
    private static final float STAT_ICON_X = 176 + DX, STAT_NUM_X = 193 + DX, FOOD_TOP = 76, THIRST_TOP = 55, NUM = 1.25f;
    private static final float HEART_X = 124 + DX, HEART_BOTTOM = 11, HEART_STEP = 19.45f, HEART_TEX = 17f / 29f, ROW_STEP = 16;
    private static final float XP_TOP = 7, XP_H = 6;
    private static final float MAIN_X = 57.5f, MAIN_Y = 59, MAIN_R = 40, MAIN_ITEM = 3f;
    private static final float ARROW_L = 105, ARROW_R = 11, ARROW_H = 8;
    private static final float SLOT_RIGHT = 81, SLOT_BOTTOM = 12.5f, SLOT_SCALE = 2.8f;
    private static final float BARS_RIGHT = 7.5f, BARS_SCALE = 1.9f;
    private static final float OFF_X = 133.5f, OFF_Y = 37.5f, OFF_R = 24, OFF_ITEM = 1.4f;
    private static final float TEMP_X = 182, TEMP_TOP = 51.5f, TEMP_TEXT = 1.3f, THERMO_TOP = 36, THERMO_TEX = 20f / 29f;
    /** altura do canto direito (o minimapa fica em cima dele) */
    private static final float NAME_K = 0.95f;   // nome do item (um pouco menor que o do jogo), acima do circulo
    private static final float RIGHT_H = MAIN_Y + MAIN_R + 6 + 9 * NAME_K + 3;

    // (30/11) o tamanho acompanha a altura da tela, como no desenho (1600x900): o mesmo pedaco da tela em qualquer
    // "Escala da interface" do jogo. O "Tamanho do visor" (115% por padrao) aumenta/diminui a partir dai.
    private static float scale() {
        float fit = Minecraft.getInstance().getWindow().getGuiScaledHeight() / 450f;
        return fit * HudScale.scale / 1.15f;
    }

    /** x (pixels de interface) onde comeca o que fica a direita do busto: nomes de regiao etc. */
    public static float leftInset() { return active() ? (RING_X - RING_R) * scale() : 0; }

    // ---------------------------------------------------------------- visor que se esconde (30/11)
    // Normal: so o busto, o nivel, as maos e a temperatura (como no criativo). Cada informacao aparece quando muda e
    // fica uns segundos antes de apagar; tambem fica a mostra enquanto: vida nao esta cheia, estamina recarregando,
    // fome/sede abaixo de 50%, sem ar. Segurando a tecla "Mostrar visor" (Alt esquerdo) aparece tudo, ate no criativo.
    public static final net.minecraft.client.KeyMapping SHOW = new net.minecraft.client.KeyMapping("key.binosvanillaplus.show_hud",
            net.neoforged.neoforge.client.settings.KeyConflictContext.IN_GAME, com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
            org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT, "key.categories.binosvanillaplus");
    private static final long HOLD_MS = 3000;
    private static boolean showAll;
    private static long lastFrame;
    private static float frameMs;

    @SubscribeEvent
    public static void registerKeys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) { e.register(SHOW); }

    private static final class Fade {
        long last = -100000; float a; long key = Long.MIN_VALUE;
        float update(boolean cond, long value) {
            long now = net.minecraft.Util.getMillis();
            if (key != Long.MIN_VALUE && value != key) last = now;
            key = value;
            boolean on = cond || showAll || now - last < HOLD_MS;
            a = on ? Math.min(1f, a + frameMs / 150f) : Math.max(0f, a - frameMs / 700f);
            return a;
        }
    }
    private static final Fade F_HEARTS = new Fade(), F_STAMINA = new Fade(), F_FOOD = new Fade(), F_THIRST = new Fade(),
            F_XP = new Fade(), F_AIR = new Fade();
    /** shader do busto (bino_bust, registrado em MapClientEvents) e se ele esta valendo agora (GameRendererBustShaderMixin) */
    public static net.minecraft.client.renderer.ShaderInstance bustShader;
    public static boolean shading;

    /** transparencia do que esta sendo desenhado agora (0..1) */
    private static float alpha = 1f;

    /** quantos pixels de interface o canto de baixo a direita ocupa (para o minimapa subir) */
    public static int rightHeight() { return active() ? Math.round(RIGHT_H * scale()) : 0; }

    /** HUD novo ligado? (no espectador fica o menu do jogo) */
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc.gameMode != null && mc.gameMode.getPlayerMode() != GameType.SPECTATOR && mc.getCameraEntity() instanceof Player;
    }

    @SubscribeEvent
    public static void registerLayer(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "hud"), BinoHud::render);
    }

    private static boolean chatPushed;

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLayer(RenderGuiLayerEvent.Pre e) {
        String n = e.getName().toString();
        if (REPLACED.contains(n) && active()) e.setCanceled(true);
    }

    // o chat sobe para nao ficar em cima do busto (com a caixa de digitar aberta ele fica no lugar de sempre,
    // senao os cliques nos links do chat erram)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onChat(RenderGuiLayerEvent.Pre e) {
        if (!e.getName().equals(VanillaGuiLayers.CHAT) || e.isCanceled() || !active()) return;
        if (Minecraft.getInstance().screen instanceof ChatScreen) return;
        float lift = (LVL_TOP + 6) * scale() - 40;
        if (lift <= 0) return;
        e.getGuiGraphics().pose().pushPose();
        e.getGuiGraphics().pose().translate(0, -lift, 0);
        chatPushed = true;
    }

    // icones de efeito do jogo (canto de cima a direita): vao para a esquerda do minimapa quando ele aparece
    private static boolean effectsPushed;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEffects(RenderGuiLayerEvent.Pre e) {
        if (!e.getName().equals(VanillaGuiLayers.EFFECTS) || e.isCanceled()) return;
        int dx = com.bino.binosvanillaplus.client.map.MinimapHud.topRightWidth();
        if (dx <= 0) return;
        e.getGuiGraphics().pose().pushPose();
        e.getGuiGraphics().pose().translate(-dx, 0, 0);
        effectsPushed = true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEffectsPost(RenderGuiLayerEvent.Post e) {
        if (effectsPushed && e.getName().equals(VanillaGuiLayers.EFFECTS)) { e.getGuiGraphics().pose().popPose(); effectsPushed = false; }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onChatPost(RenderGuiLayerEvent.Post e) {
        if (chatPushed && e.getName().equals(VanillaGuiLayers.CHAT)) { e.getGuiGraphics().pose().popPose(); chatPushed = false; }
    }

    // ---------------------------------------------------------------- desenho

    private static void render(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || !active() || !(mc.getCameraEntity() instanceof Player p)) return;
        long nowF = net.minecraft.Util.getMillis();
        frameMs = lastFrame == 0 ? 16f : Mth.clamp(nowF - lastFrame, 0, 200);
        lastFrame = nowF;
        showAll = SHOW.isDown() && mc.screen == null;
        float pt = dt.getGameTimeDeltaPartialTick(false);
        int w = g.guiWidth(), h = g.guiHeight();
        float s = scale();
        boolean survival = mc.gameMode.canHurtPlayer();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // o que aparece agora (cada um com a sua transicao)
        LivingEntity mount = p.getVehicle() instanceof LivingEntity v && v.showVehicleHealth() ? v : null;
        boolean hurt = mount != null ? mount.getHealth() < mount.getMaxHealth() : p.getHealth() < p.getMaxHealth() || p.getAbsorptionAmount() > 0;
        float hpKey = mount != null ? mount.getHealth() : p.getHealth() * 31f + p.getAbsorptionAmount();
        float aHearts = F_HEARTS.update(survival && hurt, Float.floatToIntBits(hpKey));
        // (01/12) montado numa montaria com folego: o anel mostra o folego dela (e o pulo carregado)
        com.bino.binosvanillaplus.mount.Mounts.Spec ms = com.bino.binosvanillaplus.mount.Mounts.of(p.getVehicle());
        mountRing = ms.breath();
        jumpScale = ms.jumpRing() && mc.player != null && mc.player.jumpableVehicle() != null ? mc.player.getJumpRidingScale() : 0f;
        float ringF = mountRing ? com.bino.binosvanillaplus.client.mount.MountClient.breath() : Stamina.fraction();
        float aStamina = mountRing
                ? F_STAMINA.update(ringF < 0.999f || jumpScale > 0f, Math.round(ringF * 400) + Math.round(jumpScale * 100) * 1000)
                : F_STAMINA.update(Stamina.shown() && Stamina.fraction() < 0.999f, Math.round(Stamina.fraction() * 400));
        int food = p.getFoodData().getFoodLevel(), water = ClientThirst.level();
        float aFood = F_FOOD.update(survival && food < 10, food);
        float aThirst = F_THIRST.update(survival && water < com.bino.binosvanillaplus.thirst.Thirst.MAX / 2f, water);
        float aXp = F_XP.update(xpBusy(), p.experienceLevel * 100000L + Math.round(p.experienceProgress * 10000));
        float aAir = F_AIR.update(p.isEyeInFluid(FluidTags.WATER) || p.getAirSupply() < p.getMaxAirSupply(), p.getAirSupply());
        if (!survival && !showAll && !mountRing) { aHearts = 0; aStamina = 0; aFood = 0; aThirst = 0; aAir = 0; }
        else if (!survival && !showAll) { aHearts = 0; aFood = 0; aThirst = 0; aAir = 0; }

        // barra de experiencia: em toda a base, do busto ate a borda direita
        alpha = aXp;
        if (alpha > 0.01f) xpBar(g, p, 0, w, h, s);   // (30/11) comeca na borda esquerda, atras do busto

        // ---- canto esquerdo
        g.pose().pushPose();
        g.pose().translate(0, h, 0);
        g.pose().scale(s, s, 1f);
        alpha = 1f;
        bust(g, mc, p, pt);
        level(g, mc);
        int rows = hearts(g, p, mc, mount, aHearts, aAir);
        g.pose().pushPose();
        g.pose().translate(0, -(rows - 1) * ROW_STEP, 0);   // mais fileiras de coracoes: o resto sobe junto
        alpha = aStamina;
        if (alpha > 0.01f) stamina(g);
        foodAndThirst(g, mc, p, aFood, aThirst);
        g.pose().popPose();
        g.pose().popPose();

        // ---- canto direito
        g.pose().pushPose();
        g.pose().translate(w, h, 0);
        g.pose().scale(s, s, 1f);
        alpha = 1f;
        hands(g, mc, p);
        alpha = aXp;
        if (alpha > 0.01f) {
            barsNumber(g, mc, p);
        }
        alpha = 1f;
        if (ClientTemperature.has()) temperature(g, mc);   // sempre, ate no criativo
        g.pose().popPose();
        alpha = 1f;
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /** texto com a fonte do jogo (com sombra), no tamanho k, na transparencia atual */
    private static void text(GuiGraphics g, Minecraft mc, String str, float x, float y, float k, int rgb) {
        int a = Math.round(alpha * 255);
        if (a < 8) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1f);
        g.drawString(mc.font, str, 0, 0, (a << 24) | (rgb & 0xFFFFFF), true);
        g.pose().popPose();
    }

    private static int fade(int argb) {
        int a = Math.round(((argb >>> 24) & 255) * alpha);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    // ---------------------------------------------------------------- experiencia (30/11)
    // Barra lisa, com um pouco de volume (fio claro em cima, sombra embaixo). Inspirada em RPGs de acao:
    //  - ganhou XP: o pedaco novo aparece claro (quase branco) e vai "assentando" no verde em ~0,7 s, e a ponta
    //    da barra brilha de leve;
    //  - completou uma barra: a barra inteira acende em branco-dourado, um brilho varre da esquerda para a direita e
    //    ela esvazia suave ate o novo valor; o numero faz a animacao do Bino (o antigo desce, o novo sobe).
    private static final int XP_GREEN = 0xFF79FF26;
    private static int lastLevel = -1;
    private static float lastProgress = -1, ghostFrom;
    private static long levelUpAt = -100000, gainAt = -100000, numberAt = -100000;

    private static void xpBar(GuiGraphics g, Player p, float x0, int w, int h, float s) {
        long now = net.minecraft.Util.getMillis();
        float prog = Mth.clamp(p.experienceProgress, 0f, 1f);
        int level = p.experienceLevel;
        if (lastLevel >= 0 && level > lastLevel) { levelUpAt = now; numberAt = now; }
        else if (lastProgress >= 0 && level == lastLevel && prog > lastProgress + 1e-4f) {
            if (now - gainAt > 700) ghostFrom = lastProgress;   // comeco do pedaco novo (junta ganhos seguidos)
            gainAt = now;
        }
        lastLevel = level; lastProgress = prog;

        float y0 = h - XP_TOP * s, y1 = y0 + XP_H * s, bh = y1 - y0, line = Math.max(1f, bh / 6f);
        fillF(g, x0, y0, w, y1, fade(0x55FFFFFF));
        long tl = now - levelUpAt;
        float shown = prog;
        if (tl < 350) shown = 1f;                                                   // acende cheia
        else if (tl < 900) { float k = (tl - 350) / 550f; k = 1f - (1f - k) * (1f - k); shown = Mth.lerp(k, 1f, prog); }   // esvazia suave
        float fill = x0 + (w - x0) * shown;
        if (fill > x0) {
            fillF(g, x0, y0, fill, y1, fade(XP_GREEN));
            fillF(g, x0, y0, fill, y0 + line, fade(0x80E8FFC8));                   // fio claro em cima (volume)
            fillF(g, x0, y1 - line, fill, y1, fade(0x40205010));                   // sombra embaixo
        }
        // pedaco novo assentando: claro -> verde
        long tg = now - gainAt;
        if (tl >= 900 && tg < 700) {
            float k = tg / 700f, a = (1f - k) * (1f - k);
            float gx = x0 + (w - x0) * Math.min(ghostFrom, prog);
            fillF(g, gx, y0, fill, y1, fade(((int) (220 * a) << 24) | 0xF4FFE6));
            // ponta brilhando
            float glow = 6 * s * (0.6f + 0.4f * a);
            for (int i = 0; i < 4; i++)
                fillF(g, fill - glow * (i + 1) / 4f, y0 - line * 0.5f, fill, y1 + line * 0.5f, fade(((int) (60 * a) << 24) | 0xFFFFFF));
        }
        // subiu de barra: acende branco-dourado e um brilho varre a barra
        if (tl < 900) {
            float k = tl / 900f;
            int a = (int) (170 * (1f - k) * (1f - k));
            fillF(g, x0, y0, w, y1, fade((a << 24) | 0xFFF3B0));
            if (tl < 600) {
                float cx = x0 + (w - x0 + 60 * s) * (tl / 600f) - 30 * s, band = 60 * s;
                for (int i = 0; i < 10; i++) {
                    float f = 1f - Math.abs(i - 4.5f) / 5f;
                    fillF(g, cx - band / 2 + band * i / 10f, y0 - line, cx - band / 2 + band * (i + 1) / 10f, y1 + line,
                            fade(((int) (200 * f * f) << 24) | 0xFFFFFF));
                }
            }
        }
    }

    /** a barra ainda esta animando (fica a mostra) */
    private static boolean xpBusy() { return net.minecraft.Util.getMillis() - levelUpAt < 1500; }

    // numero de barras: o antigo desce e o novo sobe (quadros do Bino: sobe 3/8 da altura por quadro, branco ->
    // amarelo -> verde); fica no lugar no fim
    private static final int[] NUM_COLORS = {0xFFFFFF, 0xF6FF63, 0xF0FF00, 0xB8FF00, 0x7CFF00, 0x53FF00, 0x53FF00};
    private static final float[] NUM_OFF = {19f, 16f, 12f, 9f, 6f, 3f, 0f};   // pixels (de 8 de altura) abaixo do lugar

    private static void barsNumber(GuiGraphics g, Minecraft mc, Player p) {
        long t = net.minecraft.Util.getMillis() - numberAt;
        int fps = 14, n = NUM_OFF.length;
        int level = p.experienceLevel;
        String txt; int f;
        if (t < (long) n * 1000 / fps) {                  // o antigo descendo (ao contrario)
            txt = String.valueOf(Math.max(0, level - 1)); f = n - 1 - (int) (t * fps / 1000);
        } else if (t < (long) 2 * n * 1000 / fps) {        // o novo subindo
            txt = String.valueOf(level); f = (int) ((t - (long) n * 1000 / fps) * fps / 1000);
        } else {
            txt = String.valueOf(level); f = n - 1;
        }
        f = Mth.clamp(f, 0, n - 1);
        float gh = 7 * BARS_SCALE;
        float dy = NUM_OFF[f] / 8f * gh;
        float x = -BARS_RIGHT - mc.font.width(txt) * BARS_SCALE, y = -SLOT_BOTTOM - gh + dy;
        float keep = alpha;
        if (f <= 1) alpha *= f == 0 ? 0.45f : 0.8f;          // entrando por baixo
        text(g, mc, txt, x, y, BARS_SCALE, NUM_COLORS[f]);
        alpha = keep;
    }

    private static void fillF(GuiGraphics g, float x0, float y0, float x1, float y1, int c) {
        // fill com fracao: usa a pose para nao arredondar a barra fina
        g.pose().pushPose();
        g.pose().translate(x0, y0, 0);
        g.pose().scale((x1 - x0) / 64f, (y1 - y0) / 64f, 1f);
        g.fill(0, 0, 64, 64, c);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- busto 3D
    private static void bust(GuiGraphics g, Minecraft mc, Player p, float pt) {
        if (p.isInvisible()) return;
        // (30/11) sem recorte: o busto aparece inteiro (ombros, ombreiras, chifres do capacete...); so a borda da tela corta
        float k = HEAD / 0.5f;   // pixels por bloco (a cabeca tem meio bloco)
        // pose: de frente, um pouco virado; a cabeca acompanha para onde a camera olha (com limite)
        float bodyO = p.yBodyRotO, body = p.yBodyRot, yRotO = p.yRotO, yRot = p.getYRot(), xRotO = p.xRotO, xRot = p.getXRot(),
                headO = p.yHeadRotO, head = p.yHeadRot;
        float rel = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(pt, headO, head) - Mth.rotLerp(pt, bodyO, body)), -60f, 60f);
        float pitch = Mth.clamp(Mth.lerp(pt, xRotO, xRot), -40f, 40f);
        float face = 180f - 14f;
        p.yBodyRot = p.yBodyRotO = face;
        p.setYRot(face + rel * 0.6f); p.yRotO = p.getYRot();
        p.yHeadRot = p.yHeadRotO = face + rel * 0.6f;
        p.setXRot(pitch * 0.7f); p.xRotO = p.getXRot();
        FirstPersonBody.gui++;
        // (01/12) voando de elytra o modelo deita e gira junto com o movimento: no busto ficava de cabeca para baixo
        boolean flying = p.isFallFlying();
        if (flying) ((com.bino.binosvanillaplus.mixin.client.EntityFlagInvoker) p).binos$setSharedFlag(7, false);
        try {
            g.pose().pushPose();
            // (30/11) bem "fundo" (z -4000) com o fundo de profundidade limpo antes: o jogo afasta a armadura do corpo
            // escalando 0,99975 a partir do olho (no mundo isso evita a armadura brigar com a pele); no visor isso so
            // funciona longe do z 0 - perto dele a parte de cima do elmo ficava listrada
            g.flush();
            RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            g.pose().translate(HEAD_X, -HEAD_Y, -4000);
            g.pose().scale(k, k, -k);
            g.pose().translate(0, p.getEyeHeight() + 0.12f, 0);   // centro da cabeca no ponto (HEAD_X, HEAD_Y)
            Quaternionf q = new Quaternionf().rotateZ((float) Math.PI);
            g.pose().mulPose(q);
            Lighting.setupForEntityInInventory();
            EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
            d.overrideCameraOrientation(new Quaternionf().rotateY((float) Math.PI));
            d.setRenderShadow(false);
            bustLight(mc, p, pt);
            shading = bustShader != null;
            try { Draw.entity(d, p, g, d.getPackedLightCoords(p, pt)); } finally { shading = false; }
            g.flush();
            RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);   // o resto do visor por cima
            d.setRenderShadow(true);
            g.pose().popPose();
            Lighting.setupFor3DItems();
        } finally {
            FirstPersonBody.gui--;
            if (flying) ((com.bino.binosvanillaplus.mixin.client.EntityFlagInvoker) p).binos$setSharedFlag(7, true);
            p.yBodyRot = body; p.yBodyRotO = bodyO;
            p.setYRot(yRot); p.yRotO = yRotO;
            p.setXRot(xRot); p.xRotO = xRotO;
            p.yHeadRot = head; p.yHeadRotO = headO;
        }
    }

    // (30/11) "shader" proprio do busto (o Iris nao alcanca o visor): a luz estilizada do inventario, tingida pela hora
    // do dia (dia neutro, por do sol alaranjado, noite azulada), mais neutra/quente longe do ceu (caverna, tocha), e o
    // recorte de luz na cor do ceu. A escuridao do lugar vem do lightmap (luz do bloco onde o personagem esta).
    private static void bustLight(Minecraft mc, Player p, float pt) {
        if (bustShader == null || mc.level == null) return;
        var lvl = mc.level;
        float r = 1f, gr = 1f, b = 1f, rr = 0.45f, rg = 0.65f, rb = 1f;
        if (lvl.dimensionType().hasSkyLight()) {
            float tod = lvl.getTimeOfDay(pt);
            float day = Mth.clamp(Mth.cos(tod * Mth.TWO_PI) * 2f + 0.5f, 0f, 1f);
            r = Mth.lerp(day, 0.50f, 1.06f); gr = Mth.lerp(day, 0.60f, 1.00f); b = Mth.lerp(day, 1.00f, 0.90f);   // noite bem azul, dia quente
            float[] sun = lvl.effects().getSunriseColor(tod, pt);
            if (sun != null) {
                float k = sun[3] * 0.8f;   // por/nascer do sol bem alaranjado
                r = Mth.lerp(k, r, 0.6f + sun[0] * 0.6f); gr = Mth.lerp(k, gr, 0.5f + sun[1] * 0.5f); b = Mth.lerp(k, b, 0.45f + sun[2] * 0.45f);
            }
            var sky = lvl.getSkyColor(p.position(), pt);
            float mx = (float) Math.max(0.2, Math.max(sky.x, Math.max(sky.y, sky.z)));
            rr = (float) sky.x / mx; rg = (float) sky.y / mx; rb = (float) sky.z / mx;
            // longe do ceu (caverna): a cor da hora some, fica a luz quente das tochas
            float open = lvl.getBrightness(net.minecraft.world.level.LightLayer.SKY, p.blockPosition().above()) / 15f;
            r = Mth.lerp(open, 1.06f, r); gr = Mth.lerp(open, 0.97f, gr); b = Mth.lerp(open, 0.88f, b);
            rr = Mth.lerp(open, 1.0f, rr); rg = Mth.lerp(open, 0.75f, rg); rb = Mth.lerp(open, 0.45f, rb);
        } else if (lvl.dimensionType().ultraWarm()) {   // Nether
            r = 1.08f; gr = 0.88f; b = 0.78f; rr = 1f; rg = 0.45f; rb = 0.2f;
        } else {                                         // End
            r = 0.92f; gr = 0.86f; b = 1.04f; rr = 0.75f; rg = 0.5f; rb = 1f;
        }
        bustShader.safeGetUniform("BustTint").set(r, gr, b);
        bustShader.safeGetUniform("BustRim").set(rr, rg, rb);
    }

    // o desenho em si (separado para o RenderSystem.runAsFancy, como no inventario do jogo)
    private static final class Draw {
        // luz do lugar onde o personagem esta (escuro na caverna/de noite, claro ao sol): o shader do Iris nao alcanca
        // o visor, entao o busto pelo menos acompanha a luz do mundo
        static void entity(EntityRenderDispatcher d, Player p, GuiGraphics g, int light) {
            RenderSystem.runAsFancy(() -> d.render(p, 0.0, 0.0, 0.0, 0.0F, 1.0F, g.pose(), g.bufferSource(), light));
        }
    }

    // ---------------------------------------------------------------- nivel
    private static void level(GuiGraphics g, Minecraft mc) {
        Component t = Component.literal("Lvl." + ClientStats.level()).withStyle(Style.EMPTY.withFont(INTER));
        float tw = mc.font.width(t) * LVL_TEXT, pad = 7;
        RoundRect.fill(g, LVL_X, -LVL_TOP, tw + pad * 2, LVL_H, 2.5f, 0x80000000);
        g.pose().pushPose();
        g.pose().translate(LVL_X + pad, -LVL_TOP + (LVL_H - 9 * LVL_TEXT) / 2f + 1.5f, 0);
        g.pose().scale(LVL_TEXT, LVL_TEXT, 1f);
        g.drawString(mc.font, t, 0, 0, 0xFFFFFFFF, false);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- estamina (anel liso com os efeitos de antes)
    // O anel e' dividido em SEG pedacos (como os pixels do desenho antigo). O pedaco que some passa por verde-escuro,
    // vermelho e laranja/amarelo e apaga (alguns apagam antes, como antes); o que volta passa por azuis ate o verde.
    // O primeiro a sumir e' o do topo, girando para a esquerda. Sem estamina e apertando: o que falta pisca vermelho.
    private static final int SEG = 120;
    private static final long[] LOST = new long[SEG], GAINED = new long[SEG];
    private static final boolean[] ON = new boolean[SEG];
    private static boolean segInit;
    private static final int GREEN = 0xFF00FF62;

    private static boolean mountRing;
    private static float jumpScale;

    private static void stamina(GuiGraphics g) {
        if (mountRing) staminaRing(g, com.bino.binosvanillaplus.client.mount.MountClient.breath(),
                com.bino.binosvanillaplus.client.mount.MountClient.tired(), 0L);
        else staminaRing(g, Stamina.fraction(), Stamina.winded(), Stamina.deniedAt());
        // (01/12) pulo da montaria: segurando o espaco o anel vai enchendo de dourado; no maximo pisca branco
        if (jumpScale > 0f) {
            int[] jc = new int[SEG];
            boolean max = jumpScale >= 0.98f && (System.currentTimeMillis() / 90) % 2 == 0;
            for (int i = 0; i < SEG; i++) jc[i] = (i + 0.5f) / SEG <= jumpScale ? (max ? 0xFFFFFFFF : 0xFFFFD34D) : 0;
            ring(g, RING_X, -RING_Y, RING_R, jc, 0);
        }
    }

    private static void staminaRing(GuiGraphics g, float f, boolean winded, long deniedAt) {
        long now = System.currentTimeMillis();
        boolean flash = now - deniedAt < 350 && (now / 70) % 2 == 0;
        int[] col = new int[SEG];
        for (int i = 0; i < SEG; i++) {
            float pos = (i + 0.5f) / SEG;              // 0 no topo, crescendo para a esquerda
            boolean on = pos >= 1f - f - 1e-4f;        // some primeiro o do topo
            if (!segInit) ON[i] = on;
            if (on != ON[i]) { if (on) GAINED[i] = now; else LOST[i] = now; ON[i] = on; }
            int c;
            if (on) {
                long t = now - GAINED[i];
                c = t >= 300 ? GREEN : t < 60 ? (i % 2 == 0 ? 0xFF0088FF : 0xFF009EFF) : t < 120 ? 0xFF00B5FF : t < 190 ? 0xFF00E2FF : 0xFF00FFAB;
                if (winded) c = 0xFFFF5A3C;
            } else {
                long t = now - LOST[i];
                if (t >= 300 || (t > 220 && ((i * 7) % 3) == 0)) c = flash ? 0xFFFF2040 : 0;   // apagou
                else c = t < 80 ? 0xFF19822D : t < 160 ? (i % 2 == 0 ? 0xFFFF0051 : 0xFFFF003B) : (i % 2 == 0 ? 0xFFFF7F00 : 0xFFFFA100);
            }
            col[i] = c;
        }
        segInit = true;
        ring(g, RING_X, -RING_Y, RING_R, null, 0x60000000);   // fundo do anel (o que falta)
        ring(g, RING_X, -RING_Y, RING_R, col, 0);
    }

    /** anel (ring.png) em volta de (cx,cy); cada pedaco com a sua cor (0 = nao desenha); cols null = tudo em 'argb' */
    private static void ring(GuiGraphics g, float cx, float cy, float r, int[] cols, int argb) {
        g.flush();
        Minecraft.getInstance().getTextureManager().getTexture(RING).setFilter(true, false);
        RenderSystem.setShaderTexture(0, RING);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f m = g.pose().last().pose();
        float out = r / Mth.cos(Mth.PI / SEG);   // poligono por fora do circulo (a textura faz a borda redonda)
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean any = false;
        for (int i = 0; i < SEG; i++) {
            int c = fade(cols == null ? argb : cols[i]);
            if ((c >>> 24) == 0) continue;
            any = true;
            int a = (c >>> 24) & 255, rr = (c >> 16) & 255, gg = (c >> 8) & 255, bb = c & 255;
            // pedaco i: do topo para a esquerda (sentido anti-horario na tela)
            float a0 = -Mth.HALF_PI - Mth.TWO_PI * i / SEG, a1 = -Mth.HALF_PI - Mth.TWO_PI * (i + 1) / SEG;
            float x0 = Mth.cos(a0) * out, y0 = Mth.sin(a0) * out, x1 = Mth.cos(a1) * out, y1 = Mth.sin(a1) * out;
            buf.addVertex(m, cx, cy, 0).setUv(0.5f, 0.5f).setColor(rr, gg, bb, a);
            buf.addVertex(m, cx + x0, cy + y0, 0).setUv(0.5f + 0.5f * x0 / r, 0.5f + 0.5f * y0 / r).setColor(rr, gg, bb, a);
            buf.addVertex(m, cx + x1, cy + y1, 0).setUv(0.5f + 0.5f * x1 / r, 0.5f + 0.5f * y1 / r).setColor(rr, gg, bb, a);
        }
        if (!any) { buf.build(); return; }
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
    }

    /** disco liso (disk.png) */
    private static void disk(GuiGraphics g, float cx, float cy, float r, int argb) {
        Minecraft.getInstance().getTextureManager().getTexture(DISK).setFilter(true, false);
        tinted(g, DISK, cx - r, cy - r, r * 2, r * 2, 0, 0, 128, 128, 128, 128, argb);
    }

    /** um pedaco de textura (u,v,uw,vh em texels) desenhado em (x,y,w,h) com cor/transparencia */
    private static void tinted(GuiGraphics g, ResourceLocation t, float x, float y, float w, float h, int u, int v, int uw, int vh, int tw, int th, int argb) {
        g.flush();
        RenderSystem.enableBlend();
        if (alpha * ((argb >>> 24) & 255) < 2) return;
        RenderSystem.setShaderColor(((argb >> 16) & 255) / 255f, ((argb >> 8) & 255) / 255f, (argb & 255) / 255f, ((argb >>> 24) & 255) / 255f * alpha);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(w / uw, h / vh, 1f);
        g.blit(t, 0, 0, u, v, uw, vh, tw, th);
        g.pose().popPose();
        g.flush();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    // ---------------------------------------------------------------- fome e sede
    private static int thirstFrame = -1;
    private static long thirstStep;
    private static int foodFrame = -1, lastFi = -1;
    private static long foodStep, crumbsAt = -100000;

    private static void foodAndThirst(GuiGraphics g, Minecraft mc, Player p, float aFood, float aThirst) {
        int food = p.getFoodData().getFoodLevel(), water = ClientThirst.level();
        boolean hungry = p.hasEffect(MobEffects.HUNGER), sick = p.hasEffect(MobEffects.CONFUSION);
        int fi = Mth.clamp((food + 1) / 2, 0, 10), ti = Mth.clamp((water + 1) / 2, 0, 10);
        alpha = aFood;
        // (01/12) animacao do Bino: a coxa vai sendo mordida (0 = cheia ... 10 = so o osso); comendo volta ao contrario.
        // Quando a fome desce caem farelos; com a fome no fim o osso pisca; com o efeito Fome a carne fica podre (verde).
        long nowFood = net.minecraft.Util.getMillis();
        if (lastFi >= 0 && fi < lastFi) crumbsAt = nowFood;
        lastFi = fi;
        if (alpha > 0.01f) {
            int target = 10 - fi;
            if (foodFrame < 0) foodFrame = target;
            if (foodFrame != target && nowFood - foodStep >= 70) { foodFrame += foodFrame < target ? 1 : -1; foodStep = nowFood; }
            int col = foodFrame;
            if (foodFrame == target && fi <= 1) {
                long ph = nowFood % 1400;
                if (ph < 120 || (ph >= 240 && ph < 360)) col = 12; else if (ph < 240) col = 11;
            }
            int row = hungry ? 1 : 0;
            float fx = STAT_ICON_X - 0.5f, fy = -FOOD_TOP - 1f;
            tinted(g, FOOD_ANIM, fx, fy, 16f, 16f, col * 32, row * 32, 32, 32, 32 * 13, 128, 0xFFFFFFFF);
            long ct = nowFood - crumbsAt;
            if (ct < 3 * 90) tinted(g, FOOD_ANIM, fx, fy, 16f, 16f, (int) (ct / 90) * 32, (2 + row) * 32, 32, 32, 32 * 13, 128, 0xFFFFFFFF);
            text(g, mc, Math.round(food * 5f) + "%", STAT_NUM_X, -FOOD_TOP + 3, NUM, 0xFFFFFF);
        }
        alpha = aThirst;
        if (alpha > 0.01f) {
            // (30/11) animacao do Bino: 11 quadros da gota esvaziando (0 = cheia, 10 = vazia); ao beber volta ao contrario.
            // A gota anda um quadro por vez ate o nivel atual; com a sede no fim, a ultima gotinha pisca. Com nausea
            // (agua suja) a agua fica verde (linha de baixo da folha).
            int target = 10 - ti;
            long now = net.minecraft.Util.getMillis();
            if (thirstFrame < 0) thirstFrame = target;
            if (thirstFrame != target && now - thirstStep >= 70) { thirstFrame += thirstFrame < target ? 1 : -1; thirstStep = now; }
            int col = thirstFrame;
            if (thirstFrame == target && ti <= 1) {
                long ph = now % 1400;
                if (ph < 90 || (ph >= 180 && ph < 270)) col = 11; else if (ph < 180) col = 12;
            }
            tinted(g, THIRST_ANIM, STAT_ICON_X - 0.5f, -THIRST_TOP - 0.5f, 15.5f, 14.5f, col * 31, sick ? 29 : 0, 31, 29, 31 * 13, 58, 0xFFFFFFFF);
            text(g, mc, Math.round(water * 100f / com.bino.binosvanillaplus.thirst.Thirst.MAX) + "%", STAT_NUM_X, -THIRST_TOP + 2, NUM, 0xFFFFFF);
        }
        alpha = 1f;
    }

    // ---------------------------------------------------------------- coracoes, absorcao, ar, montaria
    /** desenha e devolve quantas fileiras usou */
    private static int hearts(GuiGraphics g, Player p, Minecraft mc, LivingEntity mount, float aHearts, float aAir) {
        alpha = aHearts;
        int ticks = mc.gui.getGuiTicks();
        var rnd = net.minecraft.util.RandomSource.create(ticks * 312871L);
        float hw = 29 * HEART_TEX, hh = 24 * HEART_TEX;
        int count, rows;
        if (mount != null) {
            LivingEntity v = mount;
            // (01/12) montado: a vida da montaria com os coracoes do jogador pintados de laranja (com as mesmas animacoes)
            if (heartOwner != v.getId()) { HeartAnim.reset(); heartOwner = v.getId(); }
            int hp = (int) Math.ceil(v.getHealth()), n = Math.min(30, (int) Math.ceil(v.getMaxHealth() / 2f));
            HeartAnim.Frame[] fr = HeartAnim.update(hp, n, v.hasEffect(MobEffects.REGENERATION), net.minecraft.Util.getMillis());
            for (int i = 0; i < n; i++) {
                float x = HEART_X + (i % 10) * HEART_STEP, y = -HEART_BOTTOM - hh - (i / 10) * ROW_STEP;
                HeartAnim.Frame f = i < fr.length ? fr[i] : new HeartAnim.Frame(HeartAnim.LOSS, 0);
                heartFrame(g, 5, f.anim(), f.frame(), x, y);
            }
            count = Math.min(n, 10);
            rows = Math.max(1, (n + 9) / 10);
        } else {
            float hp = p.getHealth();
            int full = (int) Math.ceil(hp), n = Math.max(1, (int) Math.ceil(p.getMaxHealth() / 2f));
            int abs = (int) Math.ceil(p.getAbsorptionAmount()), an = (abs + 1) / 2;
            int kind = p.hasEffect(MobEffects.WITHER) ? 2 : p.hasEffect(MobEffects.POISON) ? 1 : p.isFullyFrozen() ? 3 : 0;
            int total = n + an;
            // (30/11) animacoes do Bino (HeartAnim): perder, ganhar, piscar branco, batimento, regeneracao, brilho
            if (heartOwner != -1) { HeartAnim.reset(); heartOwner = -1; }
            HeartAnim.Frame[] fr = HeartAnim.update(full, n, p.hasEffect(MobEffects.REGENERATION), net.minecraft.Util.getMillis());
            for (int i = 0; i < total; i++) {
                float x = HEART_X + (i % 10) * HEART_STEP, y = -HEART_BOTTOM - hh - (i / 10) * ROW_STEP;
                if (i < n) {
                    HeartAnim.Frame f = i < fr.length ? fr[i] : new HeartAnim.Frame(HeartAnim.LOSS, 0);
                    heartFrame(g, kind, f.anim(), f.frame(), x, y);
                } else {
                    int j = i - n;
                    heartFrame(g, 4, HeartAnim.LOSS, abs >= j * 2 + 2 ? 0 : 11, x, y);   // absorcao (amarelo)
                }
            }
            count = Math.min(total, 10);
            rows = Math.max(1, (total + 9) / 10);
        }
        // ar: bolhas do Bino a direita do ultimo coracao (ou do ultimo amarelo), so debaixo d'agua / sem ar cheio
        int air = p.getAirSupply(), maxAir = p.getMaxAirSupply();
        alpha = aAir;
        if (alpha > 0.01f) {
            int fullB = Mth.ceil((air - 2) * 10.0 / maxAir), burst = Mth.ceil(air * 10.0 / maxAir) - fullB;
            float bx = HEART_X + count * HEART_STEP + 3, size = 12, step = 12.5f;
            float by = -HEART_BOTTOM - hh / 2f - size / 2f;
            for (int i = 0; i < 10; i++) {
                ResourceLocation spr = i < fullB ? AIR : i < fullB + burst ? AIR_BURSTING : AIR_EMPTY;
                g.pose().pushPose();
                g.pose().translate(bx + i * step, by, 0);
                g.pose().scale(size / 9f, size / 9f, 1f);
                RenderSystem.enableBlend();
                RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
                g.blitSprite(spr, 0, 0, 9, 9);
                g.flush();
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                g.pose().popPose();
            }
        }
        alpha = 1f;
        return rows;
    }

    private static final ResourceLocation HEARTS_ANIM = tex("hearts_anim");
    private static int heartOwner = -1;   // de quem sao os coracoes animados agora (-1 = jogador, senao a montaria)

    /** um quadro da folha de animacoes (31x26: 1 texel de folga em volta do coracao de 29x24) */
    private static void heartFrame(GuiGraphics g, int kind, int anim, int frame, float x, float y) {
        float k = HEART_TEX;
        tinted(g, HEARTS_ANIM, x - k, y - k, 31 * k, 26 * k, frame * 31, (kind * 6 + anim) * 26, 31, 26, 527, 936, 0xFFFFFFFF);
    }

    // ---------------------------------------------------------------- maos (canto direito)
    private static int prevSlot = -1, slideDir = 1;
    private static ItemStack slideOld = ItemStack.EMPTY;
    private static long slideAt = -100000;
    private static final int SLIDE_MS = 200;

    private static void hands(GuiGraphics g, Minecraft mc, Player p) {
        disk(g, -MAIN_X, -MAIN_Y, MAIN_R, 0x4D000000);
        disk(g, -OFF_X, -OFF_Y, OFF_R, 0x4D000000);
        // setinhas de trocar (a rodinha do mouse e as teclas 1-9 continuam trocando o item)
        mc.getTextureManager().getTexture(ARROW).setFilter(true, false);
        float aw = ARROW_H * 0.75f;
        // (30/11) trocou de slot: o item atual sai rolando para um lado e o proximo chega do outro; a setinha do lado
        // para onde rolou da um toque para fora
        int sel = p.getInventory().selected;
        long now = net.minecraft.Util.getMillis();
        if (prevSlot >= 0 && sel != prevSlot) {
            slideDir = ((sel - prevSlot + 9) % 9) <= 4 ? 1 : -1;   // para frente (rodinha/tecla maior) = o novo vem da direita
            slideOld = p.getInventory().getItem(prevSlot);
            slideAt = now;
        }
        prevSlot = sel;
        float st = Mth.clamp((now - slideAt) / (float) SLIDE_MS, 0f, 1f), se = 1f - (1f - st) * (1f - st) * (1f - st);
        float bump = st < 1f ? Mth.sin(st * Mth.PI) * 1.8f : 0f;
        tinted(g, ARROW, -ARROW_R - aw + (slideDir > 0 ? bump : 0f), -MAIN_Y - ARROW_H / 2f, aw, ARROW_H, 4, 0, 24, 32, 32, 32, 0xFFFFFFFF);
        g.pose().pushPose();
        g.pose().translate(-ARROW_L - (slideDir < 0 ? bump : 0f), 0, 0);
        g.pose().scale(-1f, 1f, 1f);
        // (30/11) espelhada vira "de costas" e o jogo nao desenhava (face de tras e' descartada): sem descarte aqui
        RenderSystem.disableCull();
        tinted(g, ARROW, -aw, -MAIN_Y - ARROW_H / 2f, aw, ARROW_H, 4, 0, 24, 32, 32, 32, 0xFFFFFFFF);
        RenderSystem.enableCull();
        g.pose().popPose();

        if (st < 1f) {
            float out = MAIN_R * 0.85f;
            if (!slideOld.isEmpty())   // o que sai: vai para o lado e diminui
                item(g, mc, slideOld, -MAIN_X - slideDir * out * se, -MAIN_Y, MAIN_ITEM * (1f - 0.45f * se));
            // o que chega: vem do outro lado e cresce ate o tamanho normal
            item(g, mc, p.getMainHandItem(), -MAIN_X + slideDir * out * (1f - se), -MAIN_Y, MAIN_ITEM * (0.55f + 0.45f * se));
        } else {
            item(g, mc, p.getMainHandItem(), -MAIN_X, -MAIN_Y, MAIN_ITEM);
        }
        item(g, mc, p.getOffhandItem(), -OFF_X, -OFF_Y, OFF_ITEM);

        itemName(g, mc, p.getMainHandItem());

        // numero do slot escolhido (1-9)
        String slot = String.valueOf(p.getInventory().selected + 1);
        text(g, mc, slot, -SLOT_RIGHT - mc.font.width(slot) * SLOT_SCALE, -SLOT_BOTTOM - 7 * SLOT_SCALE, SLOT_SCALE, 0xFFFFFF);
    }

    // nome do item ao trocar: a direita, em cima do circulo, um pouco menor que o do jogo (some depois de 2 s)
    private static net.minecraft.world.item.Item lastItem;
    private static Component lastName;
    private static long nameAt = -100000;

    private static void itemName(GuiGraphics g, Minecraft mc, ItemStack st) {
        long now = net.minecraft.Util.getMillis();
        Component name = st.isEmpty() ? null : st.getHoverName();
        if (name != null && (st.getItem() != lastItem || !name.equals(lastName))) nameAt = now;
        lastItem = st.isEmpty() ? null : st.getItem();
        lastName = name;
        long t = now - nameAt;
        if (name == null || t > 2500) return;
        float a = t < 2000 ? 1f : 1f - (t - 2000) / 500f;
        int ai = Math.round(a * 255);
        if (ai < 8) return;
        Component c = Component.empty().append(name).withStyle(st.getRarity().color());
        if (st.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) c = c.copy().withStyle(net.minecraft.ChatFormatting.ITALIC);
        float w = mc.font.width(c) * NAME_K;
        g.pose().pushPose();
        g.pose().translate(-ARROW_R - w, -(MAIN_Y + MAIN_R) - 3 - 9 * NAME_K, 0);
        g.pose().scale(NAME_K, NAME_K, 1f);
        g.drawString(mc.font, c, 0, 0, (ai << 24) | 0xFFFFFF, true);
        g.pose().popPose();
    }

    private static void item(GuiGraphics g, Minecraft mc, ItemStack st, float cx, float cy, float k) {
        if (st.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(k, k, 1f);
        g.renderItem(st, -8, -8);
        g.pose().popPose();
        // durabilidade em porcentagem no canto (como a quantidade), na cor da barra do jogo (verde ate vermelho)
        if (st.isDamageableItem() && st.isDamaged()) {
            int pct = Math.max(1, Math.round(100f * (st.getMaxDamage() - st.getDamageValue()) / st.getMaxDamage()));
            String n = pct + "%";
            float ns = k >= 2 ? 1.25f : 0.9f;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            text(g, mc, n, cx + 8 * k - mc.font.width(n) * ns, cy + 8 * k - 7 * ns, ns, st.getBarColor());
            g.pose().popPose();
        } else if (st.getCount() > 1) {
            String n = String.valueOf(st.getCount());
            float ns = k >= 2 ? 1.6f : 1.1f;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            text(g, mc, n, cx + 8 * k - mc.font.width(n) * ns, cy + 8 * k - 7 * ns, ns, 0xFFFFFF);
            g.pose().popPose();
        }
    }

    // ---------------------------------------------------------------- temperatura
    private static void temperature(GuiGraphics g, Minecraft mc) {
        int c = ClientTemperature.ambient();
        boolean f = com.bino.binosvanillaplus.ClientConfig.fahrenheit();
        String txt = (f ? Math.round(c * 9f / 5f + 32f) : c) + (f ? "°F" : "°C");
        float tw = mc.font.width(txt) * TEMP_TEXT;
        text(g, mc, txt, -TEMP_X - tw / 2f, -TEMP_TOP, TEMP_TEXT, 0xFFFFFF);
        // termometro do Bino (30/11): o liquido branco sobe e desce entre os limites do sistema de temperatura
        // (Temperature.EXTREME_COLD = vazio ... EXTREME_HOT = cheio). Muito frio (faixa congelante): azul claro piscando;
        // muito quente (faixa escaldante): laranja piscando.
        float k = THERMO_TEX, x = -TEMP_X - 15 * k / 2f, y = -THERMO_TOP;
        int band = ClientTemperature.band(c);
        boolean blink = (net.minecraft.Util.getMillis() / 300) % 2 == 0;
        int col = band == 0 ? (blink ? 0xFF8FD8FF : 0xFFFFFFFF) : band == 4 ? (blink ? 0xFFFF9A2E : 0xFFFFFFFF) : 0xFFFFFFFF;
        float lo = com.bino.binosvanillaplus.thirst.Temperature.EXTREME_COLD, hi = com.bino.binosvanillaplus.thirst.Temperature.EXTREME_HOT;
        float lvl = Mth.clamp((c - lo) / (hi - lo), 0f, 1f);
        int top = 2, bottom = 27, bulb = 10;   // linhas do liquido na textura; o bulbo (10 linhas de baixo) sempre cheio
        int rows = bulb + Math.round((bottom - top - bulb) * lvl);
        int v = bottom - rows;
        tinted(g, THERMO, x, y + v * k, 15 * k, rows * k, 15, v, 15, rows, 30, 29, col);
        tinted(g, THERMO, x, y, 15 * k, 29 * k, 0, 0, 15, 29, 30, 29, 0xFFFFFFFF);
    }
}
