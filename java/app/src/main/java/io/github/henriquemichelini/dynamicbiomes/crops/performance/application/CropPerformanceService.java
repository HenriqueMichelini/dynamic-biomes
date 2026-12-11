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
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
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
    private final Telemetry telemetry;

    public CropPerformanceService(
        @NonNull SeasonProfileProvider seasonProfileProvider,
        @NonNull EnvironmentalStateComposer environmentalStateComposer,
        @NonNull CropPerformanceProfileProvider profileProvider,
        @NonNull CropPerformanceCalculator calculator
    ) {
        this(seasonProfileProvider, environmentalStateComposer, profileProvider, calculator, Telemetry.disabled());
    }

    public CropPerformanceService(
        @NonNull SeasonProfileProvider seasonProfileProvider,
        @NonNull EnvironmentalStateComposer environmentalStateComposer,
        @NonNull CropPerformanceProfileProvider profileProvider,
        @NonNull CropPerformanceCalculator calculator,
        @NonNull Telemetry telemetry
    ) {
        this.seasonProfileProvider = seasonProfileProvider;
        this.environmentalStateComposer = environmentalStateComposer;
        this.profileProvider = profileProvider;
        this.calculator = calculator;
        this.telemetry = telemetry;
    }

    @Override
    public CropPerformanceResult performanceFor(BiomeContext biome, SeasonId season, CropKind crop) {
        return assess(biome, season, crop).performance();
    }

    public Assessment assess(@NonNull BiomeContext biome, @NonNull SeasonId season, @NonNull CropKind crop) {
        long started = telemetry.start(Operation.CROP_PERFORMANCE);
        Outcome outcome = Outcome.FAILED;
        Assessment assessment;
        try {
            assessment = calculateAssessment(biome, season, crop);
            outcome = assessment.preferences().isPresent() ? Outcome.OBSERVED : Outcome.UNAVAILABLE;
        } finally {
            telemetry.finish(Operation.CROP_PERFORMANCE, started, outcome);
        }
        if (telemetry.shouldLog(Operation.CROP_PERFORMANCE)) {
            CropPerformanceResult performance = assessment.performance();
            telemetry.logSample(Operation.CROP_PERFORMANCE, outcome, "crop=" + crop.policyKey()
                + " biome=" + biome.biomeId().value() + " season=" + season.value()
                + " speed-factor=" + performance.growthSpeedFactor()
                + " chance-factor=" + performance.growthChanceFactor()
                + " harvest-factor=" + performance.harvestQuantityFactor());
        }
        return assessment;
    }

    private Assessment calculateAssessment(BiomeContext biome, SeasonId season, CropKind crop) {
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
