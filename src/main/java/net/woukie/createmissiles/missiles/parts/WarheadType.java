package net.woukie.createmissiles.missiles.parts;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.woukie.createmissiles.missiles.Trajectory;
import org.joml.Vector3d;

import java.util.concurrent.atomic.AtomicReference;

import static net.woukie.createmissiles.Util.traverseSupercover;

public abstract class WarheadType extends MissilePartType {
    @Override
    public int getStartSlot() {
        return 0;
    }

    @Override
    public int getEndSlot() {
        return 32;
    }

    public abstract float getNoseDragCoefficient();

    @Override
    public void registerJEIStats(MutableComponent component) {
        super.registerJEIStats(component);
        // TODO: Make this pretty ('pointed', 'conical', 'blunt' or whatever)
        component.append(Component.translatable("description.jei.createmissiles.generic.nose_drag_coefficient", Float.toString(getNoseDragCoefficient())));
        component.append("\n");
    }

    @Override
    public void onTick(Trajectory trajectory, MinecraftServer server) {
        ServerLevel level = server.getLevel(trajectory.getLevelKey());
        Vec3 hitPosition = hitPosition(trajectory, server);

        if (level == null) return;
        if (trajectory.getTick() > 20 && hitPosition != null) {
            onDetonate(hitPosition, trajectory, server);
            trajectory.setSpent(true);
        } else if (trajectory.getPosition().y < level.getMinBuildHeight()) {
            trajectory.setSpent(true);
        }
    }

    /**
     * Interpolates from 'current position - velocity' to 'current position' and returns the position of the first block that isn't empty
     * @return BlockPos if a block is intercepted
     */
    protected Vec3 hitPosition(Trajectory trajectory, MinecraftServer server) {
        ServerLevel level = server.getLevel(trajectory.getLevelKey());
        if (level == null) return null;
        Vector3d from = trajectory.getLastPosition();
        Vector3d to = trajectory.getPosition();

        AtomicReference<Vec3> solidLocation = new AtomicReference<>();
        traverseSupercover(from, to, blockPos -> {
            if (!level.isEmptyBlock(new BlockPos((int) blockPos.x, (int) blockPos.y, (int) blockPos.z))) {
                solidLocation.set(new Vec3(blockPos.x, blockPos.y, blockPos.z));
                return true;
            }
            return false;
        });

        return solidLocation.get();
    }
}
