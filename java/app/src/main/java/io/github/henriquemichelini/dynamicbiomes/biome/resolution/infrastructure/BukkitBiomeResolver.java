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
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate;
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
    private final PaperTerrainClimate terrainClimate;

    public BukkitBiomeResolver(
        @NonNull Server server,
        @NonNull BiomeProfileProvider profileProvider,
        @NonNull PaperStormClimate stormClimate,
        @NonNull PaperTerrainClimate terrainClimate
    ) {
        this.server = server;
        this.profileProvider = profileProvider;
        this.stormClimate = stormClimate;
        this.terrainClimate = terrainClimate;
    }

    @Override
    public BiomeContext resolve(@NonNull BlockPosition position) {
        return resolve(position, false, false);
    }

    @Override
    public BiomeContext resolveClimate(@NonNull BlockPosition position) {
        return resolve(position, true, false);
    }

    public BiomeContext resolveCalmClimate(BlockPosition position) {
        World world = server.getWorld(position.world().id());
        if (world == null || !world.isChunkLoaded(position.x() >> 4, position.z() >> 4)) {
            throw new UnsupportedBiomeException("Local climate is unavailable for unloaded terrain");
        }
        BiomeId biomeId = biomeAt(world, position);
        return new BiomeContext(biomeId, requireProfile(biomeId), Optional.empty(), Optional.empty(),
            Optional.of(terrainClimate.observe(world, position, false)));
    }

    public BiomeContext resolvePlayerClimate(@NonNull BlockPosition position) {
        return resolve(position, true, true);
    }

    private BiomeContext resolve(BlockPosition position, boolean includeClimate, boolean playerCheck) {
        World world = server.getWorld(position.world().id());

        if (includeClimate && (world == null || !world.isChunkLoaded(position.x() >> 4, position.z() >> 4))) {
            throw new UnsupportedBiomeException("Local climate is unavailable for unloaded terrain");
        }
        if (world == null) {
            throw new IllegalStateException(
                "Unable to resolve biome because Bukkit world is unavailable: " +
                    position.world().id()
            );
        }

        return resolveContext(biomeAt(world, position), world, position, includeClimate, playerCheck);
    }

    BiomeContext resolveContext(BiomeId biomeId, World world, BlockPosition position, boolean includeClimate, boolean playerCheck) {
        BiomeProfile profile = requireProfile(biomeId);
        Optional<TerrainClimate> terrain = includeClimate
            ? Optional.of(terrainClimate.observe(world, position, playerCheck))
            : Optional.empty();

        if (world.getEnvironment() != World.Environment.NORMAL && (!includeClimate || !world.hasSkyLight())) {
            return new BiomeContext(biomeId, profile, Optional.empty(), Optional.empty(), terrain);
        }
        SkyWeather weather = skyWeather(world);
        EcologicalRegionState ecologicalState = EcologicalRegionState.observedAt(position, weather, world.getTime());
        Optional<StormIntensity> intensity = Optional.empty();
        if (includeClimate && weather != SkyWeather.CLEAR) {
            intensity = switch (terrain.orElseThrow().state()) {
                case OPEN -> stormClimate.intensityInExposedColumn(world, biomeId);
                case SHELTERED, CAVE, PENDING -> Optional.empty();
                case UNKNOWN -> stormClimate.intensityAt(world, position, biomeId);
            };
        }
        return new BiomeContext(biomeId, profile, Optional.of(ecologicalState), intensity, terrain);
    }

    private static BiomeId biomeAt(World world, BlockPosition position) {
        Biome biome = world.getBiome(position.x(), position.y(), position.z());
        return new BiomeId(biome.getKey().toString());
    }

    private BiomeProfile requireProfile(BiomeId biomeId) {
        BiomeProfile profile = profileProvider.profileFor(biomeId);

        if (profile == null) {
            throw new UnsupportedBiomeException(
                biomeId,
                "Missing static biome profile for resolved biome: " +
                    biomeId.value()
            );
        }
        return profile;
    }

    private static SkyWeather skyWeather(World world) {
        if (!world.hasStorm()) {
            return SkyWeather.CLEAR;
        }
        return world.isThundering() ? SkyWeather.THUNDER : SkyWeather.STORM;
    }
}
