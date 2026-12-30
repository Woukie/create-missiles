package net.woukie.createmissiles.registry;

import net.minecraft.resources.ResourceLocation;
import net.woukie.createmissiles.client.MissilePartModel;

import java.util.Map;

public class PartModels {
    private static Map<ResourceLocation, MissilePartModel> models = Map.of();

    public static MissilePartModel getModel(ResourceLocation location) {
        return models.get(location);
    }

    public static void setModels(Map<ResourceLocation, MissilePartModel> models) {
        PartModels.models = Map.copyOf(models);
    }
}
