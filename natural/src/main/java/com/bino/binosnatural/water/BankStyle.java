package com.bino.binosnatural.water;

import com.bino.binosnatural.BinosNatural;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

// A cara da margem em cada bioma (26/12), em arquivos: data/<mod>/binosnatural/bank_style/<nome>.json. Datapack pode criar
// ou trocar. Vale o de maior prioridade que tiver o bioma. Cada lista vira manchas; repetir um bloco aumenta a parte dele.
//  bed = fundo   edge = beira da agua (edge_cover: quanto dela, o resto fica o chao do bioma)   steep = fundo nas descidas
//  plants/plant_density = plantas da margem   cane, seagrass, lily_pads = chance por bloco
public record BankStyle(HolderSet<Biome> biomes, int priority, List<Block> bed, List<Block> edge, List<Block> steep, float edgeCover,
                        List<Block> plants, float plantDensity, float cane, float seagrass, float lilyPads) {
    public static final ResourceKey<Registry<BankStyle>> KEY = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "bank_style"));
    private static final Codec<List<Block>> BLOCKS = BuiltInRegistries.BLOCK.byNameCodec().listOf();
    private static final Codec<List<Block>> SOLID = BuiltInRegistries.BLOCK.byNameCodec().listOf(1, 64);
    public static final Codec<BankStyle> CODEC = RecordCodecBuilder.create(i -> i.group(
            RegistryCodecs.homogeneousList(Registries.BIOME).fieldOf("biomes").forGetter(BankStyle::biomes),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(BankStyle::priority),
            SOLID.fieldOf("bed").forGetter(BankStyle::bed),
            SOLID.fieldOf("edge").forGetter(BankStyle::edge),
            SOLID.optionalFieldOf("steep", List.of(Blocks.STONE, Blocks.COBBLESTONE, Blocks.GRAVEL)).forGetter(BankStyle::steep),
            Codec.floatRange(0, 1).optionalFieldOf("edge_cover", 0.5f).forGetter(BankStyle::edgeCover),
            BLOCKS.optionalFieldOf("plants", List.of()).forGetter(BankStyle::plants),
            Codec.floatRange(0, 1).optionalFieldOf("plant_density", 0f).forGetter(BankStyle::plantDensity),
            Codec.floatRange(0, 1).optionalFieldOf("cane", 0f).forGetter(BankStyle::cane),
            Codec.floatRange(0, 1).optionalFieldOf("seagrass", 0f).forGetter(BankStyle::seagrass),
            Codec.floatRange(0, 1).optionalFieldOf("lily_pads", 0f).forGetter(BankStyle::lilyPads)
    ).apply(i, BankStyle::new));

    private static final BankStyle PLAIN = new BankStyle(HolderSet.empty(), 0, List.of(Blocks.GRAVEL), List.of(Blocks.GRAVEL), List.of(Blocks.STONE), 0.4f, List.of(), 0, 0, 0, 0);

    static BankStyle of(RegistryAccess access, Holder<Biome> biome) {
        BankStyle best = null;
        for (BankStyle s : access.registryOrThrow(KEY)) if (s.biomes.contains(biome) && (best == null || s.priority > best.priority)) best = s;
        return best == null ? PLAIN : best;
    }
}
