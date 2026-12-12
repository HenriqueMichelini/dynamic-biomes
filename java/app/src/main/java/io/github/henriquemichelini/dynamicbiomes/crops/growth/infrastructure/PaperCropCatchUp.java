package io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.destroystokyo.paper.event.server.ServerTickStartEvent;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeClimateQuery;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropGrowthService;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropCatchUpClock;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropCatchUpGrowth;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure.PaperCropDiscovery.ChunkKey;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.infrastructure.PaperCropMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.bukkit.Chunk;
import org.bukkit.GameRule;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Ageable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;

/** Owns one server-wide, in-memory scheduler. All events and block access run on the Paper thread. */
public final class PaperCropCatchUp implements Listener {
    private static final int CHECKS_PER_TURN = 8;
    private static final int CHECKS_PER_TICK = 16;
    private static final long WORK_NANOS = 1_000_000;
    private static final int UNLOAD_CHECKS_PER_TICK = 256;
    private static final long UNLOAD_NANOS = 15_000_000;
    private static final int MAX_ABSENT = 8192;
    private static final int MAX_QUEUED = 4096;
    private static final int MAX_HISTORIES = 16;

    private final Server server;
    private final int maxActiveTicks;
    private final List<SeasonId> seasons;
    private final CurrentSeasonQuery seasonQuery;
    private final BiomeClimateQuery calmClimate;
    private final CropGrowthService growthService;
    private final CropCatchUpGrowth estimate = new CropCatchUpGrowth(Math::random);
    private final PaperCropDiscovery discovery = new PaperCropDiscovery();
    private final Map<World, PaperCropGrowingConditions> growingConditions = new HashMap<>();
    private final Map<World, WorldHistory> history = new HashMap<>();
    private final Map<ChunkKey, Absence> absent = new HashMap<>();
    private final LinkedHashMap<ChunkKey, Visit> queue = new LinkedHashMap<>();
    private int absentCrops;
    private int queuedCrops;
    private long tick;
    private boolean activeTickInProgress;
    private boolean stopped;
    private int unloadChecks;
    private long unloadNanos;
    private long evaluated;
    private long advanced;
    private long skipped;
    private long capacitySkipped;

    public PaperCropCatchUp(
        Server server, int maxActiveTicks, List<SeasonId> seasons, CurrentSeasonQuery seasonQuery,
        BiomeClimateQuery calmClimate, CropGrowthService growthService
    ) {
        this.server = server;
        this.maxActiveTicks = maxActiveTicks;
        this.seasons = seasons;
        this.seasonQuery = seasonQuery;
        this.calmClimate = calmClimate;
        this.growthService = growthService;
        server.getWorlds().forEach(this::discoverExisting);
    }

