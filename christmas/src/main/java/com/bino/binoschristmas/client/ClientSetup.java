package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;

// Registros do cliente: desenhos das entidades, modelo do biscoito e teclas
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ChristmasRegistry.LIGHTS_KNOT.get(), LightsKnotRenderer::new);
        // bola de biscoito: por enquanto a bola de neve, 2x maior e brilhando
        e.registerEntityRenderer(ChristmasRegistry.CANDY_BALL.get(), ctx -> new ThrownItemRenderer<>(ctx, 2.2f, true));
        e.registerEntityRenderer(ChristmasRegistry.REINDEER.get(), com.bino.binoschristmas.client.reindeer.ReindeerRenderer::new);
        e.registerEntityRenderer(ChristmasRegistry.SLEIGH.get(), com.bino.binoschristmas.client.sleigh.SleighRenderer::new);
        com.bino.binoschristmas.client.sleigh.SleighClient.install();
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(GingerbreadModel.LAYER, GingerbreadModelData::createBodyLayer);
        e.registerLayerDefinition(com.bino.binoschristmas.client.reindeer.ReindeerModel.LAYER, com.bino.binoschristmas.client.reindeer.ReindeerModelData::createBodyLayer);
        e.registerLayerDefinition(com.bino.binoschristmas.client.sleigh.SleighRenderer.LAYER, com.bino.binoschristmas.client.sleigh.SleighModelData::createBodyLayer);
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent e) {
        if (BinosChristmas.combatLoaded()) return;   // o Combat ja tem H e G para as armas
        e.register(WeaponKeys.SWAP);
        e.register(WeaponKeys.DROP);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post t) -> WeaponKeys.tick(Minecraft.getInstance()));
    }
}
