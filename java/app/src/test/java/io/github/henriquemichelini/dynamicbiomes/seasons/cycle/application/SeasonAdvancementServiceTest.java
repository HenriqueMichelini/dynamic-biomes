package io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCalendar;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonNotInCalendarException;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonStatePersistenceException;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonStateRepository;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class SeasonAdvancementServiceTest {
    private static final SeasonId SPRING = new SeasonId("minecraft:spring");
    private static final SeasonId SUMMER = new SeasonId("minecraft:summer");
    private static final SeasonId WINTER = new SeasonId("minecraft:winter");
    private static final SeasonCalendar CALENDAR = new SeasonCalendar(List.of(
        SPRING,
        SUMMER,
        new SeasonId("minecraft:autumn"),
        WINTER
    ));

    @Test
    void recordsPersistedTransitionsAndFailedWritesAsDistinctOutcomes() {
        List<LogRecord> logs = new ArrayList<>();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { logs.add(record); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        Telemetry telemetry = new Telemetry(() -> 100, logger);
        telemetry.configure(true, false);
        CachedCurrentSeasonQuery query = new CachedCurrentSeasonQuery(SPRING);
        SeasonAdvancementService service = new SeasonAdvancementService(
            CALENDAR, new RecordingSeasonStateRepository(SPRING), query, telemetry
        );
        SeasonAdvancementService failing = new SeasonAdvancementService(
            CALENDAR, new FailingSeasonStateRepository(SUMMER), query, telemetry
        );

        assertEquals(SUMMER, service.advance());
        assertEquals(SUMMER, service.setCurrentSeason(SUMMER));
        assertThrows(SeasonStatePersistenceException.class, () -> failing.setCurrentSeason(WINTER));
        assertThrows(SeasonStatePersistenceException.class, () -> failing.setCurrentSeason(WINTER));

        var measurement = telemetry.snapshot().measurements().stream()
            .filter(candidate -> candidate.operation() == Operation.SEASON_CHANGE)
            .findFirst().orElseThrow();
        assertEquals(4, measurement.total());
        assertEquals(1L, measurement.outcomes().get(Outcome.APPLIED));
        assertEquals(1L, measurement.outcomes().get(Outcome.UNCHANGED));
        assertEquals(2L, measurement.outcomes().get(Outcome.FAILED));
        assertEquals(SUMMER, query.currentSeason());
        assertEquals(List.of(Level.INFO, Level.WARNING), logs.stream().map(LogRecord::getLevel).toList());
    }

    @Test
    void advancesToNextSeasonAndUpdatesCache() {
        RecordingSeasonStateRepository repository = new RecordingSeasonStateRepository(
            SPRING
        );
        CachedCurrentSeasonQuery currentSeasonQuery = new CachedCurrentSeasonQuery(
            SPRING
        );
        SeasonAdvancementService service = new SeasonAdvancementService(
            CALENDAR,
            repository,
            currentSeasonQuery
        );

        SeasonId nextSeason = service.advance();

        assertEquals(SUMMER, nextSeason);
        assertEquals(SUMMER, repository.savedSeason);
        assertEquals(SUMMER, currentSeasonQuery.currentSeason());
    }

    @Test
    void advancingASingleSeasonCalendarSkipsPersistence() {
        RecordingSeasonStateRepository repository = new RecordingSeasonStateRepository(SPRING);
        CachedCurrentSeasonQuery currentSeasonQuery = new CachedCurrentSeasonQuery(SPRING);
        SeasonAdvancementService service = new SeasonAdvancementService(
            new SeasonCalendar(List.of(SPRING)), repository, currentSeasonQuery
        );

        assertEquals(SPRING, service.advance());
        assertEquals(SPRING, currentSeasonQuery.currentSeason());
        assertNull(repository.savedSeason);
    }

    @Test
    void wrapsFromLastSeasonToFirstAndUpdatesCache() {
        RecordingSeasonStateRepository repository = new RecordingSeasonStateRepository(
            WINTER
        );
        CachedCurrentSeasonQuery currentSeasonQuery = new CachedCurrentSeasonQuery(
            WINTER
        );
        SeasonAdvancementService service = new SeasonAdvancementService(
            CALENDAR,
            repository,
            currentSeasonQuery
        );

        SeasonId nextSeason = service.advance();

        assertEquals(SPRING, nextSeason);
        assertEquals(SPRING, repository.savedSeason);
        assertEquals(SPRING, currentSeasonQuery.currentSeason());
    }

    @Test
    void doesNotUpdateCacheWhenPersistenceFails() {
        FailingSeasonStateRepository repository = new FailingSeasonStateRepository(
            SPRING
        );
        CachedCurrentSeasonQuery currentSeasonQuery = new CachedCurrentSeasonQuery(
            SPRING
        );
        SeasonAdvancementService service = new SeasonAdvancementService(
            CALENDAR,
            repository,
            currentSeasonQuery
        );

        assertThrows(
            SeasonStatePersistenceException.class,
            service::advance
        );

        assertEquals(SPRING, currentSeasonQuery.currentSeason());
    }

    @Test
    void failsWhenCurrentSeasonIsNotInCalendar() {
        SeasonId monsoon = new SeasonId("minecraft:monsoon");
        RecordingSeasonStateRepository repository = new RecordingSeasonStateRepository(
            monsoon
        );
        CachedCurrentSeasonQuery currentSeasonQuery = new CachedCurrentSeasonQuery(
            monsoon
        );
        SeasonAdvancementService service = new SeasonAdvancementService(
            CALENDAR,
            repository,
            currentSeasonQuery
        );

        assertThrows(SeasonNotInCalendarException.class, service::advance);
        assertEquals(monsoon, currentSeasonQuery.currentSeason());
    }

    @Test
    void setsSeasonAndContinuesFromItOnNextAdvancement() {
        RecordingSeasonStateRepository repository = new RecordingSeasonStateRepository(SPRING);
        CachedCurrentSeasonQuery currentSeasonQuery = new CachedCurrentSeasonQuery(SPRING);
        SeasonAdvancementService service = new SeasonAdvancementService(
            CALENDAR, repository, currentSeasonQuery
        );

        assertEquals(WINTER, service.setCurrentSeason(WINTER));
        assertEquals(WINTER, repository.savedSeason);
        assertEquals(WINTER, currentSeasonQuery.currentSeason());
        assertEquals(SPRING, service.advance());
    }

    @Test
    void refusesToSetASeasonOutsideTheCalendar() {
        RecordingSeasonStateRepository repository = new RecordingSeasonStateRepository(SPRING);
        CachedCurrentSeasonQuery currentSeasonQuery = new CachedCurrentSeasonQuery(SPRING);
        SeasonAdvancementService service = new SeasonAdvancementService(
            CALENDAR, repository, currentSeasonQuery
        );

        assertThrows(
            SeasonNotInCalendarException.class,
            () -> service.setCurrentSeason(new SeasonId("minecraft:monsoon"))
        );
        assertEquals(SPRING, repository.findCurrentSeason().orElseThrow());
        assertEquals(SPRING, currentSeasonQuery.currentSeason());
    }

    @Test
    void leavesCurrentSeasonInPlaceWhenSettingItFailsToPersist() {
        FailingSeasonStateRepository repository = new FailingSeasonStateRepository(SPRING);
        CachedCurrentSeasonQuery currentSeasonQuery = new CachedCurrentSeasonQuery(SPRING);
        SeasonAdvancementService service = new SeasonAdvancementService(
            CALENDAR, repository, currentSeasonQuery
        );

        assertThrows(SeasonStatePersistenceException.class, () -> service.setCurrentSeason(WINTER));
        assertEquals(SPRING, currentSeasonQuery.currentSeason());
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

    private static final class FailingSeasonStateRepository
        implements SeasonStateRepository {
        private final SeasonId currentSeason;

        FailingSeasonStateRepository(SeasonId currentSeason) {
            this.currentSeason = currentSeason;
        }

        @Override
        public Optional<SeasonId> findCurrentSeason() {
            return Optional.of(currentSeason);
        }

        @Override
        public void saveCurrentSeason(SeasonId seasonId) {
            throw new SeasonStatePersistenceException("Persistence failed", null);
        }
    }
}
