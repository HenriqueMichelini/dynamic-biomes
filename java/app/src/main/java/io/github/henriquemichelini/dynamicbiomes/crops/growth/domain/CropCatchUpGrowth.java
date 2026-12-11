package io.github.henriquemichelini.dynamicbiomes.crops.growth.domain;

/** Samples single-stage advances among Paper's random selections in one season. */
public final class CropCatchUpGrowth {
    private static final int BLOCKS_PER_SECTION = 16 * 16 * 16;
    private final CropGrowthChanceVariationSource variation;

    public CropCatchUpGrowth(CropGrowthChanceVariationSource variation) {
        this.variation = variation;
    }

    public int stages(int remainingStages, long selections, double chancePerRandomTick) {
        if (remainingStages == 0 || selections == 0 || chancePerRandomTick == 0.0) return 0;

        double logMiss = Math.log1p(-chancePerRandomTick / BLOCKS_PER_SECTION);
        int stages = 0;
        while (stages < remainingStages && selections > 0) {
            // Skip the failed selections before the next successful one. Work scales with crop age.
            double misses = Math.floor(Math.log1p(-variation.nextUnitValue()) / logMiss);
            if (misses >= selections) break;
            selections -= (long) misses + 1;
            stages++;
        }
        return stages;
    }
}
