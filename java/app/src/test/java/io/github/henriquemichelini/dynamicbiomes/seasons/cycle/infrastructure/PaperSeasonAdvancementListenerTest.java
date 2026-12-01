package io.github.henriquemichelini.dynamicbiomes.seasons.cycle.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.destroystokyo.paper.event.server.ServerTickStartEvent;

import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application.CachedCurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application.SeasonAdvancementService;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCalendar;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCycleSettings;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonStateRepository;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PaperSeasonAdvancementListenerTest {

    @Test
    void advancesOnlyWhenTheInitialDelayOrIntervalExpires() {
        SeasonCalendar calendar = new SeasonCalendar(List.of(
            new SeasonId("minecraft:spring"),
            new SeasonId("minecraft:summer")
        ));
        RecordingSeasonStateRepository repository = new RecordingSeasonStateRepository(
            new SeasonId("minecraft:spring")
        );
        SeasonAdvancementService service = new SeasonAdvancementService(
            calendar,
            repository,
            new CachedCurrentSeasonQuery(new SeasonId("minecraft:spring"))
        );
        PaperSeasonAdvancementListener listener = new PaperSeasonAdvancementListener(
            service, new SeasonCycleSettings(true, 2, 3, calendar)
        );

        listener.onTickStart(new ServerTickStartEvent(1));
        assertNull(repository.savedSeason);
        listener.onTickStart(new ServerTickStartEvent(2));
        assertEquals(new SeasonId("minecraft:summer"), repository.savedSeason);
        listener.onTickStart(new ServerTickStartEvent(3));
        listener.onTickStart(new ServerTickStartEvent(4));
        assertEquals(new SeasonId("minecraft:summer"), repository.savedSeason);
        listener.onTickStart(new ServerTickStartEvent(5));
        assertEquals(new SeasonId("minecraft:spring"), repository.savedSeason);
    }

    private static final class RecordingSeasonStateRepository
        implements SeasonStateRepository {
        private SeasonId currentSeason;
        private SeasonId savedSeason;

        RecordingSeasonStateRepository(SeasonId currentSeason) {
            this.currentSeason = currentSeason;
        }

        @Override
        public Optional<SeasonId> findCurrentSeason() {
            return Optional.ofNullable(currentSeason);
        }

        @Override
        public void saveCurrentSeason(SeasonId seasonId) {
            this.savedSeason = seasonId;
            this.currentSeason = seasonId;
        }
    }
}
