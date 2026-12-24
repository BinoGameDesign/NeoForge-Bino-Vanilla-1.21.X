package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;

// Registros do cliente: desenhos das entidades, modelo do biscoito e teclas
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ChristmasRegistry.LIGHTS_KNOT.get(), LightsKnotRenderer::new);
        // (15/12) Golem de Neve com o modelo do Bino (troca o desenho do golem do jogo)
        e.registerEntityRenderer(net.minecraft.world.entity.EntityType.SNOW_GOLEM, com.bino.binoschristmas.client.golem.SnowGolemRenderer::new);
        // bola de biscoito: por enquanto a bola de neve, 2x maior e brilhando
        e.registerEntityRenderer(ChristmasRegistry.CANDY_BALL.get(), com.bino.binoschristmas.client.bb.CandyBallRenderer::new);
        e.registerEntityRenderer(ChristmasRegistry.GINGERBREAD_MAN.get(), GingerClient.MobRenderer::new);
        e.registerEntityRenderer(ChristmasRegistry.REINDEER.get(), com.bino.binoschristmas.client.reindeer.ReindeerRenderer::new);
        e.registerEntityRenderer(ChristmasRegistry.SLEIGH.get(), com.bino.binoschristmas.client.sleigh.SleighRenderer::new);
        e.registerEntityRenderer(ChristmasRegistry.KRAMPUS.get(), com.bino.binoschristmas.client.krampus.KrampusRenderer::new);
        e.registerEntityRenderer(ChristmasRegistry.KRAMPUS_SNOWBALL.get(), com.bino.binoschristmas.client.krampus.KrampusSnowballRenderer::new);
        e.registerBlockEntityRenderer(ChristmasRegistry.RUDOLPH_SKULL_BE.get(), com.bino.binoschristmas.client.krampus.RudolphSkullRenderer::new);
        com.bino.binoschristmas.client.sleigh.SleighClient.install();
        com.bino.binoschristmas.client.scene.SceneEvents.install();
        e.registerBlockEntityRenderer(ChristmasRegistry.PRESENT_BE.get(), com.bino.binoschristmas.client.present.PresentRenderer::new);
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(GingerbreadModel.LAYER, GingerbreadModelData::createBodyLayer);
        e.registerLayerDefinition(com.bino.binoschristmas.client.golem.SnowGolemModel.LAYER, com.bino.binoschristmas.client.golem.SnowGolemModelData::createBodyLayer);
        e.registerLayerDefinition(com.bino.binoschristmas.client.reindeer.ReindeerModel.LAYER, com.bino.binoschristmas.client.reindeer.ReindeerModelData::createBodyLayer);
        e.registerLayerDefinition(com.bino.binoschristmas.client.reindeer.ReindeerModel.LAYER_MALE, com.bino.binoschristmas.client.reindeer.ReindeerMaleModelData::createBodyLayer);
        e.registerLayerDefinition(com.bino.binoschristmas.hat.SantaHatModel.BODY, com.bino.binoschristmas.hat.SantaHatModel::bodyLayer);
        e.registerLayerDefinition(com.bino.binoschristmas.hat.SantaHatModel.HAT, com.bino.binoschristmas.hat.SantaHatModelData::createBodyLayer);
        e.registerLayerDefinition(com.bino.binoschristmas.client.sleigh.SleighRenderer.LAYER, com.bino.binoschristmas.client.sleigh.SleighModelData::createBodyLayer);
    }

    // toca de Natal: desenho 3D na cabeca
    @SubscribeEvent
    public static void itemExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent e) {
        e.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            private com.bino.binoschristmas.hat.SantaHatModel model;
            @Override
            public net.minecraft.client.model.HumanoidModel<?> getHumanoidArmorModel(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.item.ItemStack stack,
                                                                                      net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.client.model.HumanoidModel<?> original) {
                if (model == null) {
                    var models = Minecraft.getInstance().getEntityModels();
                    model = new com.bino.binoschristmas.hat.SantaHatModel(models.bakeLayer(com.bino.binoschristmas.hat.SantaHatModel.BODY),
                            models.bakeLayer(com.bino.binoschristmas.hat.SantaHatModel.HAT));
                }
                model.wearer = entity;
                model.partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
                return model;
            }
        }, ChristmasRegistry.SANTA_HAT.get());
        // (04/12) bengala e pisca-pisca: o 3D na mao vem direto do .bbmodel
        e.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            private com.bino.binoschristmas.client.bb.BBItemRenderer r;
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (r == null) r = new com.bino.binoschristmas.client.bb.BBItemRenderer();
                return r;
            }
        }, ChristmasRegistry.CANDY_CANE.get(), ChristmasRegistry.CHRISTMAS_LIGHTS.get(), ChristmasRegistry.RUDOLPH_SKULL_ITEM.get());
    }

    @SubscribeEvent
    public static void screens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) {
        e.register(ChristmasRegistry.PRESENT_LOOM.get(), com.bino.binoschristmas.client.present.PresentLoomScreen::new);
    }

    // presente: papel (camada 0) e fita (camada 1) na cor do embrulho
    @SubscribeEvent
    public static void blockColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block e) {
        // (14/12) particulas do presente (quebrar/bater): textura cinza do papel pintada com a cor do papel
        e.register((state, level, pos, tint) -> level != null && pos != null
                        && level.getBlockEntity(pos) instanceof com.bino.binoschristmas.present.PresentBlockEntity be
                        ? com.bino.binoschristmas.client.present.PresentRenderer.color(be.wrap().paper())
                        : com.bino.binoschristmas.client.present.PresentRenderer.color(com.bino.binoschristmas.present.Wrap.DEFAULT.paper()),
                ChristmasRegistry.PRESENT.get());
        // (15/12) tubo coberto: a cor da cobertura (ex.: folhas, grama) vem do bloco guardado
        e.register((state, level, pos, tint) -> {
            if (level == null || pos == null || !(level.getBlockEntity(pos) instanceof com.bino.binoschristmas.chimney.ChimneyPipeBlockEntity be) || be.cover() == null) return -1;
            return net.minecraft.client.Minecraft.getInstance().getBlockColors().getColor(be.cover(), level, pos, tint);
        }, ChristmasRegistry.CHIMNEY_PIPE.get());
        // (14/12) folha decorada (modelo do Bino): folha de pinheiro do jogo, cor fixa de pinheiro
        e.register((state, level, pos, tint) -> tint == 0 ? net.minecraft.world.level.FoliageColor.getEvergreenColor() : -1,
                ChristmasRegistry.CHRISTMAS_LEAVES.get());
    }

    @SubscribeEvent
    public static void itemColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item e) {
        e.register((stack, tint) -> {
            var w = stack.getOrDefault(ChristmasRegistry.WRAP.get(), com.bino.binoschristmas.present.Wrap.DEFAULT);
            return tint == 0 ? com.bino.binoschristmas.client.present.PresentRenderer.color(w.paper())
                    : tint == 1 ? com.bino.binoschristmas.client.present.PresentRenderer.color(w.ribbon()) : -1;
        }, ChristmasRegistry.PRESENT_ITEM.get());
        // (14/12) folha decorada: verde do pinheiro so na folha (tint 0); as bolinhas ficam com a cor da textura
        e.register((stack, tint) -> tint == 0 ? net.minecraft.world.level.FoliageColor.getEvergreenColor() | 0xFF000000 : -1,
                ChristmasRegistry.CHRISTMAS_LEAVES_ITEM.get());
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent e) {
        e.register(com.bino.binoschristmas.client.sleigh.SleighClient.SWAP_SEAT);   // (24/12) trocar de banco no treno
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post t) -> com.bino.binoschristmas.client.sleigh.SleighClient.keyTick());
        if (BinosChristmas.combatLoaded()) return;   // o Combat ja tem H e G para as armas
        e.register(WeaponKeys.SWAP);
        e.register(WeaponKeys.DROP);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post t) -> WeaponKeys.tick(Minecraft.getInstance()));
    }
}
