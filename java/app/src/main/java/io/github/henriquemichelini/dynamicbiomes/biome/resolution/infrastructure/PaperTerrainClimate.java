package io.github.henriquemichelini.dynamicbiomes.biome.resolution.infrastructure;

import com.destroystokyo.paper.event.server.ServerTickStartEvent;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate.State;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import org.bukkit.HeightMap;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.StructureGrowEvent;

/** A Paper-thread cache and shared scheduler for loaded terrain observations. */
public final class PaperTerrainClimate implements Listener {
    private static final int BAND_HEIGHT = 16;
    private static final int REFRESH_TICKS = 15;
    private static final int FRESH_TICKS = 20;
    private static final int ORDINARY_MAX_AGE_TICKS = 40;
    private static final int MAX_PENDING_COLUMNS = 1024;
    private static final int PLAYER_RESERVED_QUEUE_SLOTS = 256;
    private static final int MAX_CACHED_CHUNKS = 128;
    private static final int MAX_BANDS_PER_COLUMN = 32;
    private static final int MAX_CACHED_BANDS = 8192;

    private final int bandsPerTick;
    private final int playerBandsPerTick;
    private final int oldestBandsPerTick;
    private final Telemetry telemetry;
    private final LinkedHashMap<Column, Work> pending = new LinkedHashMap<>();
    private final LinkedHashMap<Column, Work> pendingPlayers = new LinkedHashMap<>();
    private final LinkedHashMap<Column, Work> rotation = new LinkedHashMap<>();
    private final LinkedHashMap<ChunkKey, CachedChunk> cache = new LinkedHashMap<>(16, 0.75f, true);
    private int cachedBands;
    private long tick;
    private int blockReadsThisTick;
    private int peakBlockReadsPerTick;
    private long totalBlockReads;
    private long maxCompletedWaitTicks;

    public PaperTerrainClimate() {
        this(Telemetry.disabled());
    }

    public PaperTerrainClimate(Telemetry telemetry) {
        this(8, 4, telemetry);
    }

    PaperTerrainClimate(int bandsPerTick, int playerBandsPerTick) {
        this(bandsPerTick, playerBandsPerTick, Telemetry.disabled());
    }

    private PaperTerrainClimate(int bandsPerTick, int playerBandsPerTick, Telemetry telemetry) {
        if (playerBandsPerTick < 1 || playerBandsPerTick >= bandsPerTick) {
            throw new IllegalArgumentException("Terrain work requires room for player checks and the oldest request");
        }
        this.bandsPerTick = bandsPerTick;
        this.playerBandsPerTick = playerBandsPerTick;
        this.oldestBandsPerTick = Math.max(1, (bandsPerTick - playerBandsPerTick) / 2);
        this.telemetry = telemetry;
    }

    public TerrainClimate observe(World world, BlockPosition position, boolean playerCheck) {
        int y = position.y();
        int seaLevel = world.getSeaLevel();
        if (!world.hasSkyLight() || y < world.getMinHeight() || !world.isChunkLoaded(position.x() >> 4, position.z() >> 4)) {
            return new TerrainClimate(y, seaLevel, State.UNKNOWN, OptionalInt.empty());
        }

        int surface = world.getHighestBlockYAt(position.x(), position.z(), HeightMap.MOTION_BLOCKING);
        Column column = new Column(position.world().id(), position.x(), position.z());
        CachedColumn observed = cachedColumn(column, surface, false);
        int depth = surface - y;
        if (depth <= 0) {
            return new TerrainClimate(y, seaLevel, State.OPEN, OptionalInt.empty());
        }
        if (depth < TerrainClimate.MINIMUM_BURIAL_DEPTH) {
            return new TerrainClimate(y, seaLevel, State.SHELTERED, OptionalInt.of(depth));
        }

        CoverProof proof = observed == null ? null : observed.proof;
        if (proof != null && proof.covers(y)) {
            long age = tick - proof.sampledAt;
            if (age >= REFRESH_TICKS) request(column, world, surface, y + 1, playerCheck);
            if (age < (playerCheck ? FRESH_TICKS : ORDINARY_MAX_AGE_TICKS)) {
                return new TerrainClimate(y, seaLevel, proof.classify(y), OptionalInt.of(depth));
            }
        } else {
            request(column, world, surface, y + 1, playerCheck);
        }
        return new TerrainClimate(y, seaLevel, State.PENDING, OptionalInt.of(depth));
    }

