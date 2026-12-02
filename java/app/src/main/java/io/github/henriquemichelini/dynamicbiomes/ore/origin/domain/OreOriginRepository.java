package io.github.henriquemichelini.dynamicbiomes.ore.origin.domain;

import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Live ore origins and write admission on the server thread. */
public interface OreOriginRepository {
    Optional<OreOrigin> findByPosition(BlockPosition position);

    /** Accepted removals are applied even when there are no queue slots available. */
    void clearTrackedOrigins(Collection<BlockPosition> positions);

    default boolean isPlayerPlaced(BlockPosition position) {
        return findByPosition(position).filter(origin -> origin.type() == OreOriginType.PLAYER_PLACED).isPresent();
    }

    /** Reserves space for an event that Paper can still cancel. */
    Optional<WriteReservation> reserveWrite();

    /** A single reserved write slot, confined to the server thread. */
    final class WriteReservation {
        private final Consumer<Write> complete;
        private boolean finished;

        public WriteReservation(Consumer<Write> complete) {
            this.complete = Objects.requireNonNull(complete);
        }

        public void finish(Supplier<Write> plan) {
            if (finished) throw new IllegalStateException("Ore origin write reservation already finished");
            finished = true;

            Write write = Write.NONE;
            try {
                write = Objects.requireNonNull(plan.get());
            } finally {
                complete.accept(write);
            }
        }

        public void cancel() {
            finish(() -> Write.NONE);
        }
    }

    record Write(Set<BlockPosition> removals, List<OreOrigin> additions) {
        public static final Write NONE = new Write(Set.of(), List.of());

        public Write {
            removals = Set.copyOf(removals);
            additions = List.copyOf(additions);
        }

        public boolean isEmpty() {
            return removals.isEmpty() && additions.isEmpty();
        }
    }
}
