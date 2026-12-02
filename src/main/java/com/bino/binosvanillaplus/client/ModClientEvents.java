package com.bino.binosvanillaplus.client;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.bino.binosvanillaplus.entity.ModEntities;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.allay.Allay;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.minecraft.client.particle.HeartParticle;
import com.bino.binosvanillaplus.entity.ModParticles;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import com.bino.binosvanillaplus.network.CameraModePayload;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID, value = Dist.CLIENT)
public class ModClientEvents {

    private static boolean lastFront = false;   // último estado enviado ao servidor

    // A cada tick do cliente: se você trocou para (ou saiu de) a câmera frontal, avisa o servidor
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) { lastFront = false; return; }   // fora de um mundo: reseta

        boolean front = mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT;
        if (front != lastFront) {
            lastFront = front;
            PacketDistributor.sendToServer(new CameraModePayload(front));
        }
    }

    // Ensina o jogo a desenhar a entidade: o ícone do item, sempre iluminado (true = brilho total)
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.CYALUME_STICK.get(),
                context -> new ThrownItemRenderer<>(context, 1.0f, true));

        // Renderizador do Allay (modelo e animação vanilla), mas com a textura trocada conforme a cor do pet
        event.<Allay>registerEntityRenderer(ModEntities.COMPANION_ALLAY.get(), CompanionAllayRenderer::new);
        // faccoes: por enquanto o modelo do jogo com outra cor (a arte final vem depois)
        // FACTION-OFF event.registerEntityRenderer(ModEntities.PILLAGER_GOLEM.get(), com.bino.binosvanillaplus.client.faction.FactionRenderers.PillagerGolemRenderer::new);
        // FACTION-OFF event.registerEntityRenderer(ModEntities.VILLAGER_GUARD.get(), com.bino.binosvanillaplus.client.faction.FactionRenderers.VillagerGuardRenderer::new);
        // FACTION-OFF event.registerEntityRenderer(ModEntities.VILLAGER_MAGE.get(), com.bino.binosvanillaplus.client.faction.FactionRenderers.VillagerMageRenderer::new);
        // FACTION-OFF event.registerEntityRenderer(ModEntities.VILLAGER_VEX.get(), com.bino.binosvanillaplus.client.faction.FactionRenderers.VillagerVexRenderer::new);
        // FACTION-OFF event.registerEntityRenderer(ModEntities.VILLAGER_WITCH.get(), com.bino.binosvanillaplus.client.faction.FactionRenderers.VillagerWitchRenderer::new);
        // FACTION-OFF event.registerEntityRenderer(ModEntities.VILLAGER_RAVAGER.get(), com.bino.binosvanillaplus.client.faction.FactionRenderers.VillagerRavagerRenderer::new);
        event.registerEntityRenderer(ModEntities.CAVE_GOBLIN.get(), com.bino.binosvanillaplus.client.goblin.CaveGoblinRenderer::new);
        event.registerEntityRenderer(ModEntities.RAT.get(), com.bino.binosvanillaplus.client.rat.RatRenderer::new);
        registerDireRat(event);
        event.registerEntityRenderer(ModEntities.KING_RAT.get(), com.bino.binosvanillaplus.client.rat.KingRatRenderer::new);
        event.registerEntityRenderer(ModEntities.KING_RAT_SPIT.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        // baus do jogo com os modelos do Bino; mimico revelado
        event.registerBlockEntityRenderer(net.minecraft.world.level.block.entity.BlockEntityType.CHEST, com.bino.binosvanillaplus.client.chest.BinoChestRenderer::new);
        event.registerBlockEntityRenderer(net.minecraft.world.level.block.entity.BlockEntityType.TRAPPED_CHEST, com.bino.binosvanillaplus.client.chest.BinoChestRenderer::new);
        event.registerBlockEntityRenderer(net.minecraft.world.level.block.entity.BlockEntityType.ENDER_CHEST, com.bino.binosvanillaplus.client.chest.BinoChestRenderer::new);
        event.registerEntityRenderer(ModEntities.MIMIC.get(), com.bino.binosvanillaplus.client.chest.MimicRenderer::new);
        event.registerEntityRenderer(ModEntities.MIMIC_DOUBLE.get(), com.bino.binosvanillaplus.client.chest.MimicRenderer::new);
        // FACTION-OFF event.registerEntityRenderer(ModEntities.PILLAGER_SMUGGLER.get(), com.bino.binosvanillaplus.client.faction.FactionRenderers.PillagerSmugglerRenderer::new);
    }

    // o Rato Gigante e' um RatEntity: usa o renderer de rato com outro modelo/textura
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerDireRat(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer((net.minecraft.world.entity.EntityType) ModEntities.DIRE_RAT.get(),
                ctx -> new com.bino.binosvanillaplus.client.rat.DireRatRenderer((net.minecraft.client.renderer.entity.EntityRendererProvider.Context) ctx));
    }

    // cores do ovo do Pillager civil (os outros ovos pintam sozinhos)
    @SubscribeEvent
    public static void onItemColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        // FACTION-OFF event.register((stack, tint) -> tint == 0 ? com.bino.binosvanillaplus.item.CivilianSpawnEggItem.BASE : com.bino.binosvanillaplus.item.CivilianSpawnEggItem.SPOTS,
                // FACTION-OFF com.bino.binosvanillaplus.item.ModItems.PILLAGER_CIVILIAN_SPAWN_EGG.get());
        // Agua Fervida: o liquido da garrafa (camada 0) num azul claro e limpo
        event.register((stack, tint) -> tint == 0 ? 0xFF7FD4F5 : 0xFFFFFFFF, com.bino.binosvanillaplus.item.ModItems.BOILED_WATER.get());
        // bebidas de temperatura: cha marrom, refresco rosado
        event.register((stack, tint) -> tint == 0 ? 0xFFA0602E : 0xFFFFFFFF, com.bino.binosvanillaplus.item.ModItems.HOT_TEA.get());
        event.register((stack, tint) -> tint == 0 ? 0xFFF38BA0 : 0xFFFFFFFF, com.bino.binosvanillaplus.item.ModItems.REFRESHMENT.get());
        // frascos cheios: o liquido na cor da pocao (agua fervida mais clara)
        event.register((stack, tint) -> {
            if (tint != 0) return 0xFFFFFFFF;
            if (com.bino.binosvanillaplus.thirst.Vessels.boiled(stack)) return 0xFF7FD4F5;
            return net.minecraft.util.FastColor.ARGB32.opaque(com.bino.binosvanillaplus.thirst.Vessels.contents(stack).getColor());
        }, com.bino.binosvanillaplus.item.ModItems.FILLED_VIAL.get(), com.bino.binosvanillaplus.item.ModItems.FILLED_FLASK.get(),
                com.bino.binosvanillaplus.item.ModItems.FILLED_LARGE_FLASK.get(), com.bino.binosvanillaplus.item.ModItems.FILLED_JUG.get());
    }

    // Ensina o jogo a desenhar o coração rosa: usa o comportamento do coração normal (sobe e some)
    // mas com a imagem pink_heart.png
    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.SLEEP_Z.get(), com.bino.binosvanillaplus.client.SleepZParticle.Provider::new);
        event.registerSpriteSet(ModParticles.PINK_HEART.get(), sprites -> {
            HeartParticle.Provider base = new HeartParticle.Provider(sprites);
            // Cria o coração normal e encolhe pela metade (0.5). Mude o número para ajustar o tamanho.
            return (type, level, x, y, z, xSpeed, ySpeed, zSpeed) -> {
                net.minecraft.client.particle.Particle particle =
                        base.createParticle(type, level, x, y, z, xSpeed, ySpeed, zSpeed);
                if (particle != null) particle.scale(0.5f);
                return particle;
            };
        });
    }

    // Quando os recursos recarregam (F3+T, troca de resource pack), as texturas pintadas são refeitas
    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)
                manager -> { AllayColorTextures.clear(); com.bino.binosmining.client.gear.HandArmor.reset(); });
    }


    // Registra a camada da tela que mostra o cronômetro
    @SubscribeEvent
    public static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "cyalume_timer"),
                CyalumeHud::render);
    }

}