package io.github.henriquemichelini.dynamicbiomes.crops.performance.application;

import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropEnvironmentalState;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.NormalizedEnvironmentalValue;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import lombok.NonNull;

public final class CropEnvironmentalStateComposer implements EnvironmentalStateComposer {

    private static final NormalizedEnvironmentalValue NEUTRAL_ENVIRONMENTAL_VALUE =
        new NormalizedEnvironmentalValue(0.50);

    @Override
    public CropEnvironmentalState compose(
        @NonNull BiomeProfile biomeProfile,
        @NonNull SeasonClimateAdjustment seasonClimate
    ) {
        NormalizedEnvironmentalValue windSpeed = NEUTRAL_ENVIRONMENTAL_VALUE;
        NormalizedEnvironmentalValue rainStrength = NEUTRAL_ENVIRONMENTAL_VALUE;

        NormalizedEnvironmentalValue humidity =
            seasonAdjustedEnvironmentalValue(
                biomeProfile.climate().humidity().normalized(),
                seasonClimate.humidity()
            );

        NormalizedEnvironmentalValue temperature =
            seasonAdjustedEnvironmentalValue(
                biomeProfile.climate().temperature().normalized(),
                seasonClimate.temperature()
            );

        NormalizedEnvironmentalValue solarIncidence =
            NEUTRAL_ENVIRONMENTAL_VALUE;

        NormalizedEnvironmentalValue soilFertility = environmentalValue(
            biomeProfile.fertility().normalized()
        );

        return new CropEnvironmentalState(
            windSpeed,
            rainStrength,
            humidity,
            temperature,
            solarIncidence,
            soilFertility
        );
    }

    private static NormalizedEnvironmentalValue seasonAdjustedEnvironmentalValue(
        double biomeNormalizedValue,
        SeasonalAdjustment seasonAdjustment
    ) {
        double seasonAdjustmentFactor = 1.0 + seasonAdjustment.normalized();
        double adjustedValue = biomeNormalizedValue * seasonAdjustmentFactor;

        return environmentalValue(clamp01(adjustedValue));
    }

    private static NormalizedEnvironmentalValue environmentalValue(
        double normalizedValue
    ) {
        return new NormalizedEnvironmentalValue(normalizedValue);
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
