package io.github.henriquemichelini.dynamicbiomes.animals.inspection.application;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicy;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicy.Chances;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService.Assessment;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress.Risk;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Objects;
import java.util.Optional;

public final class AnimalInspectionService {
    private final AnimalBreedingPolicyProvider policies;
    private final CurrentSeasonQuery currentSeason;
    private final AnimalClimateService climate;

    public AnimalInspectionService(
        AnimalBreedingPolicyProvider policies, CurrentSeasonQuery currentSeason, AnimalClimateService climate
    ) {
        this.policies = Objects.requireNonNull(policies);
        this.currentSeason = Objects.requireNonNull(currentSeason);
        this.climate = Objects.requireNonNull(climate);
    }

    public Report inspect(AnimalKind animal, BlockPosition position) {
        SeasonId season = currentSeason.currentSeason();
        Assessment assessment = climate.assessAt(position, season);
        double suitability = assessment.suitability();
        AnimalBreedingPolicy policy = policies.policyFor(animal).orElse(AnimalBreedingPolicy.DEFAULT);
        Optional<Risk> risk = assessment.climate()
            .flatMap(localClimate -> AnimalTemperatureStress.risk(localClimate.temperature()));

        return new Report(season, assessment, suitability, policy.chances(season, suitability), risk);
    }

    public record Report(
        SeasonId season, Assessment assessment, double suitability, Chances breeding, Optional<Risk> temperatureRisk
    ) {}
}
