package io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain;

import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.util.Map;
import java.util.function.DoubleSupplier;

public record AnimalBreedingPolicy(Map<SeasonId, Double> seasonalChances) {
    public static final AnimalBreedingPolicy DEFAULT = new AnimalBreedingPolicy(Map.of());

    public AnimalBreedingPolicy {
        seasonalChances = Map.copyOf(seasonalChances);
        seasonalChances.forEach((season, chance) -> {
            if (!isUnitValue(chance)) {
                throw new InvalidAnimalBreedingPolicyException(
                    "Breeding chance for " + season.value() + " must be within [0.0, 1.0]"
                );
            }
        });
    }

    public Chances chances(SeasonId season, double suitability) {
        double base = seasonalChances.getOrDefault(season, 1.0);
        return new Chances(base, Math.min(1.0, base * suitability), Math.max(0.0, suitability - 1.0));
    }

    public int offspringCount(SeasonId season, double suitability, DoubleSupplier variationSource) {
        return chances(season, suitability).offspringCount(variationSource);
    }

    public record Chances(double base, double effective, double extraBabyGivenSuccess) {
        public int offspringCount(DoubleSupplier variationSource) {
            if (!passes(effective, variationSource)) {
                return 0;
            }
            return passes(extraBabyGivenSuccess, variationSource) ? 2 : 1;
        }
    }

    private static boolean passes(double chance, DoubleSupplier variationSource) {
        if (chance == 1.0) {
            return true;
        }
        if (chance == 0.0) {
            return false;
        }

        double roll = variationSource.getAsDouble();
        if (!isUnitValue(roll)) {
            throw new IllegalArgumentException("Breeding chance roll must be within [0.0, 1.0]");
        }
        return roll < chance;
    }

    private static boolean isUnitValue(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 1.0;
    }
}