    private void request(Column column, World world, int surface, int bottom, boolean playerCheck) {
        Work work = pending.get(column);
        if (work == null) {
            int limit = playerCheck ? MAX_PENDING_COLUMNS : MAX_PENDING_COLUMNS - PLAYER_RESERVED_QUEUE_SLOTS;
            if (pending.size() >= limit) return;
            work = new Work(world, surface, bottom, tick);
            pending.put(column, work);
            rotation.put(column, work);
        } else {
            work.bottom = Math.min(bottom, work.bottom);
        }
        if (playerCheck) pendingPlayers.putIfAbsent(column, work);
    }

    @EventHandler
    public void onTickStart(ServerTickStartEvent event) {
        advance();
    }

    void advance() {
        tick++;
        blockReadsThisTick = 0;
        if (pending.isEmpty()) return;

        long started = telemetry.start(Operation.TERRAIN_BATCH);
        int pendingBefore = pending.size();
        Outcome outcome = Outcome.FAILED;
        try {
            sampleBatch();
            outcome = Outcome.APPLIED;
        } finally {
            telemetry.finish(Operation.TERRAIN_BATCH, started, outcome);
        }
        if (telemetry.shouldLog(Operation.TERRAIN_BATCH)) {
            telemetry.logSample(Operation.TERRAIN_BATCH, outcome,
                "pending_before=" + pendingBefore + " pending_after=" + pending.size()
                    + " band_budget=" + bandsPerTick + " block_reads=" + blockReadsThisTick
                    + " cached_bands=" + cachedBands);
        }
    }

    private void sampleBatch() {
        for (int slot = 0; slot < bandsPerTick && !pending.isEmpty(); slot++) {
            var entry = slot < playerBandsPerTick + oldestBandsPerTick
                ? pending.firstEntry() : rotation.firstEntry();
            if (slot < playerBandsPerTick && !pendingPlayers.isEmpty()) entry = pendingPlayers.firstEntry();
            Column column = entry.getKey();
            Work work = entry.getValue();
            rotation.putLast(column, work);
            sampleNext(column, work);
        }
        peakBlockReadsPerTick = Math.max(peakBlockReadsPerTick, blockReadsThisTick);
        totalBlockReads += blockReadsThisTick;
    }

    private void sampleNext(Column column, Work work) {
        World world = work.world;
        if (!world.isChunkLoaded(column.x >> 4, column.z >> 4)) {
            remove(column);
            return;
        }
        int surface = world.getHighestBlockYAt(column.x, column.z, HeightMap.MOTION_BLOCKING);
        int maxAge = pendingPlayers.containsKey(column) ? FRESH_TICKS : ORDINARY_MAX_AGE_TICKS;
        // A scan may have spent many ticks waiting between bands. Finish with fresh evidence.
        if (work.surface != surface || tick - work.scan.oldestSampledAt >= maxAge) {
            work.surface = surface;
            work.scan = new CoverScan(surface);
        }
        if (surface - work.bottom + 1 < TerrainClimate.MINIMUM_BURIAL_DEPTH) {
            cachedColumn(column, surface, false);
            finish(column, work);
            return;
        }

        CachedColumn observed = cachedColumn(column, surface, true);
        State result = scanCached(observed, work.scan, work.bottom);
        if (result == State.PENDING) {
            sampleBand(column, observed, world, work.scan.nextY >> 4);
            result = scanCached(observed, work.scan, work.bottom);
            if (result == State.PENDING) return;
        }
        observed.proof = new CoverProof(work.scan.nextY + 1, result == State.CAVE, work.scan.oldestSampledAt);
        finish(column, work);
    }

