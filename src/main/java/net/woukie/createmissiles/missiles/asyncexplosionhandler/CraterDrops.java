package net.woukie.createmissiles.missiles.asyncexplosionhandler;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;

public class CraterDrops {
    private static final int REGION_BITS = 5;

    private final Level level;
    private final Long2ObjectLinkedOpenHashMap<Map<ItemStack, Pile>> regions = new Long2ObjectLinkedOpenHashMap<>();
    private final Queue<Pile> readyPiles = new ArrayDeque<>();

    private static class Pile {
        private final ItemStack stack;
        private BlockPos pos;
        private int sources = 0;

        private Pile(ItemStack stack) {
            this.stack = stack;
        }
    }

    public CraterDrops(Level level) {
        this.level = level;
    }

    public void add(BlockPos pos, ItemStack drop) {
        final long region = BlockPos.asLong(pos.getX() >> REGION_BITS, pos.getY() >> REGION_BITS, pos.getZ() >> REGION_BITS);
        final var piles = regions.computeIfAbsent(region, key -> new Object2ObjectOpenCustomHashMap<>(ItemStackLinkedSet.TYPE_AND_TAG));
        final ItemStack remaining = drop.copy();
        while (!remaining.isEmpty()) {
            Pile pile = piles.get(remaining);
            if (pile == null) {
                pile = new Pile(remaining.split(remaining.getMaxStackSize()));
                piles.put(pile.stack, pile);
            } else {
                int moved = Math.min(remaining.getCount(), pile.stack.getMaxStackSize() - pile.stack.getCount());
                pile.stack.grow(moved);
                remaining.shrink(moved);
            }

            if (level.random.nextInt(++pile.sources) == 0) pile.pos = pos;

            if (pile.stack.getCount() >= pile.stack.getMaxStackSize()) {
                piles.remove(pile.stack);
                readyPiles.add(pile);
            }
        }
    }

    public boolean spawnNext() {
        if (readyPiles.isEmpty()) {
            regions.values().forEach(piles -> readyPiles.addAll(piles.values()));
            regions.clear();
        }
        Pile pile = readyPiles.poll();
        if (pile == null) return false;
        Block.popResource(level, pile.pos, pile.stack);
        return true;
    }

    public boolean isEmpty() {
        return readyPiles.isEmpty() && regions.values().stream().allMatch(Map::isEmpty);
    }

    public ListTag save() {
        ListTag data = new ListTag();
        readyPiles.forEach(pile -> data.add(savePile(pile)));
        regions.values().forEach(piles -> piles.values().forEach(pile -> data.add(savePile(pile))));
        return data;
    }

    private CompoundTag savePile(Pile pile) {
        CompoundTag data = new CompoundTag();
        data.putLong("Pos", pile.pos.asLong());
        data.put("Stack", pile.stack.save(level.registryAccess()));
        return data;
    }

    public void load(ListTag data) {
        for (Tag tag : data) {
            CompoundTag pile = (CompoundTag) tag;
            ItemStack.parse(level.registryAccess(), pile.getCompound("Stack"))
                    .ifPresent(stack -> add(BlockPos.of(pile.getLong("Pos")), stack));
        }
    }
}
