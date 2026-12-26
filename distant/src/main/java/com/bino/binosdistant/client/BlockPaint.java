package com.bino.binosdistant.client;

import com.bino.binosdistant.lod.Materials;
import com.bino.binosdistant.lod.Paint;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.List;

// Cor media da face de cima de um bloco (da textura em uso) vezes o tom do bioma, e as texturas dele. Usado em segundo plano.
final class BlockPaint implements Paint {
    private static final int UNTINTED = -1;
    private final long[] cache = new long[Materials.MAX];   // 1 << 40 | tint << 24 (8 bits) | rgb; 0 = ainda nao calculado

    @Override
    public int color(int material, Biome biome, int x, int y, int z) {
        long base = cache[material];
        if (base == 0) cache[material] = base = average(Materials.state(material));
        int rgb = (int) base & 0xFFFFFF, tintIndex = (byte) (base >> 24);
        if (tintIndex == UNTINTED || biome == null) return rgb;
        int tint;
        try {
            BlockState s = Materials.state(material);
            tint = Minecraft.getInstance().getBlockColors().getColor(s, new Tint(biome, s), new BlockPos(x, y, z), tintIndex);
        } catch (RuntimeException e) {   // bloco de mod que so aceita o mundo de verdade
            tint = -1;
        }
        if (tint == -1) return rgb;
        return (rgb >> 16) * (tint >> 16 & 255) / 255 << 16 | (rgb >> 8 & 255) * (tint >> 8 & 255) / 255 << 8 | (rgb & 255) * (tint & 255) / 255;
    }

    /** textura de um lado do bloco: onde esta no atlas e a cor media. own = usa a cor da coluna (a mesma textura do topo, ou com tom de bioma).
     *  full = sem furos: textura furada (folhas) deixaria ver o ceu atraves da copa, que por dentro e' oca */
    record Look(float u0, float u1, float v0, float v1, int r, int g, int b, boolean own, boolean full) {
        int rgb() { return r << 16 | g << 8 | b; }
    }

    private final Look[] tops = new Look[Materials.MAX], sides = new Look[Materials.MAX];

    Look look(int material, boolean top) {
        Look[] in = top ? tops : sides;
        Look l = in[material];
        if (l != null) return l;
        BlockState s = Materials.state(material);
        BakedQuad q = top || s.is(Blocks.WATER) || s.is(Blocks.LAVA) ? null : quad(s, Direction.NORTH);
        TextureAtlasSprite up = sprite(s), sprite = q == null ? up : q.getSprite();
        int c = (int) average(s, sprite, 0) & 0xFFFFFF;
        return in[material] = new Look(sprite.getU(0.01f), sprite.getU(0.99f), sprite.getV(0.01f), sprite.getV(0.99f),
                Math.max(1, c >> 16), Math.max(1, c >> 8 & 255), Math.max(1, c & 255), sprite == up || q.isTinted(), full(sprite));
    }

    private static boolean full(TextureAtlasSprite sprite) {
        SpriteContents c = sprite.contents();
        for (int y = 0; y < c.height(); y++) for (int x = 0; x < c.width(); x++) if (c.getOriginalImage().getPixelRGBA(x, y) >>> 24 < 26) return false;
        return true;
    }

    private static BakedQuad quad(BlockState s, Direction side) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
        for (Direction d : new Direction[]{side, null}) {
            List<BakedQuad> quads = model.getQuads(s, d, RandomSource.create(42));
            if (!quads.isEmpty()) return quads.getFirst();
        }
        return null;
    }

    /** a textura de cima */
    private static TextureAtlasSprite sprite(BlockState s) {
        Minecraft mc = Minecraft.getInstance();
        if (s.is(Blocks.WATER) || s.is(Blocks.LAVA))
            return mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace(s.is(Blocks.WATER) ? "block/water_still" : "block/lava_still"));
        BakedQuad q = quad(s, Direction.UP);
        return q == null ? mc.getBlockRenderer().getBlockModel(s).getParticleIcon() : q.getSprite();
    }

    private static long average(BlockState s) {
        BakedQuad q = s.is(Blocks.WATER) || s.is(Blocks.LAVA) ? null : quad(s, Direction.UP);
        return average(s, sprite(s), s.is(Blocks.WATER) ? 0 : q == null ? UNTINTED : q.getTintIndex());
    }

    private static long average(BlockState s, TextureAtlasSprite sprite, int tint) {
        SpriteContents c = sprite.contents();
        NativeImage img = c.getOriginalImage();
        long r = 0, g = 0, b = 0, n = 0;
        for (int y = 0; y < c.height(); y++)
            for (int x = 0; x < c.width(); x++) {
                int p = img.getPixelRGBA(x, y);   // na memoria e' ABGR
                if ((p >>> 24) < 26) continue;
                r += p & 255; g += p >> 8 & 255; b += p >> 16 & 255; n++;
            }
        if (n == 0) return 1L << 40 | 255L << 24 | 0x808080;
        // folhas tem buracos: de perto o escuro de dentro aparece entre elas
        float dim = s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock ? 0.92f : 1;
        return 1L << 40 | (long) (tint & 255) << 24 | (long) (r * dim / n) << 16 | (long) (g * dim / n) << 8 | (long) (b * dim / n);
    }

    /** o minimo de um "mundo" para as cores de bioma */
    private record Tint(Biome biome, BlockState state) implements BlockAndTintGetter {
        @Override public float getShade(Direction d, boolean shade) { return 1; }
        @Override public LevelLightEngine getLightEngine() { return Minecraft.getInstance().level.getLightEngine(); }
        @Override public int getBlockTint(BlockPos p, ColorResolver r) { return r.getColor(biome, p.getX(), p.getZ()); }
        @Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
        @Override public BlockState getBlockState(BlockPos p) { return state; }
        @Override public FluidState getFluidState(BlockPos p) { return Fluids.EMPTY.defaultFluidState(); }
        @Override public int getHeight() { return 4064; }
        @Override public int getMinBuildHeight() { return -2032; }
    }
}
