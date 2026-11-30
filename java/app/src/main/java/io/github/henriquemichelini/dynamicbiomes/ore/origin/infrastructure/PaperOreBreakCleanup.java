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
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import org.bukkit.event.block.BlockBreakEvent;

/** Server-thread cleanup shared by the ore removal listeners across configuration reloads. */
public final class PaperOreBreakCleanup {
    private final OreOriginTrackingService originTracking;
    private final IntSupplier currentTick;
    private final Consumer<Runnable> scheduleNextTick;
    private final Map<Integer, List<PendingBreak>> pendingByTick = new HashMap<>();

    public PaperOreBreakCleanup(
        OreOriginTrackingService originTracking,
        IntSupplier currentTick,
        Consumer<Runnable> scheduleNextTick
    ) {
        this.originTracking = originTracking;
        this.currentTick = currentTick;
        this.scheduleNextTick = scheduleNextTick;
    }

    void defer(BlockBreakEvent event, BlockPosition position) {
        int breakTick = currentTick.getAsInt();
        List<PendingBreak> batch = pendingByTick.get(breakTick);
        if (batch == null) {
            scheduleNextTick.accept(() -> flush(breakTick));
            batch = new ArrayList<>();
            pendingByTick.put(breakTick, batch);
        }
        batch.add(new PendingBreak(event, position));
    }

    private void flush(int breakTick) {
        // A task queued before Paper's scheduler heartbeat can run later in the same server tick.
        if (currentTick.getAsInt() == breakTick) {
            scheduleNextTick.accept(() -> flush(breakTick));
            return;
        }

        Set<BlockPosition> confirmed = new LinkedHashSet<>();
        for (PendingBreak pending : pendingByTick.remove(breakTick)) {
            BlockBreakEvent event = pending.event();
            if (!event.isCancelled() && !PaperOreMaterialMapper.isSupportedOre(event.getBlock().getType())) {
                confirmed.add(pending.position());
            }
        }
        if (!confirmed.isEmpty()) originTracking.clearTrackedOrigins(confirmed);
    }

    private record PendingBreak(BlockBreakEvent event, BlockPosition position) {}
}
