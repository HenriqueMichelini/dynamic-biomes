package io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import org.junit.jupiter.api.Test;

class StormIntensityTest {
    @Test
    void usesTheStormSeedAndCanonicalBiomeIdForAStableIntensity() {
        BiomeId plains = new BiomeId("minecraft:plains");
        BiomeId sunflowerPlains = new BiomeId("minecraft:sunflower_plains");
        StormIntensity intensity = StormIntensity.forBiome(123L, plains);

        assertEquals(intensity, StormIntensity.forBiome(123L, plains));
        assertNotEquals(intensity, StormIntensity.forBiome(123L, sunflowerPlains));
        assertNotEquals(intensity, StormIntensity.forBiome(124L, plains));
        assertTrue(intensity.normalized() >= 0.0 && intensity.normalized() <= 1.0);
    }

    @Test
    void mapsOneIntensityToAllThreeApprovedRanges() {
        StormIntensity weak = new StormIntensity(0.0);
        StormIntensity strong = new StormIntensity(1.0);
        assertEquals(0.10, weak.humidityIncrease(), 1e-12);
        assertEquals(0.20, strong.humidityIncrease(), 1e-12);
        assertEquals(0.07, weak.temperatureDrop(), 1e-12);
        assertEquals(0.15, strong.temperatureDrop(), 1e-12);
        assertEquals(0.60, weak.rainStrength(), 1e-12);
        assertEquals(0.90, strong.rainStrength(), 1e-12);
        assertThrows(IllegalArgumentException.class, () -> new StormIntensity(Double.NaN));
    }
}
