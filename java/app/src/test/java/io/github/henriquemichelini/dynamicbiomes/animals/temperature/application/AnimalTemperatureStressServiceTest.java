package io.github.henriquemichelini.dynamicbiomes.animals.temperature.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress.Kind;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class AnimalTemperatureStressServiceTest {
    private static final SeasonId SPRING = new SeasonId("minecraft:spring");
    private static final SeasonId SUMMER = new SeasonId("minecraft:summer");
    private static final SeasonId WINTER = new SeasonId("minecraft:winter");
    private static final WorldReference WORLD = new WorldReference(new UUID(0, 1));

    @Test
    void seasonCanPushDifferentBiomesIntoColdAndHeatStress() {
        BlockPosition snowyPlains = new BlockPosition(WORLD, 0, 64, 0);
        BlockPosition desert = new BlockPosition(WORLD, 20, 64, 0);
        AtomicReference<SeasonId> season = new AtomicReference<>(SPRING);
        AnimalClimateService climate = new AnimalClimateService(
            position -> position.equals(snowyPlains) ? biome("snowy_plains", 0.34) : biome("desert", 0.79),
            id -> seasonProfile(id, id.equals(SUMMER) ? 0.2 : id.equals(WINTER) ? -0.2 : 0.0)
        );
        AnimalTemperatureStressService service = new AnimalTemperatureStressService(season::get, climate, () -> 0.0);

        assertTrue(service.assess(snowyPlains).isEmpty());
        assertTrue(service.assess(desert).isEmpty());
        season.set(WINTER);
        assertEquals(Kind.COLD, service.assess(snowyPlains).orElseThrow().kind());
        assertTrue(service.assess(desert).isEmpty());
        season.set(SUMMER);
        assertTrue(service.assess(snowyPlains).isEmpty());
        assertEquals(Kind.HEAT, service.assess(desert).orElseThrow().kind());
    }

    @Test
    void missingBiomeProfilePreservesAnimalHealth() {
        AnimalClimateService climate = new AnimalClimateService(
            position -> { throw new UnsupportedBiomeException("No profile"); },
            id -> seasonProfile(id, -1.0)
        );
        AnimalTemperatureStressService service = new AnimalTemperatureStressService(() -> WINTER, climate, () -> {
            throw new AssertionError("A missing profile should skip the roll");
        });

        assertTrue(service.assess(new BlockPosition(WORLD, 0, 64, 0)).isEmpty());
    }

    private static BiomeContext biome(String name, double temperature) {
        BiomeId id = new BiomeId("minecraft:" + name);
        return new BiomeContext(id, new BiomeProfile(
            id, new ClimateProfile(new Humidity(0.5), new Temperature(temperature)), new Fertility(0.5)
        ));
    }

    private static SeasonProfile seasonProfile(SeasonId id, double temperatureAdjustment) {
        return new SeasonProfile(id, new SeasonClimateAdjustment(
            new SeasonalAdjustment(temperatureAdjustment), new SeasonalAdjustment(0.0)
        ));
    }
}
