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
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Optional;
import java.util.function.Consumer;
import lombok.NonNull;

public final class CropGrowthService {
    private final BiomeClimateQuery biomeClimate;
    private final CropGrowthPolicyProvider policyProvider;
    private final CurrentSeasonQuery currentSeasonQuery;
    private final CropPerformanceQuery cropPerformanceQuery;
    private final Telemetry telemetry;

    public CropGrowthService(
        @NonNull BiomeClimateQuery biomeClimate,
        @NonNull CropGrowthPolicyProvider policyProvider,
        @NonNull CurrentSeasonQuery currentSeasonQuery,
        @NonNull CropPerformanceQuery cropPerformanceQuery
    ) {
        this(biomeClimate, policyProvider, currentSeasonQuery, cropPerformanceQuery, Telemetry.disabled());
    }

    public CropGrowthService(
        @NonNull BiomeClimateQuery biomeClimate,
        @NonNull CropGrowthPolicyProvider policyProvider,
        @NonNull CurrentSeasonQuery currentSeasonQuery,
        @NonNull CropPerformanceQuery cropPerformanceQuery,
        @NonNull Telemetry telemetry
    ) {
        this.biomeClimate = biomeClimate;
        this.policyProvider = policyProvider;
        this.currentSeasonQuery = currentSeasonQuery;
        this.cropPerformanceQuery = cropPerformanceQuery;
        this.telemetry = telemetry;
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
        long started = telemetry.start(Operation.CROP_GROWTH);
        Outcome outcome = Outcome.FAILED;
        String sample = null;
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

            int stages = policy.decide(performanceAdjustedChance) == CropGrowthDecision.CANCEL_GROWTH
                ? 0 : policy.stagesForAllowedGrowth(remainingStages, cropPerformance.growthSpeedFactor());
            outcome = switch (stages) {
                case 0 -> Outcome.CANCELLED;
                case 1 -> Outcome.UNCHANGED;
                default -> Outcome.INCREASED;
            };
            if (telemetry.shouldLog(Operation.CROP_GROWTH)) {
                double seasonalFactor = policy.seasonalFactorFor(currentSeason)
                    .map(factor -> factor.factor()).orElse(1.0);
                sample = "crop=" + cropKind.policyKey()
                    + " biome=" + biomeContext.biomeId().value() + " season=" + currentSeason.value()
                    + " base-chance=" + policy.configuredChance().value() + " seasonal-factor=" + seasonalFactor
                    + " environmental-factor=" + cropPerformance.growthChanceFactor()
                    + " adjusted-chance=" + performanceAdjustedChance.value()
                    + " speed-factor=" + cropPerformance.growthSpeedFactor()
                    + " remaining-stages=" + remainingStages + " stages=" + stages;
            }
            return stages;
        } catch (
            UnsupportedBiomeException
            | UnsupportedCropGrowthPolicyException e
        ) {
            outcome = Outcome.VANILLA;
            if (telemetry.shouldLog(Operation.CROP_GROWTH)) {
                sample = "crop=" + cropKind.policyKey() + " stages=1 reason="
                    + (e instanceof UnsupportedBiomeException ? "unsupported-biome" : "unsupported-policy");
            }
            return 1;
        } finally {
            telemetry.finish(Operation.CROP_GROWTH, started, outcome);
            if (sample != null) telemetry.logSample(Operation.CROP_GROWTH, outcome, sample);
        }
    }

    /** The current performance model advances at most one stage per growth proposal. */
    public double catchUpAdvanceChance(Optional<BiomeContext> calmBiome, CropKind crop, SeasonId season) {
        return catchUpAdvanceChance(calmBiome, crop, season, null);
    }

    public double catchUpAdvanceChance(
        Optional<BiomeContext> calmBiome, CropKind crop, SeasonId season, Consumer<Outcome> sample
    ) {
        long started = telemetry.start(Operation.CROP_CATCH_UP_CHANCE);
        Outcome outcome = Outcome.FAILED;
        try {
            if (calmBiome.isEmpty()) {
                outcome = Outcome.VANILLA;
                return 1.0;
            }
            BiomeContext biome = calmBiome.get();
            CropGrowthPolicy policy = policyProvider.policyFor(biome.biomeId(), crop);
            CropPerformanceResult performance = cropPerformanceQuery.performanceFor(biome, season, crop);
            CropGrowthChance chance = policy.performanceAdjustedChanceFor(season, performance.growthChanceFactor());
            double adjustedChance = policy.chanceToAdvance(chance, performance.growthSpeedFactor()).value();
            outcome = Outcome.OBSERVED;
            return adjustedChance;
        } catch (UnsupportedCropGrowthPolicyException unsupported) {
            outcome = Outcome.VANILLA;
            return 1.0;
        } finally {
            telemetry.finish(Operation.CROP_CATCH_UP_CHANCE, started, outcome);
            if (sample != null) sample.accept(outcome);
        }
    }
}
