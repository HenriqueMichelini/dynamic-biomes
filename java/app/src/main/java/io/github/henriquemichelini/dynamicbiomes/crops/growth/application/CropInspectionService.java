package io.github.henriquemichelini.dynamicbiomes.crops.growth.application;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeClimateQuery;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthChance;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthPolicy;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.UnsupportedCropGrowthPolicyException;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropPerformanceService;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropPerformanceService.Assessment;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceResult;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldCropRule;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldMultiplierRange;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.UnsupportedCropYieldPolicyException;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Optional;
import lombok.NonNull;

public final class CropInspectionService {
    private final BiomeClimateQuery biomeClimate;
    private final CropGrowthPolicyProvider growthPolicies;
    private final CurrentSeasonQuery currentSeason;
    private final CropPerformanceService cropPerformance;
    private final CropYieldPolicyProvider yieldPolicies;

    public CropInspectionService(
        @NonNull BiomeClimateQuery biomeClimate,
        @NonNull CropGrowthPolicyProvider growthPolicies,
        @NonNull CurrentSeasonQuery currentSeason,
        @NonNull CropPerformanceService cropPerformance,
        @NonNull CropYieldPolicyProvider yieldPolicies
    ) {
        this.biomeClimate = biomeClimate;
        this.growthPolicies = growthPolicies;
        this.currentSeason = currentSeason;
        this.cropPerformance = cropPerformance;
        this.yieldPolicies = yieldPolicies;
    }

    public Report inspect(BlockPosition position, CropKind crop) {
        BiomeContext biome;
        try {
            biome = biomeClimate.resolveClimate(position);
        } catch (UnsupportedBiomeException exception) {
            return new Report(crop, exception.biomeId(), Optional.empty(), Optional.empty());
        }

        Optional<CropGrowthPolicy> growthPolicy = growthPolicyFor(biome.biomeId(), crop);
        Optional<CropYieldCropRule> yieldRule = yieldRuleFor(biome.biomeId(), crop);
        Optional<Conditions> conditions = Optional.empty();
        if (growthPolicy.isPresent() || yieldRule.isPresent()) {
            SeasonId season = currentSeason.currentSeason();
            Assessment assessment = cropPerformance.assess(biome, season, crop);
            conditions = Optional.of(new Conditions(
                season,
                assessment,
                growthPolicy.map(policy -> growth(policy, season, assessment.performance())),
                yieldRule.map(rule -> harvest(crop, rule, season, assessment.performance().harvestQuantityFactor()))
            ));
        }
        return new Report(crop, Optional.of(biome.biomeId()), Optional.of(biome.profile()), conditions);
    }

    private Optional<CropGrowthPolicy> growthPolicyFor(BiomeId biome, CropKind crop) {
        try {
            return Optional.of(growthPolicies.policyFor(biome, crop));
        } catch (UnsupportedCropGrowthPolicyException exception) {
            return Optional.empty();
        }
    }

    private Optional<CropYieldCropRule> yieldRuleFor(BiomeId biome, CropKind crop) {
        try {
            return Optional.of(yieldPolicies.policyFor(biome).ruleFor(crop));
        } catch (UnsupportedCropYieldPolicyException exception) {
            return Optional.empty();
        }
    }

    private static Growth growth(CropGrowthPolicy policy, SeasonId season, CropPerformanceResult performance) {
        CropGrowthChance adjustedChance = policy.performanceAdjustedChanceFor(season, performance.growthChanceFactor());
        return new Growth(
            policy, policy.effectiveChanceFor(season), adjustedChance,
            policy.chanceToAdvance(adjustedChance, performance.growthSpeedFactor())
        );
    }

    private static Harvest harvest(CropKind crop, CropYieldCropRule rule, SeasonId season, double quantityFactor) {
        CropYieldMultiplierRange range = rule.multiplierRange();
        return new Harvest(
            range,
            rule.seasonalFactorFor(season),
            rule.effectiveMultiplier(crop, range.minimum(), season, quantityFactor),
            rule.effectiveMultiplier(crop, range.maximum(), season, quantityFactor)
        );
    }

    public record Report(
        CropKind crop, Optional<BiomeId> biomeId, Optional<BiomeProfile> biomeProfile, Optional<Conditions> conditions
    ) {}

    public record Conditions(
        SeasonId season, Assessment assessment, Optional<Growth> growth, Optional<Harvest> harvest
    ) {}

    public record Growth(
        CropGrowthPolicy policy, CropGrowthChance seasonAdjustedChance, CropGrowthChance performanceAdjustedChance,
        CropGrowthChance advanceChance
    ) {}

    public record Harvest(
        CropYieldMultiplierRange configuredRange, double seasonalFactor, double effectiveMinimum, double effectiveMaximum
    ) {}
}
