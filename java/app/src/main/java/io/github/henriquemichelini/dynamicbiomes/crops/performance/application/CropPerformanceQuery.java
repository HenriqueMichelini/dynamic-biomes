package io.github.henriquemichelini.dynamicbiomes.crops.performance.application;

import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceResult;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;

@FunctionalInterface
public interface CropPerformanceQuery {
    CropPerformanceResult performanceFor(BiomeContext biome, SeasonId season, CropKind crop);
}
