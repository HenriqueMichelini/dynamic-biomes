package io.github.henriquemichelini.dynamicbiomes.ore.origin.domain;

import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;

/** Resolves ore origin on the server thread. Positions without a player-placed marker are natural. */
@FunctionalInterface
public interface OreOriginQuery {
    OreOriginType originTypeAt(BlockPosition position);
}
