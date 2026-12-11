package io.github.henriquemichelini.dynamicbiomes.telemetry;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Event.ORE_QUEUE_SATURATED;
import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.CROP_GROWTH;
import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ORE_DROPS;
import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome.APPLIED;
import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome.UNCHANGED;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class TelemetryTest {
    private final AtomicLong now = new AtomicLong();
    private final AtomicLong clockReads = new AtomicLong();
    private final List<LogRecord> logs = new ArrayList<>();
    private final Telemetry telemetry = new Telemetry(() -> {
        clockReads.incrementAndGet();
        return now.get();
    }, logger());

    @Test
    void countsEveryOutcomeAndRotatesOneTimingSamplePerSixtyFourInvocations() {
        telemetry.configure(true, false);
        for (int invocation = 1; invocation <= 135; invocation++) {
            long start = telemetry.start(CROP_GROWTH);
            boolean expectedSample = invocation == 1 || invocation == 68 || invocation == 135;
            now.addAndGet(expectedSample ? 12_000 : 1_000_000);
            telemetry.finish(CROP_GROWTH, start, invocation == 135 ? UNCHANGED : APPLIED);
        }

        var data = telemetry.snapshot().measurements().getFirst();
        assertEquals(CROP_GROWTH, data.operation());
        assertEquals(135, data.total());
        assertEquals(Map.of(APPLIED, 134L, UNCHANGED, 1L), data.outcomes());
        assertEquals(3, data.timingSamples());
        assertEquals(Duration.ofNanos(25_000), data.p95UpperBound().orElseThrow());
        assertEquals(8, clockReads.get()); // Enable, three start/end pairs, and snapshot.
    }

    @Test
    void disabledAndNestedBatchPathsAvoidClockAndLogWork() {
        long start = telemetry.start(CROP_GROWTH);
        telemetry.finish(CROP_GROWTH, start, APPLIED);
        assertFalse(telemetry.shouldLog(CROP_GROWTH));
        assertFalse(telemetry.snapshot().enabled());
        assertEquals(0, clockReads.get());

        telemetry.configure(true, true);
        telemetry.beginBatch();
        telemetry.beginBatch();
        telemetry.finish(CROP_GROWTH, telemetry.start(CROP_GROWTH), APPLIED);
        assertFalse(telemetry.shouldLog(CROP_GROWTH));
        telemetry.endBatch();
        assertFalse(telemetry.shouldLog(CROP_GROWTH));
        telemetry.endBatch();
        assertEquals(1, clockReads.get());
        var measurement = telemetry.snapshot().measurements().getFirst();
        assertEquals(1, measurement.total());
        assertTrue(measurement.p95UpperBound().isEmpty());
    }

    @Test
    void keepsTheWindowWhileEnabledAndResetsItOnReenable() {
        telemetry.configure(true, false);
        telemetry.count(CROP_GROWTH, APPLIED);
        now.addAndGet(50);
        telemetry.configure(true, true);
        assertEquals(Duration.ofNanos(50), telemetry.snapshot().window());
        assertEquals(1, telemetry.snapshot().measurements().getFirst().total());

        telemetry.configure(false, true);
        assertFalse(telemetry.snapshot().calculationLogs());
        assertTrue(telemetry.snapshot().measurements().isEmpty());
        telemetry.configure(true, false);
        assertTrue(telemetry.snapshot().measurements().isEmpty());
        assertEquals(Duration.ZERO, telemetry.snapshot().window());
    }

    @Test
    void togglingCollectionKeepsTheCalculationLogCooldown() {
        telemetry.configure(true, true);
        assertTrue(telemetry.shouldLog(CROP_GROWTH));
        now.set(Duration.ofSeconds(5).toNanos());
        telemetry.configure(false, false);
        telemetry.configure(true, true);
        assertFalse(telemetry.shouldLog(CROP_GROWTH));
        now.set(Duration.ofSeconds(10).toNanos());
        assertTrue(telemetry.shouldLog(CROP_GROWTH));
    }

    @Test
    void reservesASamplePerOperationEveryTenSecondsAndThrottlesWarningsIndependently() {
        telemetry.configure(true, true);
        assertTrue(telemetry.sampleDue(CROP_GROWTH));
        assertTrue(telemetry.sampleDue(CROP_GROWTH));
        assertTrue(telemetry.shouldLog(CROP_GROWTH));
        telemetry.logSample(CROP_GROWTH, APPLIED, "base_chance=0.8 effective_chance=0.7");
        assertFalse(telemetry.shouldLog(CROP_GROWTH));
        assertTrue(telemetry.shouldLog(ORE_DROPS));
        telemetry.warnRateLimited(ORE_QUEUE_SATURATED, "");
        telemetry.warnRateLimited(ORE_QUEUE_SATURATED, "");
        now.set(Duration.ofSeconds(10).toNanos());
        assertTrue(telemetry.shouldLog(CROP_GROWTH));
        telemetry.warnRateLimited(ORE_QUEUE_SATURATED, "");
        now.set(Duration.ofSeconds(60).toNanos());
        telemetry.warnRateLimited(ORE_QUEUE_SATURATED, "");

        assertEquals(3, logs.size());
        assertTrue(logs.getFirst().getMessage().contains("operation=crop_growth outcome=applied"));
        assertEquals(logs.get(1).getMessage(), logs.get(2).getMessage());
    }

    @Test
    void isolatesLogHandlerFailuresFromGameplayAndPersistence() {
        Logger failingLogger = Logger.getAnonymousLogger();
        failingLogger.setUseParentHandlers(false);
        failingLogger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { throw new IllegalStateException("handler failed"); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        var recorder = new Telemetry(now::get, failingLogger);
        recorder.configure(true, true);
        assertTrue(recorder.shouldLog(CROP_GROWTH));
        assertDoesNotThrow(() -> recorder.logSample(CROP_GROWTH, APPLIED, "stages=1"));
        assertDoesNotThrow(() -> recorder.warnRateLimited(ORE_QUEUE_SATURATED, ""));
    }

    private Logger logger() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { logs.add(record); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        return logger;
    }
}
