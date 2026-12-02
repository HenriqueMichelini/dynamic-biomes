package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.junit.jupiter.api.Test;

class PaperOreMovementListenerTest {

    private static final UUID WORLD_ID = UUID.fromString(
        "fdab89dd-8aac-4be0-9c26-8752ae6ce85e"
    );
    private static final BlockPosition SOURCE = new BlockPosition(
        new WorldReference(WORLD_ID),
        10,
        64,
        -20
    );

    @Test
    void pistonExtendMovesTrackedPlayerPlacedOre() {
        InMemoryOreOriginRepository repository =
            new InMemoryOreOriginRepository();

        repository.markPlaced(SOURCE);

        PaperOreMovementListener listener = listener(repository);

        BlockPosition destination = new BlockPosition(
            SOURCE.world(),
            SOURCE.x(),
            SOURCE.y(),
            SOURCE.z() - 1
        );
        BlockPistonExtendEvent event = new BlockPistonExtendEvent(
            pistonBlock(),
            List.of(movedBlock(Material.IRON_ORE, SOURCE)),
            BlockFace.NORTH
        );
        dispatchExtend(listener, event);

        assertFalse(repository.isPlayerPlaced(SOURCE));
        assertTrue(repository.isPlayerPlaced(destination));
    }

    @Test
    void pistonExtendMovesTrackedConfiguredNonIronOre() {
        InMemoryOreOriginRepository repository =
            new InMemoryOreOriginRepository();
        repository.markPlaced(SOURCE);
        PaperOreMovementListener listener = listener(repository);

        BlockPosition destination = new BlockPosition(
            SOURCE.world(),
            SOURCE.x(),
            SOURCE.y(),
            SOURCE.z() - 1
        );
        BlockPistonExtendEvent event = new BlockPistonExtendEvent(
            pistonBlock(),
            List.of(movedBlock(Material.DIAMOND_ORE, SOURCE)),
            BlockFace.NORTH
        );
        dispatchExtend(listener, event);

        assertFalse(repository.isPlayerPlaced(SOURCE));
        assertTrue(repository.isPlayerPlaced(destination));
    }

    @Test
    void pistonExtendIgnoresUntrackedOre() {
        InMemoryOreOriginRepository repository =
            new InMemoryOreOriginRepository();
        PaperOreMovementListener listener = listener(repository);

        BlockPosition destination = new BlockPosition(
            SOURCE.world(),
            SOURCE.x(),
            SOURCE.y(),
            SOURCE.z() - 1
        );
        BlockPistonExtendEvent event = new BlockPistonExtendEvent(
            pistonBlock(),
            List.of(movedBlock(Material.IRON_ORE, SOURCE)),
            BlockFace.NORTH
        );
        dispatchExtend(listener, event);

        assertFalse(repository.isPlayerPlaced(SOURCE));
        assertFalse(repository.isPlayerPlaced(destination));
    }

    @Test
    void pistonPushingAdjacentOresPreservesTheOriginOfEachBlock() {
        InMemoryOreOriginRepository repository = new InMemoryOreOriginRepository();
        BlockPosition next = new BlockPosition(SOURCE.world(), SOURCE.x(), SOURCE.y(), SOURCE.z() - 1);
        BlockPosition last = new BlockPosition(SOURCE.world(), SOURCE.x(), SOURCE.y(), SOURCE.z() - 2);
        repository.markPlaced(SOURCE);
        BlockPistonExtendEvent event = new BlockPistonExtendEvent(
            pistonBlock(),
            List.of(movedBlock(Material.IRON_ORE, SOURCE), movedBlock(Material.DIAMOND_ORE, next)),
            BlockFace.NORTH
        );

        dispatchExtend(listener(repository), event);

        assertFalse(repository.isPlayerPlaced(SOURCE));
        assertTrue(repository.isPlayerPlaced(next));
        assertFalse(repository.isPlayerPlaced(last));
    }

