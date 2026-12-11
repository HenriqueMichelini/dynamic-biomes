package io.github.henriquemichelini.dynamicbiomes.ore.origin.domain;

import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Live player-placed markers and write admission on the server thread. */
public interface OreOriginRepository {
    boolean isPlayerPlaced(BlockPosition position);

    /** Accepted removals are applied even when there are no queue slots available. */
    void clearTrackedOrigins(Collection<BlockPosition> positions);

    /** Reserves space for an event that Paper can still cancel. */
    Optional<WriteReservation> reserveWrite();

    /** A single reserved write slot, confined to the server thread. */
    final class WriteReservation {
        private final Consumer<OreOriginChange> complete;
        private boolean finished;

        public WriteReservation(Consumer<OreOriginChange> complete) {
            this.complete = Objects.requireNonNull(complete);
        }

        public void finish(Supplier<OreOriginChange> plan) {
            finishAndGetChange(plan);
        }

        public OreOriginChange finishAndGetChange(Supplier<OreOriginChange> plan) {
            if (finished) throw new IllegalStateException("Ore origin write reservation already finished");
            finished = true;

            OreOriginChange change = OreOriginChange.NONE;
            try {
                change = Objects.requireNonNull(plan.get());
            } finally {
                complete.accept(change);
            }
            return change;
        }

        public void cancel() {
            finish(() -> OreOriginChange.NONE);
        }
    }
}
