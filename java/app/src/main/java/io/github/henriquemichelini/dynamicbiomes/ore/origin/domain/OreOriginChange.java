package io.github.henriquemichelini.dynamicbiomes.ore.origin.domain;

import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** One change to the set of player-placed markers. Apply removals before additions. */
public record OreOriginChange(Set<BlockPosition> removals, Set<BlockPosition> additions) {
    public static final OreOriginChange NONE = new OreOriginChange(Set.of(), Set.of());

    public OreOriginChange {
        removals = removals.isEmpty() ? Set.of() : Collections.unmodifiableSet(new HashSet<>(removals));
        additions = additions.isEmpty() ? Set.of() : Collections.unmodifiableSet(new HashSet<>(additions));
    }

    public boolean isEmpty() {
        return removals.isEmpty() && additions.isEmpty();
    }
}
