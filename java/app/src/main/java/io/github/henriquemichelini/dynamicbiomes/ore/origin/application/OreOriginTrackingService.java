package io.github.henriquemichelini.dynamicbiomes.ore.origin.application;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginChange;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginQuery;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginType;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

public final class OreOriginTrackingService implements OreOriginQuery {
    private final OreOriginRepository repository;

    public OreOriginTrackingService(OreOriginRepository repository) {
        this.repository = repository;
    }

    @Override
    public OreOriginType originTypeAt(BlockPosition position) {
        return repository.isPlayerPlaced(position) ? OreOriginType.PLAYER_PLACED : OreOriginType.NATURAL;
    }

    public void clearTrackedOrigins(Collection<BlockPosition> positions) {
        repository.clearTrackedOrigins(positions);
    }

    public Optional<PendingChange> reservePlayerPlacement(BlockPosition position) {
        return reserve(() -> repository.isPlayerPlaced(position)
            ? OreOriginChange.NONE
            : new OreOriginChange(Set.of(), Set.of(position)));
    }

    public Optional<PendingChange> reserveMovements(Map<BlockPosition, BlockPosition> movements) {
        Map<BlockPosition, BlockPosition> snapshot = Map.copyOf(movements);
        return reserve(() -> planMovements(snapshot));
    }

    private Optional<PendingChange> reserve(Supplier<OreOriginChange> plan) {
        // A nested server event can change membership before this event reaches MONITOR.
        return repository.reserveWrite().map(reservation -> accepted -> {
            if (accepted) {
                reservation.finish(plan);
            } else {
                reservation.cancel();
            }
        });
    }

    private OreOriginChange planMovements(Map<BlockPosition, BlockPosition> movements) {
        Set<BlockPosition> affectedPositions = new HashSet<>(movements.keySet());
        affectedPositions.addAll(movements.values());

        Set<BlockPosition> arrivals = new HashSet<>();
        movements.forEach((source, destination) -> {
            if (repository.isPlayerPlaced(source)) arrivals.add(destination);
        });
        Set<BlockPosition> additions = new HashSet<>();
        Set<BlockPosition> removals = new HashSet<>();
        for (BlockPosition position : affectedPositions) {
            boolean wasPlaced = repository.isPlayerPlaced(position);
            boolean arrivesPlaced = arrivals.contains(position);
            if (wasPlaced == arrivesPlaced) continue;
            if (wasPlaced) removals.add(position);
            else additions.add(position);
        }
        return new OreOriginChange(removals, additions);
    }

    @FunctionalInterface
    public interface PendingChange {
        void finish(boolean accepted);
    }
}
