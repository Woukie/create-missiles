package net.woukie.createmissiles.missiles.asyncexplosionhandler;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.woukie.createmissiles.ExplosionResistanceOverrides;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static net.woukie.createmissiles.Util.traverseSupercover;
import static net.woukie.createmissiles.missiles.asyncexplosionhandler.ExplosionSweep.HARDNESS_MULTIPLIER;
import static net.woukie.createmissiles.missiles.asyncexplosionhandler.ExplosionSweep.HARDNESS_OFFSET;

public class Explosion {
    private static final double DEFAULT_DECAY = 0.3;

    private final BlockPos originBlockPosition;
    private final double power, decay;
    private final ResourceKey<Level> levelKey;
    private final Level level;

    private final int maxRadius;

    private final List<Entity> pendingLaunches = new ArrayList<>();

    private CompoundTag savedProgress;
    private ExplosionSnapshot snapshot;
    private ExplosionSweep sweep;
    private CraterClearer crater;
    private boolean stopped = false;

    public Explosion(Level level, Vec3 originPosition, double power) {
        this(level, originPosition, power, DEFAULT_DECAY);
    }

    public Explosion(Level level, Vec3 originPosition, double power, double decay) {
        this.levelKey = level.dimension();
        this.level = level;
        this.originBlockPosition = BlockPos.containing(originPosition);
        this.power = power;
        this.decay = decay;
        maxRadius = Math.max(1, (int) Math.ceil(ExplosionSweep.getReach(power, decay)));
    }

    public void damageEntities() {
        var c1 = originBlockPosition.getCenter().subtract(new Vec3(maxRadius, maxRadius, maxRadius));
        var c2 = originBlockPosition.getCenter().add(new Vec3(maxRadius, maxRadius, maxRadius));
        List<Entity> entities = this.level.getEntities(null, new AABB(c1.x, c1.y, c1.z, c2.x, c2.y, c2.z));
        entities.forEach(entity -> {
            if (!(entity instanceof LivingEntity)) return;
            double proximity = Math.sqrt(entity.distanceToSqr(originBlockPosition.getCenter()));
            double proportionToEdge = proximity / (double) maxRadius;
            double proportionToCenter = 1 - proportionToEdge;
            if (!(proportionToEdge <= (double) 1.0F)) return;

            final AtomicReference<Float> totalHardness = new AtomicReference<>(0f);
            final AtomicReference<Integer> passedCount = new AtomicReference<>(0);
            Vector3d origin = new Vector3d(originBlockPosition.getX(), originBlockPosition.getY(), originBlockPosition.getZ()).add(0.5, 0.5, 0.5);
            Vector3d target = new Vector3d(entity.position().x, entity.position().y, entity.position().z);
            final double startPower = this.power;
            traverseSupercover(origin, target, traversedPos -> {
                double distance = traversedPos.distance(origin);
                if (distance > maxRadius) return true;

                final BlockPos traversedBlockPos = BlockPos.containing(traversedPos.x, traversedPos.y, traversedPos.z);
                final float hardness = ExplosionResistanceOverrides.getResistance(level.getBlockState(traversedBlockPos).getBlock());
                totalHardness.updateAndGet(current -> current + hardness);
                passedCount.updateAndGet(a -> ++a);

                final int passedBlocks = Math.max(passedCount.get(), 1);
                final double averageHardness = totalHardness.get() / (double) passedBlocks;
                final double powerLeft = startPower - ((HARDNESS_MULTIPLIER * (averageHardness / 5) + HARDNESS_OFFSET + this.decay) * distance);

                return powerLeft <= 0;
            });

            final double distance = target.distance(origin);
            final int passedBlocks = Math.max(passedCount.get(), 1);
            final double averageHardness = totalHardness.get() / (double) passedBlocks;
            final double powerLeft = startPower - ((HARDNESS_MULTIPLIER * (averageHardness / 5) + HARDNESS_OFFSET + this.decay) * distance);
            if (powerLeft <= 0) return;
            double exposure = powerLeft / this.power;
            exposure = exposure >= 1 ? 1 : 1 - Math.pow(2, -10 * exposure); // Adjusted for a further falloff
            double impact = proportionToCenter * exposure;
            entity.hurt(level.damageSources().explosion(null, null), (int)((impact * impact * impact) * 7 * power + 1));
            entity.setDeltaMovement(entity.getDeltaMovement().add(entity.position().subtract(originBlockPosition.getCenter()).normalize().scale(exposure)));
        });
    }

