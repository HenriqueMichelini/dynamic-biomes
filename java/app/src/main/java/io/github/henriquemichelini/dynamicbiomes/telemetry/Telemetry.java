package io.github.henriquemichelini.dynamicbiomes.telemetry;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.LongSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Paper-thread gameplay measurements and operational logs from either runtime thread. */
public final class Telemetry {
    private static final long UNTIMED = Long.MIN_VALUE;
    private static final int TIMING_INTERVAL = 64;
    private static final int TIMING_OFFSET_STEP = 3;
    private static final long SAMPLE_INTERVAL = Duration.ofSeconds(10).toNanos();
    private static final long WARNING_INTERVAL = Duration.ofMinutes(1).toNanos();
    private static final long[] UPPER_BOUNDS = {
        1_000, 5_000, 10_000, 25_000, 50_000, 100_000, 250_000, 500_000,
        1_000_000, 2_000_000, 5_000_000, 10_000_000, 25_000_000, 50_000_000, 100_000_000
    };
    private static final Operation[] OPERATIONS = Operation.values();
    private static final Outcome[] OUTCOMES = Outcome.values();
    private static final Telemetry DISABLED = new Telemetry();

    private final LongSupplier clock;
    private final Logger logger;
    private final OperationData[] data = new OperationData[OPERATIONS.length];
    private final Cooldown[] sampleCooldowns = new Cooldown[OPERATIONS.length];
    private final Cooldown[] warningCooldowns = new Cooldown[Event.values().length];
    private boolean enabled;
    private boolean calculationLogs;
    private long windowStart;
    private int batchDepth;

    public Telemetry(LongSupplier clock, Logger logger) {
        this.clock = Objects.requireNonNull(clock);
        this.logger = Objects.requireNonNull(logger);
        Arrays.setAll(sampleCooldowns, index -> new Cooldown());
        Arrays.setAll(warningCooldowns, index -> new Cooldown());
    }

    private Telemetry() {
        clock = System::nanoTime;
        logger = null;
    }

    public static Telemetry disabled() {
        return DISABLED;
    }

    public void configure(boolean enabled, boolean calculationLogs) {
        if (logger == null) return;
        if (enabled && !this.enabled) {
            Arrays.setAll(data, index -> new OperationData());
            windowStart = clock.getAsLong();
        }
        this.enabled = enabled;
        this.calculationLogs = enabled && calculationLogs;
    }

    /** Marks a loop whose surrounding batch owns timing and log sampling. */
    public void beginBatch() {
        if (logger != null) batchDepth++;
    }

    public void endBatch() {
        if (logger != null) batchDepth--;
    }

    public long start(Operation operation) {
        if (!enabled || batchDepth != 0) return UNTIMED;
        OperationData entry = data[operation.ordinal()];
        long invocation = entry.timingInvocations++;
        long window = invocation / TIMING_INTERVAL;
        // Move the sample through periodic workloads such as HUD and player heat phases.
        long offset = window * TIMING_OFFSET_STEP % TIMING_INTERVAL;
        return invocation % TIMING_INTERVAL == offset ? clock.getAsLong() : UNTIMED;
    }

    public void finish(Operation operation, long start, Outcome outcome) {
        if (!enabled) return;
        OperationData entry = data[operation.ordinal()];
        if (start != UNTIMED) entry.time(clock.getAsLong() - start);
        entry.record(outcome);
    }

    public void count(Operation operation, Outcome outcome) {
        if (enabled) data[operation.ordinal()].record(outcome);
    }

    /** Reserves this operation's next log slot before the caller builds its sample. */
    public boolean shouldLog(Operation operation) {
        return canLogSamples()
            && sampleCooldowns[operation.ordinal()].acquire(clock.getAsLong(), SAMPLE_INTERVAL);
    }

    /** Allows a batch to collect a candidate without spending a slot before it has a result. */
    public boolean sampleDue(Operation operation) {
        return canLogSamples() && sampleCooldowns[operation.ordinal()].isDue(clock.getAsLong(), SAMPLE_INTERVAL);
    }

    private boolean canLogSamples() {
        return calculationLogs && batchDepth == 0 && logger.isLoggable(Level.INFO);
    }

    public void logSample(Operation operation, Outcome outcome, String fields) {
        if (calculationLogs && batchDepth == 0) {
            log(Level.INFO, "calculation", "operation=" + operation.key() + " outcome=" + outcome.key()
                + " " + fields);
        }
    }

    public void info(Event event, String fields) {
        if (logger != null) log(Level.INFO, event.key(), fields);
    }

    public void warn(Event event, String fields) {
        if (logger != null) log(Level.WARNING, event.key(), fields);
    }

