package io.github.henriquemichelini.dynamicbiomes.ore.origin.application;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ORE_ORIGIN;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginChange;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginQuery;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginType;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

public final class OreOriginTrackingService implements OreOriginQuery {
    private final OreOriginRepository repository;
    private final Telemetry telemetry;

    public OreOriginTrackingService(OreOriginRepository repository) {
        this(repository, Telemetry.disabled());
    }

    public OreOriginTrackingService(OreOriginRepository repository, Telemetry telemetry) {
        this.repository = repository;
        this.telemetry = telemetry;
    }

    @Override
    public OreOriginType originTypeAt(BlockPosition position) {
        return repository.isPlayerPlaced(position) ? OreOriginType.PLAYER_PLACED : OreOriginType.NATURAL;
    }

    public void clearTrackedOrigins(Collection<BlockPosition> positions) {
        repository.clearTrackedOrigins(positions);
    }

    public Optional<PendingChange> reservePlayerPlacement(BlockPosition position) {
        return reserve("placement", 1, () -> repository.isPlayerPlaced(position)
            ? OreOriginChange.NONE
            : new OreOriginChange(Set.of(), Set.of(position)));
    }

    public Optional<PendingChange> reserveMovements(Map<BlockPosition, BlockPosition> movements) {
        Map<BlockPosition, BlockPosition> snapshot = Map.copyOf(movements);
        return reserve("movement", snapshot.size(), () -> planMovements(snapshot));
    }

    private Optional<PendingChange> reserve(String action, int inputCount, Supplier<OreOriginChange> plan) {
        var admission = repository.reserveWrite();
        if (admission.isEmpty()) {
            telemetry.count(ORE_ORIGIN, Outcome.CANCELLED);
            if (telemetry.shouldLog(ORE_ORIGIN)) {
                telemetry.logSample(ORE_ORIGIN, Outcome.CANCELLED, "action=" + action + " input_count=" + inputCount
                    + " reason=write_admission_denied");
            }
            return Optional.empty();
        }

        // A nested server event can change membership before this event reaches MONITOR.
        var reservation = admission.orElseThrow();
        return Optional.of(accepted -> {
            long started = telemetry.start(ORE_ORIGIN);
            Outcome outcome = Outcome.FAILED;
            OreOriginChange change = OreOriginChange.NONE;
            try {
                if (accepted) {
                    change = reservation.finishAndGetChange(plan);
                    outcome = change.isEmpty() ? Outcome.UNCHANGED : Outcome.APPLIED;
                } else {
                    reservation.cancel();
                    outcome = Outcome.CANCELLED;
                }
            } finally {
                telemetry.finish(ORE_ORIGIN, started, outcome);
                if (telemetry.shouldLog(ORE_ORIGIN)) {
                    telemetry.logSample(ORE_ORIGIN, outcome, "action=" + action + " input_count=" + inputCount
                        + " additions=" + change.additions().size() + " removals=" + change.removals().size());
                }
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
