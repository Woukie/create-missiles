package net.woukie.createmissiles.missiles.asyncexplosionhandler;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class ExplosionSnapshot {
    private static final TicketType<Integer> TICKET = TicketType.create("createmissiles_explosion", Integer::compareTo);
    private static final int NEIGHBOUR_UPDATE_RANGE = 2;
    private static int nextTicketId = 0;

    private final ServerLevel level;
    private final int minSection;
    private final int lowestSection, highestSection;
    private final int ticketId = nextTicketId++;

    private final Long2ObjectOpenHashMap<CompletableFuture<List<PalettedContainer<BlockState>>>> chunks = new Long2ObjectOpenHashMap<>();
    private final List<ChunkPos> ticketed = new ArrayList<>();
    private final List<ChunkPos> pending;

    public ExplosionSnapshot(ServerLevel level, BlockPos origin, double reach) {
        this.level = level;
        this.minSection = level.getMinSection();

        final int radius = (int) Math.ceil(reach + NEIGHBOUR_UPDATE_RANGE * Math.sqrt(2));
        this.lowestSection = SectionPos.blockToSectionCoord(origin.getY() - radius);
        this.highestSection = SectionPos.blockToSectionCoord(origin.getY() + radius);

        final ChunkPos min = new ChunkPos(origin.offset(-radius, 0, -radius));
        final ChunkPos max = new ChunkPos(origin.offset(radius, 0, radius));
        for (int x = min.x; x <= max.x; x++) {
            for (int z = min.z; z <= max.z; z++) {
                ChunkPos chunkPos = new ChunkPos(x, z);
                if (distanceSquared(chunkPos, origin) > (long) radius * radius) continue;
                chunks.put(chunkPos.toLong(), new CompletableFuture<>());
                ticketed.add(chunkPos);
            }
        }
        ticketed.sort(Comparator.comparingLong(chunkPos -> distanceSquared(chunkPos, origin)));
        pending = new ArrayList<>(ticketed);
        ticketed.forEach(chunkPos -> level.getChunkSource().addRegionTicket(TICKET, chunkPos, 0, ticketId));
    }

    private static long distanceSquared(ChunkPos chunkPos, BlockPos origin) {
        long x = Math.max(0, Math.max(chunkPos.getMinBlockX() - origin.getX(), origin.getX() - chunkPos.getMaxBlockX()));
        long z = Math.max(0, Math.max(chunkPos.getMinBlockZ() - origin.getZ(), origin.getZ() - chunkPos.getMaxBlockZ()));
        return x * x + z * z;
    }

    public boolean captureLoadedChunks(long deadline) {
        return pending.removeIf(chunkPos -> {
            if (System.nanoTime() - deadline >= 0) return false;
            LevelChunk chunk = level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z);
            if (chunk == null) return false;
            chunks.get(chunkPos.toLong()).complete(copySections(chunk));
            return true;
        });
    }

    private List<PalettedContainer<BlockState>> copySections(LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        List<PalettedContainer<BlockState>> copies = new ArrayList<>(sections.length);
        for (int i = 0; i < sections.length; i++) {
            int sectionY = minSection + i;
            boolean reachable = sectionY >= lowestSection && sectionY <= highestSection;
            copies.add(reachable && !sections[i].hasOnlyAir() ? sections[i].getStates().copy() : null);
        }
        return copies;
    }

    public PalettedContainer<BlockState> getSection(int sectionX, int sectionY, int sectionZ) {
        var sections = chunks.get(ChunkPos.asLong(sectionX, sectionZ)).join();
        int index = sectionY - minSection;
        return index < 0 || index >= sections.size() ? null : sections.get(index);
    }

    public CompletableFuture<?> whenCaptured(int chunkX, int chunkZ) {
        return chunks.get(ChunkPos.asLong(chunkX, chunkZ));
    }

    public boolean isFullyCaptured() {
        return pending.isEmpty();
    }

    public boolean areNeighboursLoaded(BlockPos pos) {
        int minX = SectionPos.blockToSectionCoord(pos.getX() - NEIGHBOUR_UPDATE_RANGE);
        int maxX = SectionPos.blockToSectionCoord(pos.getX() + NEIGHBOUR_UPDATE_RANGE);
        int minZ = SectionPos.blockToSectionCoord(pos.getZ() - NEIGHBOUR_UPDATE_RANGE);
        int maxZ = SectionPos.blockToSectionCoord(pos.getZ() + NEIGHBOUR_UPDATE_RANGE);
        return isLoaded(minX, minZ) && isLoaded(minX, maxZ) && isLoaded(maxX, minZ) && isLoaded(maxX, maxZ);
    }

    private boolean isLoaded(int chunkX, int chunkZ) {
        var sections = chunks.get(ChunkPos.asLong(chunkX, chunkZ));
        return sections == null || sections.isDone();
    }

    public void release() {
        chunks.values().forEach(future -> future.complete(null));
        pending.clear();
        ticketed.forEach(chunkPos -> level.getChunkSource().removeRegionTicket(TICKET, chunkPos, 0, ticketId));
        ticketed.clear();
    }
}
