package net.woukie.createmissiles.missiles.asyncexplosionhandler;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.woukie.createmissiles.CreateMissiles;
import net.woukie.createmissiles.ExplosionResistanceOverrides;

import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicReferenceArray;

public class ExplosionSweep {
    public static final double HARDNESS_MULTIPLIER = 0.3;
    public static final double HARDNESS_OFFSET = 0.315;

    private static final double WEAKEST_RAY = 0.7 / 1.3;
    private static final double RAYS_PER_POWER = 7.5 / 4;

    private static final Executor EXECUTOR = createExecutor();
    private static final int SIZE = 16, VOLUME = SIZE * SIZE * SIZE;
    private static final int STRIDE_Z = 1, STRIDE_Y = SIZE + 2, STRIDE_X = STRIDE_Y * STRIDE_Y;

    private static final ThreadLocal<float[]> VALUES = ThreadLocal.withInitial(() -> new float[STRIDE_X * STRIDE_Y]);

    private static final float[] CLEAR = new float[0], DEAD = new float[0];

    public interface Output {
        void accept(long[] removeBlocks);
    }

    private final BlockPos origin;
    private final double power, decay, reach;
    private final ExplosionSnapshot snapshot;
    private final Output output;

    private final int originX, originY, originZ;
    private final int minX, minY, minZ, sizeX, sizeY, sizeZ;
    private final AtomicReferenceArray<float[]> averages;
    private final AtomicIntegerArray requirements;
    private final AtomicInteger remaining = new AtomicInteger();

    private volatile boolean calculated = false;
    private volatile boolean endEarly = false;

    public ExplosionSweep(BlockPos origin, double power, double decay, ExplosionSnapshot snapshot, Output output) {
        this.origin = origin;
        this.power = power;
        this.decay = decay;
        this.reach = getReach(power, decay);
        this.snapshot = snapshot;
        this.output = output;

        final int radius = Math.max(0, (int) Math.ceil(reach));
        originX = SectionPos.blockToSectionCoord(origin.getX());
        originY = SectionPos.blockToSectionCoord(origin.getY());
        originZ = SectionPos.blockToSectionCoord(origin.getZ());
        minX = SectionPos.blockToSectionCoord(origin.getX() - radius);
        minY = SectionPos.blockToSectionCoord(origin.getY() - radius);
        minZ = SectionPos.blockToSectionCoord(origin.getZ() - radius);
        sizeX = SectionPos.blockToSectionCoord(origin.getX() + radius) - minX + 1;
        sizeY = SectionPos.blockToSectionCoord(origin.getY() + radius) - minY + 1;
        sizeZ = SectionPos.blockToSectionCoord(origin.getZ() + radius) - minZ + 1;
        averages = new AtomicReferenceArray<>(sizeX * sizeY * sizeZ);
        requirements = new AtomicIntegerArray(sizeX * sizeY * sizeZ);
    }

