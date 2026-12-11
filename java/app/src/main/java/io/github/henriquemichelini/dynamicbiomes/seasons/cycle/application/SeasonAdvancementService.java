package io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application;

import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCalendar;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonNotInCalendarException;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonStatePersistenceException;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonStateRepository;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Event;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;

public final class SeasonAdvancementService {
    private final SeasonCalendar calendar;
    private final SeasonStateRepository repository;
    private final CachedCurrentSeasonQuery currentSeasonQuery;
    private final Telemetry telemetry;

    public SeasonAdvancementService(
        SeasonCalendar calendar,
        SeasonStateRepository repository,
        CachedCurrentSeasonQuery currentSeasonQuery
    ) {
        this(calendar, repository, currentSeasonQuery, Telemetry.disabled());
    }

    public SeasonAdvancementService(
        SeasonCalendar calendar,
        SeasonStateRepository repository,
        CachedCurrentSeasonQuery currentSeasonQuery,
        Telemetry telemetry
    ) {
        this.calendar = calendar;
        this.repository = repository;
        this.currentSeasonQuery = currentSeasonQuery;
        this.telemetry = telemetry;
    }

    public synchronized SeasonId advance() {
        return transition(Source.SCHEDULED, null);
    }

    public synchronized SeasonId setCurrentSeason(SeasonId season) {
        return transition(Source.MANUAL, season);
    }

    private SeasonId transition(Source source, SeasonId requested) {
        long started = telemetry.start(Operation.SEASON_CHANGE);
        SeasonId current = currentSeasonQuery.currentSeason();
        SeasonId next = requested;
        Outcome outcome = Outcome.FAILED;
        try {
            if (source == Source.SCHEDULED) {
                next = calendar.nextAfter(current);
            } else {
                calendar.requireSeason(requested);
            }
            boolean changed = !current.equals(next);
            if (changed || source == Source.MANUAL) {
                repository.saveCurrentSeason(next);
                currentSeasonQuery.updateCurrentSeason(next);
            }
            outcome = changed ? Outcome.APPLIED : Outcome.UNCHANGED;
        } catch (SeasonNotInCalendarException unsupported) {
            outcome = Outcome.UNAVAILABLE;
            throw unsupported;
        } catch (SeasonStatePersistenceException failure) {
            telemetry.warnRateLimited(Event.SEASON_CHANGE_FAILED, transitionFields(source, current, next));
            throw failure;
        } finally {
            telemetry.finish(Operation.SEASON_CHANGE, started, outcome);
        }
        if (outcome == Outcome.APPLIED) {
            telemetry.info(Event.SEASON_CHANGED, transitionFields(source, current, next));
        }
        return next;
    }

    private static String transitionFields(Source source, SeasonId previous, SeasonId next) {
        return "source=" + source + " previous=" + previous.value() + " next=" + next.value();
    }

    private enum Source {
        MANUAL, SCHEDULED
    }
}
