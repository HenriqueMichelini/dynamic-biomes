package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginChange;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginPersistenceException;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository.WriteReservation;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Event;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;

final class OreOriginWriter {
    private final OreOriginWriterSettings settings;
    private final Telemetry telemetry;
    private final String capacityLogFields;
    private final ArrayDeque<OreOriginChange> queued = new ArrayDeque<>();
    private final Set<BlockPosition> deferredRemovals = new HashSet<>();
    private final OreOriginWriteHistogram timings = new OreOriginWriteHistogram();
    private final long started = System.nanoTime();
    private final Thread thread;
    private final CompletableFuture<HashSet<BlockPosition>> ready = new CompletableFuture<>();
    private int reserved;
    private int inFlight;
    private boolean stopping;
    private long stopDeadline;
    private String latestFailure;

    OreOriginWriter(Path database, Path legacyFile, OreOriginWriterSettings settings, Telemetry telemetry) {
        this.settings = settings;
        this.telemetry = telemetry;
        capacityLogFields = "queue_capacity=" + settings.queueCapacity();
        thread = new Thread(() -> run(database, legacyFile), "dynamic-biomes-ore-origin-writer");
        thread.setDaemon(true);
    }

    HashSet<BlockPosition> start() {
        thread.start();
        try {
            return ready.join();
        } catch (CompletionException failure) {
            throw new OreOriginPersistenceException("Could not start ore origin storage", failure.getCause());
        }
    }

    Optional<WriteReservation> reserve(UnaryOperator<OreOriginChange> applyToIndex) {
        synchronized (this) {
            if (stopping) return Optional.empty();
            if (!full()) {
                reserved++;
                return Optional.of(new WriteReservation(proposed -> {
                    OreOriginChange change = OreOriginChange.NONE;
                    try {
                        if (!proposed.isEmpty()) change = applyToIndex.apply(proposed);
                    } finally {
                        finishReservation(change);
                    }
                }));
            }
        }
        telemetry.warnRateLimited(Event.ORE_QUEUE_SATURATED, capacityLogFields);
        return Optional.empty();
    }

    private synchronized void finishReservation(OreOriginChange change) {
        reserved--;
        if (!change.isEmpty()) {
            if (deferredRemovals.isEmpty()) {
                queued.addLast(change);
            } else {
                // Cleanup accepted during the reservation must precede its additions.
                deferredRemovals.addAll(change.removals());
                queued.addLast(new OreOriginChange(deferredRemovals, change.additions()));
                deferredRemovals.clear();
            }
        }
        notifyAll();
    }

    void enqueueCleanup(OreOriginChange change) {
        if (change.isEmpty()) return;
        boolean saturated;
        synchronized (this) {
            saturated = full();
            if (saturated || !deferredRemovals.isEmpty()) {
                deferredRemovals.addAll(change.removals());
            } else {
                queued.addLast(change);
            }
            notifyAll();
        }
        if (saturated) telemetry.warnRateLimited(Event.ORE_QUEUE_SATURATED, capacityLogFields);
    }

    private boolean full() {
        return queued.size() + reserved + inFlight >= settings.queueCapacity();
    }

    private synchronized List<OreOriginChange> takeBatch() throws InterruptedException {
        while (queued.isEmpty() && (deferredRemovals.isEmpty() || full())) {
            if (stopping) return List.of();
            wait();
        }
        if (pastDeadline()) return List.of();

        int batchSize = settings.batchSize();
        List<OreOriginChange> batch = new ArrayList<>(Math.min(batchSize, queued.size()));
        while (!queued.isEmpty() && batch.size() < batchSize) {
            batch.add(queued.removeFirst());
            inFlight++;
        }
        if (queued.isEmpty() && batch.size() < batchSize && !full() && !deferredRemovals.isEmpty()) {
            batch.add(new OreOriginChange(deferredRemovals, Set.of()));
            deferredRemovals.clear();
            inFlight++;
        }
        return List.copyOf(batch);
    }

    private void run(Path database, Path legacyFile) {
        try (var repository = new SqliteOreOriginRepository(database, legacyFile)) {
            ready.complete(repository.load());
            List<OreOriginChange> batch;
            while (!(batch = takeBatch()).isEmpty() && writeUntilCommitted(repository, batch)) {
                // Take more work only after the head batch committed.
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException | LinkageError failure) {
            boolean failedDuringStartup = ready.completeExceptionally(failure);
            synchronized (this) {
                stopping = true;
                latestFailure = describe(failure);
            }
            if (!failedDuringStartup) {
                telemetry.warn(Event.ORE_WRITER_FAILED, "phase=worker failure_type=" + failure.getClass().getSimpleName());
            }
        }
    }

    private boolean writeUntilCommitted(SqliteOreOriginRepository repository, List<OreOriginChange> batch)
        throws InterruptedException {
        long failedAttempts = 0;
        while (!pastDeadline()) {
            long before = System.nanoTime();
            try {
                repository.writeBatch(batch);
            } catch (OreOriginPersistenceException failure) {
                long failedAt = System.nanoTime();
                boolean alreadyStopping;
                synchronized (this) {
                    timings.record(failedAt - before, false);
                    latestFailure = describe(failure);
                    alreadyStopping = stopping;
                }
                if (++failedAttempts == 1) {
                    telemetry.warn(Event.ORE_WRITER_FAILED,
                        "batch_size=" + batch.size() + " failure_type=" + failure.getClass().getSimpleName());
                }
                long retryAt = failedAt + TimeUnit.MILLISECONDS.toNanos(settings.retryDelayMillis());
                synchronized (this) {
                    waitBeforeRetry(alreadyStopping, retryAt);
                }
                continue;
            }
            synchronized (this) {
                timings.record(System.nanoTime() - before, true);
                inFlight = 0;
            }
            if (failedAttempts > 0) {
                telemetry.info(Event.ORE_WRITER_RECOVERED,
                    "batch_size=" + batch.size() + " failed_attempts=" + failedAttempts);
            }
            return true;
        }
        return false;
    }

    private synchronized boolean pastDeadline() {
        return stopping && System.nanoTime() - stopDeadline >= 0;
    }

    // Called under the writer lock. Starting shutdown wakes a sleeping retry.
    private void waitBeforeRetry(boolean alreadyStopping, long retryAt) throws InterruptedException {
        while (stopping == alreadyStopping) {
            long now = System.nanoTime();
            long remaining = retryAt - now;
            if (stopping) remaining = Math.min(remaining, stopDeadline - now);
            if (remaining <= 0) return;
            TimeUnit.NANOSECONDS.timedWait(this, remaining);
        }
    }

    void stop() {
        int timeoutMillis = settings.shutdownTimeoutMillis();
        synchronized (this) {
            stopDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
            stopping = true;
            notifyAll();
        }
        try {
            thread.join(timeoutMillis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        if (thread.isAlive()) thread.interrupt();
    }

    synchronized BufferedOreOriginRepository.Diagnostics diagnostics(int liveCount) {
        return new BufferedOreOriginRepository.Diagnostics(
            Duration.ofNanos(System.nanoTime() - started),
            timings.successes(),
            timings.failures(),
            timings.p95UpperBound(),
            liveCount,
            queued.size() + inFlight + (deferredRemovals.isEmpty() ? 0 : 1),
            deferredRemovals.size(),
            Optional.ofNullable(latestFailure),
            thread.isAlive()
        );
    }

    private static String describe(Throwable failure) {
        Throwable cause = failure.getCause();
        return cause == null ? failure.toString() : failure.getMessage() + " (" + cause.getMessage() + ")";
    }
}
