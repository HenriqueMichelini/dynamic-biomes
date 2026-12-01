package io.github.henriquemichelini.dynamicbiomes.ore.origin.application;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOrigin;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginType;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

public final class OreOriginTrackingService {
    private final OreOriginRepository repository;

    public OreOriginTrackingService(OreOriginRepository repository) {
        this.repository = repository;
    }

    public boolean isEligibleForBiomeMultiplier(BlockPosition position) {
        return originTypeAt(position).isEligibleForBiomeBasedMultiplier();
    }

    public OreOriginType originTypeAt(BlockPosition position) {
        return repository.isPlayerPlaced(position) ? OreOriginType.PLAYER_PLACED : OreOriginType.NATURAL;
    }

    public Optional<OreOrigin> originAt(BlockPosition position) {
        return repository.findByPosition(position);
    }

    public void clearTrackedOrigins(Collection<BlockPosition> positions) {
        repository.clearTrackedOrigins(positions);
    }

    public Optional<PendingChange> reservePlayerPlacement(BlockPosition position) {
        return reserve(() -> repository.isPlayerPlaced(position)
            ? Changes.NONE
            : new Changes(Set.of(), List.of(new OreOrigin(position, OreOriginType.PLAYER_PLACED))));
    }

    public Optional<PendingChange> reserveMovements(Map<BlockPosition, BlockPosition> movements) {
        if (movements.isEmpty()) return Optional.of(PendingChange.NONE);
        Map<BlockPosition, BlockPosition> snapshot = Map.copyOf(movements);
        return reserve(() -> planMovements(snapshot));
    }

    private Optional<PendingChange> reserve(Supplier<Changes> plan) {
        // A nested server event can change membership before this event reaches MONITOR.
        if (!repository.reserveWrite()) return Optional.empty();
        return Optional.of(accepted -> {
            if (accepted) {
                Changes changes = plan.get();
                repository.finishReservedWrite(changes.removals(), changes.additions());
            } else {
                repository.cancelReservedWrite();
            }
        });
    }

    private Changes planMovements(Map<BlockPosition, BlockPosition> movements) {
        Set<BlockPosition> affectedPositions = new HashSet<>(movements.keySet());
        affectedPositions.addAll(movements.values());

        Map<BlockPosition, OreOrigin> arrivals = new HashMap<>();
        movements.forEach((source, destination) -> originAt(source).ifPresent(origin ->
            arrivals.put(destination, new OreOrigin(destination, origin.type()))
        ));
        List<OreOrigin> additions = new ArrayList<>();
        Set<BlockPosition> removals = new HashSet<>();
        for (BlockPosition position : affectedPositions) {
            OreOrigin previous = originAt(position).orElse(null);
            OreOrigin next = arrivals.get(position);
            if (Objects.equals(previous, next)) continue;
            if (previous != null) removals.add(position);
            if (next != null) additions.add(next);
        }
        return new Changes(removals, additions);
    }

    @FunctionalInterface
    public interface PendingChange {
        PendingChange NONE = accepted -> {};

        void finish(boolean accepted);
    }

    private record Changes(Set<BlockPosition> removals, List<OreOrigin> additions) {
        private static final Changes NONE = new Changes(Set.of(), List.of());
    }
}
