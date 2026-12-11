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
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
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
    private final Telemetry telemetry;

    public BukkitBiomeResolver(
        @NonNull Server server,
        @NonNull BiomeProfileProvider profileProvider,
        @NonNull PaperStormClimate stormClimate,
        @NonNull PaperTerrainClimate terrainClimate
    ) {
        this(server, profileProvider, stormClimate, terrainClimate, Telemetry.disabled());
    }

    public BukkitBiomeResolver(
        @NonNull Server server,
        @NonNull BiomeProfileProvider profileProvider,
        @NonNull PaperStormClimate stormClimate,
        @NonNull PaperTerrainClimate terrainClimate,
        @NonNull Telemetry telemetry
    ) {
        this.server = server;
        this.profileProvider = profileProvider;
        this.stormClimate = stormClimate;
        this.terrainClimate = terrainClimate;
        this.telemetry = telemetry;
    }

    @Override
    public BiomeContext resolve(@NonNull BlockPosition position) {
        return observe(position, Resolution.BIOME_ONLY);
    }

    @Override
    public BiomeContext resolveClimate(@NonNull BlockPosition position) {
        return observe(position, Resolution.LOCAL_CLIMATE);
    }

    public BiomeContext resolveCalmClimate(BlockPosition position) {
        return observe(position, Resolution.CALM_CLIMATE);
    }

    public BiomeContext resolvePlayerClimate(@NonNull BlockPosition position) {
        return observe(position, Resolution.PLAYER_CLIMATE);
    }

    private BiomeContext observe(BlockPosition position, Resolution resolution) {
        Operation operation = resolution.operation;
        long started = telemetry.start(operation);
        BiomeContext context;
        try {
            context = resolution == Resolution.CALM_CLIMATE
                ? calmClimateAt(position)
                : resolve(position, resolution != Resolution.BIOME_ONLY, resolution == Resolution.PLAYER_CLIMATE);
        } catch (UnsupportedBiomeException unavailable) {
            telemetry.finish(operation, started, Outcome.UNAVAILABLE);
            if (telemetry.shouldLog(operation)) {
                telemetry.logSample(operation, Outcome.UNAVAILABLE,
                    "biome=" + unavailable.biomeId().map(BiomeId::value).orElse("unknown"));
            }
            throw unavailable;
        } catch (RuntimeException failure) {
            telemetry.finish(operation, started, Outcome.FAILED);
            throw failure;
        }

        telemetry.finish(operation, started, Outcome.OBSERVED);
        if (telemetry.shouldLog(operation)) {
            var climate = context.profile().climate();
            telemetry.logSample(operation, Outcome.OBSERVED,
                "biome=" + context.biomeId().value() + " base_temperature=" + climate.temperature().normalized()
                    + " base_humidity=" + climate.humidity().normalized()
                    + " weather=" + context.ecologicalState().map(state -> state.weather().name()).orElse("unknown")
                    + " terrain=" + context.terrainClimate().map(terrain -> terrain.state().name()).orElse("unknown"));
        }
        return context;
    }

    private BiomeContext calmClimateAt(BlockPosition position) {
        World world = server.getWorld(position.world().id());
        if (world == null || !world.isChunkLoaded(position.x() >> 4, position.z() >> 4)) {
            throw new UnsupportedBiomeException("Local climate is unavailable for unloaded terrain");
        }
        BiomeId biomeId = biomeAt(world, position);
        return new BiomeContext(biomeId, requireProfile(biomeId), Optional.empty(), Optional.empty(),
            Optional.of(terrainClimate.observe(world, position, false)));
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
        Optional<StormIntensity> intensity = includeClimate && weather != SkyWeather.CLEAR
            ? observeStorm(world, position, biomeId, weather, terrain.orElseThrow().state())
            : Optional.empty();
        return new BiomeContext(biomeId, profile, Optional.of(ecologicalState), intensity, terrain);
    }

    private Optional<StormIntensity> observeStorm(
        World world, BlockPosition position, BiomeId biomeId, SkyWeather weather, TerrainClimate.State terrain
    ) {
        long started = telemetry.start(Operation.STORM_OBSERVATION);
        Optional<StormIntensity> intensity;
        try {
            intensity = switch (terrain) {
                case OPEN -> stormClimate.intensityInExposedColumn(world, biomeId);
                case SHELTERED, CAVE, PENDING -> Optional.empty();
                case UNKNOWN -> stormClimate.intensityAt(world, position, biomeId);
            };
        } catch (RuntimeException failure) {
            telemetry.finish(Operation.STORM_OBSERVATION, started, Outcome.FAILED);
            throw failure;
        }
        Outcome outcome = stormOutcome(intensity, terrain);
        telemetry.finish(Operation.STORM_OBSERVATION, started, outcome);
        if (telemetry.shouldLog(Operation.STORM_OBSERVATION)) {
            String fields = "biome=" + biomeId.value() + " weather=" + weather + " terrain=" + terrain;
            if (intensity.isPresent()) {
                StormIntensity storm = intensity.get();
                fields += " intensity=" + storm.normalized() + " temperature_drop=" + storm.temperatureDrop()
                    + " humidity_increase=" + storm.humidityIncrease() + " rain_strength=" + storm.rainStrength();
            }
            telemetry.logSample(Operation.STORM_OBSERVATION, outcome, fields);
        }
        return intensity;
    }

    private static Outcome stormOutcome(Optional<StormIntensity> intensity, TerrainClimate.State terrain) {
        if (intensity.isPresent()) return Outcome.APPLIED;
        return terrain == TerrainClimate.State.SHELTERED || terrain == TerrainClimate.State.CAVE
            ? Outcome.UNCHANGED : Outcome.UNAVAILABLE;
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

    private enum Resolution {
        BIOME_ONLY(Operation.BIOME_RESOLUTION),
        LOCAL_CLIMATE(Operation.CLIMATE_RESOLUTION),
        CALM_CLIMATE(Operation.CALM_CLIMATE_RESOLUTION),
        PLAYER_CLIMATE(Operation.PLAYER_CLIMATE_RESOLUTION);

        private final Operation operation;

        Resolution(Operation operation) {
            this.operation = operation;
        }
    }
}
