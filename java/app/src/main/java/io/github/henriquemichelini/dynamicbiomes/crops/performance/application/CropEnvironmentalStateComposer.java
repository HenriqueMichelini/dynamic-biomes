package io.github.henriquemichelini.dynamicbiomes.crops.performance.application;

import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.StormIntensity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropEnvironmentalState;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.NormalizedEnvironmentalValue;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import lombok.NonNull;

public final class CropEnvironmentalStateComposer implements EnvironmentalStateComposer {

    private static final NormalizedEnvironmentalValue NEUTRAL_ENVIRONMENTAL_VALUE =
        new NormalizedEnvironmentalValue(0.50);

    @Override
    public CropEnvironmentalState compose(
        @NonNull BiomeContext biome,
        @NonNull SeasonClimateAdjustment seasonClimate
    ) {
        ClimateProfile climate = biome.effectiveClimate(
            seasonClimate.humidity().factor(), seasonClimate.temperature().factor()
        );
        NormalizedEnvironmentalValue rainStrength = biome.stormIntensity()
            .map(StormIntensity::rainStrength)
            .map(NormalizedEnvironmentalValue::new)
            .orElse(NEUTRAL_ENVIRONMENTAL_VALUE);

        return new CropEnvironmentalState(
            NEUTRAL_ENVIRONMENTAL_VALUE,
            rainStrength,
            new NormalizedEnvironmentalValue(climate.humidity().normalized()),
            new NormalizedEnvironmentalValue(climate.temperature().normalized()),
            NEUTRAL_ENVIRONMENTAL_VALUE,
            new NormalizedEnvironmentalValue(biome.profile().fertility().normalized())
        );
    }
}