    public void warnRateLimited(Event event, String fields) {
        if (logger == null || !logger.isLoggable(Level.WARNING)) return;
        Cooldown cooldown = warningCooldowns[event.ordinal()];
        synchronized (cooldown) {
            if (!cooldown.acquire(clock.getAsLong(), WARNING_INTERVAL)) return;
        }
        warn(event, fields);
    }

    private void log(Level level, String event, String fields) {
        try {
            logger.log(level, "DynamicBiomes telemetry event=" + event + (fields.isEmpty() ? "" : " " + fields));
        } catch (RuntimeException ignored) {
            // An operator-supplied log handler must not interrupt gameplay or SQLite writes.
        }
    }

    public Snapshot snapshot() {
        if (!enabled) return new Snapshot(false, false, Duration.ZERO, List.of());
        var measurements = new ArrayList<Measurement>(OPERATIONS.length);
        for (Operation operation : OPERATIONS) {
            OperationData entry = data[operation.ordinal()];
            if (entry.total > 0) measurements.add(entry.snapshot(operation));
        }
        return new Snapshot(true, calculationLogs, Duration.ofNanos(clock.getAsLong() - windowStart),
            List.copyOf(measurements));
    }

    public enum Operation {
        BIOME_RESOLUTION, CLIMATE_RESOLUTION, CALM_CLIMATE_RESOLUTION, PLAYER_CLIMATE_RESOLUTION,
        TERRAIN_BATCH, STORM_OBSERVATION, STORM_TRANSITION, SEASON_CHANGE,
        ORE_DROPS, ORE_ORIGIN, CROP_GROWTH, CROP_PERFORMANCE, CROP_HARVEST, CROP_CATCH_UP_CHANCE,
        CROP_CATCH_UP_BATCH, CROP_CATCH_UP_UNLOAD, CROP_DISCOVERY, TREE_GROWTH, ANIMAL_CLIMATE, ANIMAL_BREEDING,
        ANIMAL_DROPS,
        ANIMAL_TEMPERATURE_CHECK, ANIMAL_TEMPERATURE_BATCH, PLAYER_HEAT_CHECK, PLAYER_HEAT_BATCH,
        BIOME_COMMAND, INSPECT_COMMAND, HUD_SAMPLE, HUD_BATCH;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Outcome {
        OBSERVED, APPLIED, UNCHANGED, CANCELLED, UNAVAILABLE, VANILLA, FAILED, INCREASED, DECREASED,
        WARNED, DAMAGE_REQUESTED;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum Event {
        RELOAD_SUCCEEDED, STORM_STARTED, STORM_ENDED, SEASON_CHANGED, SEASON_CHANGE_FAILED,
        ORE_WRITER_FAILED, ORE_WRITER_RECOVERED, ORE_QUEUE_SATURATED;

        private String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Snapshot(boolean enabled, boolean calculationLogs, Duration window, List<Measurement> measurements) {}

    public record Measurement(
        Operation operation, long total, Map<Outcome, Long> outcomes,
        long timingSamples, Optional<Duration> p95UpperBound
    ) {}

    private static final class Cooldown {
        private long last;
        private boolean used;

        private boolean isDue(long now, long interval) {
            return !used || now - last >= interval;
        }

        private boolean acquire(long now, long interval) {
            if (!isDue(now, interval)) return false;
            last = now;
            used = true;
            return true;
        }
    }

    private static final class OperationData {
        private final long[] outcomes = new long[OUTCOMES.length];
        private final long[] histogram = new long[UPPER_BOUNDS.length + 1];
        private long total;
        private long timingInvocations;
        private long timingSamples;
        private long maxDuration;

        private void record(Outcome outcome) {
            outcomes[outcome.ordinal()]++;
            total++;
        }

        private void time(long elapsed) {
            int bucket = 0;
            while (bucket < UPPER_BOUNDS.length && elapsed > UPPER_BOUNDS[bucket]) bucket++;
            histogram[bucket]++;
            timingSamples++;
            maxDuration = Math.max(maxDuration, elapsed);
        }

        private Measurement snapshot(Operation operation) {
            Map<Outcome, Long> counts = new EnumMap<>(Outcome.class);
            for (Outcome outcome : OUTCOMES) {
                long count = outcomes[outcome.ordinal()];
                if (count > 0) counts.put(outcome, count);
            }
            return new Measurement(operation, total, Map.copyOf(counts), timingSamples, p95UpperBound());
        }

        private Optional<Duration> p95UpperBound() {
            if (timingSamples == 0) return Optional.empty();
            long rank = timingSamples - timingSamples / 20;
            for (int bucket = 0; bucket < UPPER_BOUNDS.length; bucket++) {
                rank -= histogram[bucket];
                if (rank <= 0) return Optional.of(Duration.ofNanos(UPPER_BOUNDS[bucket]));
            }
            return Optional.of(Duration.ofNanos(maxDuration));
        }
    }
}
