package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginChange;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginType;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

class BufferedOreOriginRepositoryTest {
    private static final OreOriginWriterSettings ONE_SLOT = new OreOriginWriterSettings(1, 128, 100, 5000);

    @TempDir
    Path directory;

    private final WorldReference world = new WorldReference(UUID.randomUUID());

    @Test
    void duplicateCompletionCannotUseAnotherEventsSlotOrChangeTheLiveIndex() {
        var repository = new BufferedOreOriginRepository(
            directory.resolve("ore-origins.sqlite"), directory.resolve("ore-origins.yml"), ONE_SLOT
        );
        var tracking = new OreOriginTrackingService(repository);
        var first = new BlockPosition(world, 1, 64, 0);
        var second = new BlockPosition(world, 2, 64, 0);

        try {
            var cancelled = tracking.reservePlayerPlacement(first).orElseThrow();
            cancelled.finish(false);
            var pending = tracking.reservePlayerPlacement(second).orElseThrow();

            assertThrows(IllegalStateException.class, () -> cancelled.finish(true));
            assertThrows(IllegalStateException.class, () -> cancelled.finish(false));
            assertEquals(OreOriginType.NATURAL, tracking.originTypeAt(first));
            assertTrue(tracking.reservePlayerPlacement(first).isEmpty());
            pending.finish(true);
            assertEquals(OreOriginType.PLAYER_PLACED, tracking.originTypeAt(second));
        } finally {
            repository.stop();
        }
    }

    @Test
    void failedPlanningAndEmptyWritesEachReleaseOneSlot() {
        var repository = new BufferedOreOriginRepository(
            directory.resolve("ore-origins.sqlite"), directory.resolve("ore-origins.yml"), ONE_SLOT
        );

        try {
            var failed = repository.reserveWrite().orElseThrow();
            var failure = new IllegalArgumentException("Could not plan origin change");
            assertSame(failure, assertThrows(IllegalArgumentException.class, () -> failed.finish(() -> {
                throw failure;
            })));

            var empty = repository.reserveWrite().orElseThrow();
            assertThrows(IllegalStateException.class, failed::cancel);
            assertTrue(repository.reserveWrite().isEmpty());
            empty.finish(() -> OreOriginChange.NONE);

            var next = repository.reserveWrite().orElseThrow();
            assertThrows(IllegalStateException.class, () -> empty.finish(() -> {
                throw new AssertionError("A completed reservation must not plan again");
            }));
            assertTrue(repository.reserveWrite().isEmpty());
            next.cancel();
            assertEquals(0, repository.diagnostics().pendingChanges());
            assertEquals(0, repository.diagnostics().trackedOrigins());
            assertEquals(0, repository.diagnostics().writeAttempts());
        } finally {
            repository.stop();
        }
    }

    @Test
    void retriesTheFailedHeadBeforeDeferredCleanupAndReplacement() throws Exception {
        Path database = directory.resolve("ore-origins.sqlite");
        Path legacy = directory.resolve("ore-origins.yml");
        var captured = new CopyOnWriteArrayList<LogRecord>();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { captured.add(record); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        var telemetry = new Telemetry(System::nanoTime, logger);
        telemetry.configure(true, false);
        var repository = new BufferedOreOriginRepository(database, legacy, ONE_SLOT, telemetry);
        var tracking = new OreOriginTrackingService(repository, telemetry);
        var position = new BlockPosition(world, 1, 64, 0);
        var otherPosition = new BlockPosition(world, 2, 64, 0);

        try {
            SQLiteDataSource source = new SQLiteDataSource();
            source.setUrl("jdbc:sqlite:" + database);
            try (var lock = source.getConnection(); var statement = lock.createStatement()) {
                statement.execute("BEGIN IMMEDIATE");
                tracking.reservePlayerPlacement(position).orElseThrow().finish(true);
                assertEquals(OreOriginType.PLAYER_PLACED, tracking.originTypeAt(position));
                assertEquals(OreOriginType.NATURAL, tracking.originTypeAt(otherPosition));
                assertTrue(tracking.reservePlayerPlacement(otherPosition).isEmpty());

                await(() -> repository.diagnostics().writeFailures() >= 2);
                tracking.clearTrackedOrigins(Set.of(position));
                assertEquals(OreOriginType.NATURAL, tracking.originTypeAt(position));
                assertTrue(tracking.reservePlayerPlacement(position).isEmpty());
                assertEquals(1, repository.diagnostics().deferredRemovals());
                statement.execute("ROLLBACK");
            }

            await(() -> repository.diagnostics().pendingChanges() == 0);
            await(() -> captured.stream().anyMatch(record -> record.getLevel() == Level.INFO));
            try (var disk = new SqliteOreOriginRepository(database, legacy)) {
                assertEquals(Set.of(), disk.load());
            }
            tracking.reservePlayerPlacement(position).orElseThrow().finish(true);
            await(() -> repository.diagnostics().pendingChanges() == 0);
            long committedBatches = repository.diagnostics().writeSuccesses();
            tracking.reservePlayerPlacement(position).orElseThrow().finish(true);
            assertEquals(0, repository.diagnostics().pendingChanges());
            assertEquals(committedBatches, repository.diagnostics().writeSuccesses());

            assertEquals(1, captured.stream().filter(record -> record.getMessage().contains("queue_capacity=1")).count());
            assertEquals(1, captured.stream().filter(record -> record.getLevel() == Level.WARNING
                && record.getMessage().contains("failure_type=OreOriginPersistenceException")).count());
            assertEquals(1, captured.stream().filter(record -> record.getLevel() == Level.INFO
                && record.getMessage().contains("batch_size=1")).count());

            var measurement = telemetry.snapshot().measurements().stream()
                .filter(item -> item.operation() == Operation.ORE_ORIGIN)
                .findFirst().orElseThrow();
            assertEquals(3L, measurement.outcomes().get(Outcome.APPLIED));
            assertEquals(2L, measurement.outcomes().get(Outcome.CANCELLED));
            assertEquals(1L, measurement.outcomes().get(Outcome.UNCHANGED));
        } finally {
            assertEquals(0, repository.stop().pendingChanges());
        }

        try (var disk = new SqliteOreOriginRepository(database, legacy)) {
            assertEquals(Set.of(position), disk.load());
        }
    }

    @Test
    void reportsPendingChangesWhenShutdownCannotDrain() throws Exception {
        Path database = directory.resolve("ore-origins.sqlite");
        Path legacy = directory.resolve("ore-origins.yml");
        var repository = new BufferedOreOriginRepository(database, legacy, new OreOriginWriterSettings(1, 128, 100, 100));
        var tracking = new OreOriginTrackingService(repository);
        SQLiteDataSource source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + database);

        try (var lock = source.getConnection(); var statement = lock.createStatement()) {
            statement.execute("BEGIN IMMEDIATE");
            tracking.reservePlayerPlacement(new BlockPosition(world, 1, 64, 0)).orElseThrow().finish(true);
            await(() -> repository.diagnostics().writeFailures() > 0);

            var result = repository.stop();

            assertEquals(1, result.pendingChanges());
            assertTrue(result.latestFailure().isPresent());
            await(() -> !repository.diagnostics().workerAlive());
        } finally {
            repository.stop();
        }
    }