    public void startCrunching() {
        snapshot = new ExplosionSnapshot((ServerLevel) level, originBlockPosition, ExplosionSweep.getReach(power, decay));
        crater = new CraterClearer((ServerLevel) level, originBlockPosition, power, snapshot);
        sweep = new ExplosionSweep(originBlockPosition, power, decay, snapshot, crater);
        if (savedProgress != null) {
            sweep.load(savedProgress.getCompound("Sweep"));
            crater.load(savedProgress.getCompound("Crater"));
            savedProgress = null;
        }
        sweep.start();
    }

    public void captureLoadedChunks(long deadline) {
        if (snapshot.captureLoadedChunks(deadline)) {
            crater.retryDeferredBlocks();
        }
    }

    public boolean processBlocks(long deadline) {
        if (stopped) return false;
        var cleared = isCleared();
        if (cleared && !snapshot.isFullyCaptured()) return false;
        for (int i = 0; i < 8 && System.nanoTime() - deadline < 0; i++) {
            if (!(cleared ? crater.settle() : crater.processBlock())) return i > 0;
        }
        return true;
    }

    private boolean isCleared() {
        return sweep.isComplete() && crater.isCleared();
    }

    public void launchWhenCleared(Entity entity) {
        pendingLaunches.add(entity);
    }

    public void launchPending() {
        if (stopped || pendingLaunches.isEmpty() || !isCleared()) return;
        pendingLaunches.forEach(level::addFreshEntity);
        pendingLaunches.clear();
    }

    public boolean isComplete() {
        return pendingLaunches.isEmpty() && sweep.isComplete() && crater.isComplete();
    }

    public void releaseSnapshot() {
        snapshot.release();
    }

    public CompoundTag save() {
        CompoundTag data = new CompoundTag();
        data.putString("Level", levelKey.location().toString());
        data.putInt("PositionX", originBlockPosition.getX());
        data.putInt("PositionY", originBlockPosition.getY());
        data.putInt("PositionZ", originBlockPosition.getZ());
        data.putDouble("Power", power);
        data.putDouble("Decay", decay);
        data.put("Sweep", sweep.save());
        data.put("Crater", crater.save());
        ListTag launches = new ListTag();
        for (Entity entity : pendingLaunches) {
            CompoundTag entityData = new CompoundTag();
            if (entity.save(entityData)) launches.add(entityData);
        }
        data.put("PendingLaunches", launches);
        return data;
    }

    public static Explosion load(CompoundTag data, MinecraftServer server) {
        Level level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(data.getString("Level"))));
        Vec3 origin = new Vec3(data.getInt("PositionX"), data.getInt("PositionY"), data.getInt("PositionZ"));
        double decay = data.contains("Decay") ? data.getDouble("Decay") : DEFAULT_DECAY;
        if (level == null) return null;
        Explosion explosion = new Explosion(level, origin, data.getDouble("Power"), decay);
        explosion.savedProgress = data.contains("Workers") ? convertWorkers(data.getList("Workers", Tag.TAG_COMPOUND)) : data;
        for (Tag entityData : data.getList("PendingLaunches", Tag.TAG_COMPOUND))
            EntityType.create((CompoundTag) entityData, level).ifPresent(explosion::launchWhenCleared);
        return explosion;
    }

    private static CompoundTag convertWorkers(ListTag workers) {
        CompoundTag sweep = new CompoundTag(), crater = new CompoundTag(), data = new CompoundTag();
        sweep.putBoolean("Calculated", true);
        for (String key : List.of("RemoveBlocks", "BrokenBlocks", "ClearedBlocks")) {
            LongArrayList blocks = new LongArrayList();
            for (int i = 0; i < workers.size(); i++)
                blocks.addAll(LongArrayList.wrap(workers.getCompound(i).getLongArray(key)));
            crater.putLongArray(key, blocks.toLongArray());
        }
        data.put("Sweep", sweep);
        data.put("Crater", crater);
        return data;
    }

    public void stopCrunching() {
        stopped = true;
        sweep.endEarly();
        releaseSnapshot();
    }

    public BlockPos getOrigin() {
        return originBlockPosition;
    }

    public Level getLevel() {
        return level;
    }

    public int getMaxRadius() {
        return maxRadius;
    }

    public double getPower() {
        return power;
    }
}