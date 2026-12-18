package com.bino.binosmovement.client.skin;

import com.bino.binosmovement.BinosMovement;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

// Skins HD (17/12): o Minecraft so baixa da Mojang skins 64x64. Uma PNG quadrada com largura multipla de 64 (64, 128,
// 256...) em <pasta do jogo>/binosmovement/skins/<nome do jogador>.png troca a skin desse jogador neste PC. Os outros
// jogadores continuam vendo a skin oficial. O modelo (classico ou slim) e a capa continuam os da conta.
// Le cada arquivo uma vez; F3+T le de novo.
@EventBusSubscriber(modid = BinosMovement.MOD_ID, value = Dist.CLIENT)
public final class HdSkins {
    private HdSkins() {}

    private static final Map<String, Optional<ResourceLocation>> CACHE = new HashMap<>();

    /** a skin do jogador com a textura HD local no lugar, se houver arquivo */
    public static PlayerSkin apply(String name, PlayerSkin skin) {
        ResourceLocation tex = CACHE.computeIfAbsent(name.toLowerCase(Locale.ROOT), k -> load(name, k)).orElse(null);
        return tex == null ? skin : new PlayerSkin(tex, null, skin.capeTexture(), skin.elytraTexture(), skin.model(), skin.secure());
    }

    private static Optional<ResourceLocation> load(String name, String key) {
        Path file = FMLPaths.GAMEDIR.get().resolve("binosmovement").resolve("skins").resolve(name + ".png");
        if (!Files.isRegularFile(file)) return Optional.empty();
        try (InputStream in = Files.newInputStream(file)) {
            NativeImage img = NativeImage.read(in);
            int w = img.getWidth();
            if (w < 64 || w % 64 != 0 || img.getHeight() != w) {
                BinosMovement.LOGGER.warn("Skin {} ignorada: {}x{} (precisa ser quadrada, 64, 128, 256...)", file, w, img.getHeight());
                img.close();
                return Optional.empty();
            }
            int s = w / 64;
            // como o jogo faz nas skins baixadas: a camada de baixo (cabeca, corpo, bracos e pernas) nao tem buraco
            opaque(img, 0, 0, 32 * s, 16 * s);
            opaque(img, 0, 16 * s, 64 * s, 32 * s);
            opaque(img, 16 * s, 48 * s, 48 * s, 64 * s);
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(BinosMovement.MOD_ID, "hd_skin/" + key);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
            BinosMovement.LOGGER.info("Skin HD {}x{} carregada para {}", w, w, name);
            return Optional.of(id);
        } catch (Exception ex) {
            BinosMovement.LOGGER.warn("Skin {} com erro: {}", file, ex.toString());
            return Optional.empty();
        }
    }

    private static void opaque(NativeImage img, int x0, int y0, int x1, int y1) {
        for (int x = x0; x < x1; x++) for (int y = y0; y < y1; y++) img.setPixelRGBA(x, y, img.getPixelRGBA(x, y) | 0xFF000000);
    }

    // F3+T: solta as texturas e le os arquivos de novo
    @SubscribeEvent
    public static void reload(EntityRenderersEvent.AddLayers e) {
        for (Optional<ResourceLocation> id : CACHE.values()) id.ifPresent(Minecraft.getInstance().getTextureManager()::release);
        CACHE.clear();
    }
}
