package io.github.henriquemichelini.dynamicbiomes.animals.climate.application;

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
import java.util.Objects;
import java.util.Optional;

public final class AnimalClimateService {
    private final BiomeClimateQuery biomeClimate;
    private final SeasonProfileProvider seasonProfiles;

    public AnimalClimateService(BiomeClimateQuery biomeClimate, SeasonProfileProvider seasonProfiles) {
        this.biomeClimate = Objects.requireNonNull(biomeClimate);
        this.seasonProfiles = Objects.requireNonNull(seasonProfiles);
    }

    public double suitabilityAt(BlockPosition position, SeasonId season) {
        return assessAt(position, season).suitability();
    }

    public Optional<AnimalClimate> climateAt(BlockPosition position, SeasonId season) {
        return assessAt(position, season).climate();
    }

    public Assessment assessAt(BlockPosition position, SeasonId season) {
        BiomeContext biome;
        try {
            biome = biomeClimate.resolveClimate(position);
        } catch (UnsupportedBiomeException exception) {
            return new Assessment(exception.biomeId(), Optional.empty());
        }

        Optional<BiomeId> biomeId = Optional.of(biome.biomeId());
        try {
            SeasonClimateAdjustment seasonClimate = seasonProfiles.profileFor(season).climateAdjustment();
            ClimateProfile effective = biome.effectiveClimate(
                seasonClimate.humidity().factor(), seasonClimate.temperature().factor()
            );
            AnimalClimate climate = new AnimalClimate(effective.temperature(), effective.humidity());
            return new Assessment(biomeId, Optional.of(climate));
        } catch (MissingSeasonProfileException exception) {
            return new Assessment(biomeId, Optional.empty());
        }
    }

    public record Assessment(Optional<BiomeId> biomeId, Optional<AnimalClimate> climate) {
        public double suitability() {
            return climate.map(AnimalClimate::suitability).orElse(1.0);
        }
    }
}
