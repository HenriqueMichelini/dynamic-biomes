package io.github.henriquemichelini.dynamicbiomes.animals.climate.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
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
        BiomeId biomeId = new BiomeId("minecraft:plains");
        BiomeProfile profile = new BiomeProfile(
            biomeId, new ClimateProfile(new Humidity(humidity), new Temperature(temperature)), new Fertility(0.5)
        );
        ClimateProfile effective = new BiomeContext(biomeId, profile).effectiveClimate(
            1.0 + humidifying, 1.0 + warming
        );
        return new AnimalClimate(effective.temperature(), effective.humidity()).suitability();
    }
}
