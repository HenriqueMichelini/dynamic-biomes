package io.github.henriquemichelini.dynamicbiomes.crops.yield.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CropYieldDomainTest {
    private static final BiomeId FOREST = new BiomeId("minecraft:forest");
    private static final SeasonId SPRING = new SeasonId("minecraft:spring");
    private static final SeasonId WINTER = new SeasonId("minecraft:winter");

    @Test
    void validatesMultiplierRange() {
        assertThrows(InvalidCropYieldPolicyException.class, () -> new CropYieldMultiplierRange(-0.1, 1.0));
        assertThrows(InvalidCropYieldPolicyException.class, () -> new CropYieldMultiplierRange(1.1, 1.0));
        assertThrows(InvalidCropYieldPolicyException.class, () -> new CropYieldMultiplierRange(1.0, Double.NaN));
    }

    @Test
    void selectsMultiplierWithinConfiguredRange() {
        CropYieldMultiplierCalculator calculator = new CropYieldMultiplierCalculator(() -> 0.25);

        assertEquals(1.5, calculator.calculate(new CropYieldMultiplierRange(1.0, 3.0)));
        assertEquals(2.0, calculator.calculate(new CropYieldMultiplierRange(2.0, 2.0)));
    }

    @Test
    void calculatesQuantityWithProbabilisticRounding() {
        assertEquals(
            3,
            new CropYieldQuantityCalculator(() -> 0.49).calculate(2, 1.25)
        );
        assertEquals(
            2,
            new CropYieldQuantityCalculator(() -> 0.50).calculate(2, 1.25)
        );
    }

    @Test
    void permitsZeroAdjustedProduceQuantity() {
        assertEquals(
            0,
            new CropYieldQuantityCalculator(() -> {
                throw new AssertionError("No variation needed for exact zero");
            }).calculate(3, 0.0)
        );
    }

    @Test
    void rejectsInvalidQuantitiesAndOverflow() {
        CropYieldQuantityCalculator calculator = new CropYieldQuantityCalculator(() -> 0.0);

        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(-1, 1.0));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(1, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(Integer.MAX_VALUE, 2.0));
    }

    @ParameterizedTest
    @CsvSource({
        "MELON, 4, 2.0, 64, 8",
        "MELON, 6, 1.5, 64, 9",
        "MELON, 5, 1.9, 64, 5",
        "MELON, 9, 2.0, 64, 9",
        "MELON, 12, 2.0, 64, 12",
        "MELON, 12, 0.5, 64, 6",
        "MELON, 6, 1.5, 8, 6",
        "WHEAT, 6, 2.0, 11, 6"
    })
    void keepsCapturedProduceWhenHarvestExceedsEitherLimit(
        CropKind crop, int capturedQuantity, double multiplier, int stackCapacity, int expected
    ) {
        var calculator = new CropYieldQuantityCalculator(() -> {
            throw new AssertionError("Exact or over-limit quantities need no variation");
        });

        assertEquals(expected, calculator.calculateForHarvest(crop, capturedQuantity, multiplier, stackCapacity));
    }

    @Test
    void capsPumpkinMultiplierAfterSeasonAndPerformanceAdjustments() {
        var rule = new CropYieldCropRule(
            new CropYieldMultiplierRange(1.5, 1.5),
            Map.of(SPRING, new CropYieldSeasonalFactor(2.0))
        );

        assertEquals(1.0, rule.effectiveMultiplier(CropKind.PUMPKIN, 1.5, SPRING, 0.5));
        assertEquals(0.75, rule.effectiveMultiplier(CropKind.PUMPKIN, 1.5, WINTER, 0.5));
        assertEquals(1.5, rule.effectiveMultiplier(CropKind.WHEAT, 1.5, SPRING, 0.5));
    }

    @Test
    void appliesSeasonalFactorOrNeutralDefault() {
        CropYieldPolicy policy = new CropYieldPolicy(
            FOREST,
            Map.of(
                CropKind.WHEAT,
                new CropYieldCropRule(
                    new CropYieldMultiplierRange(1.0, 1.0),
                    Map.of(SPRING, new CropYieldSeasonalFactor(1.25))
                )
            )
        );

        assertEquals(1.25, policy.seasonalFactorFor(CropKind.WHEAT, SPRING));
        assertEquals(1.0, policy.seasonalFactorFor(CropKind.WHEAT, WINTER));
        assertThrows(
            UnsupportedCropYieldPolicyException.class,
            () -> policy.multiplierRangeFor(CropKind.CARROTS)
        );
    }

    @Test
    void rejectsInvalidSeasonalFactors() {
        assertThrows(InvalidCropYieldPolicyException.class, () -> new CropYieldSeasonalFactor(0.0));
        assertThrows(InvalidCropYieldPolicyException.class, () -> new CropYieldSeasonalFactor(Double.POSITIVE_INFINITY));
    }
}
