package io.github.henriquemichelini.dynamicbiomes.animals.climate.application;

import io.github.henriquemichelini.dynamicbiomes.animals.climate.domain.AnimalClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.MissingSeasonProfileException;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Objects;
import java.util.Optional;

public final class AnimalClimateService {
    private final BiomeResolver biomeResolver;
    private final SeasonProfileProvider seasonProfiles;

    public AnimalClimateService(BiomeResolver biomeResolver, SeasonProfileProvider seasonProfiles) {
        this.biomeResolver = Objects.requireNonNull(biomeResolver);
        this.seasonProfiles = Objects.requireNonNull(seasonProfiles);
    }

    public double suitabilityAt(BlockPosition position, SeasonId season) {
        return climateAt(position, season).map(AnimalClimate::suitability).orElse(1.0);
    }

    public Optional<AnimalClimate> climateAt(BlockPosition position, SeasonId season) {
        try {
            ClimateProfile biome = biomeResolver.resolve(position).profile().climate();
            return Optional.of(AnimalClimate.from(biome, seasonProfiles.profileFor(season).climateAdjustment()));
        } catch (UnsupportedBiomeException | MissingSeasonProfileException exception) {
            return Optional.empty();
        }
    }
}
