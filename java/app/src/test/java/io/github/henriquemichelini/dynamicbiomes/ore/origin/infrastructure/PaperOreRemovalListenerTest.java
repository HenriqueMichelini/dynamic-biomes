package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginPersistenceException;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.bukkit.ExplosionResult;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PaperOreRemovalListenerTest {
    private static final BlockPosition POSITION = new BlockPosition(
        new WorldReference(UUID.fromString("fdab89dd-8aac-4be0-9c26-8752ae6ce85e")), 10, 64, -20
    );
    private static final BlockPosition NEARBY = new BlockPosition(POSITION.world(), 11, 64, -20);

    @TempDir
    Path temporaryDirectory;

    private final List<ScheduledCleanup> scheduled = new ArrayList<>();
    private final AtomicReference<Material> material = new AtomicReference<>(Material.IRON_ORE);
    private int tick;
    private Path originFile;
    private YamlOreOriginRepository repository;
    private OreOriginTrackingService origins;
    private PaperOreRemovalListener listener;

    @BeforeEach
    void setUp() {
        originFile = temporaryDirectory.resolve("ore-origins.yml");
        repository = new YamlOreOriginRepository(originFile);
        origins = new OreOriginTrackingService(repository);
        origins.recordPlayerPlacedOre(POSITION);
        listener = new PaperOreRemovalListener(
            origins, new PaperOreBreakCleanup(origins, () -> tick, this::schedule)
        );
    }

    @Test
    void multipleTrackedBreaksShareOneWrite() {
        origins.recordPlayerPlacedOre(NEARBY);
        long writesBeforeBreaks = repository.diagnostics().writeAttempts();
        listener.onBlockBreak(breakEvent());
        listener.onBlockBreak(breakEvent(NEARBY, material::get));

        assertFalse(origins.isEligibleForBiomeMultiplier(POSITION));
        assertFalse(origins.isEligibleForBiomeMultiplier(NEARBY));
        assertEquals(writesBeforeBreaks, repository.diagnostics().writeAttempts());
        material.set(Material.AIR);
        runNextTick();

        assertEquals(writesBeforeBreaks + 1, repository.diagnostics().writeAttempts());
        assertTrue(reopenedOrigins().originAt(POSITION).isEmpty());
        assertTrue(reopenedOrigins().originAt(NEARBY).isEmpty());
    }

    @Test
    void evaluatesEachDuplicateBreakBeforeDeduplicatingItsPosition() {
        List<List<?>> removalBatches = new ArrayList<>();
        OreOriginRepository observingRepository = (OreOriginRepository) Proxy.newProxyInstance(
            OreOriginRepository.class.getClassLoader(),
            new Class<?>[] { OreOriginRepository.class },
            (proxy, method, arguments) -> {
                if (method.getName().equals("applyChanges")) {
                    removalBatches.add(List.copyOf((Collection<?>) arguments[0]));
                }
                return method.invoke(repository, arguments);
            }
        );
        OreOriginTrackingService tracking = new OreOriginTrackingService(observingRepository);
        PaperOreRemovalListener observingListener = new PaperOreRemovalListener(
            tracking, new PaperOreBreakCleanup(tracking, () -> tick, this::schedule)
        );
        BlockBreakEvent cancelled = breakEvent();
        observingListener.onBlockBreak(cancelled);
        observingListener.onBlockBreak(breakEvent());
        observingListener.onBlockBreak(breakEvent());
        cancelled.setCancelled(true);
        material.set(Material.AIR);

        assertEquals(1, scheduled.size());
        runNextTick();

        assertEquals(List.of(List.of(POSITION)), removalBatches);
        assertTrue(origins.originAt(POSITION).isEmpty());
        assertEquals(2, repository.diagnostics().writeAttempts());
    }

    @Test
    void breakBeforeThePreviousTicksFlushWaitsForItsOwnNextTick() {
        origins.recordPlayerPlacedOre(NEARBY);
        AtomicReference<Material> nearbyMaterial = new AtomicReference<>(Material.IRON_ORE);
        listener.onBlockBreak(breakEvent());
        material.set(Material.AIR);

        Runnable due = scheduled.removeFirst().task();
        tick++;
        listener.onBlockBreak(breakEvent(NEARBY, nearbyMaterial::get));
        nearbyMaterial.set(Material.AIR);
        due.run();

        assertTrue(origins.originAt(POSITION).isEmpty());
        assertTrue(origins.originAt(NEARBY).isPresent());
        assertEquals(3, repository.diagnostics().writeAttempts());
        runNextTick();
        assertTrue(origins.originAt(NEARBY).isEmpty());
        assertEquals(4, repository.diagnostics().writeAttempts());
    }

    @Test
    void cleanupRunsBeforeAlreadyQueuedDelayedRegeneration() {
        schedule(() -> material.set(Material.DEEPSLATE_DIAMOND_ORE), 1L);
        listener.onBlockBreak(breakEvent());
        material.set(Material.AIR);

        assertFalse(origins.isEligibleForBiomeMultiplier(POSITION));
        runNextTick();

        assertEquals(Material.DEEPSLATE_DIAMOND_ORE, material.get());
        assertTrue(origins.isEligibleForBiomeMultiplier(POSITION));
        assertEquals(2, repository.diagnostics().writeAttempts());
    }

    @Test
    void schedulerCallbackInTheBreakTickDefersCleanupAgain() {
        listener.onBlockBreak(breakEvent());
        material.set(Material.AIR);
        scheduled.removeFirst().task().run();

        assertEquals(1L, scheduled.getFirst().delay());
        assertTrue(origins.originAt(POSITION).isPresent());
        assertEquals(1, repository.diagnostics().writeAttempts());
        runNextTick();
        assertTrue(origins.originAt(POSITION).isEmpty());
        assertEquals(2, repository.diagnostics().writeAttempts());
    }

    @Test
    void successfulBreakWithoutDropsKeepsOriginUntilTheBlockIsGone() {
        BlockBreakEvent event = breakEvent();
        event.setDropItems(false);

        listener.onBlockBreak(event);
        assertTrue(origins.originAt(POSITION).isPresent());
        material.set(Material.AIR);
        runNextTick();

        assertTrue(origins.originAt(POSITION).isEmpty());
        assertTrue(reopenedOrigins().originAt(POSITION).isEmpty());
        assertFalse(event.isDropItems());
    }

    @Test
    void keepsOriginWhenBreakIsCancelledBeforeCleanup() {
        BlockBreakEvent event = breakEvent();

        listener.onBlockBreak(event);
        event.setCancelled(true);
        material.set(Material.AIR);
        runNextTick();

        assertTrue(origins.originAt(POSITION).isPresent());
        assertEquals(1, repository.diagnostics().writeAttempts());
    }

    @Test
    void keepsOriginWhenAnotherSupportedOreReplacesTheBrokenOre() {
        listener.onBlockBreak(breakEvent());
        material.set(Material.AIR);
        material.set(Material.DEEPSLATE_DIAMOND_ORE);

        runNextTick();

        assertTrue(origins.originAt(POSITION).isPresent());
        assertEquals(1, repository.diagnostics().writeAttempts());
    }

    @Test
    void untrackedBreakSchedulesNoCleanupAndWritesNothing() {
        listener.onBlockBreak(breakEvent(NEARBY, material::get));
        material.set(Material.AIR);

        assertTrue(scheduled.isEmpty());
        runNextTick();
        assertEquals(1, repository.diagnostics().writeAttempts());
    }

    @Test
    void failedBatchRetainsCommittedMarkersAndLaterBatchStillRuns() throws IOException {
        origins.recordPlayerPlacedOre(NEARBY);
        listener.onBlockBreak(breakEvent());
        listener.onBlockBreak(breakEvent(NEARBY, material::get));
        material.set(Material.AIR);
        Path committedFile = Files.move(originFile, temporaryDirectory.resolve("committed.yml"));
        Files.createDirectory(originFile);
        Files.createFile(originFile.resolve("blocks-replacement"));

        assertThrows(OreOriginPersistenceException.class, this::runNextTick);

        assertEquals(1, repository.diagnostics().writeFailures());
        assertTrue(origins.originAt(POSITION).isPresent());
        assertTrue(origins.originAt(NEARBY).isPresent());
        Files.delete(originFile.resolve("blocks-replacement"));
        Files.delete(originFile);
        Files.move(committedFile, originFile);
        assertTrue(reopenedOrigins().originAt(POSITION).isPresent());
        assertTrue(reopenedOrigins().originAt(NEARBY).isPresent());

        material.set(Material.IRON_ORE);
        listener.onBlockBreak(breakEvent(NEARBY, material::get));
        material.set(Material.AIR);
        runNextTick();

        assertEquals(3, repository.diagnostics().writeSuccesses());
        assertTrue(reopenedOrigins().originAt(POSITION).isPresent());
        assertTrue(reopenedOrigins().originAt(NEARBY).isEmpty());
    }

    @Test
    void blockExplosionClearsDestroyedOresBeforeAnyReplacement() {
        origins.recordPlayerPlacedOre(NEARBY);
        Block ore = block(POSITION, material::get);
        Block otherOre = block(NEARBY, () -> Material.DEEPSLATE_DIAMOND_ORE);
        Block source = block(new BlockPosition(POSITION.world(), 12, 64, -20), () -> Material.AIR);
        BlockExplodeEvent event = new BlockExplodeEvent(
            source, proxy(BlockState.class, Map.of()), List.of(ore, otherOre), 0.0f, ExplosionResult.DESTROY
        );

        listener.onBlockExplode(event);
        material.set(Material.AIR);
        material.set(Material.IRON_ORE);

        assertTrue(origins.isEligibleForBiomeMultiplier(POSITION));
        assertTrue(reopenedOrigins().originAt(POSITION).isEmpty());
        assertTrue(reopenedOrigins().originAt(NEARBY).isEmpty());
        assertEquals(List.of(ore, otherOre).size(), event.blockList().size());
    }

    private OreOriginTrackingService reopenedOrigins() {
        return new OreOriginTrackingService(new YamlOreOriginRepository(originFile));
    }

    private BlockBreakEvent breakEvent() {
        return breakEvent(POSITION, material::get);
    }

    private BlockBreakEvent breakEvent(BlockPosition position, Supplier<Material> oreMaterial) {
        return new BlockBreakEvent(block(position, oreMaterial), proxy(Player.class, Map.of()));
    }

    private void schedule(Runnable task, long delay) {
        scheduled.add(new ScheduledCleanup(task, delay));
    }

    private void runNextTick() {
        tick++;
        List<ScheduledCleanup> due = List.copyOf(scheduled);
        scheduled.clear();
        // Paper runs due tasks in scheduled-tick order and preserves enqueue order for ties.
        due.stream()
            .sorted(Comparator.comparingLong(ScheduledCleanup::delay))
            .forEach(job -> job.task().run());
    }

    private record ScheduledCleanup(Runnable task, long delay) {}

    private static Block block(BlockPosition position, Supplier<Material> material) {
        World world = proxy(World.class, Map.of("getUID", position.world().id()));
        return proxy(Block.class, Map.of(
            "getType", material,
            "getWorld", world,
            "getX", position.x(),
            "getY", position.y(),
            "getZ", position.z()
        ));
    }

    private static <T> T proxy(Class<T> type, Map<String, Object> returnValues) {
        return type.cast(Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] { type },
            (proxy, method, arguments) -> {
                Object value = returnValues.get(method.getName());
                return value instanceof Supplier<?> supplier ? supplier.get() : value;
            }
        ));
    }
}
