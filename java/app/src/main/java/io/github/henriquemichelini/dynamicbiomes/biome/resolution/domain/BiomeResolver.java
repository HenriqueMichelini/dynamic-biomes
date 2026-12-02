package io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain;

import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;

public interface BiomeResolver {
    /** @throws UnsupportedBiomeException if the resolved biome has no supported profile */
    BiomeContext resolve(BlockPosition position);

    /** Resolves the biome and the storm intensity applicable at this position. */
    default BiomeContext resolveClimate(BlockPosition position) {
        return resolve(position);
    }
}
