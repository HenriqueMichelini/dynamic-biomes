package io.github.henriquemichelini.dynamicbiomes.animals.drops.application;

import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.drops.domain.AnimalDropQuantity;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.List;
import java.util.Objects;
import java.util.function.DoubleSupplier;

public final class AnimalDropService {
    private final CurrentSeasonQuery currentSeasonQuery;
    private final AnimalClimateService climate;
    private final DoubleSupplier variationSource;

    public AnimalDropService(
        CurrentSeasonQuery currentSeasonQuery,
        AnimalClimateService climate,
        DoubleSupplier variationSource
    ) {
        this.currentSeasonQuery = Objects.requireNonNull(currentSeasonQuery);
        this.climate = Objects.requireNonNull(climate);
        this.variationSource = Objects.requireNonNull(variationSource);
    }

    public List<Integer> adjust(BlockPosition position, List<Integer> vanillaQuantities) {
        return calculate(position, vanillaQuantities).quantities();
    }

    public Adjustment calculate(BlockPosition position, List<Integer> vanillaQuantities) {
        double suitability = climate.suitabilityAt(position, currentSeasonQuery.currentSeason());
        List<Integer> quantities = vanillaQuantities.stream()
            .map(quantity -> AnimalDropQuantity.adjust(quantity, suitability, variationSource))
            .toList();
        return new Adjustment(suitability, quantities);
    }

    public record Adjustment(double suitability, List<Integer> quantities) {}
}
