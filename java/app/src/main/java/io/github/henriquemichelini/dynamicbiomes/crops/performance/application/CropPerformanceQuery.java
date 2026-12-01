package io.github.henriquemichelini.dynamicbiomes.crops.performance.application;

import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceResult;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;

@FunctionalInterface
public interface CropPerformanceQuery {
    CropPerformanceResult performanceFor(BiomeProfile biome, SeasonId season, CropKind crop);
}
