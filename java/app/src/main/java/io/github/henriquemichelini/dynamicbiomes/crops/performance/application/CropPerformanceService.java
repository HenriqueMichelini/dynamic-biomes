package io.github.henriquemichelini.dynamicbiomes.crops.performance.application;

import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropEnvironmentalState;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceProfile;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceResult;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.UnsupportedCropPerformanceProfileException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import java.util.Optional;
import java.util.OptionalDouble;
import lombok.NonNull;

public final class CropPerformanceService implements CropPerformanceQuery {

    private static final CropPerformanceResult NEUTRAL_PERFORMANCE =
        new CropPerformanceResult(OptionalDouble.empty(), 1.0, 1.0, 1.0);

    private final SeasonProfileProvider seasonProfileProvider;
    private final EnvironmentalStateComposer environmentalStateComposer;
    private final CropPerformanceProfileProvider profileProvider;
    private final CropPerformanceCalculator calculator;

    public CropPerformanceService(
        @NonNull SeasonProfileProvider seasonProfileProvider,
        @NonNull EnvironmentalStateComposer environmentalStateComposer,
        @NonNull CropPerformanceProfileProvider profileProvider,
        @NonNull CropPerformanceCalculator calculator
    ) {
        this.seasonProfileProvider = seasonProfileProvider;
        this.environmentalStateComposer = environmentalStateComposer;
        this.profileProvider = profileProvider;
        this.calculator = calculator;
    }

    @Override
    public CropPerformanceResult performanceFor(BiomeContext biome, SeasonId season, CropKind crop) {
        return assess(biome, season, crop).performance();
    }

    public Assessment assess(@NonNull BiomeContext biome, @NonNull SeasonId season, @NonNull CropKind crop) {
        SeasonClimateAdjustment climate = seasonProfileProvider.profileFor(season).climateAdjustment();
        CropEnvironmentalState environment = environmentalStateComposer.compose(biome, climate);
        CropPerformanceProfile profile;
        try {
            profile = profileProvider.profileFor(crop);
        } catch (UnsupportedCropPerformanceProfileException exception) {
            return new Assessment(climate, environment, Optional.empty(), NEUTRAL_PERFORMANCE);
        }
        return new Assessment(climate, environment, Optional.of(profile), calculator.calculate(profile, environment));
    }

    public record Assessment(
        SeasonClimateAdjustment seasonClimate,
        CropEnvironmentalState environment,
        Optional<CropPerformanceProfile> preferences,
        CropPerformanceResult performance
    ) {}
}
