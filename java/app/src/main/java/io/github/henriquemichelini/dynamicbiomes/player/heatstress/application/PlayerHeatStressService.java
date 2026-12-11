package io.github.henriquemichelini.dynamicbiomes.player.heatstress.application;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.PLAYER_HEAT_CHECK;

import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeClimateQuery;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.player.heatstress.domain.PlayerHeatStress;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.MissingSeasonProfileException;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

public final class PlayerHeatStressService {
    private final BiomeClimateQuery biomeClimate;
    private final CurrentSeasonQuery currentSeason;
    private final SeasonProfileProvider seasonProfiles;
    private final Telemetry telemetry;

    public PlayerHeatStressService(
        BiomeClimateQuery biomeClimate, CurrentSeasonQuery currentSeason, SeasonProfileProvider seasonProfiles
    ) {
        this(biomeClimate, currentSeason, seasonProfiles, Telemetry.disabled());
    }

    public PlayerHeatStressService(
        BiomeClimateQuery biomeClimate, CurrentSeasonQuery currentSeason, SeasonProfileProvider seasonProfiles,
        Telemetry telemetry
    ) {
        this.biomeClimate = Objects.requireNonNull(biomeClimate);
        this.currentSeason = Objects.requireNonNull(currentSeason);
        this.seasonProfiles = Objects.requireNonNull(seasonProfiles);
        this.telemetry = Objects.requireNonNull(telemetry);
    }

    public Optional<PlayerHeatStress.Update> assess(BlockPosition position, PlayerHeatStress stress) {
        return assess(position, stress, null);
    }

    public Optional<PlayerHeatStress.Update> assess(BlockPosition position, PlayerHeatStress stress, Consumer<Sample> capture) {
        long started = telemetry.start(PLAYER_HEAT_CHECK);
        Outcome outcome = Outcome.FAILED;
        try {
            BiomeContext context = biomeClimate.resolveClimate(position);
            if (context.terrainClimate().filter(TerrainClimate::resolved).isEmpty()) {
                outcome = Outcome.UNAVAILABLE;
                return Optional.empty();
            }
            SeasonClimateAdjustment season = seasonProfiles.profileFor(currentSeason.currentSeason()).climateAdjustment();
            ClimateProfile climate = context.effectiveClimate(season.humidity().factor(), season.temperature().factor());
            PlayerHeatStress.Update update = stress.assess(climate);
            int previous = stress.accumulatedChecks();
            int accumulated = update.stress().accumulatedChecks();
            outcome = switch (update.effect()) {
                case WARN -> Outcome.WARNED;
                case DAMAGE -> Outcome.DAMAGE_REQUESTED;
                case NONE -> switch (Integer.compare(accumulated, previous)) {
                    case 1 -> Outcome.INCREASED;
                    case -1 -> Outcome.DECREASED;
                    default -> Outcome.UNCHANGED;
                };
            };
            if (capture != null) {
                capture.accept(new Sample(outcome, climate, season, previous, accumulated));
            }
            return Optional.of(update);
        } catch (UnsupportedBiomeException | MissingSeasonProfileException unavailable) {
            outcome = Outcome.UNAVAILABLE;
            return Optional.empty();
        } finally {
            telemetry.finish(PLAYER_HEAT_CHECK, started, outcome);
        }
    }

    public record Sample(
        Outcome outcome, ClimateProfile climate, SeasonClimateAdjustment adjustment, int previousChecks, int accumulatedChecks
    ) {}
}
