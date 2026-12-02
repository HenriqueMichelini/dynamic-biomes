package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginChange;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginPersistenceException;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository.Write;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginRepository.WriteReservation;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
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
import java.util.function.Function;

final class OreOriginWriter {
    private final OreOriginWriterSettings settings;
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

    OreOriginWriter(Path database, Path legacyFile, OreOriginWriterSettings settings) {
        this.settings = settings;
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

    synchronized Optional<WriteReservation> reserve(Function<Write, OreOriginChange> applyToIndex) {
        if (stopping || full()) return Optional.empty();
        reserved++;
        return Optional.of(new WriteReservation(write -> {
            OreOriginChange change = OreOriginChange.NONE;
            try {
                if (!write.isEmpty()) change = applyToIndex.apply(write);
            } finally {
                finishReservation(change);
            }
        }));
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

    synchronized void enqueueCleanup(OreOriginChange change) {
        if (change.isEmpty()) return;
        if (full() || !deferredRemovals.isEmpty()) {
            deferredRemovals.addAll(change.removals());
        } else {
            queued.addLast(change);
        }
        notifyAll();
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
            ready.completeExceptionally(failure);
            synchronized (this) {
                stopping = true;
                latestFailure = describe(failure);
            }
        }
    }

    private boolean writeUntilCommitted(SqliteOreOriginRepository repository, List<OreOriginChange> batch)
        throws InterruptedException {
        while (!pastDeadline()) {
            long before = System.nanoTime();
            try {
                repository.writeBatch(batch);
            } catch (OreOriginPersistenceException failure) {
                synchronized (this) {
                    timings.record(System.nanoTime() - before, false);
                    latestFailure = describe(failure);
                    waitBeforeRetry();
                }
                continue;
            }
            synchronized (this) {
                timings.record(System.nanoTime() - before, true);
                inFlight = 0;
            }
            return true;
        }
        return false;
    }

    private synchronized boolean pastDeadline() {
        return stopping && System.nanoTime() - stopDeadline >= 0;
    }

    // Called under the writer lock. Starting shutdown wakes a sleeping retry.
    private void waitBeforeRetry() throws InterruptedException {
        boolean alreadyStopping = stopping;
        long retryAt = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(settings.retryDelayMillis());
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
