package com.bino.binosambient.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;

import java.io.InputStreamReader;
import java.io.Reader;
import java.util.EnumSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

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
        parts("spider", "legL0", "legL1", "legL2", "legL3", "legR0", "legR1", "legR2", "legR3", "thread");
        parts("beetle", "legL0", "legL1", "legL2", "legR0", "legR1", "legR2");
        parts("centipede", "seg0", "seg1", "seg2", "seg3", "seg4", "seg5", "seg6");
        parts("grasshopper", "thighL", "thighR", "shinL", "shinR");
        for (String n : "spider_brown spider_black spider_pale beetle_black beetle_green beetle_ladybug centipede grasshopper_green grasshopper_brown".split(" ")) exists("textures/critter/" + n + ".png");
        parts("fish", "body", "tail");
        parts("tumbleweed", "body");
        for (String n : "butterfly_monarch butterfly_morpho butterfly_sulphur butterfly_white butterfly_swallowtail butterfly_violet butterfly_moth dragonfly_blue dragonfly_red dragonfly_green fish_silver fish_salmon fish_tropical tumbleweed".split(" "))
            exists("textures/critter/" + n + ".png");
        for (String n : "particle/glow particle/ring_0 particle/ring_1 particle/ring_2 particle/ring_3 particle/dust particle/leaf_0 particle/leaf_1 particle/leaf_2 block/print_boot block/print_paw block/print_bird block/print_hoof".split(" "))
            exists("textures/" + n + ".png");
        for (String n : "crickets wolf coyote loon woodpecker".split(" ")) need(sounds.has(n), "som " + n);
        for (Map.Entry<String, JsonElement> e : sounds.entrySet()) for (JsonElement f : e.getValue().getAsJsonObject().getAsJsonArray("sounds"))
            exists("sounds/" + f.getAsJsonObject().get("name").getAsString().replace("binosambient:", "") + ".ogg");
        corners();
        System.out.println("Ambient+: tudo no lugar");
    }

    /** anda por fora de um bloco solto e por dentro de uma sala fechada: tem de passar pelas 6 faces sem soltar nem entrar na pedra */
    private static void corners() {
        for (boolean room : new boolean[]{false, true}) {
            Predicate<BlockPos> inside = p -> p.getX() >= 0 && p.getX() < 2 && p.getY() >= 0 && p.getY() < 2 && p.getZ() >= 0 && p.getZ() < 2;
            Predicate<BlockPos> solid = room ? inside.negate() : inside;
            Random r = new Random(5);
            Set<Direction> seen = EnumSet.noneOf(Direction.class);
            Crawler.Spot s = new Crawler.Spot(new Vec3(0.5, room ? 0 : 2, 0.5), Direction.UP, new Vec3(1, 0, 0));
            for (int i = 0; i < 20000; i++) {
                s = Crawler.walk(new Crawler.Spot(s.p(), s.n(), Crawler.turned(s.d(), s.n(), r.nextGaussian() * 0.1)), 0.05, solid, solid.negate());
                Vec3 n = Crawler.normal(s.n());
                need(!solid.test(BlockPos.containing(s.p().add(n.scale(0.05)))) && solid.test(BlockPos.containing(s.p().subtract(n.scale(0.05)))), "chao debaixo do bicho em " + s);
                need(Math.abs(s.d().dot(n)) < 1e-6 && Math.abs(s.d().length() - 1) < 1e-3, "rumo ao longo da face em " + s);
                seen.add(s.n());
            }
            need(seen.size() == 6, "faces visitadas: " + seen);
        }
    }

    private static Reader open(String path) { return new InputStreamReader(SelfCheck.class.getResourceAsStream(ROOT + path)); }

    private static void parts(String model, String... names) {
        need(Models.get(model) != null, "modelo " + model);
        for (String n : names) need(Models.get(model).part(n) != null, model + " sem a peca " + n);
    }

    private static void exists(String path) { need(SelfCheck.class.getResource(ROOT + path) != null, path); }

    private static void need(boolean ok, String what) { if (!ok) throw new AssertionError("falta: " + what); }
}
