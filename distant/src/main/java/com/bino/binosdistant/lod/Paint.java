package com.bino.binosdistant.lod;

import net.minecraft.world.level.biome.Biome;

/** a cor media de um bloco visto de longe, com o tom do bioma */
public interface Paint {
    int color(int material, Biome biome, int x, int y, int z);
}
