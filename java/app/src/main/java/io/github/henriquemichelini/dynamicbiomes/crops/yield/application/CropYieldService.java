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
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import lombok.NonNull;

public final class CropYieldService {
    private final BiomeClimateQuery biomeClimate;
    private final CropYieldPolicyProvider policyProvider;
    private final CurrentSeasonQuery currentSeasonQuery;
    private final CropPerformanceQuery cropPerformanceQuery;
    private final CropYieldMultiplierCalculator multiplierCalculator;
    private final CropYieldQuantityCalculator quantityCalculator;
    private final Telemetry telemetry;

    public CropYieldService(
        @NonNull BiomeClimateQuery biomeClimate,
        @NonNull CropYieldPolicyProvider policyProvider,
        @NonNull CurrentSeasonQuery currentSeasonQuery,
        @NonNull CropPerformanceQuery cropPerformanceQuery,
        @NonNull CropYieldMultiplierCalculator multiplierCalculator,
        @NonNull CropYieldQuantityCalculator quantityCalculator
    ) {
        this(biomeClimate, policyProvider, currentSeasonQuery, cropPerformanceQuery, multiplierCalculator,
            quantityCalculator, Telemetry.disabled());
    }

    public CropYieldService(
        @NonNull BiomeClimateQuery biomeClimate,
        @NonNull CropYieldPolicyProvider policyProvider,
        @NonNull CurrentSeasonQuery currentSeasonQuery,
        @NonNull CropPerformanceQuery cropPerformanceQuery,
        @NonNull CropYieldMultiplierCalculator multiplierCalculator,
        @NonNull CropYieldQuantityCalculator quantityCalculator,
        @NonNull Telemetry telemetry
    ) {
        this.biomeClimate = biomeClimate;
        this.policyProvider = policyProvider;
        this.currentSeasonQuery = currentSeasonQuery;
        this.cropPerformanceQuery = cropPerformanceQuery;
        this.multiplierCalculator = multiplierCalculator;
        this.quantityCalculator = quantityCalculator;
        this.telemetry = telemetry;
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
        long started = telemetry.start(Operation.CROP_HARVEST);
        Outcome outcome = Outcome.FAILED;
        String sample = null;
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

            int quantity = quantityCalculator.calculateForHarvest(
                cropKind, capturedProduceQuantity, effectiveMultiplier, stackCapacity
            );
            outcome = switch (Integer.compare(quantity, capturedProduceQuantity)) {
                case -1 -> Outcome.DECREASED;
                case 1 -> Outcome.INCREASED;
                default -> Outcome.UNCHANGED;
            };
            if (telemetry.shouldLog(Operation.CROP_HARVEST)) {
                sample = "crop=" + cropKind.policyKey()
                    + " biome=" + biomeContext.biomeId().value() + " season=" + currentSeason.value()
                    + " selected-multiplier=" + selectedMultiplier + " effective-multiplier=" + effectiveMultiplier
                    + " vanilla-quantity=" + capturedProduceQuantity + " quantity=" + quantity;
            }
            return quantity;
        } catch (
            UnsupportedBiomeException
            | UnsupportedCropYieldPolicyException e
        ) {
            outcome = Outcome.VANILLA;
            if (telemetry.shouldLog(Operation.CROP_HARVEST)) {
                sample = "crop=" + cropKind.policyKey()
                    + " vanilla-quantity=" + capturedProduceQuantity + " reason="
                    + (e instanceof UnsupportedBiomeException ? "unsupported-biome" : "unsupported-policy");
            }
            return capturedProduceQuantity;
        } finally {
            telemetry.finish(Operation.CROP_HARVEST, started, outcome);
            if (sample != null) telemetry.logSample(Operation.CROP_HARVEST, outcome, sample);
        }
    }
}
