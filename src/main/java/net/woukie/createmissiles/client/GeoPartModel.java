package net.woukie.createmissiles.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GeoPartModel implements MissilePartModel {
    private record Stage(LayerDefinition layer, Map<String, Vector3f> attachments) {}

    private final List<Stage> stages = new ArrayList<>();
    private final ResourceLocation texture;

    public GeoPartModel(JsonObject json, ResourceLocation texture) {
        this.texture = texture;

        JsonArray geometries = GsonHelper.getAsJsonArray(json, "minecraft:geometry");
        if (geometries.size() != 1)
            throw new JsonParseException("Expected exactly one geometry, found " + geometries.size());

        JsonObject geometry = GsonHelper.convertToJsonObject(geometries.get(0), "geometry");
        JsonObject description = GsonHelper.getAsJsonObject(geometry, "description");
        int textureWidth = GsonHelper.getAsInt(description, "texture_width");
        int textureHeight = GsonHelper.getAsInt(description, "texture_height");

        Map<String, JsonObject> roots = new HashMap<>();
        Map<String, List<JsonObject>> children = new HashMap<>();
        Map<String, Vector3f> locators = new HashMap<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(geometry, "bones")) {
            JsonObject bone = GsonHelper.convertToJsonObject(element, "bone");
            if (bone.has("parent"))
                children.computeIfAbsent(GsonHelper.getAsString(bone, "parent"), key -> new ArrayList<>()).add(bone);
            else
                roots.put(GsonHelper.getAsString(bone, "name"), bone);
            readLocators(bone, locators);
        }

        stages.add(new Stage(LayerDefinition.create(new MeshDefinition(), textureWidth, textureHeight), attachments(new Vector3f())));

        for (int i = 1; i <= roots.size(); i++) {
            JsonObject root = roots.get("stage_" + i);
            if (root == null)
                throw new JsonParseException("Top-level bones must be named stage_1 to stage_" + roots.size() + ", found " + roots.keySet());
            Vector3f top = locators.get("top_" + i);
            if (top == null)
                throw new JsonParseException("Missing locator top_" + i);

            MeshDefinition mesh = new MeshDefinition();
            PartDefinition upright = mesh.getRoot().addOrReplaceChild("upright", CubeListBuilder.create(), PartPose.rotation(0, 0, (float) Math.PI));
            addBone(upright, root, new Vector3f(), children);
            stages.add(new Stage(LayerDefinition.create(mesh, textureWidth, textureHeight), attachments(top)));
        }

        if (stages.size() == 1)
            throw new JsonParseException("Model has no stages");
    }

    private static Map<String, Vector3f> attachments(Vector3f top) {
        return Map.of("bottom", new Vector3f(), "top", top);
    }

    private static void readLocators(JsonObject bone, Map<String, Vector3f> locators) {
        for (var entry : GsonHelper.getAsJsonObject(bone, "locators", new JsonObject()).entrySet()) {
            JsonElement value = entry.getValue();
            Vector3f position = value.isJsonObject() ? readVector(value.getAsJsonObject(), "offset") : toVector(value, entry.getKey());
            locators.put(entry.getKey(), position.mul(-1, 1, 1));
        }
    }

    private static void addBone(PartDefinition parent, JsonObject bone, Vector3f parentPivot, Map<String, List<JsonObject>> children) {
        String name = GsonHelper.getAsString(bone, "name");
        Vector3f pivot = readVector(bone, "pivot");
        CubeListBuilder unrotatedCubes = CubeListBuilder.create();
        List<JsonObject> rotatedCubes = new ArrayList<>();
        boolean mirror = GsonHelper.getAsBoolean(bone, "mirror", false);

        for (JsonElement element : GsonHelper.getAsJsonArray(bone, "cubes", new JsonArray())) {
            JsonObject cube = GsonHelper.convertToJsonObject(element, "cube");
            if (cube.has("rotation")) rotatedCubes.add(cube);
            else addCube(unrotatedCubes, cube, pivot, mirror);
        }

        PartDefinition part = parent.addOrReplaceChild(name, unrotatedCubes, pose(pivot, parentPivot, readVector(bone, "rotation")));

        for (int i = 0; i < rotatedCubes.size(); i++) {
            JsonObject cube = rotatedCubes.get(i);
            Vector3f cubePivot = readVector(cube, "pivot");
            CubeListBuilder builder = CubeListBuilder.create();
            addCube(builder, cube, cubePivot, mirror);
            part.addOrReplaceChild("rotated_cube/" + i, builder, pose(cubePivot, pivot, readVector(cube, "rotation")));
        }

        for (JsonObject child : children.getOrDefault(name, List.of()))
            addBone(part, child, pivot, children);
    }

    private static void addCube(CubeListBuilder builder, JsonObject cube, Vector3f pivot, boolean mirror) {
        if (!GsonHelper.isArrayNode(cube, "uv"))
            throw new JsonParseException("Per-face UVs are not supported, use box UV");

        JsonArray uv = GsonHelper.getAsJsonArray(cube, "uv");
        Vector3f origin = readVector(cube, "origin");
        Vector3f size = readVector(cube, "size");
        builder.texOffs((int) uv.get(0).getAsFloat(), (int) uv.get(1).getAsFloat())
                .mirror(GsonHelper.getAsBoolean(cube, "mirror", mirror))
                .addBox(
                        origin.x - pivot.x, pivot.y - origin.y - size.y, origin.z - pivot.z,
                        size.x, size.y, size.z,
                        new CubeDeformation(GsonHelper.getAsFloat(cube, "inflate", 0))
                );
    }

    private static PartPose pose(Vector3f pivot, Vector3f parentPivot, Vector3f degrees) {
        return PartPose.offsetAndRotation(
                pivot.x - parentPivot.x, parentPivot.y - pivot.y, pivot.z - parentPivot.z,
                (float) Math.toRadians(degrees.x), (float) Math.toRadians(degrees.y), (float) Math.toRadians(degrees.z)
        );
    }

    private static Vector3f readVector(JsonObject json, String key) {
        return json.has(key) ? toVector(json.get(key), key) : new Vector3f();
    }

    private static Vector3f toVector(JsonElement element, String name) {
        JsonArray array = GsonHelper.convertToJsonArray(element, name);
        if (array.size() != 3) throw new JsonParseException("Expected " + name + " to have 3 values");
        return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }

    @Override
    public Map<String, Vector3f> getAttachements(int stage) {
        return stages.get(stage).attachments();
    }

    @Override
    public LayerDefinition getLayerDefinition(int stage) {
        return stages.get(stage).layer();
    }

    @Override
    public ResourceLocation getTexture(int stage) {
        return texture;
    }

    @Override
    public int getStageCount() {
        return stages.size();
    }
}
