package io.github.henriquemichelini.dynamicbiomes.crops.performance.application;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropEnvironmentalState;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import org.junit.jupiter.api.Test;

class CropEnvironmentalStateComposerTest {
    private static final BiomeId FOREST = new BiomeId("minecraft:forest");
    private final CropEnvironmentalStateComposer composer = new CropEnvironmentalStateComposer();

    @Test
    void composesHumidityAndTemperatureFromBiomeVariablesAndSeasonFactors() {
        CropEnvironmentalState state = composer.compose(
            biome(0.80, 0.40, 0.65),
            climate(-0.50, 0.50)
        );

        assertAll(
            () -> assertEquals(1.00, state.humidity().normalized()),
            () -> assertEquals(0.20, state.temperature().normalized())
        );
    }

    @Test
    void usesBiomeFertilityOnlyForSoilFertility() {
        CropEnvironmentalState state = composer.compose(
            biome(0.30, 0.30, 0.70),
            climate(1.00, 1.00)
        );

        assertEquals(0.70, state.soilFertility().normalized());
    }

    @Test
    void usesNeutralDefaultsForUnavailableEnvironmentalContracts() {
        CropEnvironmentalState state = composer.compose(
            biome(0.30, 0.30, 0.70),
            climate(0.00, 0.00)
        );

        assertAll(
            () -> assertEquals(0.50, state.windSpeed().normalized()),
            () -> assertEquals(0.50, state.rainStrength().normalized()),
            () -> assertEquals(0.50, state.solarIncidence().normalized())
        );
    }

    private static BiomeContext biome(double humidity, double temperature, double fertility) {
        BiomeProfile profile = new BiomeProfile(
            FOREST,
            new ClimateProfile(new Humidity(humidity), new Temperature(temperature)),
            new Fertility(fertility)
        );
        return new BiomeContext(FOREST, profile);
    }

    private static SeasonClimateAdjustment climate(double temperatureAdjustment, double humidityAdjustment) {
        return new SeasonClimateAdjustment(
            new SeasonalAdjustment(temperatureAdjustment),
            new SeasonalAdjustment(humidityAdjustment)
        );
    }
}