    @Test
    void queuesAcceptedCleanupAheadOfAnAlreadyReservedReplacement() throws Exception {
        Path database = directory.resolve("ore-origins.sqlite");
        Path legacy = directory.resolve("ore-origins.yml");
        var repository = new BufferedOreOriginRepository(database, legacy, ONE_SLOT);
        var tracking = new OreOriginTrackingService(repository);
        var original = new BlockPosition(world, 1, 64, 0);
        var replacement = new BlockPosition(world, 2, 64, 0);

        try {
            tracking.reservePlayerPlacement(original).orElseThrow().finish(true);
            await(() -> repository.diagnostics().pendingChanges() == 0);
            tracking.reservePlayerPlacement(replacement).orElseThrow().finish(true);
            await(() -> repository.diagnostics().pendingChanges() == 0);
            var reservation = tracking.reserveMovements(Map.of(original, replacement)).orElseThrow();
            assertTrue(tracking.reservePlayerPlacement(replacement).isEmpty());
            assertTrue(tracking.reserveMovements(Map.of(replacement, original)).isEmpty());
            tracking.clearTrackedOrigins(Set.of(replacement));
            assertEquals(OreOriginType.NATURAL, tracking.originTypeAt(replacement));
            assertEquals(1, repository.diagnostics().deferredRemovals());
            reservation.finish(true);
        } finally {
            assertEquals(0, repository.stop().pendingChanges());
        }

        try (var disk = new SqliteOreOriginRepository(database, legacy)) {
            assertEquals(Set.of(replacement), disk.load());
        }
    }

    @Test
    void shutdownWakesTheRetryAndDrainsUsingTheConfiguredBatchSize() throws Exception {
        Path database = directory.resolve("ore-origins.sqlite");
        Path legacy = directory.resolve("ore-origins.yml");
        var settings = new OreOriginWriterSettings(8, 2, 30000, 3000);
        var repository = new BufferedOreOriginRepository(database, legacy, settings);
        var tracking = new OreOriginTrackingService(repository);
        SQLiteDataSource source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + database);

        try {
            try (var lock = source.getConnection(); var statement = lock.createStatement()) {
                statement.execute("BEGIN IMMEDIATE");
                tracking.reservePlayerPlacement(new BlockPosition(world, 0, 64, 0)).orElseThrow().finish(true);
                await(() -> repository.diagnostics().writeFailures() > 0);
                for (int x = 1; x <= 4; x++) {
                    tracking.reservePlayerPlacement(new BlockPosition(world, x, 64, 0)).orElseThrow().finish(true);
                }
                assertEquals(1, repository.diagnostics().writeFailures());
                statement.execute("ROLLBACK");
            }

            var result = repository.stop();

            assertEquals(0, result.pendingChanges());
            assertEquals(3, result.writeSuccesses());
        } finally {
            repository.stop();
        }
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long started = System.nanoTime();
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(5), "Writer did not catch up");
            Thread.sleep(5);
        }
    }
}
