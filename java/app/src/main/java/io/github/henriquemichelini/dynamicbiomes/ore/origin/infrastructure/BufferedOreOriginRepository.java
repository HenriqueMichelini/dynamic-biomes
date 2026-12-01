package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOrigin;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginChange;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginType;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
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
    private boolean closed;

    public BufferedOreOriginRepository(Path database, Path legacyFile, OreOriginWriterSettings settings) {
        writer = new OreOriginWriter(database, legacyFile, settings);
        playerPlaced = writer.start();
    }

    @Override
    public boolean isPlayerPlaced(BlockPosition position) {
        return playerPlaced.contains(position);
    }

    @Override
    public Optional<OreOrigin> findByPosition(BlockPosition position) {
        return isPlayerPlaced(position)
            ? Optional.of(new OreOrigin(position, OreOriginType.PLAYER_PLACED))
            : Optional.empty();
    }

    @Override
    public void clearTrackedOrigins(Collection<BlockPosition> positions) {
        if (closed) return;
        Set<BlockPosition> removals = removeFromIndex(positions);
        if (!removals.isEmpty()) writer.enqueueCleanup(new OreOriginChange(removals, Set.of()));
    }

    @Override
    public boolean reserveWrite() {
        return writer.reserve();
    }

    @Override
    public void finishReservedWrite(Collection<BlockPosition> removedPositions, Collection<OreOrigin> savedOrigins) {
        writer.finishReservation(closed ? OreOriginChange.NONE : applyToIndex(removedPositions, savedOrigins));
    }

    @Override
    public void cancelReservedWrite() {
        writer.finishReservation(OreOriginChange.NONE);
    }

    private OreOriginChange applyToIndex(Collection<BlockPosition> removedPositions, Collection<OreOrigin> savedOrigins) {
        Set<BlockPosition> removals = removeFromIndex(removedPositions);
        Set<BlockPosition> additions = new HashSet<>();
        for (OreOrigin origin : savedOrigins) {
            if (origin.type() == OreOriginType.PLAYER_PLACED && playerPlaced.add(origin.position())) {
                if (!removals.remove(origin.position())) additions.add(origin.position());
            }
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