    private CachedColumn cachedColumn(Column column, int surface, boolean create) {
        ChunkKey chunkKey = column.chunk();
        CachedChunk chunk = cache.get(chunkKey);
        CachedColumn cached = chunk == null ? null : chunk.columns.get(column);
        if (cached != null && cached.surface != surface) {
            chunk.columns.remove(column);
            discardBands(chunk, cached.bands.size());
            resetPendingScan(column, surface);
            cached = null;
        }
        if (cached != null || !create) return cached;

        if (chunk == null) {
            chunk = new CachedChunk();
            cache.put(chunkKey, chunk);
            if (cache.size() > MAX_CACHED_CHUNKS) evictOldestChunk();
        }
        cached = new CachedColumn(surface);
        chunk.columns.put(column, cached);
        return cached;
    }

    private State scanCached(CachedColumn column, CoverScan scan, int bottom) {
        while (scan.nextY >= bottom) {
            int bandIndex = scan.nextY >> 4;
            Band band = column.bands.get(bandIndex);
            if (band == null || tick - band.sampledAt >= REFRESH_TICKS) return State.PENDING;
            scan.oldestSampledAt = Math.min(scan.oldestSampledAt, band.sampledAt);
            int bandBottom = Math.max(bandIndex << 4, bottom);
            if (band.mask == 0) {
                scan.consecutive = 0;
                scan.nextY = bandBottom - 1;
                continue;
            }
            while (scan.nextY >= bandBottom) {
                boolean solid = (band.mask & (1 << (scan.nextY & (BAND_HEIGHT - 1)))) != 0;
                scan.consecutive = solid ? scan.consecutive + 1 : 0;
                scan.nextY--;
                if (scan.consecutive >= TerrainClimate.SUBSTANTIAL_COVER_HEIGHT) return State.CAVE;
            }
        }
        return State.SHELTERED;
    }

    private void sampleBand(Column column, CachedColumn observed, World world, int bandIndex) {
        int bandBase = bandIndex << 4;
        int mask = 0;
        int lower = Math.max(world.getMinHeight(), bandBase);
        int upper = Math.min(world.getMaxHeight(), bandBase + BAND_HEIGHT);
        for (int y = lower; y < upper; y++) {
            if (world.getBlockData(column.x, y, column.z).isOccluding()) mask |= 1 << (y - bandBase);
            blockReadsThisTick++;
        }
        CachedChunk chunk = cache.get(column.chunk());
        if (observed.bands.put(bandIndex, new Band(mask, tick)) == null) {
            chunk.bandCount++;
            cachedBands++;
            if (observed.bands.size() > MAX_BANDS_PER_COLUMN) {
                observed.bands.pollFirstEntry();
                discardBands(chunk, 1);
            }
            if (cachedBands > MAX_CACHED_BANDS) evictOldestChunk();
        }
    }

    private void discardBands(CachedChunk chunk, int count) {
        chunk.bandCount -= count;
        cachedBands -= count;
    }

    private void evictOldestChunk() {
        discardChunk(cache.pollFirstEntry().getValue());
    }

    private void discardChunk(CachedChunk chunk) {
        cachedBands -= chunk.bandCount;
        chunk.columns.forEach((column, cached) -> resetPendingScan(column, cached.surface));
    }

    private void resetPendingScan(Column column, int surface) {
        Work work = pending.get(column);
        if (work != null) {
            work.surface = surface;
            work.scan = new CoverScan(surface);
        }
    }

    private void finish(Column column, Work work) {
        maxCompletedWaitTicks = Math.max(maxCompletedWaitTicks, tick - work.enqueuedAt);
        remove(column);
    }

    private void remove(Column column) {
        pending.remove(column);
        pendingPlayers.remove(column);
        rotation.remove(column);
    }

    public Diagnostics diagnostics() {
        var oldest = pending.firstEntry();
        long oldestPendingTicks = oldest == null ? 0 : tick - oldest.getValue().enqueuedAt;
        return new Diagnostics(peakBlockReadsPerTick, totalBlockReads, pending.size(), oldestPendingTicks,
            maxCompletedWaitTicks, cachedBands);
    }

