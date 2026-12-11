package io.github.henriquemichelini.dynamicbiomes.crops.growth.application;

import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeClimateQuery;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthChance;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthDecision;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthPolicy;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.UnsupportedCropGrowthPolicyException;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropPerformanceQuery;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceResult;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Optional;
import lombok.NonNull;

public final class CropGrowthService {
    private final BiomeClimateQuery biomeClimate;
    private final CropGrowthPolicyProvider policyProvider;
    private final CurrentSeasonQuery currentSeasonQuery;
    private final CropPerformanceQuery cropPerformanceQuery;

    public CropGrowthService(
        @NonNull BiomeClimateQuery biomeClimate,
        @NonNull CropGrowthPolicyProvider policyProvider,
        @NonNull CurrentSeasonQuery currentSeasonQuery,
        @NonNull CropPerformanceQuery cropPerformanceQuery
    ) {
        this.biomeClimate = biomeClimate;
        this.policyProvider = policyProvider;
        this.currentSeasonQuery = currentSeasonQuery;
        this.cropPerformanceQuery = cropPerformanceQuery;
    }

    public CropGrowthDecision decideNaturalGrowth(
        @NonNull BlockPosition position,
        @NonNull CropKind cropKind
    ) {
        return naturalGrowthStages(position, cropKind, 1) == 0
            ? CropGrowthDecision.CANCEL_GROWTH
            : CropGrowthDecision.ALLOW_GROWTH;
    }

    public int naturalGrowthStages(
        @NonNull BlockPosition position,
        @NonNull CropKind cropKind,
        int remainingStages
    ) {
        try {
            BiomeContext biomeContext = biomeClimate.resolveClimate(position);
            CropGrowthPolicy policy = policyProvider.policyFor(
                biomeContext.biomeId(),
                cropKind
            );
            SeasonId currentSeason = currentSeasonQuery.currentSeason();
            CropPerformanceResult cropPerformance = cropPerformanceQuery.performanceFor(
                biomeContext, currentSeason, cropKind
            );
            CropGrowthChance performanceAdjustedChance =
                policy.performanceAdjustedChanceFor(currentSeason, cropPerformance.growthChanceFactor());

            if (policy.decide(performanceAdjustedChance) == CropGrowthDecision.CANCEL_GROWTH) {
                return 0;
            }
            return policy.stagesForAllowedGrowth(
                remainingStages,
                cropPerformance.growthSpeedFactor()
            );
        } catch (
            UnsupportedBiomeException
            | UnsupportedCropGrowthPolicyException e
        ) {
            return 1;
        }
    }

    /** The current performance model advances at most one stage per growth proposal. */
    public double catchUpAdvanceChance(Optional<BiomeContext> calmBiome, CropKind crop, SeasonId season) {
        if (calmBiome.isEmpty()) return 1.0;
        BiomeContext biome = calmBiome.get();
        try {
            CropGrowthPolicy policy = policyProvider.policyFor(biome.biomeId(), crop);
            CropPerformanceResult performance = cropPerformanceQuery.performanceFor(biome, season, crop);
            CropGrowthChance chance = policy.performanceAdjustedChanceFor(season, performance.growthChanceFactor());
            return policy.chanceToAdvance(chance, performance.growthSpeedFactor()).value();
        } catch (UnsupportedCropGrowthPolicyException unsupported) {
            return 1.0;
        }
    }
}
