package io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AnimalBreedingPolicyTest {
    private static final SeasonId SPRING = new SeasonId("minecraft:spring");
    private static final SeasonId WINTER = new SeasonId("minecraft:winter");
    private static final DoubleSupplier UNEXPECTED_ROLL = () -> {
        throw new AssertionError("No roll is needed for a certain outcome");
    };

    @Test
    void allowsBreedingInAnUnconfiguredSeasonWithoutRolling() {
        AnimalBreedingPolicy policy = new AnimalBreedingPolicy(Map.of(WINTER, 0.5));

        assertEquals(1, policy.offspringCount(SPRING, 1.0, UNEXPECTED_ROLL));
    }

    @Test
    void resolvesZeroAndFullChancesWithoutRolling() {
        AnimalBreedingPolicy policy = new AnimalBreedingPolicy(
            Map.of(WINTER, 0.0, SPRING, 1.0)
        );

        assertEquals(0, policy.offspringCount(WINTER, 1.5, UNEXPECTED_ROLL));
        assertEquals(1, policy.offspringCount(SPRING, 1.0, UNEXPECTED_ROLL));
    }

    @Test
    void allowsBreedingOnlyForARollStrictlyBelowTheConfiguredChance() {
        AnimalBreedingPolicy policy = new AnimalBreedingPolicy(Map.of(WINTER, 0.5));

        assertEquals(1, policy.offspringCount(WINTER, 1.0, () -> Math.nextDown(0.5)));
        assertEquals(0, policy.offspringCount(WINTER, 1.0, () -> 0.5));
        assertEquals(0, policy.offspringCount(WINTER, 1.0, () -> 0.75));
    }

    @Test
    void scalesTheSeasonalBaseChanceInHarshAndFavorableClimates() {
        AnimalBreedingPolicy policy = new AnimalBreedingPolicy(Map.of(WINTER, 0.6));

        assertEquals(0, policy.offspringCount(WINTER, 0.3, () -> 0.2));
        assertEquals(1, policy.offspringCount(WINTER, 1.5, () -> 0.7));
    }

    @Test
    void favorableClimateRollsForATwinAfterBreedingSucceeds() {
        AnimalBreedingPolicy policy = new AnimalBreedingPolicy(Map.of());

        assertEquals(2, policy.offspringCount(SPRING, 1.5, () -> Math.nextDown(0.5)));
        assertEquals(1, policy.offspringCount(SPRING, 1.5, () -> 0.5));
    }

    @Test
    void reportedBreedingAndBonusChancesMatchGameplayRolls() {
        AnimalBreedingPolicy policy = new AnimalBreedingPolicy(Map.of(WINTER, 0.4));
        var chances = policy.chances(WINTER, 1.5);
        assertEquals(0.4, chances.base());
        assertEquals(0.6, chances.effective(), 0.00001);
        assertEquals(0.5, chances.extraBabyGivenSuccess());

        var failed = List.of(0.61).iterator();
        assertEquals(0, policy.offspringCount(WINTER, 1.5, failed::next));
        var succeeded = List.of(0.59, 0.49).iterator();
        assertEquals(2, policy.offspringCount(WINTER, 1.5, succeeded::next));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 1.01, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsInvalidConfiguredChances(double chance) {
        assertThrows(
            InvalidAnimalBreedingPolicyException.class,
            () -> new AnimalBreedingPolicy(Map.of(WINTER, chance))
        );
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 1.01, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsInvalidRolls(double roll) {
        AnimalBreedingPolicy policy = new AnimalBreedingPolicy(Map.of(WINTER, 0.5));

        assertThrows(
            IllegalArgumentException.class,
            () -> policy.offspringCount(WINTER, 1.0, () -> roll)
        );
    }
}
