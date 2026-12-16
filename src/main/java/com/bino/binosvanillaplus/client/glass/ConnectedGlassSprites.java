package com.bino.binosvanillaplus.client.glass;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent;

import java.io.InputStream;

// Vidro conectado (16/12, pedido do Bino; ideia do Continuity, codigo nosso): para cada textura de vidro do jogo e de mods
// (textures/block/*glass.png), gera 4 versoes sem parte da moldura, a partir da propria textura carregada (nada copiado):
//   1 = meio (sem moldura), 2 = ligado na horizontal (so moldura de cima/baixo), 3 = ligado na vertical (so moldura dos lados),
//   4 = canto de dentro (sem moldura, so os pixels dos cantos). A original e o "canto de fora".
// A moldura apagada vira a continuacao do pixel de dentro (mantem a cor do vidro colorido e os riscos de brilho).
// Ligado em assets/minecraft/atlases/blocks.json; sprites binosvanillaplus:ctm/<mod>/<caminho>_<1..4>.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ConnectedGlassSprites implements SpriteSource {
    public static final MapCodec<ConnectedGlassSprites> CODEC = MapCodec.unit(new ConnectedGlassSprites());
    private static SpriteSourceType TYPE;

    @SubscribeEvent
    public static void register(RegisterSpriteSourceTypesEvent e) {
        TYPE = e.register(ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "connected_glass"), CODEC);
    }

    public static boolean glassTexture(String file) {
        return file.endsWith("glass.png") && !file.contains("_s.png") && !file.contains("_n.png");
    }

    public static ResourceLocation variant(ResourceLocation tex, int k) {
        return ResourceLocation.fromNamespaceAndPath(BinosVanillaMod.MOD_ID, "ctm/" + tex.getNamespace() + "/" + tex.getPath() + "_" + k);
    }

    @Override
    public void run(ResourceManager rm, Output out) {
        rm.listResources("textures/block", rl -> glassTexture(rl.getPath())).forEach((file, res) -> {
            String path = file.getPath();
            ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path.substring("textures/".length(), path.length() - 4));
            for (int k = 1; k <= 4; k++) {
                final int kind = k;
                ResourceLocation id = variant(tex, k);
                out.add(id, loader -> {
                    try (InputStream in = res.open(); NativeImage src = NativeImage.read(in)) {
                        return new SpriteContents(id, new FrameSize(src.getWidth(), src.getWidth()), make(src, kind), ResourceMetadata.EMPTY);
                    } catch (Exception ex) {
                        return null;
                    }
                });
            }
        });
    }

    static NativeImage make(NativeImage src, int kind) {
        int w = src.getWidth(), b = Math.max(1, w / 16);
        boolean eraseCols = kind == 1 || kind == 2 || kind == 4, eraseRows = kind == 1 || kind == 3 || kind == 4;
        NativeImage img = new NativeImage(w, w, true);
        for (int y = 0; y < w; y++) for (int x = 0; x < w; x++) {
            boolean colB = x < b || x >= w - b, rowB = y < b || y >= w - b;
            int sx = x, sy = y;
            if (kind == 4 && colB && rowB) { /* canto de dentro: mantem o pixel do canto */ }
            else {
                if (eraseCols && colB && !(kind == 2 && rowB)) sx = Math.max(b, Math.min(w - 1 - b, x));
                if (eraseRows && rowB && !(kind == 3 && colB)) sy = Math.max(b, Math.min(w - 1 - b, y));
            }
            img.setPixelRGBA(x, y, src.getPixelRGBA(sx, sy));
        }
        return img;
    }

    @Override public SpriteSourceType type() { return TYPE; }
}
