package net.woukie.createmissiles.missiles.parts.warheads;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.woukie.createmissiles.CreateMissiles;
import net.woukie.createmissiles.missiles.Trajectory;
import net.woukie.createmissiles.missiles.parts.WarheadType;

import java.util.*;

import static net.woukie.createmissiles.Util.locateAir;

public class ShulkerBoxWarhead extends WarheadType {
    @Override
    public float getMass() {
        return 15f;
    }

    @Override
    public float getNoseDragCoefficient() {
        return 1f;
    }

    @Override
    public float getLength() {
        return 1f;
    }

    @Override
    public CompoundTag saveTo(Container container, CompoundTag data) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return data;

        HolderLookup.Provider provider = server.registryAccess();

        ListTag boxes = new ListTag();
        for (int i = getStartSlot(); i < getEndSlot(); i++) {
            ItemStack stack = container.getItem(i);
            boolean isShulker = stack.is(Items.SHULKER_BOX) || Arrays.stream(DyeColor.values()).anyMatch(c -> stack.is(ShulkerBoxBlock.getBlockByColor(c).asItem()));
            if (isShulker)
                boxes.add(stack.save(provider, new CompoundTag()));
        }
        data.put("ShulkerBoxes", boxes);
        return data;
    }

    @Override
    public void onDetonate(Vec3 hitPosition, Trajectory trajectory, MinecraftServer server) {
        var level = server.getLevel(trajectory.getLevelKey());
        if (level == null) return;
        level.playSound(null, BlockPos.containing(hitPosition), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 10, 1);
        level.playSound(null, BlockPos.containing(hitPosition), SoundEvents.SHULKER_TELEPORT, SoundSource.HOSTILE, 10, 1);
        CompoundTag data = trajectory.getWarheadData();
        if (data != null && !data.isEmpty()) {
            ListTag boxes = data.getList("ShulkerBoxes", 10);

            if (!boxes.isEmpty()) {
                for (int i = 0; i < boxes.size(); ++i) {
                    var itemStack = ItemStack.parseOptional(server.registryAccess(), boxes.getCompound(i));
                    var emptyBlock = locateAir(hitPosition.add(0, 1, 0), level, 100);
                    if (emptyBlock != null) {
                        var success = ((BlockItem)(itemStack.getItem())).place(new DirectionalPlaceContext(level, emptyBlock, Direction.UP, itemStack, Direction.UP)).consumesAction();
                        if (success) continue;
                    }
                    DefaultDispenseItemBehavior.spawnItem(level, itemStack, 1, Direction.UP, hitPosition);
                }
            }
        }
    }

    @Override
    public void onLaunch(Trajectory trajectory, ServerLevel level) {
        var p = trajectory.getPosition();
        level.playSound(null, p.x, p.y, p.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.NEUTRAL, 1, 1);
    }

    @Override
    public ResourceLocation getResourceLocation() {
        return ResourceLocation.fromNamespaceAndPath(CreateMissiles.MOD_ID, "shulker_box_warhead");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("warheads.createmissiles.shulker_box_warhead");
    }
}
