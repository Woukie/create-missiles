package net.woukie.createmissiles.block.navigationpanel;

import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.neoforged.neoforge.network.PacketDistributor;
import net.woukie.createmissiles.MultiblockHelper;
import net.woukie.createmissiles.block.assemblypanel.AssemblyPanelBlock;
import net.woukie.createmissiles.block.assemblypanel.AssemblyPanelBlockEntity;
import net.woukie.createmissiles.block.entity.AbstractBasicBlockEntity;
import net.woukie.createmissiles.block.navigationpanel.messages.UpdateMapDataMessage;
import net.woukie.createmissiles.inventory.NavigationPanelMenu;
import net.woukie.createmissiles.missiles.Trajectory;
import net.woukie.createmissiles.missiles.parts.ChassisType;
import net.woukie.createmissiles.missiles.parts.MissilePartType;
import net.woukie.createmissiles.missiles.parts.ThrusterType;
import net.woukie.createmissiles.missiles.parts.WarheadType;
import net.woukie.createmissiles.missiles.trajectories.AimableTrajectory;
import net.woukie.createmissiles.missiles.trajectories.AimableTrajectorySolver;
import net.woukie.createmissiles.registry.BlockEntities;
import net.woukie.createmissiles.registry.PartTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class NavigationPanelBlockEntity extends AbstractBasicBlockEntity {
    public static final int SLOT_MAP = 0;

    private double mapCrosshairX, mapCrosshairZ;
    private float thrustDurationPercent;
    private float initialVelocity;
    private int ignitionTick;
    private int pitchoverTick;
    private boolean initialized;
    private BlockPos target;
    private final ContainerData dataAccess;
    private List<Double> launchAngles = new ArrayList<>();
    private int selectedLaunchAngle = -1;
    private @Nullable CompletableFuture<List<Double>> pendingSolutions;
    private BlockPos lastLaunchPadCentre;
    private List<MissilePartType> lastParts;

    public NavigationPanelBlockEntity(BlockEntityType<?> blockEntityType, BlockPos blockPos, BlockState blockState) {
        super(blockEntityType, blockPos, blockState);
        this.items = NonNullList.withSize(1, ItemStack.EMPTY);
        this.mapCrosshairX = 64;
        this.mapCrosshairZ = 64;
        this.thrustDurationPercent = 0.5f;
        this.dataAccess = new ContainerData() {
            public int get(int i) {
                return switch (i) {
                    case 0 -> (int) mapCrosshairX;
                    case 1 -> (int) mapCrosshairZ;
                    case 2 -> target == null ? 0 : 1;
                    case 3 -> target == null ? 0 : target.getX();
                    case 4 -> target == null ? 0 : target.getY();
                    case 5 -> target == null ? 0 : target.getZ();
                    case 6 -> getBlockPos().getX();
                    case 7 -> getBlockPos().getY();
                    case 8 -> getBlockPos().getZ();
                    case 9 -> Float.floatToIntBits(thrustDurationPercent) >> 16;
                    case 10 -> Float.floatToIntBits(thrustDurationPercent) & 0xFFFF;
                    case 11 -> MultiblockHelper.findCorner( // Whether launch pad exists
                            blockPos,
                            blockState.getValue(AssemblyPanelBlock.FACING).getOpposite(),
                            level
                    ) == null ? 0 : 1;
//                    TODO: Keep track of multiblock instead of searching for it every tick, but this isnt actually expensive. worst case 38 blocks searched
                    case 12 -> MultiblockHelper.findEdgeBlock(
                            NavigationPanelBlockEntity.this,
                            getLevel(),
                            BlockEntities.ASSEMBLY_PANEL.get()
                    ) == null ? 0 : 1;
                    case 13, 14, 15, 16 -> (int) (Double.doubleToLongBits(getLaunchAngleSynced()) >> (16 * (16 - i))) & 0xFFFF;
                    case 17 -> launchAngles.size();
                    case 18 -> Float.floatToIntBits(initialVelocity) >> 16;
                    case 19 -> Float.floatToIntBits(initialVelocity) & 0xFFFF;
                    case 20 -> ignitionTick;
                    case 21 -> pitchoverTick;
                    default -> 0;
                };
            }

            public void set(int i, int j) {}

            public int getCount() {
                return 22;
            }
        };
    }

    public void serverTick() {
        if (!initialized && hasLevel()) {
            initialized = true;
            NavigationPanelInstanceTracker.add(this);
        }

        tickTarget();
        tickTrajectory();
    }

    public void fuelClicked(float fuelPercent) {
        this.thrustDurationPercent = fuelPercent;
        clearSolutions();
    }

    public void setLaunchParameters(float initialVelocity, int ignitionTick, int pitchoverTick) {
        this.initialVelocity = initialVelocity;
        this.ignitionTick = ignitionTick;
        this.pitchoverTick = pitchoverTick;
        clearSolutions();
    }

    public void mapClicked(double mapCrosshairX, double mapCrosshairZ) {
        this.mapCrosshairX = mapCrosshairX;
        this.mapCrosshairZ = mapCrosshairZ;
        this.target = null;
        clearSolutions();
    }

    public BlockPos getTarget() {
        return this.target;
    }

    private void tickTarget() {
        ItemStack mapItem = getItem(SLOT_MAP);
        if (!mapItem.is(Items.FILLED_MAP) || level == null) {
            target = null;
            clearSolutions();
            return;
        }

        MapItemSavedData mapData = MapItem.getSavedData(mapItem, level);
        if (mapData == null) {
            target = null;
            clearSolutions();
            return;
        }

        int multiplier = 1 << mapData.scale;
        int blockX = (int)(mapData.centerX - 64 * multiplier + (multiplier * mapCrosshairX));
        int blockZ = (int)(mapData.centerZ - 64 * multiplier + (multiplier * mapCrosshairZ));

        ChunkPos chunkPos = new ChunkPos(new BlockPos(blockX, 0, blockZ));
        if (!level.isLoaded(new BlockPos(blockX, 0, blockZ))) {
            ((ServerLevel) level).setChunkForced(chunkPos.x,  chunkPos.z, true);
            return;
        }

        int scan = level.getMaxBuildHeight();
        BlockPos impactPos = new BlockPos(blockX, scan, blockZ);
        while (scan >= level.getMinBuildHeight()) {
            impactPos = new BlockPos(blockX, scan, blockZ);
            if (!level.getBlockState(impactPos).isAir())
                break;
            scan--;
        }
        target = impactPos;
        ((ServerLevel) level).setChunkForced(chunkPos.x,  chunkPos.z, false);
    }

    private void tickTrajectory() {
        if (target == null) return;
        Direction facing = getBlockState().getValue(AssemblyPanelBlock.FACING).getOpposite();
        BlockPos corner = MultiblockHelper.findCorner(getBlockPos(), facing, level);
        if (corner == null) return;

        BlockPos launchPadCentre = MultiblockHelper.getLaunchPadCentre(corner, facing);
        if (lastLaunchPadCentre != null && !lastLaunchPadCentre.equals(launchPadCentre)) clearSolutions();
        lastLaunchPadCentre = launchPadCentre;

        BlockEntity blockEntity = MultiblockHelper.findEdgeBlock(corner, facing, getLevel(), BlockEntities.ASSEMBLY_PANEL.get());
        if (blockEntity == null) return;
        AssemblyPanelBlockEntity assemblyPanel = (AssemblyPanelBlockEntity) blockEntity;
        if (!assemblyPanel.hasAllAssemblies()) return;

        List<MissilePartType> parts = Arrays.asList(PartTypes.get(assemblyPanel.getItem(0)), PartTypes.get(assemblyPanel.getItem(1)), PartTypes.get(assemblyPanel.getItem(2)));
        if (lastParts != null && !lastParts.equals(parts)) clearSolutions();
        lastParts = parts;

        if (selectedLaunchAngle != -1) return;
        if (pendingSolutions == null) {
            startSolving(assemblyPanel, launchPadCentre);
        } else if (pendingSolutions.isDone()) {
            launchAngles.addAll(pendingSolutions.join());
            pendingSolutions = null;
            cycleSolution();
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        NavigationPanelInstanceTracker.remove(this);
    }

    @Override
    protected void loadAdditional(CompoundTag compoundTag, HolderLookup.Provider registries) {
        super.loadAdditional(compoundTag, registries);

        this.items = NonNullList.withSize(this.getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(compoundTag, this.items, registries);

        this.mapCrosshairX = compoundTag.getDouble("MapCrosshairX");
        this.mapCrosshairZ = compoundTag.getDouble("MapCrosshairZ");
        this.thrustDurationPercent = compoundTag.getFloat("FuelPercent");
        this.initialVelocity = compoundTag.contains("InitialVelocity") ? compoundTag.getFloat("InitialVelocity") : 0;
        this.ignitionTick = compoundTag.contains("IgnitionTick") ? compoundTag.getInt("IgnitionTick") : 0;
        this.pitchoverTick = compoundTag.contains("PitchoverTick") ? compoundTag.getInt("PitchoverTick") : 0;

        clearSolutions();
        if (compoundTag.contains("LaunchAngles")) {
            var angles = compoundTag.getCompound("LaunchAngles");
            for (int i = 0; angles.contains("" + i); i++) launchAngles.add(angles.getDouble("" + i));
        }

        this.selectedLaunchAngle = compoundTag.contains("SelectedLaunchAngle") ? compoundTag.getInt("SelectedLaunchAngle") : -1;
        if (selectedLaunchAngle >= launchAngles.size()) selectedLaunchAngle = -1;
    }

    @Override
    protected void saveAdditional(CompoundTag compoundTag, HolderLookup.Provider registries) {
        super.saveAdditional(compoundTag, registries);

        compoundTag.putDouble("MapCrosshairX", this.mapCrosshairX);
        compoundTag.putDouble("MapCrosshairZ", this.mapCrosshairZ);
        compoundTag.putFloat("FuelPercent", this.thrustDurationPercent);
        compoundTag.putFloat("InitialVelocity", this.initialVelocity);
        compoundTag.putInt("IgnitionTick", this.ignitionTick);
        compoundTag.putInt("PitchoverTick", this.pitchoverTick);
        compoundTag.putInt("SelectedLaunchAngle", this.selectedLaunchAngle);

        var angles = new CompoundTag();
        for (int i = 0; i < launchAngles.size(); i++) angles.putDouble(""+i, launchAngles.get(i));
        compoundTag.put("LaunchAngles", angles);

        ContainerHelper.saveAllItems(compoundTag, this.items, registries);
    }

    @Override
    protected @NotNull Component getDefaultName() {
        return Component.translatable("container.createmissiles.navigation_panel");
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return this.items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected @NotNull AbstractContainerMenu createMenu(int id, @NotNull Inventory playerInventory) {
        Direction facing = getBlockState().getValue(AssemblyPanelBlock.FACING).getOpposite();
        BlockPos corner = MultiblockHelper.findCorner(getBlockPos(), facing, level);
        BlockEntity assemblyPanel = MultiblockHelper.findEdgeBlock(corner, facing, getLevel(), BlockEntities.ASSEMBLY_PANEL.get());
        if (level != null && !level.isClientSide) {
            ItemStack itemStack = getItem(SLOT_MAP);
            if (itemStack.is(Items.FILLED_MAP) && !itemStack.isEmpty()) {
                MapItemSavedData data = MapItem.getSavedData(itemStack, level);
                MapId mapId = itemStack.get(DataComponents.MAP_ID);
                if (data != null && mapId != null) {
                    PacketDistributor.sendToPlayer((ServerPlayer) playerInventory.player, new UpdateMapDataMessage(mapId.id(), data.save(new CompoundTag(), level.registryAccess())));
                }
            }
        }
        return new NavigationPanelMenu(id, playerInventory, this, this.dataAccess, assemblyPanel == null ? new SimpleContainer(3) : (AssemblyPanelBlockEntity)assemblyPanel);
    }

    @Override
    public boolean canPlaceItem(int i, @NotNull ItemStack itemStack) {
        return i == 0 && itemStack.is(Items.FILLED_MAP);
    }

    private void startSolving(AssemblyPanelBlockEntity assemblyPanel, BlockPos launchPadCentre) {
        clearSolutions();

        var warheadType = (WarheadType) PartTypes.get(assemblyPanel.getItem(0));
        var chassisType = (ChassisType) PartTypes.get(assemblyPanel.getItem(1));
        var thrusterType = (ThrusterType) PartTypes.get(assemblyPanel.getItem(2));
        Vector3d start = new Vector3d(launchPadCentre.getX(), launchPadCentre.getY(), launchPadCentre.getZ()).add(.5d, .5d, .5d);
        Vector3d end = new Vector3d(target.getX(), target.getY(), target.getZ()).add(.5d, .5d, .5d);

        Trajectory trajectory = thrusterType.createTrajectory(level, start, end, warheadType, chassisType, thrusterType, null, AimableTrajectorySolver.MAX_LAUNCH_ANGLE, this);
        if (trajectory instanceof AimableTrajectory aimableTrajectory) {
            pendingSolutions = CompletableFuture.supplyAsync(() -> AimableTrajectorySolver.solve(aimableTrajectory), Util.backgroundExecutor());
        }
    }

    private void clearSolutions() {
        launchAngles.clear();
        selectedLaunchAngle = -1;
        pendingSolutions = null;
    }

    public void cycleSolution() {
        if (launchAngles.isEmpty()) {
            selectedLaunchAngle = -1;
        } else {
            selectedLaunchAngle = (selectedLaunchAngle + 1) % launchAngles.size();
        }
    }

    public @Nullable Double getLaunchAngle() {
        if (selectedLaunchAngle == -1) return null;
        return launchAngles.get(selectedLaunchAngle);
    }

    private double getLaunchAngleSynced() {
        Double launchAngle = getLaunchAngle();
        return launchAngle == null ? Double.NaN : launchAngle;
    }

    public float getThrustDurationPercent() {
        return thrustDurationPercent;
    }

    public float getInitialVelocity() {
        return initialVelocity;
    }

    public int getIgnitionTick() {
        return ignitionTick;
    }

    public int getPitchoverTick() {
        return pitchoverTick;
    }
}
