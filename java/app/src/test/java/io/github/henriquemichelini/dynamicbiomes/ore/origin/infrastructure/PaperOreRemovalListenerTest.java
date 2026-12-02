package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginType;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

class PaperOreRemovalListenerTest {
    private static final BlockPosition POSITION = new BlockPosition(
        new WorldReference(UUID.fromString("fdab89dd-8aac-4be0-9c26-8752ae6ce85e")), 10, 64, -20
    );
    private static final BlockPosition NEARBY = new BlockPosition(POSITION.world(), 11, 64, -20);

    private final List<ScheduledCleanup> scheduled = new ArrayList<>();
    private final AtomicReference<Material> material = new AtomicReference<>(Material.IRON_ORE);
    private int tick;
    private RecordingOriginRepository repository;
    private OreOriginTrackingService origins;
    private PaperOreRemovalListener listener;

    @BeforeEach
    void setUp() {
        repository = new RecordingOriginRepository();
        origins = new OreOriginTrackingService(repository);
        origins.reservePlayerPlacement(POSITION).orElseThrow().finish(true);
        listener = new PaperOreRemovalListener(
            origins, new PaperOreBreakCleanup(origins, () -> tick, this::schedule)
        );
    }

    @Test
    void multipleTrackedBreaksShareOneChange() {
        origins.reservePlayerPlacement(NEARBY).orElseThrow().finish(true);
        int changesBeforeBreaks = repository.changes;
        listener.onBlockBreak(breakEvent());
        listener.onBlockBreak(breakEvent(NEARBY, material::get));

        assertEquals(OreOriginType.PLAYER_PLACED, origins.originTypeAt(POSITION));
        assertEquals(OreOriginType.PLAYER_PLACED, origins.originTypeAt(NEARBY));
        assertEquals(changesBeforeBreaks, repository.changes);
        material.set(Material.AIR);
        runNextTick();

        assertEquals(changesBeforeBreaks + 1, repository.changes);
        assertEquals(OreOriginType.NATURAL, origins.originTypeAt(POSITION));
        assertEquals(OreOriginType.NATURAL, origins.originTypeAt(NEARBY));
    }

    @Test
    void evaluatesEachDuplicateBreakBeforeDeduplicatingItsPosition() {
        BlockBreakEvent cancelled = breakEvent();
        listener.onBlockBreak(cancelled);
        listener.onBlockBreak(breakEvent());
        listener.onBlockBreak(breakEvent());
        cancelled.setCancelled(true);
        material.set(Material.AIR);

        assertEquals(1, scheduled.size());
        runNextTick();

        assertEquals(List.of(List.of(POSITION)), repository.removalBatches);
        assertEquals(OreOriginType.NATURAL, origins.originTypeAt(POSITION));
        assertEquals(2, repository.changes);
    }

    @Test
    void breakBeforeThePreviousTicksFlushWaitsForItsOwnNextTick() {
        origins.reservePlayerPlacement(NEARBY).orElseThrow().finish(true);
        AtomicReference<Material> nearbyMaterial = new AtomicReference<>(Material.IRON_ORE);
        listener.onBlockBreak(breakEvent());
        material.set(Material.AIR);

        Runnable due = scheduled.removeFirst().task();
        tick++;
        listener.onBlockBreak(breakEvent(NEARBY, nearbyMaterial::get));
        nearbyMaterial.set(Material.AIR);
        due.run();

        assertEquals(OreOriginType.NATURAL, origins.originTypeAt(POSITION));
        assertEquals(OreOriginType.PLAYER_PLACED, origins.originTypeAt(NEARBY));
        assertEquals(3, repository.changes);
        runNextTick();
        assertEquals(OreOriginType.NATURAL, origins.originTypeAt(NEARBY));
        assertEquals(4, repository.changes);
    }

    @Test
    void cleanupRunsBeforeAlreadyQueuedDelayedRegeneration() {
        schedule(() -> material.set(Material.DEEPSLATE_DIAMOND_ORE), 1L);
        listener.onBlockBreak(breakEvent());
        material.set(Material.AIR);

        assertEquals(OreOriginType.PLAYER_PLACED, origins.originTypeAt(POSITION));
        runNextTick();

        assertEquals(Material.DEEPSLATE_DIAMOND_ORE, material.get());
        assertEquals(OreOriginType.NATURAL, origins.originTypeAt(POSITION));
        assertEquals(2, repository.changes);
    }

