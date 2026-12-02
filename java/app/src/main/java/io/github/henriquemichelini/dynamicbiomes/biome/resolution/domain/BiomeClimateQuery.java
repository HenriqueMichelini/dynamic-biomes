package io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain;

import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;

/** Resolves the biome context with the local storm intensity applicable at the target position. */
@FunctionalInterface
public interface BiomeClimateQuery {
    /** @throws UnsupportedBiomeException if the resolved biome has no supported profile */
    BiomeContext resolveClimate(BlockPosition position);
}
