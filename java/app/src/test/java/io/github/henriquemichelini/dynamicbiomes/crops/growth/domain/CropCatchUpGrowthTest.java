package io.github.henriquemichelini.dynamicbiomes.crops.growth.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class CropCatchUpGrowthTest {
    @Test
    void zeroTimeAndZeroGrowthMakeNoRolls() {
        var growth = new CropCatchUpGrowth(() -> { throw new AssertionError("Unexpected roll"); });

        assertEquals(0, growth.stages(7, 0, 1.0));
        assertEquals(0, growth.stages(7, Long.MAX_VALUE, 0.0));
        assertEquals(0, growth.stages(0, Long.MAX_VALUE, 1.0));
    }

    @Test
    void cannotGrowPastMaturityOrRollAgainForAMatureCrop() {
        var growth = new CropCatchUpGrowth(() -> 0.5);
        assertEquals(2, growth.stages(2, Long.MAX_VALUE, 1.0));
    }

    @Test
    void sampledMeanMatchesIndependentRandomSelections() {
        Random random = new Random(342016);
        var growth = new CropCatchUpGrowth(random::nextDouble);
        long total = 0;
        for (int trial = 0; trial < 25_000; trial++) {
            total += growth.stages(7, 18_000, 1.0 / 7.0);
        }
        assertTrue(Math.abs(total / 25_000.0 - 18_000.0 / 4096 / 7) < 0.02);
    }
}
