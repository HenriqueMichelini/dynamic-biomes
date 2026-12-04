package io.github.henriquemichelini.dynamicbiomes.player.heatstress.application;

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
import java.util.Objects;
import java.util.Optional;

public final class PlayerHeatStressService {
    private final BiomeClimateQuery biomeClimate;
    private final CurrentSeasonQuery currentSeason;
    private final SeasonProfileProvider seasonProfiles;

    public PlayerHeatStressService(
        BiomeClimateQuery biomeClimate, CurrentSeasonQuery currentSeason, SeasonProfileProvider seasonProfiles
    ) {
        this.biomeClimate = Objects.requireNonNull(biomeClimate);
        this.currentSeason = Objects.requireNonNull(currentSeason);
        this.seasonProfiles = Objects.requireNonNull(seasonProfiles);
    }

    public Optional<PlayerHeatStress.Update> assess(BlockPosition position, PlayerHeatStress stress) {
        try {
            BiomeContext context = biomeClimate.resolveClimate(position);
            if (context.terrainClimate().filter(TerrainClimate::resolved).isEmpty()) {
                return Optional.empty();
            }
            SeasonClimateAdjustment season = seasonProfiles.profileFor(currentSeason.currentSeason()).climateAdjustment();
            return Optional.of(stress.assess(context.effectiveClimate(season.humidity().factor(), season.temperature().factor())));
        } catch (UnsupportedBiomeException | MissingSeasonProfileException unavailable) {
            return Optional.empty();
        }
    }
}
