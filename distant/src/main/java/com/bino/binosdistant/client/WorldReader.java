package com.bino.binosdistant.client;

import com.bino.binosdistant.BinosDistant;
import com.mojang.serialization.Codec;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// Um jogador: le do disco os chunks que ja existem no mundo (exploracao e construcoes de antes do mod), sem carrega-los no jogo.
final class WorldReader {
    private static final Codec<PalettedContainer<BlockState>> STATES = PalettedContainer.codecRW(
            Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());

    private final ServerLevel level;
    private final Codec<PalettedContainerRO<Holder<Biome>>> biomes;

    WorldReader(ServerLevel level) {
        this.level = level;
        Registry<Biome> r = level.registryAccess().registryOrThrow(Registries.BIOME);
        biomes = PalettedContainer.codecRO(r.asHolderIdMap(), r.holderByNameCodec(), PalettedContainer.Strategy.SECTION_BIOMES, r.getHolderOrThrow(Biomes.PLAINS));
    }

    /** regioes (32 x 32 chunks) que existem no disco */
    List<ChunkPos> regions() {
        List<ChunkPos> out = new ArrayList<>();
        Path dir = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region");
        if (!Files.isDirectory(dir)) return out;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "r.*.mca")) {
            for (Path p : files) {
                String[] n = p.getFileName().toString().split("\\.");
                if (n.length == 4) try { out.add(new ChunkPos(Integer.parseInt(n[1]), Integer.parseInt(n[2]))); } catch (NumberFormatException ignored) {}
            }
        } catch (Exception e) {
            BinosDistant.LOGGER.warn("Distant+: nao consegui listar os chunks do mundo", e);
        }
        return out;
    }

    /** null = nao existe, incompleto ou de outra versao do jogo */
    LevelChunkSection[] read(int cx, int cz) {
        Optional<CompoundTag> tag = level.getChunkSource().chunkMap.read(new ChunkPos(cx, cz)).copy().orTimeout(5, java.util.concurrent.TimeUnit.SECONDS).join();
        if (tag.isEmpty()) return null;
        CompoundTag t = tag.get();
        if (!t.getString("Status").equals("minecraft:full") || t.getInt("DataVersion") != SharedConstants.getCurrentVersion().getDataVersion().getVersion()) return null;
        LevelChunkSection[] out = new LevelChunkSection[level.getSectionsCount()];
        ListTag list = t.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag s = list.getCompound(i);
            int at = level.getSectionIndexFromSectionY(s.getByte("Y"));
            if (at < 0 || at >= out.length || !s.contains("block_states", Tag.TAG_COMPOUND) || !s.contains("biomes", Tag.TAG_COMPOUND)) continue;
            out[at] = new LevelChunkSection(STATES.parse(NbtOps.INSTANCE, s.getCompound("block_states")).getPartialOrThrow(),
                    biomes.parse(NbtOps.INSTANCE, s.getCompound("biomes")).getPartialOrThrow());
        }
        return out;
    }
}