    @Test
    void schedulerCallbackInTheBreakTickDefersCleanupAgain() {
        listener.onBlockBreak(breakEvent());
        material.set(Material.AIR);
        scheduled.removeFirst().task().run();

        assertEquals(1L, scheduled.getFirst().delay());
        assertEquals(OreOriginType.PLAYER_PLACED, origins.originTypeAt(POSITION));
        assertEquals(1, repository.changes);
        runNextTick();
        assertEquals(OreOriginType.NATURAL, origins.originTypeAt(POSITION));
        assertEquals(2, repository.changes);
    }

    @Test
    void successfulBreakWithoutDropsKeepsOriginUntilTheBlockIsGone() {
        BlockBreakEvent event = breakEvent();
        event.setDropItems(false);

        listener.onBlockBreak(event);
        assertEquals(OreOriginType.PLAYER_PLACED, origins.originTypeAt(POSITION));
        material.set(Material.AIR);
        runNextTick();

        assertEquals(OreOriginType.NATURAL, origins.originTypeAt(POSITION));
        assertFalse(event.isDropItems());
    }

    @Test
    void keepsOriginWhenBreakIsCancelledBeforeCleanup() {
        BlockBreakEvent event = breakEvent();

        listener.onBlockBreak(event);
        event.setCancelled(true);
        material.set(Material.AIR);
        runNextTick();

        assertEquals(OreOriginType.PLAYER_PLACED, origins.originTypeAt(POSITION));
        assertEquals(1, repository.changes);
    }

    @Test
    void keepsOriginWhenAnotherSupportedOreReplacesTheBrokenOre() {
        listener.onBlockBreak(breakEvent());
        material.set(Material.AIR);
        material.set(Material.DEEPSLATE_DIAMOND_ORE);

        runNextTick();

        assertEquals(OreOriginType.PLAYER_PLACED, origins.originTypeAt(POSITION));
        assertEquals(1, repository.changes);
    }

    @Test
    void untrackedBreakSchedulesNoCleanupAndWritesNothing() {
        listener.onBlockBreak(breakEvent(NEARBY, material::get));
        material.set(Material.AIR);

        assertTrue(scheduled.isEmpty());
        runNextTick();
        assertEquals(1, repository.changes);
    }

    @Test
    void blockExplosionClearsDestroyedOresBeforeAnyReplacement() {
        origins.reservePlayerPlacement(NEARBY).orElseThrow().finish(true);
        Block ore = block(POSITION, material::get);
        Block otherOre = block(NEARBY, () -> Material.DEEPSLATE_DIAMOND_ORE);
        Block source = block(new BlockPosition(POSITION.world(), 12, 64, -20), () -> Material.AIR);
        BlockExplodeEvent event = new BlockExplodeEvent(
            source, proxy(BlockState.class, Map.of()), List.of(ore, otherOre), 0.0f, ExplosionResult.DESTROY
        );

        listener.onBlockExplode(event);
        material.set(Material.AIR);
        material.set(Material.IRON_ORE);

        assertEquals(OreOriginType.NATURAL, origins.originTypeAt(POSITION));
        assertEquals(OreOriginType.NATURAL, origins.originTypeAt(NEARBY));
        assertEquals(List.of(ore, otherOre).size(), event.blockList().size());
    }

    private static final class RecordingOriginRepository implements OreOriginRepository {
        private final Set<BlockPosition> placed = new HashSet<>();
        private final List<List<BlockPosition>> removalBatches = new ArrayList<>();
        private int changes;

        @Override
        public boolean isPlayerPlaced(BlockPosition position) {
            return placed.contains(position);
        }

        @Override
        public void clearTrackedOrigins(Collection<BlockPosition> positions) {
            applyChange(positions, List.of());
        }

        @Override
        public Optional<WriteReservation> reserveWrite() {
            return Optional.of(new WriteReservation(write -> applyChange(write.removals(), write.additions())));
        }

        private void applyChange(Collection<BlockPosition> removals, Collection<BlockPosition> additions) {
            if (removals.isEmpty() && additions.isEmpty()) return;
            changes++;
            if (!removals.isEmpty()) removalBatches.add(List.copyOf(removals));
            placed.removeAll(removals);
            placed.addAll(additions);
        }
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
