package io.github.henriquemichelini.dynamicbiomes.animals.climate.domain;

import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;

public record AnimalClimate(Temperature temperature, Humidity humidity) {
    public static AnimalClimate from(ClimateProfile biome, SeasonClimateAdjustment season) {
        return new AnimalClimate(
            new Temperature(adjusted(biome.temperature().normalized(), season.temperature())),
            new Humidity(adjusted(biome.humidity().normalized(), season.humidity()))
        );
    }

    public double suitability() {
        double humidityPenalty = Math.max(0.0, Math.abs(humidity.normalized() - 0.5) - 0.15);
        return Math.max(0.15, temperatureFactor(temperature.normalized()) * (1.0 - humidityPenalty));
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
