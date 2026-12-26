package net.woukie.createmissiles.missiles;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.woukie.createmissiles.CreateMissiles;
import net.woukie.createmissiles.entity.MissileEntity;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.registry.EntityTypes;
import net.woukie.createmissiles.registry.PartTypes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public class Trajectories extends SavedData {
    private final List<Trajectory> activeTrajectories = new ArrayList<>();
    private final HashMap<UUID, Entity> entityCache = new HashMap<>();

    private static Trajectories instance;
    private static boolean initialized = false;
    private static boolean destroyOnSave = false;
    private static MinecraftServer server;

    public static final SavedData.Factory<Trajectories> FACTORY = new SavedData.Factory<>(
            Trajectories::get,
            (tag, provider) -> Trajectories.get().load(tag),
            null
    );

    private Trajectories() {}

    public static Trajectories get() {
        if (instance == null)
            instance = new Trajectories();
        return instance;
    }

    public void init(MinecraftServer server) {
        if (initialized)
            return;
        initialized = true;

        Trajectories.server = server;
        DimensionDataStorage storage = server.overworld().getDataStorage();
        storage.computeIfAbsent(FACTORY, "Trajectories");
    }

    public void stop() {
        if (!initialized) return;
        initialized = false;

        setDirty();
        destroyOnSave = true;
    }

    public void serverTick(MinecraftServer server) {
        activeTrajectories.forEach(trajectory -> {
            ServerLevel level = server.getLevel(trajectory.getLevelKey());
            if (level == null) return;

            if (trajectory.getEntityId() == null) {
                MissileEntity entity = new MissileEntity(EntityTypes.MISSILE.get(), level);
                var uuid = UUID.randomUUID();
                entity.setUUID(uuid);
                trajectory.updateEntityModel(entity);
                trajectory.setEntityId(uuid);
                level.addFreshEntity(entity);
                entityCache.put(uuid, entity);
                setDirty();
                return;
            }

            UUID uuid = trajectory.getEntityId();
            Entity entity = entityCache.get(uuid);

//            just loaded from disk
            if (entity == null || entity.isRemoved()) {
                entityCache.remove(uuid);
                trajectory.setEntityId(null); // To create a new entity for it next tick
            }

            trajectory.tick();
            trajectory.warheadType.onTick(trajectory, server);
            trajectory.chassisType.onTick(trajectory, server);
            trajectory.thrusterType.onTick(trajectory, server);

            trajectory.updateEntityModel((MissileEntity)entity);
        });

        activeTrajectories.removeIf(trajectory -> {
            if (!trajectory.getSpent()) return false;

            Entity entity = entityCache.remove(trajectory.getEntityId());
            if (entity != null) entity.discard();
            setDirty();
            return true;
        });
    }

    public void launch(Trajectory trajectory) {
        activeTrajectories.add(trajectory);
    }

    public Trajectories load(CompoundTag nbt) {
        ListTag trajectories = nbt.getList("Trajectories", 10);
        trajectories.forEach(tag -> {
            CompoundTag savedData = (CompoundTag) tag;
            ThrusterType thrusterType = (ThrusterType) PartTypes.get(ResourceLocation.parse(savedData.getString("ThrusterType")));
            launch(thrusterType.constructTrajectory(savedData, server));
        });

        CreateMissiles.LOGGER.info("Trajectories loaded");

        return this;
    }

    @Override
    public CompoundTag save(CompoundTag compoundTag, HolderLookup.Provider provider) {
        ListTag trajectories = new ListTag();
        for (Trajectory trajectory : activeTrajectories) {
            CreateMissiles.LOGGER.info("Saving trajectory at {}", trajectory.position);
            trajectories.add(trajectory.saveTo(new CompoundTag()));
        }

        compoundTag.put("Trajectories", trajectories);

        if (destroyOnSave) {
            destroyOnSave = false;
            initialized = false;
            server = null;
            activeTrajectories.clear();
            entityCache.clear();
            instance = null;
        }

        return compoundTag;
    }
}
