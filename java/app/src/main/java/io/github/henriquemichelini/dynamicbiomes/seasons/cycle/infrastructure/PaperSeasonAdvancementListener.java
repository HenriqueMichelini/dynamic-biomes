package io.github.henriquemichelini.dynamicbiomes.seasons.cycle.infrastructure;

import com.destroystokyo.paper.event.server.ServerTickStartEvent;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application.SeasonAdvancementService;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCycleSettings;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public final class PaperSeasonAdvancementListener implements Listener {
    private final SeasonAdvancementService advancementService;
    private final long intervalTicks;
    private long ticksUntilAdvance;

    public PaperSeasonAdvancementListener(
        SeasonAdvancementService advancementService, SeasonCycleSettings settings
    ) {
        this.advancementService = advancementService;
        this.intervalTicks = settings.intervalTicks();
        this.ticksUntilAdvance = Math.max(1L, settings.initialDelayTicks());
    }

    @EventHandler
    public void onTickStart(ServerTickStartEvent event) {
        // Count callbacks instead of comparing deadlines with Paper's signed int tick counter.
        if (--ticksUntilAdvance == 0) {
            ticksUntilAdvance = intervalTicks;
            advancementService.advance();
        }
    }
}
