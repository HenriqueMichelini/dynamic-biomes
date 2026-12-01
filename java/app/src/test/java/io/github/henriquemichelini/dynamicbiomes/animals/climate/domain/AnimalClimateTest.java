package io.github.henriquemichelini.dynamicbiomes.animals.climate.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import org.junit.jupiter.api.Test;

class AnimalClimateTest {
    @Test
    void coldWinterBiomeHasAnAdditionalPenalty() {
        double snowyWinter = suitability(0.34, 0.51, -0.2, 0.1);
        double snowySpring = suitability(0.34, 0.51, 0.0, 0.1);
        double plainsWinter = suitability(0.64, 0.51, -0.2, 0.1);

        assertEquals(0.296, snowyWinter, 0.001);
        assertTrue(snowyWinter < snowySpring);
        assertTrue(snowySpring < plainsWinter);
    }

    @Test
    void mildTemperaturesAndModerateHumidityGiveTheLargestBonus() {
        assertEquals(1.5, suitability(0.6, 0.5, 0, 0), 0.00001);
        assertEquals(1.0, suitability(0.5, 0.5, 0, 0));
        assertTrue(suitability(0.6, 0.0, 0, 0) < 1.5);
        assertTrue(suitability(0.9, 0.5, 0, 0) < 1.0);
    }

    private static double suitability(double temperature, double humidity, double warming, double humidifying) {
        return AnimalClimate.from(
            new ClimateProfile(new Humidity(humidity), new Temperature(temperature)),
            new SeasonClimateAdjustment(new SeasonalAdjustment(warming), new SeasonalAdjustment(humidifying))
        ).suitability();
    }
}
