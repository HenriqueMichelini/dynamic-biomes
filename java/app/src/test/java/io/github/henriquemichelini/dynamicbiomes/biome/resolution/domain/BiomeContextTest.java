package io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState.DayPhase;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState.SkyWeather;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.StormIntensity;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.EcologicalRegionId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BiomeContextTest {
    private static final BiomeId PLAINS = new BiomeId("minecraft:plains");
    private static final BiomeProfile PLAINS_PROFILE = profileFor(PLAINS);

    @Test
    void containsResolvedIdentityAndMatchingStaticProfile() {
        BiomeContext context = new BiomeContext(PLAINS, PLAINS_PROFILE);

        assertAll(
            () -> assertEquals(PLAINS, context.biomeId()),
            () -> assertEquals(PLAINS_PROFILE, context.profile()),
            () -> assertEquals(Optional.empty(), context.ecologicalState())
        );
    }

    @Test
    void carriesOptionalEcologicalStateAlongsideTheStaticProfile() {
        EcologicalRegionState observation = new EcologicalRegionState(
            new EcologicalRegionId(new WorldReference(new UUID(0, 1)), 0, 0),
            SkyWeather.THUNDER,
            DayPhase.NIGHT
        );

        BiomeContext context = new BiomeContext(
            PLAINS, PLAINS_PROFILE, Optional.of(observation)
        );

        assertEquals(Optional.of(observation), context.ecologicalState());
        assertEquals(PLAINS_PROFILE, context.profile());
    }

    @Test
    void appliesTheStormAfterSeasonalClimateAndKeepsTheProfileIntact() {
        BiomeContext clear = new BiomeContext(PLAINS, PLAINS_PROFILE);
        BiomeContext exposed = new BiomeContext(
            PLAINS, PLAINS_PROFILE, Optional.empty(), Optional.of(new StormIntensity(0.5))
        );

        assertEquals(new ClimateProfile(new Humidity(0.55), new Temperature(0.45)),
            clear.effectiveClimate(1.1, 0.9));
        ClimateProfile effective = exposed.effectiveClimate(1.1, 0.9);
        assertEquals(0.70, effective.humidity().normalized(), 1e-12);
        assertEquals(0.34, effective.temperature().normalized(), 1e-12);
        assertEquals(0.89, exposed.effectiveClimate(1.0, 3.0).temperature().normalized(), 1e-12);
        assertEquals(1.0, exposed.effectiveClimate(1.8, 1.0).humidity().normalized());
        assertEquals(0.0, exposed.effectiveClimate(1.0, 0.1).temperature().normalized());
        assertEquals(PLAINS_PROFILE, exposed.profile());
    }

    @Test
    void rejectsMissingIdentityOrProfile() {
        assertAll(
            () -> assertThrows(NullPointerException.class, () -> new BiomeContext(null, PLAINS_PROFILE)),
            () -> assertThrows(NullPointerException.class, () -> new BiomeContext(PLAINS, null))
        );
    }

    @Test
    void combinesSeasonStormAndOutdoorElevationWithoutChangingHumidityAtHeight() {
        ClimateProfile lowland = climateAt(80, 80, TerrainClimate.State.OPEN, OptionalInt.empty());
        ClimateProfile mountain = climateAt(160, 80, TerrainClimate.State.OPEN, OptionalInt.empty());
        ClimateProfile openBelowSea = climateAt(16, 80, TerrainClimate.State.OPEN, OptionalInt.empty());

        assertEquals(0.70, lowland.humidity().normalized(), 1e-12);
        assertEquals(lowland.humidity(), mountain.humidity());
        assertEquals(lowland, openBelowSea);
        assertEquals(0.34, lowland.temperature().normalized(), 1e-12);
        assertEquals(0.22, mountain.temperature().normalized(), 1e-12);
    }

    @Test
    void lowerCavesKeepTheirSeasonalBaselineAndPendingTerrainAddsNoAdjustment() {
        ClimateProfile pending = climateAt(16, 80, TerrainClimate.State.PENDING, OptionalInt.of(21));
        ClimateProfile high = climateAt(160, 80, TerrainClimate.State.CAVE, OptionalInt.of(21));
        ClimateProfile shallow = climateAt(48, 80, TerrainClimate.State.CAVE, OptionalInt.of(21));
        ClimateProfile deep = climateAt(16, 80, TerrainClimate.State.CAVE, OptionalInt.of(21));

        assertEquals(0.45, pending.temperature().normalized(), 1e-12);
        assertEquals(0.55, pending.humidity().normalized(), 1e-12);
        assertEquals(0.33, high.temperature().normalized(), 1e-12);
        assertEquals(0.55, high.humidity().normalized(), 1e-12);
        assertEquals(0.525, shallow.temperature().normalized(), 1e-12);
        assertEquals(0.60, deep.temperature().normalized(), 1e-12);
        assertEquals(0.63, shallow.humidity().normalized(), 1e-12);
        assertEquals(0.71, deep.humidity().normalized(), 1e-12);
    }

    private static ClimateProfile climateAt(int y, int seaLevel, TerrainClimate.State state, OptionalInt depth) {
        Optional<StormIntensity> storm = state == TerrainClimate.State.OPEN
            ? Optional.of(new StormIntensity(0.5)) : Optional.empty();
        BiomeContext context = new BiomeContext(PLAINS, PLAINS_PROFILE, Optional.empty(), storm,
            Optional.of(new TerrainClimate(y, seaLevel, state, depth)));
        return context.effectiveClimate(1.1, 0.9);
    }

    @Test
    void rejectsProfileForDifferentBiomeIdentity() {
        BiomeProfile desertProfile = profileFor(new BiomeId("minecraft:desert"));

        assertThrows(
            IllegalArgumentException.class,
            () -> new BiomeContext(PLAINS, desertProfile)
        );
    }

    private static BiomeProfile profileFor(BiomeId biomeId) {
        return new BiomeProfile(
            biomeId,
            new ClimateProfile(new Humidity(0.5), new Temperature(0.5)),
            new Fertility(0.5)
        );
    }
}
