package io.github.henriquemichelini.dynamicbiomes.animals.climate.application;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ANIMAL_CLIMATE;

import io.github.henriquemichelini.dynamicbiomes.animals.climate.domain.AnimalClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeClimateQuery;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.MissingSeasonProfileException;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Objects;
import java.util.Optional;

public final class AnimalClimateService {
    private final BiomeClimateQuery biomeClimate;
    private final SeasonProfileProvider seasonProfiles;
    private final Telemetry telemetry;

    public AnimalClimateService(BiomeClimateQuery biomeClimate, SeasonProfileProvider seasonProfiles) {
        this(biomeClimate, seasonProfiles, Telemetry.disabled());
    }

    public AnimalClimateService(
        BiomeClimateQuery biomeClimate, SeasonProfileProvider seasonProfiles, Telemetry telemetry
    ) {
        this.biomeClimate = Objects.requireNonNull(biomeClimate);
        this.seasonProfiles = Objects.requireNonNull(seasonProfiles);
        this.telemetry = Objects.requireNonNull(telemetry);
    }

    public double suitabilityAt(BlockPosition position, SeasonId season) {
        return assessAt(position, season).suitability();
    }

    public Optional<AnimalClimate> climateAt(BlockPosition position, SeasonId season) {
        return assessAt(position, season).climate();
    }

    public Assessment assessAt(BlockPosition position, SeasonId season) {
        long started = telemetry.start(ANIMAL_CLIMATE);
        Outcome outcome = Outcome.FAILED;
        try {
            BiomeContext biome;
            try {
                biome = biomeClimate.resolveClimate(position);
            } catch (UnsupportedBiomeException exception) {
                outcome = Outcome.UNAVAILABLE;
                logFallback("missing_biome_profile");
                return new Assessment(exception.biomeId(), Optional.empty());
            }

            Optional<BiomeId> biomeId = Optional.of(biome.biomeId());
            try {
                SeasonClimateAdjustment seasonClimate = seasonProfiles.profileFor(season).climateAdjustment();
                double humidityFactor = seasonClimate.humidity().factor();
                double temperatureFactor = seasonClimate.temperature().factor();
                ClimateProfile effective = biome.effectiveClimate(humidityFactor, temperatureFactor);
                AnimalClimate climate = new AnimalClimate(effective.temperature(), effective.humidity());
                outcome = Outcome.OBSERVED;
                if (telemetry.shouldLog(ANIMAL_CLIMATE)) {
                    ClimateProfile base = biome.profile().climate();
                    telemetry.logSample(ANIMAL_CLIMATE, outcome,
                        "baseTemperature=" + base.temperature().normalized() + " baseHumidity=" + base.humidity().normalized()
                            + " temperatureFactor=" + temperatureFactor + " humidityFactor=" + humidityFactor
                            + " temperature=" + effective.temperature().normalized()
                            + " humidity=" + effective.humidity().normalized());
                }
                return new Assessment(biomeId, Optional.of(climate));
            } catch (MissingSeasonProfileException exception) {
                outcome = Outcome.UNAVAILABLE;
                logFallback("missing_season_profile");
                return new Assessment(biomeId, Optional.empty());
            }
        } finally {
            telemetry.finish(ANIMAL_CLIMATE, started, outcome);
        }
    }

    private void logFallback(String reason) {
        if (telemetry.shouldLog(ANIMAL_CLIMATE)) {
            telemetry.logSample(ANIMAL_CLIMATE, Outcome.UNAVAILABLE, "reason=" + reason + " fallbackSuitability=1.0");
        }
    }

    public record Assessment(Optional<BiomeId> biomeId, Optional<AnimalClimate> climate) {
        public double suitability() {
            return climate.map(AnimalClimate::suitability).orElse(1.0);
        }
    }
}
