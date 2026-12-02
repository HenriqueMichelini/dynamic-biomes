package io.github.henriquemichelini.dynamicbiomes.ore.origin.application;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginQuery;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginType;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OreOriginTrackingServiceTest {

    private static final BlockPosition POSITION = new BlockPosition(
        new WorldReference(
            UUID.fromString("fdab89dd-8aac-4be0-9c26-8752ae6ce85e")
        ),
        10,
        64,
        -20
    );

    private final InMemoryOreOriginRepository repository = new InMemoryOreOriginRepository();
    private final OreOriginTrackingService service = new OreOriginTrackingService(repository);

    @Test
    void recordingPlayerPlacedOreStoresItsPosition() {
        service.reservePlayerPlacement(POSITION).orElseThrow().finish(true);

        assertTrue(repository.isPlayerPlaced(POSITION));
    }

    @Test
    void queryReadsPlayerPlacedOreWithoutChangingRepository() {
        repository.placed.add(POSITION);
        OreOriginQuery query = service;

        assertEquals(OreOriginType.PLAYER_PLACED, query.originTypeAt(POSITION));
        assertTrue(repository.isPlayerPlaced(POSITION));
    }

    @Test
    void untrackedOreResolvesAsNatural() {
        OreOriginQuery query = service;

        assertEquals(OreOriginType.NATURAL, query.originTypeAt(POSITION));
        assertFalse(repository.isPlayerPlaced(POSITION));
    }

    @Test
    void clearingTrackedOriginRestoresNaturalOrigin() {
        service.reservePlayerPlacement(POSITION).orElseThrow().finish(true);
        assertEquals(OreOriginType.PLAYER_PLACED, service.originTypeAt(POSITION));

        service.clearTrackedOrigins(List.of(POSITION));

        assertEquals(OreOriginType.NATURAL, service.originTypeAt(POSITION));
    }

    @Test
    void clearingUnknownOriginIsSafe() {
        service.clearTrackedOrigins(List.of(POSITION));

        assertEquals(OreOriginType.NATURAL, service.originTypeAt(POSITION));
    }

    @Test
    void movementTransfersPlayerPlacedMarkerToDestination() {
        repository.placed.add(POSITION);
        BlockPosition destination = new BlockPosition(
            POSITION.world(),
            POSITION.x() + 1,
            POSITION.y(),
            POSITION.z()
        );

        service.reserveMovements(Map.of(POSITION, destination)).orElseThrow().finish(true);

        assertAll(
            () -> assertFalse(repository.isPlayerPlaced(POSITION)),
            () -> assertTrue(repository.isPlayerPlaced(destination))
        );
    }

    @Test
    void movingNaturalOreToAMarkedDestinationClearsTheMarker() {
        BlockPosition destination = new BlockPosition(
            POSITION.world(),
            POSITION.x(),
            POSITION.y() + 1,
            POSITION.z()
        );
        repository.placed.add(destination);

        service.reserveMovements(Map.of(POSITION, destination)).orElseThrow().finish(true);

        assertAll(
            () -> assertFalse(repository.isPlayerPlaced(POSITION)),
            () -> assertEquals(OreOriginType.NATURAL, service.originTypeAt(destination))
        );
    }

    @Test
    void movingNaturalOreLeavesBothPositionsUnmarked() {
        BlockPosition destination = new BlockPosition(
            POSITION.world(),
            POSITION.x(),
            POSITION.y(),
            POSITION.z() + 1
        );

        service.reserveMovements(Map.of(POSITION, destination)).orElseThrow().finish(true);

        assertAll(
            () -> assertFalse(repository.isPlayerPlaced(POSITION)),
            () -> assertFalse(repository.isPlayerPlaced(destination))
        );
    }

    private static final class InMemoryOreOriginRepository implements OreOriginRepository {
        private final Set<BlockPosition> placed = new HashSet<>();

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
            return Optional.of(new WriteReservation(change -> {
                placed.removeAll(change.removals());
                placed.addAll(change.additions());
            }));
        }
    }
}
