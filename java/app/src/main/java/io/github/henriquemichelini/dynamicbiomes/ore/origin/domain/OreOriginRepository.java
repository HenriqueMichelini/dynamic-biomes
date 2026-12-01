package io.github.henriquemichelini.dynamicbiomes.ore.origin.domain;

import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Collection;
import java.util.Optional;

/** Live ore origins and write admission on the server thread. */
public interface OreOriginRepository {
    Optional<OreOrigin> findByPosition(BlockPosition position);

    /** Accepted removals are applied even when there are no queue slots available. */
    void clearTrackedOrigins(Collection<BlockPosition> positions);

    default boolean isPlayerPlaced(BlockPosition position) {
        return findByPosition(position).filter(origin -> origin.type() == OreOriginType.PLAYER_PLACED).isPresent();
    }

    /** Reserves space for an event that Paper can still cancel. */
    default boolean reserveWrite() {
        return true;
    }

    void finishReservedWrite(Collection<BlockPosition> removedPositions, Collection<OreOrigin> savedOrigins);

    default void cancelReservedWrite() {}
}
