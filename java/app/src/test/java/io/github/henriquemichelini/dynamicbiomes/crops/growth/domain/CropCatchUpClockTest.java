package io.github.henriquemichelini.dynamicbiomes.crops.growth.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

class CropCatchUpClockTest {
    @Test
    void keepsOnlyTheMostRecentActiveTicksAndTheirSeasonAndTickSpeed() {
        var clock = new CropCatchUpClock(3, 2);
        var unload = clock.mark();

        clock.tick(0, 15);
        clock.tick(0, 3);
        clock.tick(1, 0);
        clock.tick(1, 7);

        assertArrayEquals(new long[]{3, 7}, clock.since(unload, false));
        assertArrayEquals(new long[]{18, 0}, clock.since(unload, true));
    }

    @Test
    void creditsOnlyCompleteTicksDuringAnAbsence() {
        var clock = new CropCatchUpClock(3, 2);
        clock.tick(0, 12);
        var unload = clock.mark();
        assertArrayEquals(new long[]{0, 0}, clock.since(unload, true));

        clock.tick(1, 2);
        clock.tick(0, 4);

        assertArrayEquals(new long[]{0, 2}, clock.since(unload, true));
        assertArrayEquals(new long[]{4, 2}, clock.since(unload, false));
    }

    @Test
    void retainsHistoryAcrossManyBufferWrapsAndUsesLongTotals() {
        var clock = new CropCatchUpClock(2, 2);
        var unload = clock.mark();
        for (int i = 0; i < 9; i++) clock.tick(i % 2, Integer.MAX_VALUE);

        assertArrayEquals(new long[]{Integer.MAX_VALUE, Integer.MAX_VALUE}, clock.since(unload, false));
        assertArrayEquals(new long[]{Integer.MAX_VALUE, Integer.MAX_VALUE}, clock.since(unload, true));
    }
}
