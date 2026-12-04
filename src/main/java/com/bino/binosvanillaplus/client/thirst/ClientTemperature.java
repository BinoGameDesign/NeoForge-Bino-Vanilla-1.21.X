package com.bino.binosvanillaplus.client.thirst;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.bino.binosvanillaplus.item.ModDataComponents;
import com.bino.binosvanillaplus.thirst.Temperature;
import com.bino.binosvanillaplus.thirst.TemperatureSyncPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

// Temperatura no cliente: o termometro do Bino (5 cores pela faixa) e a temperatura do ambiente em °C, no canto
// esquerdo, ao lado dos coracoes (equilibra com a estamina do lado direito). Frio forte: tremedeira leve na camera;
// calor forte: borda quente na tela. Forro na descricao da armadura.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID, value = Dist.CLIENT)
public final class ClientTemperature {
    private ClientTemperature() {}

    private static int ambient = 20, exposure = 0;
    private static boolean has;

    public static int ambient() { return ambient; }
    public static boolean has() { return has; }
    // (04/12) exposicao ao frio/calor (-100 frio .. +100 calor): o inverno do Christmas+/Natural+ le por reflexao
    public static int exposure() { return exposure; }

    public static void receive(TemperatureSyncPayload m) { ambient = m.ambient(); exposure = m.exposure(); has = true; }

    // tamanho do visor (opcao do cliente) para todos os mods
    @SubscribeEvent
    public static void onFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) {
        com.bino.binosmovement.client.HudScale.scale = com.bino.binosvanillaplus.ClientConfig.hudScale();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { has = false; ambient = 20; exposure = 0; }

    private static ResourceLocation sprite(String n) { return ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "hud/thermometer_" + n); }
    private static final ResourceLocation[] THERMO = {sprite("freezing"), sprite("cold"), sprite("mild"), sprite("hot"), sprite("scorching")};

    /** faixa do termometro: 0 congelante, 1 frio, 2 agradavel, 3 quente, 4 escaldante */
    public static int band(int c) { return c <= 0 ? 0 : c <= 14 ? 1 : c <= 27 ? 2 : c <= 37 ? 3 : 4; }

    @SubscribeEvent
    public static void registerLayer(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.PLAYER_HEALTH, ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "temperature"), ClientTemperature::render);
        e.registerBelow(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "heat_vignette"), ClientTemperature::vignette);
    }

    // (27/11) espelha a estamina do outro lado: centrado na mesma altura (meio em h-38) e encostado nas barras como
    // ela (2 px), so desviando do numero verde das barras de experiencia; um pouco menor que a estamina
    private static final float SCALE = 27f / 21f, TEXT = 1.25f;

    private static void render(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!has || mc.options.hideGui || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return;
        if (!(mc.getCameraEntity() instanceof Player)) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float right = Math.min(w / 2f - 91 - 2, com.bino.binosvanillaplus.client.stats.ClientStats.barsNumberLeft(w) - 2);
        float tx = right - 10 * SCALE, ty = h - 38 - 21 * SCALE / 2f;
        g.pose().pushPose();
        g.pose().translate(tx, ty, 0);
        g.pose().scale(SCALE, SCALE, 1f);
        g.blitSprite(THERMO[band(ambient)], 0, 0, 10, 21);
        g.pose().popPose();
        // numero (digitos do Bino, em branco) e embaixo a unidade, alinhados a direita do termometro
        boolean f = com.bino.binosvanillaplus.ClientConfig.fahrenheit();
        String num = String.valueOf(f ? Math.round(ambient * 9f / 5f + 32f) : ambient), unit = f ? "°F" : "°C";
        float k = TEXT, gap = 2;
        float numW = com.bino.binosvanillaplus.client.stats.HudDigits.width(num) * k, unitW = com.bino.binosvanillaplus.client.stats.HudDigits.width(unit) * k;
        com.bino.binosvanillaplus.client.stats.HudDigits.draw(g, num, tx - gap - numW, ty + 1, k, 0xFFFFFF);
        com.bino.binosvanillaplus.client.stats.HudDigits.draw(g, unit, tx - gap - unitW, ty + 1 + (8 + 3) * k, k, 0xFFFFFF);
    }

    // calor forte: bordas alaranjadas na tela (etapa 2 fraca, etapa 3 mais forte)
    private static void vignette(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!has || exposure < Temperature.STAGE_2 || mc.options.hideGui) return;
        float k = exposure >= Temperature.STAGE_3 ? 1f : 0.55f;
        float pulse = 0.85f + 0.15f * Mth.sin((mc.player != null ? mc.player.tickCount : 0) * 0.15f);
        int a = (int) (90 * k * pulse);
        int edge = (a << 24) | 0xE05A10, none = 0x00E05A10;
        int w = g.guiWidth(), h = g.guiHeight(), d = h / 5;
        g.fillGradient(0, 0, w, d, edge, none);
        g.fillGradient(0, h - d, w, h, none, edge);
    }

    // frio forte: a camera treme de leve (etapa 2) e um pouco mais (etapa 3)
    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles e) {
        if (!has || -exposure < Temperature.STAGE_2) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused()) return;
        float k = -exposure >= Temperature.STAGE_3 ? 0.6f : 0.3f;
        float t = (mc.player.tickCount + (float) e.getPartialTick()) * 1.7f;
        e.setRoll(e.getRoll() + Mth.sin(t) * k);
        e.setYaw(e.getYaw() + Mth.sin(t * 1.3f + 1f) * k * 0.5f);
    }

    // descricao: forro da armadura
    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent e) {
        int l = e.getItemStack().getOrDefault(ModDataComponents.LINING.get(), 0);
        if (l == Temperature.LINING_WOOL) e.getToolTip().add(Component.translatable("tooltip.binosvanillaplus.lining.wool").withStyle(ChatFormatting.GOLD));
        else if (l == Temperature.LINING_LIGHT) e.getToolTip().add(Component.translatable("tooltip.binosvanillaplus.lining.light").withStyle(ChatFormatting.AQUA));
    }
}
