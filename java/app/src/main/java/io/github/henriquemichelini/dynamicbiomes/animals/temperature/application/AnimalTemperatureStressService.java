package io.github.henriquemichelini.dynamicbiomes.animals.temperature.application;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ANIMAL_TEMPERATURE_CHECK;

import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.domain.AnimalClimate;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress.Risk;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

public final class AnimalTemperatureStressService {
    private final CurrentSeasonQuery currentSeason;
    private final AnimalClimateService climate;
    private final DoubleSupplier random;
    private final Telemetry telemetry;

    public AnimalTemperatureStressService(
        CurrentSeasonQuery currentSeason, AnimalClimateService climate, DoubleSupplier random
    ) {
        this(currentSeason, climate, random, Telemetry.disabled());
    }

    public AnimalTemperatureStressService(
        CurrentSeasonQuery currentSeason, AnimalClimateService climate, DoubleSupplier random, Telemetry telemetry
    ) {
        this.currentSeason = Objects.requireNonNull(currentSeason);
        this.climate = Objects.requireNonNull(climate);
        this.random = Objects.requireNonNull(random);
        this.telemetry = Objects.requireNonNull(telemetry);
    }

    public Optional<AnimalTemperatureStress> assess(BlockPosition position) {
        return assess(position, null);
    }

    public Optional<AnimalTemperatureStress> assess(BlockPosition position, Consumer<Sample> capture) {
        long started = telemetry.start(ANIMAL_TEMPERATURE_CHECK);
        Outcome outcome = Outcome.FAILED;
        try {
            Optional<AnimalClimate> localClimate = climate.climateAt(position, currentSeason.currentSeason());
            if (localClimate.isEmpty()) {
                outcome = Outcome.UNAVAILABLE;
                return Optional.empty();
            }
            var temperature = localClimate.get().temperature();
            Optional<Risk> risk = AnimalTemperatureStress.risk(temperature);
            Optional<AnimalTemperatureStress> result = risk.flatMap(value -> value.roll(random));
            outcome = result.isPresent() ? Outcome.DAMAGE_REQUESTED : Outcome.UNCHANGED;
            if (capture != null) {
                capture.accept(new Sample(temperature.normalized(), risk, result));
            }
            return result;
        } finally {
            telemetry.finish(ANIMAL_TEMPERATURE_CHECK, started, outcome);
        }
    }

    public record Sample(double temperature, Optional<Risk> risk, Optional<AnimalTemperatureStress> result) {}
}