    private static Executor createExecutor() {
        int threads = Math.max(2, Runtime.getRuntime().availableProcessors() / 2);
        AtomicInteger threadCount = new AtomicInteger();
        ThreadPoolExecutor executor = new ThreadPoolExecutor(threads, threads, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
            Thread thread = new Thread(task, "Create Missiles explosion worker " + threadCount.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    public static double getReach(double power, double decay) {
        return power / (HARDNESS_OFFSET + decay) - 0.3;
    }

    private double getPowerLeft(double startPower, double averageHardness, double distance) {
        return startPower - (HARDNESS_MULTIPLIER * averageHardness + HARDNESS_OFFSET + decay) * (distance + 0.3);
    }

    private double getStrongestRay(int layer, ThreadLocalRandom random) {
        double raysAcross = Math.max(1, RAYS_PER_POWER * power / Math.max(1, layer));
        double strongestRoll = Math.pow(random.nextDouble(), 1 / (raysAcross * raysAcross));
        return power * (WEAKEST_RAY + (1 - WEAKEST_RAY) * strongestRoll);
    }

    public void start() {
        if (calculated) return;

        int sections = 0;
        for (int x = minX; x < minX + sizeX; x++) {
            for (int y = minY; y < minY + sizeY; y++) {
                for (int z = minZ; z < minZ + sizeZ; z++) {
                    if (!isInReach(x, y, z)) continue;
                    int nearerNeighbours = Math.abs(Integer.signum(x - originX)) + Math.abs(Integer.signum(y - originY)) + Math.abs(Integer.signum(z - originZ));
                    requirements.set(index(x, y, z), nearerNeighbours + 1);
                    sections++;
                }
            }
        }
        remaining.set(sections);

        for (int x = minX; x < minX + sizeX; x++) {
            for (int z = minZ; z < minZ + sizeZ; z++) {
                if (!isInReach(x, originY, z)) continue;
                final int chunkX = x, chunkZ = z;
                snapshot.whenCaptured(chunkX, chunkZ).thenRun(() -> {
                    for (int y = minY; y < minY + sizeY; y++)
                        meetRequirement(chunkX, y, chunkZ);
                });
            }
        }
    }

    private int index(int x, int y, int z) {
        return ((x - minX) * sizeY + y - minY) * sizeZ + z - minZ;
    }

    private boolean isInReach(int x, int y, int z) {
        if (x < minX || y < minY || z < minZ || x >= minX + sizeX || y >= minY + sizeY || z >= minZ + sizeZ) return false;
        long dx = distanceToSection(x, origin.getX()), dy = distanceToSection(y, origin.getY()), dz = distanceToSection(z, origin.getZ());
        return x == originX && y == originY && z == originZ || dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    private static int distanceToSection(int section, int block) {
        int min = SectionPos.sectionToBlockCoord(section);
        return Math.max(0, Math.max(min - block, block - (min + SIZE - 1)));
    }

    private void meetRequirement(int x, int y, int z) {
        if (endEarly || !isInReach(x, y, z)) return;
        if (requirements.decrementAndGet(index(x, y, z)) == 0) {
            EXECUTOR.execute(() -> {
                if (endEarly) return;
                int index = index(x, y, z);

                if (averages.get(index) == null) averages.set(index, calculateOrStop(x, y, z));

                if (x >= originX) meetRequirement(x + 1, y, z);
                if (x <= originX) meetRequirement(x - 1, y, z);
                if (y >= originY) meetRequirement(x, y + 1, z);
                if (y <= originY) meetRequirement(x, y - 1, z);
                if (z >= originZ) meetRequirement(x, y, z + 1);
                if (z <= originZ) meetRequirement(x, y, z - 1);

                if (remaining.decrementAndGet() == 0) calculated = true;
            });
        }
    }

    private float[] calculateOrStop(int sectionX, int sectionY, int sectionZ) {
        try {
            return calculate(sectionX, sectionY, sectionZ);
        } catch (Throwable throwable) {
            CreateMissiles.LOGGER.error("Explosion at {} failed to calculate section {}, {}, {}", origin.toShortString(), sectionX, sectionY, sectionZ, throwable);
            return DEAD;
        }
    }

    private float[] calculate(int sectionX, int sectionY, int sectionZ) {
        final PalettedContainer<BlockState> states = snapshot.getSection(sectionX, sectionY, sectionZ);
        final int towardsX = Integer.signum(originX - sectionX), towardsY = Integer.signum(originY - sectionY), towardsZ = Integer.signum(originZ - sectionZ);
        final float[][] neighbours = new float[8][];
        boolean allClear = true, allDead = towardsX != 0 || towardsY != 0 || towardsZ != 0;
        for (int i = 0; i <= Math.abs(towardsX); i++) {
            for (int j = 0; j <= Math.abs(towardsY); j++) {
                for (int k = 0; k <= Math.abs(towardsZ); k++) {
                    if (i == 0 && j == 0 && k == 0) continue;
                    float[] neighbour = averages.get(index(sectionX + i * towardsX, sectionY + j * towardsY, sectionZ + k * towardsZ));
                    allClear &= neighbour == CLEAR;
                    allDead &= neighbour == DEAD;
                    neighbours[i << 2 | j << 1 | k] = neighbour;
                }
            }
        }
        if (allDead) return DEAD;
        if (allClear && states == null) return CLEAR;

        final float[] values = VALUES.get();
        Arrays.fill(values, 0);
        for (int i = 0; i < neighbours.length; i++) {
            if (neighbours[i] == null || neighbours[i] == CLEAR) continue;
            copyBorder(values, neighbours[i], sectionX, sectionY, sectionZ, (i >> 2) * towardsX, (i >> 1 & 1) * towardsY, (i & 1) * towardsZ);
        }

        final int startX = SectionPos.sectionToBlockCoord(sectionX) - origin.getX();
        final int startY = SectionPos.sectionToBlockCoord(sectionY) - origin.getY();
        final int startZ = SectionPos.sectionToBlockCoord(sectionZ) - origin.getZ();
        final int[] orderX = nearestFirst(startX), orderY = nearestFirst(startY), orderZ = nearestFirst(startZ);
        final LongArrayList removeBlocks = new LongArrayList();
        final ThreadLocalRandom random = ThreadLocalRandom.current();

        BlockState lastState = null;
        float hardness = 0;
        boolean alive = false;

        for (int localX : orderX) {
            final int x = startX + localX, stepX = -Integer.signum(x) * STRIDE_X, absX = Math.abs(x);
            for (int localY : orderY) {
                final int y = startY + localY, stepY = -Integer.signum(y) * STRIDE_Y, absY = Math.abs(y);
                for (int localZ : orderZ) {
                    final int z = startZ + localZ, stepZ = -Integer.signum(z) * STRIDE_Z, absZ = Math.abs(z);
                    final double distance = Math.sqrt((double) x * x + (double) y * y + (double) z * z);
                    if (distance > reach && distance > 0) continue;

                    BlockState state = states == null ? null : states.get(localX, localY, localZ);
                    if (state != lastState) {
                        lastState = state;
                        hardness = state == null ? 0 : ExplosionResistanceOverrides.getResistance(state.getBlock());
                    }

                    final int index = valueIndex(localX, localY, localZ);
                    final int layer = Math.max(absX, Math.max(absY, absZ));
                    float previous = 0;
                    if (layer > 0) {
                        if (layer == absX) previous = blend(values, index + stepX, stepY, (float) absY / layer, stepZ, (float) absZ / layer);
                        else if (layer == absY) previous = blend(values, index + stepY, stepX, (float) absX / layer, stepZ, (float) absZ / layer);
                        else previous = blend(values, index + stepZ, stepX, (float) absX / layer, stepY, (float) absY / layer);
                    }
                    final float average = (previous * layer + hardness) / (layer + 1);
                    values[index] = average;

                    if (getPowerLeft(power, average, distance) <= 0) continue;
                    alive = true;
                    if (state == null || state.isAir()) continue;
                    if (getPowerLeft(power * WEAKEST_RAY, average, distance) <= 0
                            && getPowerLeft(getStrongestRay(layer, random), average, distance) <= 0) continue;

                    removeBlocks.add(BlockPos.asLong(origin.getX() + x, origin.getY() + y, origin.getZ() + z));
                }
            }
        }

        if (!removeBlocks.isEmpty()) output.accept(removeBlocks.toLongArray());
        return alive ? withoutBorder(values) : DEAD;
    }

    private static float blend(float[] values, int index, int stepA, float fractionA, int stepB, float fractionB) {
        float near = values[index] * (1 - fractionA) + values[index + stepA] * fractionA;
        float far = values[index + stepB] * (1 - fractionA) + values[index + stepB + stepA] * fractionA;
        return near * (1 - fractionB) + far * fractionB;
    }

    private static int valueIndex(int localX, int localY, int localZ) {
        return (localX + 1) * STRIDE_X + (localY + 1) * STRIDE_Y + localZ + 1;
    }

    private void copyBorder(float[] values, float[] neighbour, int sectionX, int sectionY, int sectionZ, int dx, int dy, int dz) {
        for (int x = borderStart(dx); x <= borderEnd(dx); x++) {
            for (int y = borderStart(dy); y <= borderEnd(dy); y++) {
                for (int z = borderStart(dz); z <= borderEnd(dz); z++) {
                    values[valueIndex(x, y, z)] = neighbour == DEAD
                            ? getDeadAverage(SectionPos.sectionToBlockCoord(sectionX, x), SectionPos.sectionToBlockCoord(sectionY, y), SectionPos.sectionToBlockCoord(sectionZ, z))
                            : neighbour[((x & 15) * SIZE + (y & 15)) * SIZE + (z & 15)];
                }
            }
        }
    }

    private static int borderStart(int direction) {
        return direction > 0 ? SIZE : direction;
    }

    private static int borderEnd(int direction) {
        return direction > 0 ? SIZE : direction < 0 ? -1 : SIZE - 1;
    }

    private float getDeadAverage(int x, int y, int z) {
        double distance = Math.sqrt(origin.distSqr(new BlockPos(x, y, z)));
        return (float) Math.max(0, (power / (distance + 0.3) - HARDNESS_OFFSET - decay) / HARDNESS_MULTIPLIER);
    }

    private static int[] nearestFirst(int start) {
        int[] order = new int[SIZE];
        int count = 0;
        for (int i = Math.max(0, -start); i < SIZE; i++) order[count++] = i;
        for (int i = Math.min(SIZE, -start) - 1; i >= 0; i--) order[count++] = i;
        return order;
    }

    private static float[] withoutBorder(float[] values) {
        float[] section = new float[VOLUME];
        for (int x = 0; x < SIZE; x++)
            for (int y = 0; y < SIZE; y++)
                System.arraycopy(values, valueIndex(x, y, 0), section, (x * SIZE + y) * SIZE, SIZE);
        for (float value : section)
            if (value != 0) return section;
        return CLEAR;
    }

    public boolean isComplete() {
        return calculated;
    }

    public void endEarly() {
        endEarly = true;
    }

    public CompoundTag save() {
        CompoundTag data = new CompoundTag();
        final boolean calculated = this.calculated;
        data.putBoolean("Calculated", calculated);
        if (calculated) return data;

        LongArrayList clear = new LongArrayList(), dead = new LongArrayList(), sections = new LongArrayList();
        ListTag sectionAverages = new ListTag();
        for (int x = minX; x < minX + sizeX; x++) {
            for (int y = minY; y < minY + sizeY; y++) {
                for (int z = minZ; z < minZ + sizeZ; z++) {
                    float[] section = averages.get(index(x, y, z));
                    if (section == null) continue;
                    long pos = SectionPos.asLong(x, y, z);
                    if (section == CLEAR) clear.add(pos);
                    else if (section == DEAD) dead.add(pos);
                    else {
                        int[] bits = new int[VOLUME];
                        Arrays.setAll(bits, i -> Float.floatToIntBits(section[i]));
                        sections.add(pos);
                        sectionAverages.add(new IntArrayTag(bits));
                    }
                }
            }
        }
        data.putLongArray("Clear", clear.toLongArray());
        data.putLongArray("Dead", dead.toLongArray());
        data.putLongArray("Sections", sections.toLongArray());
        data.put("Averages", sectionAverages);
        return data;
    }

    public void load(CompoundTag data) {
        calculated = data.getBoolean("Calculated");
        for (long pos : data.getLongArray("Clear")) loadSection(pos, CLEAR);
        for (long pos : data.getLongArray("Dead")) loadSection(pos, DEAD);

        long[] sections = data.getLongArray("Sections");
        ListTag sectionAverages = data.getList("Averages", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < Math.min(sections.length, sectionAverages.size()); i++) {
            int[] bits = sectionAverages.getIntArray(i);
            if (bits.length != VOLUME) continue;
            float[] section = new float[VOLUME];
            for (int j = 0; j < VOLUME; j++) section[j] = Float.intBitsToFloat(bits[j]);
            loadSection(sections[i], section);
        }
    }

    private void loadSection(long pos, float[] section) {
        int x = SectionPos.x(pos), y = SectionPos.y(pos), z = SectionPos.z(pos);
        if (isInReach(x, y, z)) averages.set(index(x, y, z), section);
    }
}
