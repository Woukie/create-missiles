package net.woukie.createmissiles.missiles.asyncexplosionhandler;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public class CraterClearer implements ExplosionSweep.Output {
    private final ServerLevel level;
    private final ExplosionSnapshot snapshot;
    private final double dropChance;

    private final Queue<long[]> incoming = new ConcurrentLinkedQueue<>();
    private final NearestSectionQueue removeBlocks;
    private final LongArrayList deferredRemoveBlocks = new LongArrayList();
    private final Queue<ClearedBlock> clearedBlocks = new ArrayDeque<>();
    private final CraterDrops drops;

    private record ClearedBlock(BlockPos pos, BlockState oldState) {}

    public CraterClearer(ServerLevel level, BlockPos origin, double power, ExplosionSnapshot snapshot) {
        this.level = level;
        this.snapshot = snapshot;
        this.dropChance = 1 / power;
        this.removeBlocks = new NearestSectionQueue(origin);
        this.drops = new CraterDrops(level);
    }

    @Override
    public void accept(long[] removeBlocks) {
        incoming.add(removeBlocks);
    }

    private boolean receiveBatch() {
        long[] batch = incoming.poll();
        if (batch == null) return false;
        removeBlocks.addAll(batch);
        return true;
    }

    public boolean isCleared() {
        return incoming.isEmpty() && removeBlocks.isEmpty() && deferredRemoveBlocks.isEmpty();
    }

    public boolean isComplete() {
        return clearedBlocks.isEmpty() && isCleared() && drops.isEmpty();
    }

    public boolean processBlock() {
        if (receiveBatch()) return true;
        BlockPos blockPos = pollReady();
        if (blockPos == null) return false;

        BlockState state = level.getBlockState(blockPos);
        BlockState replacement = state.getFluidState().createLegacyBlock();
        if (state.isAir() || state == replacement || state.is(Blocks.DRAGON_EGG)) return true;

        boolean dropBlock = level.random.nextDouble() < dropChance;
        List<ItemStack> blockDrops = List.of();
        if (dropBlock) {
            var blockEntity = state.hasBlockEntity() ? level.getBlockEntity(blockPos) : null;
            blockDrops = Block.getDrops(state, level, blockPos, blockEntity);
        }

        if (level.setBlock(blockPos, replacement, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_MOVE_BY_PISTON)) {
            clearedBlocks.add(new ClearedBlock(blockPos, state));
            if (dropBlock) {
                state.spawnAfterBreak(level, blockPos, ItemStack.EMPTY, false);
                for (ItemStack drop : blockDrops) drops.add(blockPos, drop);
            }
        }
        return true;
    }

    private BlockPos pollReady() {
        while (!removeBlocks.isEmpty()) {
            long packed = removeBlocks.poll();
            BlockPos blockPos = BlockPos.of(packed);
            if (snapshot.areNeighboursLoaded(blockPos)) return blockPos;
            deferredRemoveBlocks.add(packed);
        }
        return null;
    }

    public void retryDeferredBlocks() {
        removeBlocks.addAll(deferredRemoveBlocks.toLongArray());
        deferredRemoveBlocks.clear();
    }

    public boolean settle() {
        return drops.spawnNext() || updateClearedBlock();
    }

    private boolean updateClearedBlock() {
        ClearedBlock cleared = clearedBlocks.poll();
        if (cleared == null) return false;
        BlockPos pos = cleared.pos();
        if (!hasSurvivingNeighbour(pos)) return true;

        BlockState oldState = cleared.oldState();
        level.updateNeighborsAt(pos, oldState.getBlock());
        oldState.updateIndirectNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
        BlockState newState = level.getBlockState(pos);
        newState.updateNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
        newState.updateIndirectNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
        return true;
    }

    private boolean hasSurvivingNeighbour(BlockPos pos) {
        for (Direction direction : Direction.values())
            if (!level.getBlockState(pos.relative(direction)).isAir()) return true;
        return false;
    }

    public CompoundTag save() {
        while (receiveBatch());
        LongArrayList remove = removeBlocks.toList();
        remove.addAll(deferredRemoveBlocks);

        CompoundTag data = new CompoundTag();
        data.putLongArray("RemoveBlocks", remove.toLongArray());
        data.putLongArray("ClearedBlocks", clearedBlocks.stream().map(cleared -> cleared.pos().asLong()).toList());
        data.put("Drops", drops.save());
        return data;
    }

    public void load(CompoundTag data) {
        removeBlocks.addAll(data.getLongArray("RemoveBlocks"));
        drops.load(data.getList("Drops", Tag.TAG_COMPOUND));
        for (long pos : data.getLongArray("ClearedBlocks"))
            clearedBlocks.add(new ClearedBlock(BlockPos.of(pos), Blocks.AIR.defaultBlockState()));
    }

    private static class NearestSectionQueue {
        private final BlockPos origin;
        private final Long2ObjectOpenHashMap<Section> sections = new Long2ObjectOpenHashMap<>();
        private final PriorityQueue<Section> nearest = new PriorityQueue<>(Comparator.comparingDouble(Section::distance));
        private Section current;

        private record Section(long pos, double distance, LongArrayList blocks) {}

        private NearestSectionQueue(BlockPos origin) {
            this.origin = origin;
        }

        private void addAll(long[] blocks) {
            for (int i = blocks.length - 1; i >= 0; i--) {
                long pos = SectionPos.blockToSection(blocks[i]);
                Section section = sections.get(pos);
                if (section == null) {
                    section = new Section(pos, SectionPos.of(pos).center().distSqr(origin), new LongArrayList());
                    sections.put(pos, section);
                    nearest.add(section);
                }
                section.blocks().add(blocks[i]);
            }
        }

        private boolean isEmpty() {
            return sections.isEmpty();
        }

        private long poll() {
            if (current == null) current = nearest.poll();
            LongArrayList blocks = current.blocks();
            long block = blocks.removeLong(blocks.size() - 1);
            if (blocks.isEmpty()) {
                sections.remove(current.pos());
                current = null;
            }
            return block;
        }

        private LongArrayList toList() {
            LongArrayList blocks = new LongArrayList();
            sections.values().forEach(section -> blocks.addAll(section.blocks()));
            return blocks;
        }
    }
}
