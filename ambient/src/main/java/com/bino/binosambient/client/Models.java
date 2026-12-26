package com.bino.binosambient.client;

import com.bino.binosambient.BinosAmbient;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;

// Le os modelos de critters.json, escrito por tools/ambient/gen_critters.py (a mesma medida pinta a textura e monta o modelo).
final class Models {
    private Models() {}

    /** root desenha tudo; part = cada peca pelo nome */
    record Model(ModelPart root, Map<String, ModelPart> parts) {
        ModelPart part(String name) { return parts.get(name); }
        void reset() { parts.values().forEach(ModelPart::resetPose); }
    }

    private static final Map<String, Model> ALL = new HashMap<>();

    static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(BinosAmbient.MOD_ID, path); }

    static ResourceLocation texture(String name) { return id("textures/critter/" + name + ".png"); }

    static Model get(String name) {
        if (ALL.isEmpty()) load();
        return ALL.get(name);
    }

    private static void load() {
        try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(id("critters.json"))) {
            read(in);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    static void read(Reader in) {
        for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(in).getAsJsonObject().entrySet()) ALL.put(e.getKey(), bake(e.getValue().getAsJsonObject()));
    }

    private static Model bake(JsonObject o) {
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> made = new HashMap<>();
        made.put("", mesh.getRoot());
        for (JsonElement e : o.getAsJsonArray("parts")) {
            JsonObject p = e.getAsJsonObject();
            CubeListBuilder cubes = CubeListBuilder.create();
            for (JsonElement b : p.getAsJsonArray("boxes")) {
                JsonArray n = b.getAsJsonArray();
                cubes.texOffs(n.get(0).getAsInt(), n.get(1).getAsInt()).mirror(n.get(2).getAsInt() == 1)
                        .addBox(n.get(3).getAsFloat(), n.get(4).getAsFloat(), n.get(5).getAsFloat(), n.get(6).getAsFloat(), n.get(7).getAsFloat(), n.get(8).getAsFloat());
            }
            JsonArray at = p.getAsJsonArray("pivot"), rot = p.getAsJsonArray("rot");
            made.put(p.get("name").getAsString(), made.get(p.get("parent").getAsString()).addOrReplaceChild(p.get("name").getAsString(), cubes,
                    PartPose.offsetAndRotation(at.get(0).getAsFloat(), at.get(1).getAsFloat(), at.get(2).getAsFloat(),
                            rot.get(0).getAsFloat(), rot.get(1).getAsFloat(), rot.get(2).getAsFloat())));
        }
        int size = o.get("size").getAsInt();
        ModelPart root = LayerDefinition.create(mesh, size, size).bakeRoot();
        Map<String, ModelPart> parts = new HashMap<>();
        for (JsonElement e : o.getAsJsonArray("parts")) {   // o pai vem sempre antes do filho
            JsonObject p = e.getAsJsonObject();
            String parent = p.get("parent").getAsString(), name = p.get("name").getAsString();
            parts.put(name, (parent.isEmpty() ? root : parts.get(parent)).getChild(name));
        }
        return new Model(root, parts);
    }
}
