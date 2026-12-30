package net.woukie.createmissiles.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.woukie.createmissiles.CreateMissiles;
import net.woukie.createmissiles.registry.PartModels;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

public class GeoPartModelLoader extends SimpleJsonResourceReloadListener {
    public GeoPartModelLoader() {
        super(new Gson(), "missile_parts");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, @NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler) {
        Map<ResourceLocation, MissilePartModel> models = new HashMap<>();
        files.forEach((file, json) -> {
            if (!file.getPath().endsWith(".geo")) return;
            load(models, file.withPath(path -> path.substring(0, path.length() - ".geo".length())), json);
        });

        PartModels.setModels(models);
        MissileRenderer.clearBakedParts();
    }

    private static void load(Map<ResourceLocation, MissilePartModel> models, ResourceLocation part, JsonElement json) {
        try {
            ResourceLocation texture = part.withPath("textures/entity/" + part.getPath() + ".png");
            models.put(part, new GeoPartModel(GsonHelper.convertToJsonObject(json, "model"), texture));
        } catch (RuntimeException e) {
            CreateMissiles.LOGGER.error("Failed to load missile part model {}", part, e);
        }
    }
}