    public record Diagnostics(
        int peakBlockReadsPerTick, long totalBlockReads, int pendingColumns, long oldestPendingTicks,
        long maxCompletedWaitTicks, int cachedBands
    ) {}

    void invalidate(World world, int x, int y, int z) {
        Column column = new Column(world.getUID(), x, z);
        var chunk = cache.get(column.chunk());
        CachedColumn cached = chunk == null ? null : chunk.columns.get(column);
        if (cached != null) {
            if (cached.bands.remove(y >> 4) != null) discardBands(chunk, 1);
            if (cached.proof != null && y >= cached.proof.bottom && y <= cached.surface) cached.proof = null;
        }
        Work work = pending.get(column);
        if (work != null && y > work.scan.nextY) work.scan = new CoverScan(work.surface);
    }

    private void invalidate(Block block) {
        invalidate(block.getWorld(), block.getX(), block.getY(), block.getZ());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (event instanceof BlockMultiPlaceEvent multiple) {
            multiple.getReplacedBlockStates().forEach(state -> invalidate(state.getBlock()));
        } else {
            invalidate(event.getBlockPlaced());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        invalidate(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplosion(BlockExplodeEvent event) {
        invalidate(event.getBlock());
        event.blockList().forEach(this::invalidate);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplosion(EntityExplodeEvent event) {
        event.blockList().forEach(this::invalidate);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        invalidateMoved(event.getBlock(), event.getDirection());
        event.getBlocks().forEach(block -> invalidateMoved(block, event.getDirection()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        invalidateMoved(event.getBlock(), event.getDirection().getOppositeFace());
        event.getBlocks().forEach(block -> invalidateMoved(block, event.getDirection()));
    }

    private void invalidateMoved(Block block, BlockFace direction) {
        invalidate(block);
        invalidate(block.getWorld(), block.getX() + direction.getModX(),
            block.getY() + direction.getModY(), block.getZ() + direction.getModZ());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        invalidate(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        invalidate(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        invalidate(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFade(BlockFadeEvent event) {
        invalidate(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGrow(BlockGrowEvent event) {
        invalidate(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStructureGrow(StructureGrowEvent event) {
        event.getBlocks().forEach(state -> invalidate(state.getBlock()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent event) {
        ChunkKey key = new ChunkKey(event.getWorld().getUID(), event.getChunk().getX(), event.getChunk().getZ());
        var chunk = cache.remove(key);
        if (chunk != null) discardChunk(chunk);
    }

    private record ChunkKey(UUID world, int x, int z) {}
    private record Band(int mask, long sampledAt) {}

    private record CoverProof(int bottom, boolean cave, long sampledAt) {
        private boolean covers(int y) {
            return cave || y >= bottom - 1;
        }

        private State classify(int y) {
            return cave && y < bottom ? State.CAVE : State.SHELTERED;
        }
    }

    private static final class CachedChunk {
        private final Map<Column, CachedColumn> columns = new HashMap<>();
        private int bandCount;
    }

    private static final class CachedColumn {
        private final int surface;
        private final LinkedHashMap<Integer, Band> bands = new LinkedHashMap<>(8, 0.75f, true);
        private CoverProof proof;

        private CachedColumn(int surface) {
            this.surface = surface;
        }
    }

    private record Column(UUID world, int x, int z) {
        private ChunkKey chunk() {
            return new ChunkKey(world, x >> 4, z >> 4);
        }
    }

    private static final class CoverScan {
        private int nextY;
        private int consecutive;
        private long oldestSampledAt = Long.MAX_VALUE;

        private CoverScan(int surface) {
            nextY = surface;
        }
    }

    private static final class Work {
        private final World world;
        private final long enqueuedAt;
        private int surface;
        private int bottom;
        private CoverScan scan;

        private Work(World world, int surface, int bottom, long enqueuedAt) {
            this.world = world;
            this.surface = surface;
            this.bottom = bottom;
            this.scan = new CoverScan(surface);
            this.enqueuedAt = enqueuedAt;
        }
    }
}
