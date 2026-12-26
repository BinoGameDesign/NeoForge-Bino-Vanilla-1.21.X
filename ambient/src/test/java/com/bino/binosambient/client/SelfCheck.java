package com.bino.binosambient.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import java.io.InputStreamReader;
import java.io.Reader;
import java.util.Map;

// Nomes trocados so apareceriam com o jogo aberto (textura roxa, bicho mudo, queda ao desenhar). Aqui aparecem antes.
public final class SelfCheck {
    private static final String ROOT = "/assets/binosambient/";

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());   // sem mods
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (Reader in = open("critters.json")) { Models.read(in); }
        JsonObject sounds;
        try (Reader in = open("sounds.json")) { sounds = JsonParser.parseReader(in).getAsJsonObject(); }
        for (Species s : Species.values()) {
            parts(s.model, "body", "tail", "foldL", "foldR", "wingL", "wingR", "tipL", "tipR", "neck", "head", "legL", "legR");
            exists(s.texture.getPath());
            if (s.song != null && s.song.getLocation().getNamespace().equals("binosambient")) need(sounds.has(s.song.getLocation().getPath()), "som de " + s);
        }
        parts("butterfly", "body", "wingL", "wingR");
        parts("dragonfly", "wingL_front", "wingR_front", "wingL_back", "wingR_back");
        parts("fish", "body", "tail");
        parts("tumbleweed", "body");
        for (String n : "butterfly_monarch butterfly_morpho butterfly_sulphur butterfly_white butterfly_swallowtail butterfly_violet butterfly_moth dragonfly_blue dragonfly_red dragonfly_green fish_silver fish_salmon fish_tropical tumbleweed".split(" "))
            exists("textures/critter/" + n + ".png");
        for (String n : "particle/glow particle/ring_0 particle/ring_1 particle/ring_2 particle/ring_3 particle/dust particle/leaf_0 particle/leaf_1 particle/leaf_2 block/print_boot block/print_paw block/print_bird block/print_hoof".split(" "))
            exists("textures/" + n + ".png");
        for (String n : "crickets wolf coyote loon woodpecker".split(" ")) need(sounds.has(n), "som " + n);
        for (Map.Entry<String, JsonElement> e : sounds.entrySet()) for (JsonElement f : e.getValue().getAsJsonObject().getAsJsonArray("sounds"))
            exists("sounds/" + f.getAsJsonObject().get("name").getAsString().replace("binosambient:", "") + ".ogg");
        System.out.println("Ambient+: tudo no lugar");
    }

    private static Reader open(String path) { return new InputStreamReader(SelfCheck.class.getResourceAsStream(ROOT + path)); }

    private static void parts(String model, String... names) {
        need(Models.get(model) != null, "modelo " + model);
        for (String n : names) need(Models.get(model).part(n) != null, model + " sem a peca " + n);
    }

    private static void exists(String path) { need(SelfCheck.class.getResource(ROOT + path) != null, path); }

    private static void need(boolean ok, String what) { if (!ok) throw new AssertionError("falta: " + what); }
}
