package io.github.henriquemichelini.dynamicbiomes.animals.climate.domain;

import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;

public final class AnimalClimate {
    private AnimalClimate() {}

    public static double suitability(ClimateProfile biome, SeasonClimateAdjustment season) {
        double temperature = adjusted(biome.temperature().normalized(), season.temperature());
        double humidity = adjusted(biome.humidity().normalized(), season.humidity());
        double humidityPenalty = Math.max(0.0, Math.abs(humidity - 0.5) - 0.15);
        return Math.max(0.15, temperatureFactor(temperature) * (1.0 - humidityPenalty));
    }

    private static double adjusted(double biomeValue, SeasonalAdjustment seasonAdjustment) {
        return Math.clamp(biomeValue * (1.0 + seasonAdjustment.normalized()), 0.0, 1.0);
    }

    private static double temperatureFactor(double temperature) {
        if (temperature < 0.5) {
            double relativeWarmth = temperature / 0.5;
            return relativeWarmth * relativeWarmth;
        }
        if (temperature <= 0.6) {
            return 1.0 + 5.0 * (temperature - 0.5);
        }
        return 1.5 - 5.0 * (temperature - 0.6);
    }
}
