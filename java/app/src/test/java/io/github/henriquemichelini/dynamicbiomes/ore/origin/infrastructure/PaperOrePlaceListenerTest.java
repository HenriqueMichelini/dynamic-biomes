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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;

class PaperOrePlaceListenerTest {
    private static final UUID WORLD_ID = UUID.fromString(
        "fdab89dd-8aac-4be0-9c26-8752ae6ce85e"
    );
    private static final BlockPosition POSITION = new BlockPosition(
        new WorldReference(WORLD_ID),
        10,
        64,
        -20
    );

    @Test
    void recordsConfiguredOrePlacementAsPlayerPlaced() {
        InMemoryOreOriginRepository repository = new InMemoryOreOriginRepository();
        PaperOrePlaceListener listener = listener(repository);

        dispatch(listener, eventFor(Material.IRON_ORE));

        assertTrue(repository.isPlayerPlaced(POSITION));
    }

    @Test
    void recordsConfiguredNonIronOrePlacementAsPlayerPlaced() {
        InMemoryOreOriginRepository repository = new InMemoryOreOriginRepository();
        PaperOrePlaceListener listener = listener(repository);

        dispatch(listener, eventFor(Material.DIAMOND_ORE));

        assertTrue(repository.isPlayerPlaced(POSITION));
    }

    @Test
    void ignoresNonOrePlacement() {
        InMemoryOreOriginRepository repository = new InMemoryOreOriginRepository();
        PaperOrePlaceListener listener = listener(repository);

        dispatch(listener, eventFor(Material.STONE));

        assertFalse(repository.isPlayerPlaced(POSITION));
    }

    @Test
    void ignoresPlacementWhenThePlayerCannotBuild() {
        InMemoryOreOriginRepository repository = new InMemoryOreOriginRepository();
        BlockPlaceEvent event = eventFor(Material.IRON_ORE);
        event.setBuild(false);

        dispatch(listener(repository), event);

        assertFalse(repository.isPlayerPlaced(POSITION));
    }

    @Test
    void cancelsOrePlacementBeforeChangingTheOriginWhenTheQueueIsFull() {
        InMemoryOreOriginRepository repository = new InMemoryOreOriginRepository();
        repository.failWrites = true;
        BlockPlaceEvent event = eventFor(Material.IRON_ORE);

        dispatch(listener(repository), event);

        assertTrue(event.isCancelled());
        assertFalse(repository.isPlayerPlaced(POSITION));
    }

    @Test
    void cancellationAfterReservationLeavesTheOriginUnset() {
        InMemoryOreOriginRepository repository = new InMemoryOreOriginRepository();
        PaperOrePlaceListener listener = listener(repository);
        BlockPlaceEvent event = eventFor(Material.IRON_ORE);

        listener.onBlockPlace(event);
        assertFalse(repository.isPlayerPlaced(POSITION));
        event.setCancelled(true);
        listener.onBlockPlaceFinished(event);

        assertFalse(repository.isPlayerPlaced(POSITION));
    }

    private static void dispatch(PaperOrePlaceListener listener, BlockPlaceEvent event) {
        listener.onBlockPlace(event);
        listener.onBlockPlaceFinished(event);
    }

    private static PaperOrePlaceListener listener(OreOriginRepository repository) {
        return new PaperOrePlaceListener(new OreOriginTrackingService(repository));
    }

    private static BlockPlaceEvent eventFor(Material material) {
        World world = proxy(
            World.class,
            Map.of("getUID", WORLD_ID)
        );
        Block block = proxy(
            Block.class,
            Map.of(
                "getType", material,
                "getWorld", world,
                "getX", POSITION.x(),
                "getY", POSITION.y(),
                "getZ", POSITION.z()
            )
        );
        return new BlockPlaceEvent(
            block,
            null,
            null,
            null,
            null,
            true,
            EquipmentSlot.HAND
        );
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Map<String, Object> returnValues) {
        return (T) Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] { type },
            (proxy, method, arguments) -> returnValues.get(method.getName())
        );
    }

    private static final class InMemoryOreOriginRepository
        implements OreOriginRepository {
        private final Set<BlockPosition> placed = new HashSet<>();
        private boolean failWrites;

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
