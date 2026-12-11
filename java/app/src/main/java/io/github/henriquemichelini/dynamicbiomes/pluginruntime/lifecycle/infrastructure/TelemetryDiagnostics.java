package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.biome.resolution.infrastructure.PaperTerrainClimate;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Measurement;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import java.util.Locale;
import java.util.stream.Collectors;
import org.bukkit.command.CommandSender;

final class TelemetryDiagnostics {
    private TelemetryDiagnostics() {}

    static void report(
        CommandSender sender, PaperTerrainClimate.Diagnostics terrain, Telemetry.Snapshot snapshot,
        boolean playerHeatStress, boolean automaticSeasons
    ) {
        sender.sendMessage("Terrain sampler since plugin startup: reads=%d peak-reads-per-tick=%d "
            .formatted(terrain.totalBlockReads(), terrain.peakBlockReadsPerTick())
            + "pending-columns=%d oldest-pending-ticks=%d max-completed-wait-ticks=%d cached-bands=%d"
                .formatted(terrain.pendingColumns(), terrain.oldestPendingTicks(),
                    terrain.maxCompletedWaitTicks(), terrain.cachedBands()));
        if (!snapshot.enabled()) {
            sender.sendMessage("Telemetry disabled.");
            return;
        }

        sender.sendMessage(String.format(Locale.ROOT, "Telemetry window: %.3f s since collection began",
            snapshot.window().toNanos() / 1_000_000_000.0));
        sender.sendMessage(snapshot.calculationLogs() ? "Calculation logs enabled." : "Calculation logs disabled.");
        if (!playerHeatStress) sender.sendMessage("Player heat stress disabled.");
        if (!automaticSeasons) sender.sendMessage("Automatic season advancement disabled.");
        snapshot.measurements().forEach(measurement -> sender.sendMessage(format(measurement)));
        if (snapshot.measurements().size() < Operation.values().length) {
            sender.sendMessage("Other telemetry operations: no activity.");
        }
    }

    private static String format(Measurement measurement) {
        String outcomes = measurement.outcomes().entrySet().stream()
            .sorted(java.util.Map.Entry.comparingByKey())
            .map(entry -> entry.getKey().key() + "=" + entry.getValue())
            .collect(Collectors.joining(" "));
        String p95 = measurement.p95UpperBound()
            .map(duration -> String.format(Locale.ROOT, "<= %.3f ms",
                Math.ceil(duration.toNanos() / 1_000.0) / 1_000.0))
            .orElse("no samples");
        return "%s count=%d %s approximate-p95=%s samples=%d"
            .formatted(measurement.operation().key(), measurement.total(), outcomes, p95, measurement.timingSamples());
    }
}
