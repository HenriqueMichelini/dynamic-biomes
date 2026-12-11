package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ORE_ORIGIN;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginChange;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/** The live origin index is confined to the Paper server thread. */
public final class BufferedOreOriginRepository implements OreOriginRepository {
    private final HashSet<BlockPosition> playerPlaced;
    private final OreOriginWriter writer;
    private final Telemetry telemetry;
    private boolean closed;

    public BufferedOreOriginRepository(Path database, Path legacyFile, OreOriginWriterSettings settings) {
        this(database, legacyFile, settings, Telemetry.disabled());
    }

    public BufferedOreOriginRepository(
        Path database, Path legacyFile, OreOriginWriterSettings settings, Telemetry telemetry
    ) {
        this.telemetry = telemetry;
        writer = new OreOriginWriter(database, legacyFile, settings, telemetry);
        playerPlaced = writer.start();
    }

    @Override
    public boolean isPlayerPlaced(BlockPosition position) {
        return playerPlaced.contains(position);
    }

    @Override
    public void clearTrackedOrigins(Collection<BlockPosition> positions) {
        if (closed) return;
        long started = telemetry.start(ORE_ORIGIN);
        Outcome outcome = Outcome.FAILED;
        int removed = 0;
        try {
            Set<BlockPosition> removals = removeFromIndex(positions);
            removed = removals.size();
            if (!removals.isEmpty()) writer.enqueueCleanup(new OreOriginChange(removals, Set.of()));
            outcome = removals.isEmpty() ? Outcome.UNCHANGED : Outcome.APPLIED;
        } finally {
            telemetry.finish(ORE_ORIGIN, started, outcome);
            if (telemetry.shouldLog(ORE_ORIGIN)) {
                telemetry.logSample(ORE_ORIGIN, outcome, "action=cleanup input_count=" + positions.size()
                    + " additions=0 removals=" + removed);
            }
        }
    }

    @Override
    public Optional<WriteReservation> reserveWrite() {
        return writer.reserve(this::applyToIndex);
    }

    private OreOriginChange applyToIndex(OreOriginChange proposed) {
        if (closed) return OreOriginChange.NONE;
        Set<BlockPosition> removals = removeFromIndex(proposed.removals());
        Set<BlockPosition> additions = new HashSet<>();
        for (BlockPosition position : proposed.additions()) {
            if (playerPlaced.add(position) && !removals.remove(position)) additions.add(position);
        }
        return new OreOriginChange(removals, additions);
    }

    private Set<BlockPosition> removeFromIndex(Collection<BlockPosition> positions) {
        Set<BlockPosition> removals = new HashSet<>();
        for (BlockPosition position : positions) {
            if (playerPlaced.remove(position)) removals.add(position);
        }
        return removals;
    }

    public Diagnostics diagnostics() {
        return writer.diagnostics(playerPlaced.size());
    }

    public Diagnostics stop() {
        closed = true;
        writer.stop();
        return diagnostics();
    }

    public record Diagnostics(
        Duration window,
        long writeSuccesses,
        long writeFailures,
        Optional<Duration> p95UpperBound,
        int trackedOrigins,
        int pendingChanges,
        int deferredRemovals,
        Optional<String> latestFailure,
        boolean workerAlive
    ) {
        public long writeAttempts() {
            return writeSuccesses + writeFailures;
        }
    }
}
