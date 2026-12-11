package io.github.henriquemichelini.dynamicbiomes.animals.breeding.application;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicy;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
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
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class AnimalBreedingServiceTest {
    private static final SeasonId SPRING = new SeasonId("minecraft:spring");
    private static final SeasonId WINTER = new SeasonId("minecraft:winter");
    private static final WorldReference WORLD = new WorldReference(new UUID(0, 1));
    private static final BlockPosition SNOWY = new BlockPosition(WORLD, 0, 64, 0);
    private static final BlockPosition MILD = new BlockPosition(WORLD, 20, 64, 0);

    @Test
    void samplingTheBreedingDecisionUsesTheSameChancesAndRandomDraws() {
        Telemetry telemetry = new Telemetry(() -> 1, Logger.getAnonymousLogger());
        telemetry.configure(true, true);
        AtomicInteger draws = new AtomicInteger();
        AnimalBreedingService service = new AnimalBreedingService(
            animal -> Optional.of(new AnimalBreedingPolicy(Map.of(SPRING, 0.5))),
            () -> SPRING,
            new AnimalClimateService(position -> biome("plains", 0.6),
                id -> new SeasonProfile(id, new SeasonClimateAdjustment(
                    new SeasonalAdjustment(0.0), new SeasonalAdjustment(0.0)
                ))),
            () -> { draws.incrementAndGet(); return 0.25; },
            telemetry
        );

        assertEquals(2, service.offspringCount(AnimalKind.COW, MILD));
        assertEquals(2, draws.get());
        var measurement = telemetry.snapshot().measurements().stream()
            .filter(row -> row.operation() == Operation.ANIMAL_BREEDING).findFirst().orElseThrow();
        assertEquals(1, measurement.total());
        assertEquals(1L, measurement.outcomes().get(Outcome.INCREASED));
    }

    @Test
    void usesCurrentSeasonAndPolicyForTheRequestedAnimal() {
        AtomicReference<SeasonId> season = new AtomicReference<>(SPRING);
        Map<AnimalKind, AnimalBreedingPolicy> policies = Map.of(
            AnimalKind.COW, new AnimalBreedingPolicy(Map.of(WINTER, 0.4)),
            AnimalKind.SHEEP, new AnimalBreedingPolicy(Map.of(WINTER, 0.8))
        );
        AnimalBreedingService service = new AnimalBreedingService(
            animal -> Optional.ofNullable(policies.get(animal)),
            season::get,
            new AnimalClimateService(
                position -> { throw new UnsupportedBiomeException("No biome profile"); },
                id -> { throw new AssertionError("No biome profile is available"); }
            ),
            () -> 0.5
        );

        assertEquals(1, service.offspringCount(AnimalKind.COW, MILD));
        season.set(WINTER);
        assertEquals(0, service.offspringCount(AnimalKind.COW, MILD));
        assertEquals(1, service.offspringCount(AnimalKind.SHEEP, MILD));
    }

    @Test
    void appliesBiomeAndLiveSeasonWithNoExplicitAnimalRule() {
        AtomicReference<SeasonId> season = new AtomicReference<>(SPRING);
        AnimalClimateService climate = new AnimalClimateService(
            position -> position.equals(SNOWY)
                ? biome("snowy_plains", 0.34)
                : biome("plains", 0.64),
            id -> new SeasonProfile(id, new SeasonClimateAdjustment(
                new SeasonalAdjustment(id.equals(WINTER) ? -0.2 : 0.0), new SeasonalAdjustment(0.1)
            ))
        );
        AnimalBreedingService service = new AnimalBreedingService(
            animal -> Optional.empty(), season::get, climate, () -> 0.4
        );

        assertEquals(1, service.offspringCount(AnimalKind.PIG, SNOWY));
        season.set(WINTER);
        assertEquals(0, service.offspringCount(AnimalKind.PIG, SNOWY));
        assertEquals(1, service.offspringCount(AnimalKind.PIG, MILD));
    }

    private static BiomeContext biome(String name, double temperature) {
        BiomeId id = new BiomeId("minecraft:" + name);
        return new BiomeContext(id, new BiomeProfile(
            id, new ClimateProfile(new Humidity(0.51), new Temperature(temperature)), new Fertility(0.5)
        ));
    }
}
