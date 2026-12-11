package io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.crops.identity.infrastructure.PaperCropMaterialMapper;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;

/** Finds loaded crops before an unload can make their blocks unavailable. */
final class PaperCropDiscovery {
    private static final int MAX_SCANS = 8192;
    private static final int MAX_RECORDS = 8192;
    private static final int MAX_PER_CHUNK = 256;
    private static final int READS_PER_TICK = 512;
    private static final int READS_PER_TURN = 128;

    private final LinkedHashMap<ChunkKey, Scan> surface = new LinkedHashMap<>();
    private final LinkedHashMap<ChunkKey, Scan> belowSurface = new LinkedHashMap<>();
    private final Map<ChunkKey, Set<Long>> observed = new HashMap<>();
    private int retained;
    private int surfaceTurns;
    private long capacitySkipped;
    private long scansSkipped;

    void schedule(ChunkKey key) {
        if (surface.containsKey(key) || belowSurface.containsKey(key)) return;
        if (surface.size() + belowSurface.size() >= MAX_SCANS) {
            scansSkipped++;
            return;
        }
        surface.put(key, new Scan());
    }

    int discover(long deadline) {
        int remaining = READS_PER_TICK;
        while (remaining > 0 && System.nanoTime() < deadline) {
            boolean sampleBelow = surface.isEmpty() || (!belowSurface.isEmpty() && surfaceTurns == 3);
            var queue = sampleBelow ? belowSurface : surface;
            var next = queue.pollFirstEntry();
            if (next == null) break;
            if (sampleBelow) surfaceTurns = 0;
            else if (surfaceTurns < 3) surfaceTurns++;
            ChunkKey key = next.getKey();
            if (!key.loaded()) {
                remaining--;
                continue;
            }
            Scan scan = next.getValue();
            int work = 0;
            while (work < READS_PER_TURN && remaining > 0 && scan.column < 256 && System.nanoTime() < deadline) {
                scan.step(key);
                remaining--;
                work++;
            }
            if (scan.column < 256) {
                queue.put(key, scan);
            } else if (scan.depth == 0 && scan.maxDepth > 0) {
                scan.below();
                belowSurface.put(key, scan);
            }
        }
        return READS_PER_TICK - remaining;
    }

    void observe(Block block, Ageable crop) {
        if (crop.getAge() < crop.getMaximumAge()) remember(block);
    }

    void remember(Block block) {
        ChunkKey chunk = ChunkKey.of(block);
        Set<Long> positions = observed.get(chunk);
        long position = block.getBlockKey();
        if (positions != null && positions.contains(position)) return;
        if (retained == MAX_RECORDS || (positions != null && positions.size() == MAX_PER_CHUNK)) {
            capacitySkipped++;
            return;
        }
        observed.computeIfAbsent(chunk, ignored -> new LinkedHashSet<>()).add(position);
        retained++;
    }

    void forget(Block block) {
        ChunkKey key = ChunkKey.of(block);
        Set<Long> positions = observed.get(key);
        if (positions != null && positions.remove(block.getBlockKey())) {
            retained--;
            if (positions.isEmpty()) observed.remove(key);
        }
    }

    Set<Long> finish(ChunkKey key) {
        surface.remove(key);
        belowSurface.remove(key);
        Set<Long> positions = observed.remove(key);
        if (positions == null) return Set.of();
        retained -= positions.size();
        return positions;
    }

    void removeWorld(World world) {
        surface.keySet().removeIf(key -> key.world() == world);
        belowSurface.keySet().removeIf(key -> key.world() == world);
        observed.entrySet().removeIf(entry -> {
            if (entry.getKey().world() != world) return false;
            retained -= entry.getValue().size();
            return true;
        });
    }

    void clear() {
        surface.clear();
        belowSurface.clear();
        observed.clear();
        retained = 0;
    }

    long capacitySkipped() {
        return capacitySkipped;
    }

    long scansSkipped() {
        return scansSkipped;
    }

    int pendingScans() {
        return surface.size() + belowSurface.size();
    }

    int retainedCrops() {
        return retained;
    }

    private final class Scan {
        private int[] surfaceY;
        private int column;
        private int depth;
        private int maxDepth;
        private boolean heightRead;

        private void step(ChunkKey key) {
            World world = key.world();
            int x = (key.x() << 4) + (column & 15);
            int z = (key.z() << 4) + (column >> 4);
            if (depth == 0 && !heightRead) {
                if (surfaceY == null) surfaceY = new int[256];
                int height = world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
                surfaceY[column] = height;
                maxDepth = Math.max(maxDepth, height - world.getMinHeight());
                heightRead = true;
                return;
            }

            int y = surfaceY[column] - depth;
            if (y >= world.getMinHeight()) {
                Block block = world.getBlockAt(x, y, z);
                if (PaperCropMaterialMapper.growthCropKindFor(block.getType()).isPresent()
                    && block.getBlockData() instanceof Ageable age) {
                    observe(block, age);
                }
            }
            heightRead = false;
            column++;
            if (column == 256 && depth > 0 && depth < maxDepth) below();
        }

        private void below() {
            depth++;
            column = 0;
        }
    }

    record ChunkKey(World world, int x, int z) {
        static ChunkKey of(Chunk chunk) {
            return new ChunkKey(chunk.getWorld(), chunk.getX(), chunk.getZ());
        }

        static ChunkKey of(Block block) {
            return new ChunkKey(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
        }

        boolean loaded() {
            return world.isChunkLoaded(x, z);
        }

        Block block(long position) {
            return world.getBlockAt(Block.getBlockKeyX(position), Block.getBlockKeyY(position), Block.getBlockKeyZ(position));
        }
    }
}
