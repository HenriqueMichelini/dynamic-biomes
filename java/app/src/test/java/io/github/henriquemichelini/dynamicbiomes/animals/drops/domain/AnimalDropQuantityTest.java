package io.github.henriquemichelini.dynamicbiomes.animals.drops.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AnimalDropQuantityTest {
    @Test
    void scalesTheQuantityPaperAlreadyRolled() {
        assertEquals(1, AnimalDropQuantity.adjust(4, 0.25, AnimalDropQuantityTest::unexpectedRoll));
        assertEquals(4, AnimalDropQuantity.adjust(4, 1.0, AnimalDropQuantityTest::unexpectedRoll));
        assertEquals(6, AnimalDropQuantity.adjust(4, 1.5, AnimalDropQuantityTest::unexpectedRoll));
        assertEquals(0, AnimalDropQuantity.adjust(0, 1.5, AnimalDropQuantityTest::unexpectedRoll));
    }

    @Test
    void probabilisticallyRoundsFractionalDropsIncludingZero() {
        assertEquals(0, AnimalDropQuantity.adjust(1, 0.3, () -> 0.31));
        assertEquals(1, AnimalDropQuantity.adjust(1, 0.3, () -> 0.29));
        assertEquals(2, AnimalDropQuantity.adjust(1, 1.5, () -> 0.49));
        assertEquals(1, AnimalDropQuantity.adjust(1, 1.5, () -> 0.50));
    }

    private static double unexpectedRoll() {
        throw new AssertionError("No roll is needed for an exact quantity");
    }
}
