package io.github.henriquemichelini.dynamicbiomes.biome.resolution.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate.State;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import org.bukkit.HeightMap;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.junit.jupiter.api.Test;

class PaperTerrainClimateTest {
    private static final WorldReference WORLD = new WorldReference(new UUID(0, 1));

    @Test
    void recordsOneTelemetryMeasurementForAWholeNonemptyBatch() {
        AtomicLong clock = new AtomicLong();
        Telemetry telemetry = new Telemetry(() -> clock.addAndGet(100), Logger.getAnonymousLogger());
        telemetry.configure(true, false);
        TerrainWorld terrain = new TerrainWorld();
        terrain.cap(0, -4, 3);
        PaperTerrainClimate climate = new PaperTerrainClimate(telemetry);

        climate.advance();
        assertEquals(State.PENDING, observe(climate, terrain, 0, -9, false).state());
        climate.advance();
        climate.advance();

        var measurement = telemetry.snapshot().measurements().stream()
            .filter(candidate -> candidate.operation() == Operation.TERRAIN_BATCH)
            .findFirst().orElseThrow();
        assertEquals(1, measurement.total());
        assertEquals(1L, measurement.outcomes().get(Outcome.APPLIED));
        assertEquals(1, measurement.timingSamples());
        assertEquals(32, terrain.blockReads);
        assertEquals(State.CAVE, observe(climate, terrain, 0, -9, false).state());
    }

    @Test
    void depthUsesExactYAndCoverSpansNegativeBandBoundary() {
        TerrainWorld terrain = new TerrainWorld();
        terrain.cap(0, -4, 3);
        PaperTerrainClimate climate = new PaperTerrainClimate(8, 4);

        assertEquals(State.SHELTERED, observe(climate, terrain, 0, -8, false).state());
        assertEquals(State.PENDING, observe(climate, terrain, 0, -9, false).state());
        assertEquals(0, terrain.blockReads);
        climate.advance();

        TerrainClimate result = observe(climate, terrain, 0, -9, false);
        assertEquals(State.CAVE, result.state());
        assertEquals(12, result.burialDepth().orElseThrow());
        assertEquals(State.CAVE, observe(climate, terrain, 0, -15, false).state());
        assertEquals(State.SHELTERED, observe(climate, terrain, 0, -8, false).state());
        assertEquals(32, terrain.blockReads);
    }

    @Test
    void thinRoofAndOpenShaftNeverQualify() {
        TerrainWorld terrain = new TerrainWorld();
        terrain.cap(0, 39, 39);
        PaperTerrainClimate climate = new PaperTerrainClimate(8, 4);

        assertEquals(State.OPEN, observe(climate, terrain, 1, -5, false).state());
        assertEquals(State.PENDING, observe(climate, terrain, 0, -5, false).state());
        climate.advance();
        assertEquals(State.SHELTERED, observe(climate, terrain, 0, -5, false).state());

        terrain.remove(0, 39);
        assertEquals(State.OPEN, observe(climate, terrain, 0, -5, false).state());
    }

    @Test
    void changedCoverIsPendingEvenWhenHeightDoesNotChange() {
        TerrainWorld terrain = new TerrainWorld();
        terrain.cap(0, 8, 15);
        PaperTerrainClimate climate = new PaperTerrainClimate(8, 4);
        observe(climate, terrain, 0, 0, false);
        climate.advance();
        assertEquals(State.CAVE, observe(climate, terrain, 0, 0, false).state());

        terrain.remove(0, 12);
        climate.invalidate(terrain.world, 0, 12, 0);
        assertEquals(State.PENDING, observe(climate, terrain, 0, 0, true).state());
        climate.advance();
        assertEquals(State.SHELTERED, observe(climate, terrain, 0, 0, true).state());
    }

    @Test
    void budgetsReservePlayerWorkAndOldestWorkWhileAllowingUnusedCapacityToMove() {
        TerrainWorld terrain = new TerrainWorld();
        PaperTerrainClimate climate = new PaperTerrainClimate(4, 2);
        for (int x = 0; x < 8; x++) {
            terrain.cap(x, 8, 15);
            assertEquals(State.PENDING, observe(climate, terrain, x, 0, x >= 5).state());
        }
        observe(climate, terrain, 0, 0, false);
        assertEquals(8, climate.diagnostics().pendingColumns());

        climate.advance();
        assertEquals(64, climate.diagnostics().peakBlockReadsPerTick());
        assertEquals(State.CAVE, observe(climate, terrain, 0, 0, false).state());
        assertEquals(State.CAVE, observe(climate, terrain, 1, 0, false).state());
        assertEquals(State.CAVE, observe(climate, terrain, 5, 0, true).state());
        assertEquals(State.CAVE, observe(climate, terrain, 6, 0, true).state());
        assertEquals(State.PENDING, observe(climate, terrain, 7, 0, true).state());
        climate.advance();

        assertEquals(0, climate.diagnostics().pendingColumns());
        assertEquals(128, climate.diagnostics().totalBlockReads());
        assertTrue(climate.diagnostics().maxCompletedWaitTicks() >= 2);
    }

    @Test
    void staleCoverRefreshesOnlyOnDemandAndUnloadedTerrainIsNeverRead() {
        TerrainWorld terrain = new TerrainWorld();
        terrain.cap(0, 8, 15);
        PaperTerrainClimate climate = new PaperTerrainClimate(8, 4);
        observe(climate, terrain, 0, 0, false);
        climate.advance();
        assertEquals(State.CAVE, observe(climate, terrain, 0, 0, false).state());

        for (int tick = 0; tick < 20; tick++) {
            climate.advance();
        }
        assertEquals(16, terrain.blockReads);
        assertEquals(State.CAVE, observe(climate, terrain, 0, 0, false).state());
        assertEquals(State.PENDING, observe(climate, terrain, 0, 0, true).state());
        assertEquals(1, climate.diagnostics().pendingColumns());
        terrain.loaded = false;
        assertEquals(State.UNKNOWN, observe(climate, terrain, 0, 0, true).state());
        climate.advance();
        assertEquals(16, terrain.blockReads);
        assertEquals(0, climate.diagnostics().pendingColumns());
    }

