package io.github.henriquemichelini.dynamicbiomes.crops.growth.domain;

/** One world's capped active-tick history. A sample contains the random selections per section. */
public final class CropCatchUpClock {
    private final int cap;
    private final int[] speeds;
    private final int[] seasons;
    private final long[] rolling;
    private final long[] total;
    private long ticks;

    public CropCatchUpClock(int cap, int seasonCount) {
        this.cap = cap;
        // Keep one additional sample so a load during an active tick can exclude that tick.
        speeds = new int[cap + 1];
        seasons = new int[cap + 1];
        rolling = new long[seasonCount];
        total = new long[seasonCount];
    }

    public void tick(int season, int speed) {
        if (ticks >= cap) {
            int expired = index(ticks - cap);
            rolling[seasons[expired]] -= speeds[expired];
        }
        int slot = index(ticks++);
        seasons[slot] = season;
        speeds[slot] = speed;
        rolling[season] += speed;
        total[season] += speed;
    }

    public Mark mark() {
        return new Mark(ticks, total.clone());
    }

    public long[] since(Mark mark, boolean excludeLatest) {
        long end = ticks - (excludeLatest ? 1 : 0);
        long elapsed = end - mark.tick;
        if (elapsed <= 0) return new long[total.length];

        long[] credit;
        if (elapsed >= cap) {
            credit = rolling.clone();
            if (excludeLatest) {
                int restored = index(end - cap);
                credit[seasons[restored]] += speeds[restored];
            }
        } else {
            credit = total.clone();
            for (int season = 0; season < credit.length; season++) {
                credit[season] -= mark.total[season];
            }
        }
        if (excludeLatest) {
            int latest = index(end);
            credit[seasons[latest]] -= speeds[latest];
        }
        return credit;
    }

    private int index(long tick) {
        return (int) (tick % speeds.length);
    }

    public static final class Mark {
        private final long tick;
        private final long[] total;

        private Mark(long tick, long[] total) {
            this.tick = tick;
            this.total = total;
        }
    }
}
