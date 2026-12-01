package io.github.henriquemichelini.dynamicbiomes.animals.temperature.application;

import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Objects;
import java.util.Optional;
import java.util.function.DoubleSupplier;

public final class AnimalTemperatureStressService {
    private final CurrentSeasonQuery currentSeason;
    private final AnimalClimateService climate;
    private final DoubleSupplier random;

    public AnimalTemperatureStressService(
        CurrentSeasonQuery currentSeason, AnimalClimateService climate, DoubleSupplier random
    ) {
        this.currentSeason = Objects.requireNonNull(currentSeason);
        this.climate = Objects.requireNonNull(climate);
        this.random = Objects.requireNonNull(random);
    }

    public Optional<AnimalTemperatureStress> assess(BlockPosition position) {
        return climate.climateAt(position, currentSeason.currentSeason())
            .flatMap(localClimate -> AnimalTemperatureStress.roll(localClimate.temperature(), random));
    }
}
