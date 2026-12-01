package io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain;

import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import java.util.Optional;
import java.util.function.DoubleSupplier;

public record AnimalTemperatureStress(Kind kind, double damage) {
    private static final double COLD_LIMIT = 0.30;
    private static final double HEAT_LIMIT = 0.90;
    private static final double SEVERITY_RANGE = 0.10;
    private static final double MAX_CHANCE = 0.50;

    public static Optional<AnimalTemperatureStress> roll(Temperature temperature, DoubleSupplier random) {
        double value = temperature.normalized();
        if (value < COLD_LIMIT) {
            return roll(Kind.COLD, COLD_LIMIT - value, random);
        }
        if (value > HEAT_LIMIT) {
            return roll(Kind.HEAT, value - HEAT_LIMIT, random);
        }
        return Optional.empty();
    }

    private static Optional<AnimalTemperatureStress> roll(Kind kind, double beyondLimit, DoubleSupplier random) {
        double severity = Math.min(1.0, beyondLimit / SEVERITY_RANGE);
        if (random.getAsDouble() < MAX_CHANCE * severity) {
            return Optional.of(new AnimalTemperatureStress(kind, 1.0 + 3.0 * severity));
        }
        return Optional.empty();
    }

    public enum Kind {
        COLD, HEAT
    }
}
