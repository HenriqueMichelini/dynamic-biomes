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
        return risk(temperature)
            .filter(risk -> random.getAsDouble() < risk.chance())
            .map(risk -> new AnimalTemperatureStress(risk.kind(), risk.damage()));
    }

    public static Optional<Risk> risk(Temperature temperature) {
        double value = temperature.normalized();
        if (value < COLD_LIMIT) {
            return Optional.of(risk(Kind.COLD, COLD_LIMIT - value));
        }
        if (value > HEAT_LIMIT) {
            return Optional.of(risk(Kind.HEAT, value - HEAT_LIMIT));
        }
        return Optional.empty();
    }

    private static Risk risk(Kind kind, double beyondLimit) {
        double severity = Math.min(1.0, beyondLimit / SEVERITY_RANGE);
        return new Risk(kind, MAX_CHANCE * severity, 1.0 + 3.0 * severity);
    }

    public record Risk(Kind kind, double chance, double damage) {}

    public enum Kind {
        COLD, HEAT
    }
}
