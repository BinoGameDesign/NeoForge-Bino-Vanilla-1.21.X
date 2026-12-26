package com.bino.binosnatural;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.level.DataPackConfig;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

// Relevo por bioma (26/12): serras, colinas, dunas, mesas, planaltos e fundo do mar. E' um datapack embutido (resources/relevo,
// feito por tools/natural/gen_relief.py), ligado em mundo novo; da para tirar em Criar mundo > Mais > Pacotes de dados.
public final class Relief {
    private Relief() {}

    private static final ResourceLocation PACK = ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "relevo");
    static final String ID = "mod/" + PACK;

    static void addPack(AddPackFindersEvent e) {
        if (Stream.of("tectonic", "terralith", "lithosphere").anyMatch(ModList.get()::isLoaded)) return;   // ja refazem o relevo
        // TOP: com BOTTOM o NeoForge poe o pacote embaixo do proprio jogo, e o relevo do jogo ganharia
        e.addPackFinders(PACK, PackType.SERVER_DATA, Component.translatable("binosnatural.relief"), PackSource.BUILT_IN, false, Pack.Position.TOP);
    }

    /** mundo criado sem o relevo novo continua sem ele: ligar no meio cortaria o terreno em paredao na borda do que ja existe */
    public static DataPackConfig keepOld(DataPackConfig saved) {
        if (saved.getEnabled().contains(ID) || saved.getDisabled().contains(ID)) return saved;
        List<String> off = new ArrayList<>(saved.getDisabled());
        off.add(ID);
        return new DataPackConfig(saved.getEnabled(), off);
    }
}