    @Test
    void deepPartialScanResumesUnderTheTickCap() {
        TerrainWorld terrain = new TerrainWorld();
        terrain.cap(0, 200, 200);
        terrain.cap(0, -55, -48);
        PaperTerrainClimate climate = new PaperTerrainClimate(2, 1);

        assertEquals(State.PENDING, observe(climate, terrain, 0, -60, true).state());
        for (int tick = 0; tick < 8; tick++) {
            climate.advance();
            assertEquals(State.PENDING, observe(climate, terrain, 0, -60, true).state());
        }
        climate.advance();

        assertEquals(State.CAVE, observe(climate, terrain, 0, -60, true).state());
        assertEquals(32, climate.diagnostics().peakBlockReadsPerTick());
        assertEquals(9, climate.diagnostics().maxCompletedWaitTicks());
    }

    @Test
    void ordinaryDeepScansBecomeUsableWhileBackloggedCallersKeepPolling() {
        TerrainWorld terrain = new TerrainWorld();
        PaperTerrainClimate climate = new PaperTerrainClimate();
        int columns = 192;
        int drainLimitTicks = 600;
        boolean[] resolved = new boolean[columns];
        for (int x = 0; x < columns; x++) {
            terrain.cap(x, 200, 200);
            terrain.cap(x, -55, -48);
            assertEquals(State.PENDING, observe(climate, terrain, x, -60, false).state());
        }

        int remaining = columns;
        for (int tick = 0; tick < drainLimitTicks && remaining > 0; tick++) {
            climate.advance();
            for (int x = 0; x < columns; x++) {
                if (resolved[x]) continue;
                State state = observe(climate, terrain, x, -60, false).state();
                if (state == State.PENDING) continue;
                assertEquals(State.CAVE, state);
                resolved[x] = true;
                remaining--;
            }
        }

        assertEquals(0, remaining, "every caller must receive usable cover evidence after arrivals stop");
        // Deep refreshes also share the fixed read budget.
        for (int tick = 0; tick < drainLimitTicks && climate.diagnostics().pendingColumns() > 0; tick++) {
            climate.advance();
        }
        assertEquals(0, climate.diagnostics().pendingColumns(), "queued refreshes must drain once callers resolve");
        assertEquals(128, climate.diagnostics().peakBlockReadsPerTick());
    }

    @Test
    void deepOrdinaryScanCanUseItsOwnFreshnessWindow() {
        TerrainWorld terrain = new TerrainWorld();
        terrain.minHeight = -1504;
        terrain.maxHeight = 2032;
        terrain.cap(0, 1999, 1999);
        PaperTerrainClimate climate = new PaperTerrainClimate();

        for (int tick = 0; tick < 25; tick++) {
            assertEquals(State.PENDING, observe(climate, terrain, 0, -1201, false).state());
            climate.advance();
        }

        assertEquals(State.SHELTERED, observe(climate, terrain, 0, -1201, false).state());
        assertEquals(128, climate.diagnostics().peakBlockReadsPerTick());
    }

    private static TerrainClimate observe(PaperTerrainClimate climate, TerrainWorld terrain, int x, int y, boolean player) {
        return climate.observe(terrain.world, new BlockPosition(WORLD, x, y, 0), player);
    }

    private static final class TerrainWorld {
        private final Map<Integer, Map<Integer, Boolean>> columns = new HashMap<>();
        private int blockReads;
        private int minHeight = -64;
        private int maxHeight = 320;
        private boolean loaded = true;
        private final World world = (World) Proxy.newProxyInstance(
            World.class.getClassLoader(), new Class<?>[] { World.class }, (proxy, method, args) -> switch (method.getName()) {
                case "getUID" -> WORLD.id();
                case "getSeaLevel" -> 63;
                case "getMinHeight" -> minHeight;
                case "getMaxHeight" -> maxHeight;
                case "hasSkyLight" -> true;
                case "isChunkLoaded" -> loaded;
                case "getHighestBlockYAt" -> {
                    assertTrue(loaded);
                    assertEquals(HeightMap.MOTION_BLOCKING, args[2]);
                    yield columns.getOrDefault((int) args[0], Map.of()).keySet().stream()
                        .mapToInt(Integer::intValue)
                        .max().orElse(-64);
                }
                case "getBlockData" -> {
                    assertTrue(loaded);
                    blockReads++;
                    boolean solid = columns.getOrDefault((int) args[0], Map.of())
                        .getOrDefault((int) args[1], false);
                    yield Proxy.newProxyInstance(BlockData.class.getClassLoader(), new Class<?>[] { BlockData.class },
                        (block, blockMethod, blockArgs) -> {
                            if (blockMethod.getName().equals("isOccluding")) return solid;
                            throw new UnsupportedOperationException(blockMethod.getName());
                        });
                }
                default -> throw new UnsupportedOperationException(method.getName());
            }
        );

        private void cap(int x, int lower, int upper) {
            for (int y = lower; y <= upper; y++) columns.computeIfAbsent(x, ignored -> new HashMap<>()).put(y, true);
        }

        private void remove(int x, int y) {
            columns.get(x).remove(y);
        }
    }
}
