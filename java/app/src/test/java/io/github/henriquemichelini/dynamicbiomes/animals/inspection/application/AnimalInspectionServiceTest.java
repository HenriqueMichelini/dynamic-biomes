package io.github.henriquemichelini.dynamicbiomes.animals.inspection.application;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.application.AnimalBreedingService;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicy;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.drops.application.AnimalDropService;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.application.AnimalTemperatureStressService;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AnimalInspectionServiceTest {
    @Test
    void inspectionLeavesGameplayRollsUnconsumedAndReportsTheValuesTheyUse() {
        BiomeId biome = new BiomeId("minecraft:snowy_plains");
        SeasonId season = new SeasonId("minecraft:winter");
        BlockPosition position = new BlockPosition(new WorldReference(new UUID(0, 1)), 0, 64, 0);
        AnimalClimateService climate = new AnimalClimateService(
            target -> new BiomeContext(biome, new BiomeProfile(
                biome, new ClimateProfile(new Humidity(0.5), new Temperature(0.25)), new Fertility(0.5)
            )),
            id -> new SeasonProfile(id, new SeasonClimateAdjustment(
                new SeasonalAdjustment(0.0), new SeasonalAdjustment(0.0)
            ))
        );
        CurrentSeasonQuery currentSeason = () -> season;
        AnimalBreedingPolicyProvider policies =
            kind -> Optional.of(new AnimalBreedingPolicy(Map.of(season, 0.4)));
        var rolls = new ArrayDeque<>(List.of(0.09, 0.24, 0.49));
        var breeding = new AnimalBreedingService(policies, currentSeason, climate, rolls::remove);
        var temperature = new AnimalTemperatureStressService(currentSeason, climate, rolls::remove);
        var drops = new AnimalDropService(currentSeason, climate, rolls::remove);
        var inspection = new AnimalInspectionService(policies, currentSeason, climate);

        var report = inspection.inspect(AnimalKind.COW, position);

        assertEquals(3, rolls.size());
        assertEquals(0.10, report.breeding().effective(), 0.00001);
        assertEquals(1, breeding.offspringCount(AnimalKind.COW, position));
        var risk = report.temperatureRisk().orElseThrow();
        assertEquals(0.25, risk.chance(), 0.00001);
        var stress = temperature.assess(position).orElseThrow();
        assertEquals(risk.kind(), stress.kind());
        assertEquals(risk.damage(), stress.damage());
        assertEquals(0.25, report.suitability());
        assertEquals(List.of(2), drops.adjust(position, List.of(6)));
        assertEquals(0, rolls.size());
    }
}
