package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.identity.infrastructure.PaperOreMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.function.ObjLongConsumer;
import org.bukkit.event.block.BlockBreakEvent;

/** Server-thread cleanup shared by the ore removal listeners across configuration reloads. */
public final class PaperOreBreakCleanup {
    private final OreOriginTrackingService originTracking;
    private final IntSupplier currentTick;
    private final ObjLongConsumer<Runnable> schedule;
    private final Map<Integer, List<PendingBreak>> pendingByTick = new HashMap<>();

    public PaperOreBreakCleanup(
        OreOriginTrackingService originTracking,
        IntSupplier currentTick,
        ObjLongConsumer<Runnable> schedule
    ) {
        this.originTracking = originTracking;
        this.currentTick = currentTick;
        this.schedule = schedule;
    }

    void defer(BlockBreakEvent event, BlockPosition position) {
        int breakTick = currentTick.getAsInt();
        List<PendingBreak> batch = pendingByTick.get(breakTick);
        if (batch == null) {
            // Preserve the order ahead of one-tick regeneration tasks queued after the heartbeat.
            schedule.accept(() -> flush(breakTick), 0L);
            batch = new ArrayList<>();
            pendingByTick.put(breakTick, batch);
        }
        batch.add(new PendingBreak(event, position));
    }

    private void flush(int breakTick) {
        List<PendingBreak> batch = pendingByTick.get(breakTick);
        if (batch == null) return;
        // Paper can run a zero-delay task in the break tick. A one-tick delay advances the callback.
        if (currentTick.getAsInt() == breakTick) {
            schedule.accept(() -> flush(breakTick), 1L);
            return;
        }

        pendingByTick.remove(breakTick);
        Set<BlockPosition> confirmed = new LinkedHashSet<>();
        collectConfirmed(batch, confirmed);
        if (!confirmed.isEmpty()) originTracking.clearTrackedOrigins(confirmed);
    }

    /** Called after listeners unregister and before the writer stops accepting updates. */
    public void flushConfirmedBreaks() {
        Set<BlockPosition> confirmed = new LinkedHashSet<>();
        pendingByTick.values().forEach(batch -> collectConfirmed(batch, confirmed));
        pendingByTick.clear();
        if (!confirmed.isEmpty()) originTracking.clearTrackedOrigins(confirmed);
    }

    private static void collectConfirmed(List<PendingBreak> batch, Set<BlockPosition> confirmed) {
        for (PendingBreak pending : batch) {
            BlockBreakEvent event = pending.event();
            if (!event.isCancelled() && !PaperOreMaterialMapper.isSupportedOre(event.getBlock().getType())) {
                confirmed.add(pending.position());
            }
        }
    }

    private record PendingBreak(BlockBreakEvent event, BlockPosition position) {}
}
