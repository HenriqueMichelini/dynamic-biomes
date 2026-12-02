package io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain;

import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.StormIntensity;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import java.util.Optional;
import lombok.NonNull;

public record BiomeContext(
    @NonNull BiomeId biomeId,
    @NonNull BiomeProfile profile,
    @NonNull Optional<EcologicalRegionState> ecologicalState,
    @NonNull Optional<StormIntensity> stormIntensity
) {
    public BiomeContext(BiomeId biomeId, BiomeProfile profile) {
        this(biomeId, profile, Optional.empty());
    }

    public BiomeContext(BiomeId biomeId, BiomeProfile profile, Optional<EcologicalRegionState> ecologicalState) {
        this(biomeId, profile, ecologicalState, Optional.empty());
    }

    public BiomeContext {
        if (!biomeId.equals(profile.biomeId())) {
            throw new IllegalArgumentException(
                "Resolved biome identity must match biome profile identity"
            );
        }
    }

    public ClimateProfile effectiveClimate(double humiditySeasonFactor, double temperatureSeasonFactor) {
        double humidity = Math.clamp(profile.climate().humidity().normalized() * humiditySeasonFactor, 0.0, 1.0);
        double temperature = Math.clamp(
            profile.climate().temperature().normalized() * temperatureSeasonFactor, 0.0, 1.0
        );
        if (stormIntensity.isPresent()) {
            StormIntensity storm = stormIntensity.get();
            humidity = Math.clamp(humidity + storm.humidityIncrease(), 0.0, 1.0);
            temperature = Math.clamp(temperature - storm.temperatureDrop(), 0.0, 1.0);
        }
        return new ClimateProfile(new Humidity(humidity), new Temperature(temperature));
    }
}
