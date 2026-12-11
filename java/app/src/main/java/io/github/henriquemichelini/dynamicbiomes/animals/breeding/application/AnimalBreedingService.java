package io.github.henriquemichelini.dynamicbiomes.animals.breeding.application;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ANIMAL_BREEDING;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicy;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicy.Chances;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Objects;
import java.util.function.DoubleSupplier;

public final class AnimalBreedingService {
    private final AnimalBreedingPolicyProvider policyProvider;
    private final CurrentSeasonQuery currentSeasonQuery;
    private final AnimalClimateService climate;
    private final DoubleSupplier variationSource;
    private final Telemetry telemetry;

    public AnimalBreedingService(
        AnimalBreedingPolicyProvider policyProvider,
        CurrentSeasonQuery currentSeasonQuery,
        AnimalClimateService climate,
        DoubleSupplier variationSource
    ) {
        this(policyProvider, currentSeasonQuery, climate, variationSource, Telemetry.disabled());
    }

    public AnimalBreedingService(
        AnimalBreedingPolicyProvider policyProvider,
        CurrentSeasonQuery currentSeasonQuery,
        AnimalClimateService climate,
        DoubleSupplier variationSource,
        Telemetry telemetry
    ) {
        this.policyProvider = Objects.requireNonNull(policyProvider);
        this.currentSeasonQuery = Objects.requireNonNull(currentSeasonQuery);
        this.climate = Objects.requireNonNull(climate);
        this.variationSource = Objects.requireNonNull(variationSource);
        this.telemetry = Objects.requireNonNull(telemetry);
    }

    public int offspringCount(AnimalKind animal, BlockPosition position) {
        long started = telemetry.start(ANIMAL_BREEDING);
        Outcome outcome = Outcome.FAILED;
        try {
            AnimalBreedingPolicy policy = policyProvider.policyFor(animal).orElse(AnimalBreedingPolicy.DEFAULT);
            SeasonId season = currentSeasonQuery.currentSeason();
            double suitability = climate.suitabilityAt(position, season);
            Chances chances = policy.chances(season, suitability);
            int offspring = chances.offspringCount(variationSource);
            outcome = switch (offspring) {
                case 0 -> Outcome.CANCELLED;
                case 2 -> Outcome.INCREASED;
                default -> Outcome.UNCHANGED;
            };
            if (telemetry.shouldLog(ANIMAL_BREEDING)) {
                telemetry.logSample(ANIMAL_BREEDING, outcome,
                    "animal=" + animal + " baseChance=" + chances.base() + " suitability=" + suitability
                        + " effectiveChance=" + chances.effective() + " extraBabyChance=" + chances.extraBabyGivenSuccess()
                        + " offspring=" + offspring);
            }
            return offspring;
        } finally {
            telemetry.finish(ANIMAL_BREEDING, started, outcome);
        }
    }
}
