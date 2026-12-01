package io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress.Kind;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AnimalTemperatureStressTest {
    @ParameterizedTest
    @ValueSource(doubles = {0.30, 0.60, 0.90})
    void comfortableTemperatureDoesNotRollForDamage(double temperature) {
        assertTrue(AnimalTemperatureStress.roll(new Temperature(temperature), () -> {
            throw new AssertionError("Temperatures within the safe range should skip the roll");
        }).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"0.25, COLD", "0.95, HEAT"})
    void bothExtremesCanCauseDamageOrMiss(double temperature, Kind kind) {
        Temperature outsideRange = new Temperature(temperature);

        var risk = AnimalTemperatureStress.risk(outsideRange).orElseThrow();
        assertEquals(kind, risk.kind());
        assertEquals(0.25, risk.chance(), 0.00001);
        assertEquals(2.5, risk.damage(), 0.00001);
        AnimalTemperatureStress stress = AnimalTemperatureStress.roll(outsideRange, () -> 0.24).orElseThrow();

        assertEquals(kind, stress.kind());
        assertEquals(2.5, stress.damage(), 0.00001);
        assertTrue(AnimalTemperatureStress.roll(outsideRange, () -> 0.26).isEmpty());
    }

    @Test
    void theColdestTemperatureCapsChanceAndDamage() {
        Temperature coldest = new Temperature(0.0);

        assertEquals(4.0, AnimalTemperatureStress.roll(coldest, () -> 0.49).orElseThrow().damage());
        assertTrue(AnimalTemperatureStress.roll(coldest, () -> 0.50).isEmpty());
    }
}
