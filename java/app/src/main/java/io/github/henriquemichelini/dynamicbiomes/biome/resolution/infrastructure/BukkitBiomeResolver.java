package io.github.henriquemichelini.dynamicbiomes.biome.resolution.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState.SkyWeather;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.StormIntensity;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.infrastructure.PaperStormClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeClimateQuery;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Optional;
import lombok.NonNull;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Biome;

public final class BukkitBiomeResolver implements BiomeResolver, BiomeClimateQuery {

    private final Server server;
    private final BiomeProfileProvider profileProvider;
    private final PaperStormClimate stormClimate;

    public BukkitBiomeResolver(
        @NonNull Server server,
        @NonNull BiomeProfileProvider profileProvider,
        @NonNull PaperStormClimate stormClimate
    ) {
        this.server = server;
        this.profileProvider = profileProvider;
        this.stormClimate = stormClimate;
    }

    @Override
    public BiomeContext resolve(@NonNull BlockPosition position) {
        return resolve(position, false);
    }

    @Override
    public BiomeContext resolveClimate(@NonNull BlockPosition position) {
        return resolve(position, true);
    }

    private BiomeContext resolve(BlockPosition position, boolean includeStorm) {
        World world = server.getWorld(position.world().id());

        if (world == null) {
            throw new IllegalStateException(
                "Unable to resolve biome because Bukkit world is unavailable: " +
                    position.world().id()
            );
        }

        Biome biome = world.getBiome(position.x(), position.y(), position.z());
        BiomeId biomeId = new BiomeId(biome.getKey().toString());
        return resolveContext(biomeId, world, position, includeStorm);
    }

    BiomeContext resolveContext(BiomeId biomeId, World world, BlockPosition position, boolean includeStorm) {
        BiomeProfile profile = profileProvider.profileFor(biomeId);

        if (profile == null) {
            throw new UnsupportedBiomeException(
                biomeId,
                "Missing static biome profile for resolved biome: " +
                    biomeId.value()
            );
        }

        if (world.getEnvironment() != World.Environment.NORMAL && (!includeStorm || !world.hasSkyLight())) {
            return new BiomeContext(biomeId, profile);
        }

        SkyWeather weather = skyWeather(world);
        EcologicalRegionState ecologicalState = EcologicalRegionState.observedAt(position, weather, world.getTime());
        Optional<StormIntensity> intensity = includeStorm && weather != SkyWeather.CLEAR
            ? stormClimate.intensityAt(world, position, biomeId)
            : Optional.empty();
        return new BiomeContext(biomeId, profile, Optional.of(ecologicalState), intensity);
    }

    private static SkyWeather skyWeather(World world) {
        if (!world.hasStorm()) {
            return SkyWeather.CLEAR;
        }
        return world.isThundering() ? SkyWeather.THUNDER : SkyWeather.STORM;
    }
}