    private void discoverExisting(World world) {
        growingConditions.put(world, new PaperCropGrowingConditions(server, world));
        for (Chunk chunk : world.getLoadedChunks()) discovery.schedule(ChunkKey.of(chunk));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldLoad(WorldLoadEvent event) {
        discoverExisting(event.getWorld());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWorldUnload(WorldUnloadEvent event) {
        World world = event.getWorld();
        discovery.removeWorld(world);
        history.remove(world);
        growingConditions.remove(world);
        absent.entrySet().removeIf(entry -> {
            if (entry.getKey().world() != world) return false;
            int count = entry.getValue().crops().size();
            absentCrops -= count;
            skipped += count;
            return true;
        });
        queue.keySet().stream().filter(key -> key.world() == world).toList().forEach(this::discardVisit);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent event) {
        ChunkKey key = ChunkKey.of(event.getChunk());
        Set<Long> positions = discovery.finish(key);
        discardVisit(key);
        if (positions.isEmpty() || !event.isSaveChunk() || !key.loaded()) return;
        if (absent.containsKey(key)) return;
        WorldHistory worldHistory = history.get(key.world());
        if (worldHistory == null && history.size() >= MAX_HISTORIES) {
            skipAtCapacity(positions.size());
            return;
        }
        var crops = confirmAtUnload(key, positions);
        if (crops.isEmpty()) return;
        if (worldHistory == null) {
            worldHistory = new WorldHistory(new CropCatchUpClock(maxActiveTicks, seasons.size()));
            history.put(key.world(), worldHistory);
        }
        worldHistory.absences++;
        absent.put(key, new Absence(worldHistory.clock.mark(), crops));
        absentCrops += crops.size();
    }

    private LinkedHashMap<Long, Observation> confirmAtUnload(ChunkKey key, Set<Long> positions) {
        var crops = new LinkedHashMap<Long, Observation>();
        long start = System.nanoTime();
        long deadline = start + Math.max(0, UNLOAD_NANOS - unloadNanos);
        int unexamined = positions.size();
        var neighborhood = new PaperCropGrowingConditions.FarmlandNeighborhood(key.world());
        PaperCropGrowingConditions conditions = null;
        for (long position : positions) {
            if (absentCrops + crops.size() >= MAX_ABSENT || unloadChecks >= UNLOAD_CHECKS_PER_TICK
                || System.nanoTime() >= deadline) {
                skipAtCapacity(unexamined);
                break;
            }
            unexamined--;
            unloadChecks++;
            Block block = key.block(position);
            CropKind crop = PaperCropMaterialMapper.growthCropKindFor(block.getType()).orElse(null);
            if (crop == null || !(block.getBlockData() instanceof Ageable data)
                || !PaperCropGrowingConditions.eligible(block, crop, data)) continue;

            if (conditions == null) {
                conditions = growingConditions.computeIfAbsent(key.world(), world -> new PaperCropGrowingConditions(server, world));
            }
            double vanillaChance = conditions.growthChance(block, crop, data.getMaterial(), neighborhood);
            if (vanillaChance > 0.0) {
                crops.put(position, new Observation(crop, data, vanillaChance, calmBiome(block)));
            }
        }
        unloadNanos += System.nanoTime() - start;
        return crops;
    }

    private Optional<BiomeContext> calmBiome(Block block) {
        try {
            return Optional.of(calmClimate.resolveClimate(new BlockPosition(
                new WorldReference(block.getWorld().getUID()), block.getX(), block.getY(), block.getZ()
            )));
        } catch (UnsupportedBiomeException unsupported) {
            return Optional.empty();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        ChunkKey key = ChunkKey.of(event.getChunk());
        discovery.schedule(key);
        Absence absence = absent.remove(key);
        if (absence == null) return;

        WorldHistory worldHistory = history.get(key.world());
        long[] credit = worldHistory.clock.since(absence.start(), activeTickInProgress && worldHistory.sampledTick == tick);
        if (--worldHistory.absences == 0) history.remove(key.world());
        var crops = absence.crops();
        absentCrops -= crops.size();
        boolean hasCredit = false;
        for (long selections : credit) hasCredit |= selections > 0;
        if (!hasCredit) {
            skipped += crops.size();
            return;
        }
        int admitted = Math.min(crops.size(), MAX_QUEUED - queuedCrops);
        skipAtCapacity(crops.size() - admitted);
        while (crops.size() > admitted) crops.pollLastEntry();
        if (admitted == 0) return;

        queue.put(key, new Visit(credit, crops));
        queuedCrops += admitted;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTickStart(ServerTickStartEvent event) {
        tick++;
        unloadChecks = 0;
        unloadNanos = 0;
        var manager = server.getServerTickManager();
        // Paper dispatches this event before advancing the tick manager and omits it while paused empty.
        activeTickInProgress = !manager.isFrozen() || manager.getFrozenTicksToRun() > 0;
        if (!activeTickInProgress || history.isEmpty()) return;
        int season = seasons.indexOf(seasonQuery.currentSeason());
        history.forEach((world, worldHistory) -> {
            int speed = Math.max(0, world.getGameRuleValue(GameRule.RANDOM_TICK_SPEED));
            worldHistory.clock.tick(season, speed);
            worldHistory.sampledTick = tick;
        });
    }

    @EventHandler
    public void onTickEnd(ServerTickEndEvent event) {
        if (!activeTickInProgress) return;
        activeTickInProgress = false;
        long deadline = System.nanoTime() + WORK_NANOS;
        catchUp(deadline);
        if (!stopped) discovery.discover(deadline);
    }

    private void catchUp(long deadline) {
        int checks = 0;
        while (!stopped && checks < CHECKS_PER_TICK && System.nanoTime() < deadline) {
            var entry = queue.firstEntry();
            if (entry == null) return;
            ChunkKey key = entry.getKey();
            Visit visit = entry.getValue();
            if (!key.loaded()) {
                discardVisit(key);
                continue;
            }
            int turnLimit = Math.min(CHECKS_PER_TICK, checks + CHECKS_PER_TURN);
            while (!visit.crops.isEmpty() && checks < turnLimit && System.nanoTime() < deadline) {
                var next = visit.crops.pollFirstEntry();
                visit.currentPosition = next.getKey();
                visit.current = next.getValue();
                queuedCrops--;
                checks++;
                evaluated++;
                if (apply(key, visit)) advanced++;
                else skipped++;
                visit.current = null;
                if (queue.get(key) != visit) break;
            }
            if (queue.get(key) != visit) continue;
            if (visit.crops.isEmpty()) queue.remove(key);
            else queue.putLast(key, visit);
        }
    }

    private boolean apply(ChunkKey key, Visit visit) {
        Observation crop = visit.current;
        if (crop.invalidated) return false;
        Block block = key.block(visit.currentPosition);
        if (!current(block, crop)) return false;

        int originalAge = crop.data.getAge();
        int targetAge = originalAge;
        int maxAge = crop.data.getMaximumAge();
        for (int season = 0; season < seasons.size() && targetAge < maxAge; season++) {
            if (visit.credit[season] == 0) continue;
            double chance = growthService.catchUpAdvanceChance(crop.biome, crop.kind, seasons.get(season));
            targetAge += estimate.stages(maxAge - targetAge, visit.credit[season], crop.vanillaChance * chance);
        }
        if (targetAge == originalAge) return false;

        BlockState proposed = block.getState();
        Ageable aged = (Ageable) crop.data.clone();
        aged.setAge(targetAge);
        proposed.setBlockData(aged);
        var event = new CropCatchUpGrowEvent(block, proposed);
        if (!event.callEvent() || stopped || queue.get(key) != visit || crop.invalidated
            || !key.loaded() || !current(block, crop)) {
            return false;
        }

        // Protection listeners can cancel or reduce the age. Preserve material and attachment.
        if (!(proposed.getBlockData() instanceof Ageable approved) || approved.getMaterial() != aged.getMaterial()
            || approved.getAge() <= originalAge || approved.getAge() > targetAge) return false;
        aged.setAge(approved.getAge());
        block.setBlockData(aged, false);
        discovery.observe(block, aged);
        return true;
    }

    private static boolean current(Block block, Observation crop) {
        return crop.data.equals(block.getBlockData()) && PaperCropGrowingConditions.eligible(block, crop.kind, crop.data);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!event.canBuild()) return;
        Block block = event.getBlockPlaced();
        invalidate(block);
        if (PaperCropMaterialMapper.growthCropKindFor(block.getType()).isPresent()
            && block.getBlockData() instanceof Ageable age) discovery.observe(block, age);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockGrow(BlockGrowEvent event) {
        if (event instanceof CropCatchUpGrowEvent) return;
        Block block = event.getBlock();
        if (PaperCropMaterialMapper.growthCropKindFor(block.getType()).isEmpty()) return;
        if (!event.isCancelled() && event.getNewState().getBlockData() instanceof Ageable proposed) {
            invalidate(block);
            discovery.observe(block, proposed);
        } else if (block.getBlockData() instanceof Ageable data) {
            discovery.observe(block, data);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        invalidate(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        Block block = event.getBlock();
        invalidate(block);
        if (PaperCropMaterialMapper.growthCropKindFor(event.getTo()).isPresent()
            && event.getBlockData() instanceof Ageable age) discovery.observe(block, age);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHarvest(PlayerHarvestBlockEvent event) {
        Block block = event.getHarvestedBlock();
        invalidate(block);
        // Picking berries resets the bush to an immature age after the event.
        if (block.getType() == Material.SWEET_BERRY_BUSH) discovery.remember(block);
    }

    private void invalidate(Block block) {
        discovery.forget(block);
        Visit visit = queue.get(ChunkKey.of(block));
        if (visit == null) return;
        long position = CropBlockKey.of(block);
        Observation crop = visit.current != null && visit.currentPosition == position
            ? visit.current : visit.crops.get(position);
        if (crop != null) crop.invalidated = true;
    }

    private void discardVisit(ChunkKey key) {
        Visit visit = queue.remove(key);
        if (visit == null) return;
        queuedCrops -= visit.crops.size();
        skipped += visit.crops.size();
    }

    private void skipAtCapacity(int count) {
        capacitySkipped += count;
        skipped += count;
    }

    public void stop() {
        stopped = true;
        absent.clear();
        queue.clear();
        history.clear();
        growingConditions.clear();
        discovery.clear();
        absentCrops = 0;
        queuedCrops = 0;
    }

    public String diagnostics() {
        return "Crop catch-up enabled, evaluated=%d, advanced=%d, skipped=%d, queued=%d, capacity-skipped=%d, discovery-scans-skipped=%d"
            .formatted(evaluated, advanced, skipped + discovery.capacitySkipped(), queuedCrops,
                capacitySkipped + discovery.capacitySkipped(), discovery.scansSkipped());
    }

    private static final class WorldHistory {
        private final CropCatchUpClock clock;
        private int absences;
        private long sampledTick;

        private WorldHistory(CropCatchUpClock clock) {
            this.clock = clock;
        }
    }

    private record Absence(CropCatchUpClock.Mark start, LinkedHashMap<Long, Observation> crops) {}

    private static final class Observation {
        private final CropKind kind;
        private final Ageable data;
        private final double vanillaChance;
        private final Optional<BiomeContext> biome;
        private boolean invalidated;

        private Observation(CropKind kind, Ageable data, double vanillaChance, Optional<BiomeContext> biome) {
            this.kind = kind;
            this.data = data;
            this.vanillaChance = vanillaChance;
            this.biome = biome;
        }
    }

    private static final class Visit {
        private final long[] credit;
        private final LinkedHashMap<Long, Observation> crops;
        private long currentPosition;
        private Observation current;

        private Visit(long[] credit, LinkedHashMap<Long, Observation> crops) {
            this.credit = credit;
            this.crops = crops;
        }
    }
}
