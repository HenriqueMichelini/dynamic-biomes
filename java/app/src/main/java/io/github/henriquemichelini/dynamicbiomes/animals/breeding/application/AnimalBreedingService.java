package io.github.henriquemichelini.dynamicbiomes.animals.breeding.application;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicy;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Map;
import java.util.Objects;
import java.util.function.DoubleSupplier;

public final class AnimalBreedingService {
    private static final AnimalBreedingPolicy DEFAULT_POLICY = new AnimalBreedingPolicy(Map.of());

    private final AnimalBreedingPolicyProvider policyProvider;
    private final CurrentSeasonQuery currentSeasonQuery;
    private final AnimalClimateService climate;
    private final DoubleSupplier variationSource;

    public AnimalBreedingService(
        AnimalBreedingPolicyProvider policyProvider,
        CurrentSeasonQuery currentSeasonQuery,
        AnimalClimateService climate,
        DoubleSupplier variationSource
    ) {
        this.policyProvider = Objects.requireNonNull(policyProvider);
        this.currentSeasonQuery = Objects.requireNonNull(currentSeasonQuery);
        this.climate = Objects.requireNonNull(climate);
        this.variationSource = Objects.requireNonNull(variationSource);
    }

    public int offspringCount(AnimalKind animal, BlockPosition position) {
        AnimalBreedingPolicy policy = policyProvider.policyFor(animal).orElse(DEFAULT_POLICY);
        SeasonId season = currentSeasonQuery.currentSeason();
        return policy.offspringCount(season, climate.suitabilityAt(position, season), variationSource);
    }
}
