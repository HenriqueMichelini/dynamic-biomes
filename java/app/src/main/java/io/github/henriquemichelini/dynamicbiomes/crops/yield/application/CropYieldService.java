package io.github.henriquemichelini.dynamicbiomes.crops.yield.application;

import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeClimateQuery;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropPerformanceQuery;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceResult;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldCropRule;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldMultiplierCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldQuantityCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.UnsupportedCropYieldPolicyException;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import lombok.NonNull;

public final class CropYieldService {
    private final BiomeClimateQuery biomeClimate;
    private final CropYieldPolicyProvider policyProvider;
    private final CurrentSeasonQuery currentSeasonQuery;
    private final CropPerformanceQuery cropPerformanceQuery;
    private final CropYieldMultiplierCalculator multiplierCalculator;
    private final CropYieldQuantityCalculator quantityCalculator;

    public CropYieldService(
        @NonNull BiomeClimateQuery biomeClimate,
        @NonNull CropYieldPolicyProvider policyProvider,
        @NonNull CurrentSeasonQuery currentSeasonQuery,
        @NonNull CropPerformanceQuery cropPerformanceQuery,
        @NonNull CropYieldMultiplierCalculator multiplierCalculator,
        @NonNull CropYieldQuantityCalculator quantityCalculator
    ) {
        this.biomeClimate = biomeClimate;
        this.policyProvider = policyProvider;
        this.currentSeasonQuery = currentSeasonQuery;
        this.cropPerformanceQuery = cropPerformanceQuery;
        this.multiplierCalculator = multiplierCalculator;
        this.quantityCalculator = quantityCalculator;
    }

    public int calculateProduceQuantity(
        @NonNull BlockPosition position,
        @NonNull CropKind cropKind,
        int capturedProduceQuantity
    ) {
        return calculateProduceQuantity(position, cropKind, capturedProduceQuantity, Integer.MAX_VALUE);
    }

    public int calculateProduceQuantity(
        @NonNull BlockPosition position,
        @NonNull CropKind cropKind,
        int capturedProduceQuantity,
        int stackCapacity
    ) {
        try {
            BiomeContext biomeContext = biomeClimate.resolveClimate(position);
            CropYieldCropRule rule = policyProvider.policyFor(biomeContext.biomeId()).ruleFor(cropKind);
            double selectedMultiplier = multiplierCalculator.calculate(rule.multiplierRange());
            SeasonId currentSeason = currentSeasonQuery.currentSeason();
            CropPerformanceResult cropPerformance = cropPerformanceQuery.performanceFor(
                biomeContext, currentSeason, cropKind
            );
            double effectiveMultiplier = rule.effectiveMultiplier(
                cropKind, selectedMultiplier, currentSeason, cropPerformance.harvestQuantityFactor()
            );

            return quantityCalculator.calculateForHarvest(
                cropKind, capturedProduceQuantity, effectiveMultiplier, stackCapacity
            );
        } catch (
            UnsupportedBiomeException
            | UnsupportedCropYieldPolicyException e
        ) {
            return capturedProduceQuantity;
        }
    }
}