    @Test
    void pistonExtendIgnoresNonOreBlocks() {
        InMemoryOreOriginRepository repository =
            new InMemoryOreOriginRepository();
        repository.markPlaced(SOURCE);
        PaperOreMovementListener listener = listener(repository);

        BlockPosition destination = new BlockPosition(
            SOURCE.world(),
            SOURCE.x(),
            SOURCE.y(),
            SOURCE.z() - 1
        );
        BlockPistonExtendEvent event = new BlockPistonExtendEvent(
            pistonBlock(),
            List.of(movedBlock(Material.STONE, SOURCE)),
            BlockFace.NORTH
        );
        dispatchExtend(listener, event);

        assertTrue(repository.isPlayerPlaced(SOURCE));
        assertFalse(repository.isPlayerPlaced(destination));
    }

    @Test
    void pistonRetractUsesTheMovementDirectionReportedByPaper() {
        InMemoryOreOriginRepository repository =
            new InMemoryOreOriginRepository();
        repository.markPlaced(SOURCE);
        PaperOreMovementListener listener = listener(repository);

        BlockPosition destination = new BlockPosition(
            SOURCE.world(),
            SOURCE.x(),
            SOURCE.y(),
            SOURCE.z() + 1
        );
        BlockPistonRetractEvent event = new BlockPistonRetractEvent(
            pistonBlock(),
            List.of(movedBlock(Material.IRON_ORE, SOURCE)),
            BlockFace.SOUTH
        );
        listener.onPistonRetract(event);
        listener.onPistonRetractFinished(event);

        assertFalse(repository.isPlayerPlaced(SOURCE));
        assertTrue(repository.isPlayerPlaced(destination));
    }

    @Test
    void cancelsMovementBeforeChangingTheOriginsWhenTheQueueIsFull() {
        InMemoryOreOriginRepository repository = new InMemoryOreOriginRepository();
        repository.markPlaced(SOURCE);
        repository.failWrites = true;
        BlockPistonExtendEvent event = new BlockPistonExtendEvent(
            pistonBlock(),
            List.of(movedBlock(Material.IRON_ORE, SOURCE)),
            BlockFace.NORTH
        );

        dispatchExtend(listener(repository), event);

        assertTrue(event.isCancelled());
        assertTrue(repository.isPlayerPlaced(SOURCE));
    }

    private static void dispatchExtend(PaperOreMovementListener listener, BlockPistonExtendEvent event) {
        listener.onPistonExtend(event);
        listener.onPistonExtendFinished(event);
    }

    private static PaperOreMovementListener listener(
        OreOriginRepository repository
    ) {
        return new PaperOreMovementListener(
            new OreOriginTrackingService(repository)
        );
    }

    private static Block pistonBlock() {
        return proxy(Block.class, Map.of());
    }

    private static Block movedBlock(Material material, BlockPosition position) {
        World world = proxy(World.class, Map.of("getUID", WORLD_ID));
        return proxy(
            Block.class,
            Map.of(
                "getType",
                material,
                "getWorld",
                world,
                "getX",
                position.x(),
                "getY",
                position.y(),
                "getZ",
                position.z()
            )
        );
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(
        Class<T> type,
        Map<String, Object> returnValues
    ) {
        return (T) Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] { type },
            (proxy, method, arguments) -> returnValues.get(method.getName())
        );
    }

    private static final class InMemoryOreOriginRepository
        implements OreOriginRepository
    {

        private final Set<BlockPosition> placed = new HashSet<>();
        private boolean failWrites;

        private void markPlaced(BlockPosition position) {
            placed.add(position);
        }

        @Override
        public boolean isPlayerPlaced(BlockPosition position) {
            return placed.contains(position);
        }

        @Override
        public void clearTrackedOrigins(Collection<BlockPosition> positions) {
            placed.removeAll(positions);
        }

        @Override
        public Optional<WriteReservation> reserveWrite() {
            if (failWrites) return Optional.empty();
            return Optional.of(new WriteReservation(write -> {
                placed.removeAll(write.removals());
                placed.addAll(write.additions());
            }));
        }
    }
}
