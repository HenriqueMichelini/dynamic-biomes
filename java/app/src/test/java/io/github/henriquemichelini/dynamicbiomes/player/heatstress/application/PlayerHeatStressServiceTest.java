package io.github.henriquemichelini.dynamicbiomes.player.heatstress.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import io.github.henriquemichelini.dynamicbiomes.player.heatstress.domain.PlayerHeatStress;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class PlayerHeatStressServiceTest {
    @Test
    void pendingAndUnknownSamplesDoNotAdvanceOrRecoverExposure() {
        BiomeId biome = new BiomeId("minecraft:plains");
        BiomeProfile profile = new BiomeProfile(biome,
            new ClimateProfile(new Humidity(0.64), new Temperature(0.70)), new Fertility(0.75));
        SeasonId summer = new SeasonId("minecraft:summer");
        var seasonal = new SeasonClimateAdjustment(new SeasonalAdjustment(0.12), new SeasonalAdjustment(0.10));
        BlockPosition position = new BlockPosition(new WorldReference(new UUID(0, 1)), 0, -40, 0);
        var terrain = new AtomicReference<>(TerrainClimate.State.PENDING);
        Telemetry telemetry = new Telemetry(() -> 1, Logger.getAnonymousLogger());
        telemetry.configure(true, true);
        var service = new PlayerHeatStressService(
            ignored -> {
                OptionalInt depth = terrain.get() == TerrainClimate.State.UNKNOWN ? OptionalInt.empty() : OptionalInt.of(30);
                return new BiomeContext(biome, profile, Optional.empty(), Optional.empty(),
                    Optional.of(new TerrainClimate(position.y(), 63, terrain.get(), depth)));
            },
            () -> summer,
            season -> new SeasonProfile(season, seasonal),
            telemetry
        );
        PlayerHeatStress stress = new PlayerHeatStress(9);

        assertTrue(service.assess(position, stress).isEmpty());
        terrain.set(TerrainClimate.State.UNKNOWN);
        assertTrue(service.assess(position, stress).isEmpty());
        terrain.set(TerrainClimate.State.CAVE);
        var sample = new AtomicReference<PlayerHeatStressService.Sample>();
        assertEquals(PlayerHeatStress.Effect.DAMAGE, service.assess(position, stress, sample::set).orElseThrow().effect());
        assertEquals(9, sample.get().previousChecks());
        assertEquals(10, sample.get().accumulatedChecks());
        var measurement = telemetry.snapshot().measurements().stream()
            .filter(row -> row.operation() == Operation.PLAYER_HEAT_CHECK).findFirst().orElseThrow();
        assertEquals(2L, measurement.outcomes().get(Outcome.UNAVAILABLE));
        assertEquals(1L, measurement.outcomes().get(Outcome.DAMAGE_REQUESTED));
    }
}
