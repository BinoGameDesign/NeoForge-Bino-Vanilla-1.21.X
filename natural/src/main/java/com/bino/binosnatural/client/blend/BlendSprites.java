package com.bino.binosnatural.client.blend;

import com.bino.binosnatural.BinosNatural;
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
import java.util.Random;

// Para cada textura de bloco natural, 16 versoes que se desfazem em pixels: 4 lados e 4 cantos, 2 desenhos de cada.
// Feitas da textura carregada, entao acompanham o resource pack. Ligado em assets/minecraft/atlases/blocks.json.
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT)
public final class BlendSprites implements SpriteSource {
    // todas as texturas dos blocos de Blends.NATURAL
    private static final String[] TEXTURES = """
            andesite basalt_side basalt_top blackstone blackstone_top blue_ice brown_terracotta calcite clay coarse_dirt
            crimson_nylium crimson_nylium_side deepslate deepslate_top diorite dirt dripstone_block end_stone granite
            grass_block_side grass_block_side_overlay grass_block_snow grass_block_top gravel light_gray_terracotta moss_block
            mossy_cobblestone mud muddy_mangrove_roots_side muddy_mangrove_roots_top mycelium_side mycelium_top netherrack
            orange_terracotta packed_ice podzol_side podzol_top red_sand red_sandstone red_sandstone_bottom red_sandstone_top
            red_terracotta rooted_dirt sand sandstone sandstone_bottom sandstone_top smooth_basalt snow soul_sand soul_soil stone
            terracotta tuff warped_nylium warped_nylium_side white_terracotta yellow_terracotta""".split("\\s+");
    private static final int MAX = 64;   // shortcut: pack acima de 64x perde detalhe so na transicao, para o atlas nao estourar
    private static final MapCodec<BlendSprites> CODEC = MapCodec.unit(new BlendSprites());
    private static SpriteSourceType type;

    @SubscribeEvent
    public static void register(RegisterSpriteSourceTypesEvent e) {
        type = e.register(ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "blend"), CODEC);
    }

    /** k: 0 esquerda, 1 direita, 2 cima, 3 baixo, 4 a 7 cantos (na ordem de BlendModel.NB) */
    static ResourceLocation id(ResourceLocation tex, int k, int variant) {
        return ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "blend/" + tex.getNamespace() + "/" + tex.getPath() + "_" + k + "_" + variant);
    }

    @Override
    public void run(ResourceManager rm, Output out) {
        for (String name : TEXTURES) {
            ResourceLocation tex = ResourceLocation.withDefaultNamespace("block/" + name);
            rm.getResource(TEXTURE_ID_CONVERTER.idToFile(tex)).ifPresent(res -> {
                for (int i = 0; i < 16; i++) {
                    int k = i >> 1, variant = i & 1;
                    ResourceLocation id = id(tex, k, variant);
                    out.add(id, loader -> {
                        try (InputStream in = res.open(); NativeImage src = NativeImage.read(in)) {
                            NativeImage img = make(src, k, variant);
                            return new SpriteContents(id, new FrameSize(img.getWidth(), img.getHeight()), img, ResourceMetadata.EMPTY);
                        } catch (Exception ex) {
                            BinosNatural.LOGGER.warn("Natural+: transicao sem a textura {}", tex, ex);
                            return null;
                        }
                    });
                }
            });
        }
    }

    // Pixel apagado guarda a cor com alfa 1, senao a textura escurece de longe. Um deles fica com alfa 0: sem nenhum, o
    // Sodium acha que a textura e' opaca e desenha o quadrado inteiro.
    // A textura entra espelhada na divisa: sem isso a faixa verde do lado da grama apareceria no meio da terra de baixo.
    private static NativeImage make(NativeImage src, int k, int variant) {
        boolean[] mask = mask(k, variant);
        boolean flipX = k < 2 || k > 3, flipY = k > 1;
        int w = src.getWidth(), n = Math.min(w, MAX);
        NativeImage img = new NativeImage(n, n, false);
        boolean clear = false;
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            int c = src.getPixelRGBA((flipX ? n - 1 - x : x) * w / n, (flipY ? n - 1 - y : y) * w / n);
            if (!mask[(y * 16 / n) * 16 + x * 16 / n] || c >>> 24 < 128) {
                c = c & 0xFFFFFF | (clear ? 1 << 24 : 0);
                clear = true;
            }
            img.setPixelRGBA(x, y, c);
        }
        return img;
    }

    /** 16x16: metade dos pixels na beirada, nenhum depois de 10 pixels; em manchinhas, nao em chuvisco */
    static boolean[] mask(int k, int variant) {
        Random r = new Random(k * 31L + variant * 7919L + 5);
        float[] coarse = new float[36];
        for (int i = 0; i < 36; i++) coarse[i] = r.nextFloat();
        boolean[] m = new boolean[256];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int l = x, t = y, rt = 15 - x, b = 15 - y;
            double d = 0.5 + switch (k) {
                case 0 -> l; case 1 -> rt; case 2 -> t; case 3 -> b;
                case 4 -> Math.hypot(l, t); case 5 -> Math.hypot(rt, t); case 6 -> Math.hypot(l, b); default -> Math.hypot(rt, b);
            };
            float fx = x / 3.2f, fy = y / 3.2f;
            int i = (int) fy * 6 + (int) fx;
            fx -= (int) fx; fy -= (int) fy;
            float smooth = (coarse[i] * (1 - fx) + coarse[i + 1] * fx) * (1 - fy) + (coarse[i + 6] * (1 - fx) + coarse[i + 7] * fx) * fy;
            m[y * 16 + x] = 0.5 * smooth + 0.5 * r.nextFloat() < 0.55 * (1 - d / 10);
        }
        return m;
    }

    @Override public SpriteSourceType type() { return type; }
}
