package net.woukie.createmissiles.entity;

import net.minecraft.core.Rotations;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.woukie.createmissiles.missiles.parts.MissilePartType;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.registry.PartTypes;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

public class MissileEntity extends Entity {
    public static final float LAUNCH_PAD_BASE_OFFSET = 0.25f;

    private static final EntityDataAccessor<String> WARHEAD_TYPE =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> CHASSIS_TYPE =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> THRUSTER_TYPE =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.STRING);

    private static final EntityDataAccessor<Integer> WARHEAD_BUILD_PERCENT =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CHASSIS_BUILD_PERCENT =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> THRUSTER_BUILD_PERCENT =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Rotations> ROTATION =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.ROTATIONS);

    private static final EntityDataAccessor<Float> BASE_OFFSET =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.FLOAT);

    private static final EntityDataAccessor<Boolean> BURNING =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Vector3f> VELOCITY =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.VECTOR3);

    private static final EntityDataAccessor<Float> RCS_ANGULAR_ACCELERATION =
            SynchedEntityData.defineId(MissileEntity.class, EntityDataSerializers.FLOAT);

//    Used by spyglass achievement
    private boolean flying = false;

    private boolean orphaned = false;

    private Vec3 lerp;

    private final Quaternionf prevOrientation = new Quaternionf();
    private final Quaternionf orientation = new Quaternionf();
    private boolean orientationInitialised = false;
    private final Vector3d prevVelocity = new Vector3d();
    private final Vector3d velocity = new Vector3d();
    private boolean wasBurning = false;
    private double lastFrameTime = 0;

    public MissileEntity(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(WARHEAD_TYPE, "");
        builder.define(CHASSIS_TYPE, "");
        builder.define(THRUSTER_TYPE, "");
        builder.define(WARHEAD_BUILD_PERCENT, 0);
        builder.define(CHASSIS_BUILD_PERCENT, 0);
        builder.define(THRUSTER_BUILD_PERCENT, 0);
        builder.define(ROTATION, new Rotations(0, 0, 0));
        builder.define(BASE_OFFSET, LAUNCH_PAD_BASE_OFFSET);
        builder.define(BURNING, false);
        builder.define(VELOCITY, new Vector3f());
        builder.define(RCS_ANGULAR_ACCELERATION, 0f);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag compoundTag) {

    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compoundTag) {

    }

    @Override
    public CompoundTag saveWithoutId(CompoundTag compoundTag) {
        compoundTag.putBoolean("Flying", this.flying);
        return super.saveWithoutId(compoundTag);
    }

    @Override
    public void load(CompoundTag compoundTag) {
        super.load(compoundTag);
        this.flying = compoundTag.getBoolean("Flying");
        this.orphaned = this.flying;
    }

    @Override
    public boolean shouldBeSaved() {
        return !flying && super.shouldBeSaved();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (orphaned) discard();
            return;
        }

        if (lerp != null) {
            setPos(lerp);
            lerp = null;
        } else {
            setPos(position().add(getDeltaMovement()));
        }

        Rotations rotation = getRotation();
        prevOrientation.set(orientation);
        orientation.rotationZYX(rotation.getZ(), rotation.getY(), rotation.getX());
        prevVelocity.set(velocity);
        velocity.set(getVelocity());
        if (!orientationInitialised) {
            prevOrientation.set(orientation);
            prevVelocity.set(velocity);
            orientationInitialised = true;
        }
    }

    public void onRenderFrame(float partialTick) {
        if (!orientationInitialised) return;

        if (PartTypes.get(getThrusterType()) instanceof ThrusterType thrusterType)
            thrusterType.onRenderFrame(this, partialTick);

        wasBurning = isBurning();
        lastFrameTime = tickCount + partialTick;
    }

    private Quaternionf getOrientation(float partialTick) {
        return prevOrientation.slerp(orientation, partialTick, new Quaternionf());
    }

    public Vector3d getNozzlePosition(float partialTick) {
        Vector3f offset = getOrientation(partialTick).transform(new Vector3f(0, getBaseOffset(), 0));
        Vec3 position = getPosition(partialTick);
        return new Vector3d(position.x, position.y, position.z).add(offset);
    }

    public Vector3d getExhaustDirection(float partialTick) {
        return getOrientation(partialTick).transform(new Vector3d(0, -1, 0));
    }

    //    Not interpolated, as the direction is undefined while the missile is vertical
    public Vector3d getPitchUpDirection() {
        Vector3d nose = orientation.transform(new Vector3d(0, 1, 0));
        Vector3d pitchUp = new Vector3d(0, 1, 0).fma(-nose.y, nose);
        return pitchUp.lengthSquared() > 1e-10 ? pitchUp.normalize() : pitchUp.zero();
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerp = new Vec3(x, y, z);
    }

    @Override
    public double lerpTargetX() {
        return lerp != null ? lerp.x : getX();
    }

    @Override
    public double lerpTargetY() {
        return lerp != null ? lerp.y : getY();
    }

    @Override
    public double lerpTargetZ() {
        return lerp != null ? lerp.z : getZ();
    }

    public Vector3f getRenderRotation(float partialTick) {
        if (!orientationInitialised) {
            Rotations rotation = getRotation();
            return new Vector3f(rotation.getX(), rotation.getY(), rotation.getZ());
        }
        return getOrientation(partialTick).getEulerAnglesZYX(new Vector3f());
    }

    @Override
    protected @NotNull AABB makeBoundingBox() {
        return super.makeBoundingBox().move(0, getBaseOffset() - LAUNCH_PAD_BASE_OFFSET, 0);
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    public Rotations getRotation() {
        return entityData.get(ROTATION);
    }

    public void setRotation(Rotations rotation) {
        entityData.set(ROTATION, rotation);
    }

    public float getBaseOffset() {
        return entityData.get(BASE_OFFSET);
    }

    public void setBaseOffset(float offset) {
        entityData.set(BASE_OFFSET, offset);
    }

    public boolean isBurning() {
        return entityData.get(BURNING);
    }

    public boolean wasBurning() {
        return wasBurning;
    }

    public double getLastFrameTime() {
        return lastFrameTime;
    }

    public void setBurning(boolean burning) {
        entityData.set(BURNING, burning);
    }

    public Vector3d getVelocity() {
        return new Vector3d(entityData.get(VELOCITY));
    }

    public Vector3d getVelocity(float partialTick) {
        return prevVelocity.lerp(velocity, partialTick, new Vector3d());
    }

    public void setVelocity(Vector3d velocity) {
        entityData.set(VELOCITY, velocity.get(new Vector3f()));
    }

    public float getRcsAngularAcceleration() {
        return entityData.get(RCS_ANGULAR_ACCELERATION);
    }

    public void setRcsAngularAcceleration(float f) {
        entityData.set(RCS_ANGULAR_ACCELERATION, f);
    }

    public ResourceLocation getWarheadType() {
        return ResourceLocation.parse(entityData.get(WARHEAD_TYPE));
    }

    public ResourceLocation getChassisType() {
        return ResourceLocation.parse(entityData.get(CHASSIS_TYPE));
    }

    public ResourceLocation getThrusterType() {
        return ResourceLocation.parse(entityData.get(THRUSTER_TYPE));
    }

    public int getWarheadBuildPercent() {
        return entityData.get(WARHEAD_BUILD_PERCENT);
    }

    public int getThrusterBuildPercent() {
        return entityData.get(THRUSTER_BUILD_PERCENT);
    }

    public int getChassisBuildPercent() {
        return entityData.get(CHASSIS_BUILD_PERCENT);
    }

    public void setWarheadBuildPercent(int percent) {
        entityData.set(WARHEAD_BUILD_PERCENT, percent);
    }

    public void setChassisBuildPercent(int percent) {
        entityData.set(CHASSIS_BUILD_PERCENT, percent);
    }

    public void setThrusterBuildPercent(int percent) {
        entityData.set(THRUSTER_BUILD_PERCENT, percent);
    }

    public void setWarheadType(ResourceLocation type) {
        entityData.set(WARHEAD_TYPE, type == null ? "" : type.toString());
    }

    public void setChassisType(ResourceLocation type) {
        entityData.set(CHASSIS_TYPE, type == null ? "" : type.toString());
    }

    public void setThrusterType(ResourceLocation type) {
        entityData.set(THRUSTER_TYPE, type == null ? "" : type.toString());
    }

    public void setFlying(Boolean flying) {
        this.flying = flying;
    }

    public void setWarheadType(MissilePartType type) {
        entityData.set(WARHEAD_TYPE, type == null ? "" : type.getResourceLocation().toString());
    }

    public void setChassisType(MissilePartType type) {
        entityData.set(CHASSIS_TYPE, type == null ? "" : type.getResourceLocation().toString());
    }

    public void setThrusterType(MissilePartType type) {
        entityData.set(THRUSTER_TYPE, type == null ? "" : type.getResourceLocation().toString());
    }
}
