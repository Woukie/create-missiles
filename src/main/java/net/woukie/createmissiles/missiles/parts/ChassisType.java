package net.woukie.createmissiles.missiles.parts;

import net.minecraft.network.chat.Component;

import java.util.List;

public abstract class ChassisType extends MissilePartType {
    @Override
    public int getStartSlot() {
        return 32;
    }

    @Override
    public int getEndSlot() {
        return 64;
    }

    public abstract float getFuelCapacity();

    @Override
    public void appendStats(List<Component> stats) {
        super.appendStats(stats);
        stats.add(Component.translatable("description.jei.createmissiles.generic.capacity", Float.toString(getFuelCapacity())));
    }
}