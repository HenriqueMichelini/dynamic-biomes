package io.github.henriquemichelini.dynamicbiomes.biome.resolution.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState.DayPhase;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState.SkyWeather;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.StormIntensity;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.infrastructure.PaperStormClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.infrastructure.YamlBiomeProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate.State;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.EcologicalRegionId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import java.util.logging.Logger;
import org.bukkit.HeightMap;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BukkitBiomeResolverTest {
    private static final BiomeId FOREST = new BiomeId("minecraft:forest");
    private static final BiomeProfile FOREST_PROFILE = new BiomeProfile(
        FOREST,
        new ClimateProfile(new Humidity(0.50), new Temperature(0.50)),
        new Fertility(0.50)
    );
    private static final BlockPosition POSITION = new BlockPosition(
        new WorldReference(new UUID(0, 1)), -128, 64, 128
    );

    private static final PaperStormClimate STORM_CLIMATE =
        new PaperStormClimate(new NamespacedKey("dynamicbiomes", "storm-seed"));

    @TempDir
    Path temporaryDirectory;

    @Test
    void recordsUnavailableClimateWithoutReadingTerrainOnClimateQueryPaths() {
        Telemetry telemetry = new Telemetry(() -> 100, Logger.getAnonymousLogger());
        telemetry.configure(true, false);
        Server unloadedWorldServer = (Server) Proxy.newProxyInstance(
            Server.class.getClassLoader(), new Class<?>[] { Server.class },
            (proxy, method, args) -> {
                if (method.getName().equals("getWorld")) return null;
                throw new UnsupportedOperationException(method.getName());
            }
        );
        BukkitBiomeResolver resolver = new BukkitBiomeResolver(
            unloadedWorldServer, id -> FOREST_PROFILE, STORM_CLIMATE, new PaperTerrainClimate(), telemetry
        );

        assertThrows(UnsupportedBiomeException.class, () -> resolver.resolveClimate(POSITION));
        assertThrows(UnsupportedBiomeException.class, () -> resolver.resolveCalmClimate(POSITION));
        assertThrows(UnsupportedBiomeException.class, () -> resolver.resolvePlayerClimate(POSITION));

        var measurements = telemetry.snapshot().measurements();
        for (Operation operation : new Operation[] {
            Operation.CLIMATE_RESOLUTION, Operation.CALM_CLIMATE_RESOLUTION, Operation.PLAYER_CLIMATE_RESOLUTION
        }) {
            var measurement = measurements.stream().filter(candidate -> candidate.operation() == operation)
                .findFirst().orElseThrow();
            assertEquals(1L, measurement.outcomes().get(Outcome.UNAVAILABLE));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void missingBiomeProfileIsReportedAsUnsupportedBiome(boolean includeStorm) throws IOException {
        Path profileFile = writeProfiles(
            """
            profiles:
              minecraft:forest:
                climate:
                  humidity: 0.50
                  temperature: 0.50
                fertility: 0.50
            """
        );
        YamlBiomeProfileProvider profileProvider = new YamlBiomeProfileProvider(profileFile);
        BukkitBiomeResolver resolver = new BukkitBiomeResolver(
            fakeServer(),
            profileProvider,
            STORM_CLIMATE,
            new PaperTerrainClimate()
        );

        BiomeId missingBiomeId = new BiomeId("minecraft:dripstone_caves");
        UnsupportedBiomeException exception = assertThrows(
            UnsupportedBiomeException.class,
            () -> resolver.resolveContext(missingBiomeId, null, POSITION, includeStorm, false)
        );

        assertEquals(Optional.of(missingBiomeId), exception.biomeId());
        assertTrue(exception.getMessage().contains(missingBiomeId.value()));
    }

    @ParameterizedTest
    @CsvSource({
        "false, false, 6000, CLEAR, DAY",
        "true, false, 12000, STORM, SUNSET",
        "true, true, 14000, THUNDER, NIGHT"
    })
    void capturesCurrentOverworldConditionsUsingOnlyWorldTimeAndWeather(
        boolean storm,
        boolean thunder,
        long time,
        SkyWeather expectedWeather,
        DayPhase expectedDayPhase
    ) {
        BukkitBiomeResolver resolver = new BukkitBiomeResolver(fakeServer(), id -> FOREST_PROFILE, STORM_CLIMATE, new PaperTerrainClimate());
        World world = fakeWorld(World.Environment.NORMAL, storm, thunder, () -> time);

        BiomeContext context = resolver.resolveContext(FOREST, world, POSITION, false, false);

        assertEquals(
            Optional.of(
                new EcologicalRegionState(
                    new EcologicalRegionId(POSITION.world(), -1, 1),
                    expectedWeather,
                    expectedDayPhase
                )
            ),
            context.ecologicalState()
        );
        assertEquals(FOREST_PROFILE, context.profile());
        assertTrue(context.stormIntensity().isEmpty());
    }

    @Test
    void observesClockChangesOnTheNextResolutionInTheSameRegion() {
        BukkitBiomeResolver resolver = new BukkitBiomeResolver(fakeServer(), id -> FOREST_PROFILE, STORM_CLIMATE, new PaperTerrainClimate());
        AtomicLong clock = new AtomicLong(6000);
        World world = fakeWorld(World.Environment.NORMAL, false, false, clock::get);

        EcologicalRegionState day = resolver
            .resolveContext(FOREST, world, POSITION, false, false)
            .ecologicalState()
            .orElseThrow();
        clock.set(14000);
        EcologicalRegionState night = resolver
            .resolveContext(FOREST, world, POSITION, false, false)
            .ecologicalState()
            .orElseThrow();

        assertEquals(day.regionId(), night.regionId());
        assertEquals(DayPhase.DAY, day.dayPhase());
        assertEquals(DayPhase.NIGHT, night.dayPhase());
    }

    @Test
    void doesNotReadSkyConditionsInNonOverworldDimensions() {
        BukkitBiomeResolver resolver = new BukkitBiomeResolver(fakeServer(), id -> FOREST_PROFILE, STORM_CLIMATE, new PaperTerrainClimate());
        World world = fakeWorld(World.Environment.NETHER, false, false, () -> 0);

        BiomeContext context = resolver.resolveContext(FOREST, world, POSITION, false, false);

        assertEquals(Optional.empty(), context.ecologicalState());
        assertEquals(FOREST_PROFILE, context.profile());
    }

    @ParameterizedTest
    @CsvSource({
        "64, -64, true, true, OPEN, true, 1",
        "65, -64, true, true, SHELTERED, false, 1",
        "80, -64, true, true, PENDING, false, 1",
        "64, 65, true, true, UNKNOWN, true, 1",
        "64, -64, true, false, UNKNOWN, false, 0",
        "64, -64, false, true, UNKNOWN, false, 0"
    })
    void reusesKnownTerrainForStormExposureAndPreservesUnknownFallback(
        int surfaceY, int minHeight, boolean skylight, boolean loaded, State state, boolean exposed, int expectedReads
    ) {
        AtomicInteger heightMapReads = new AtomicInteger();
        World world = stormWorld(surfaceY, minHeight, skylight, loaded, heightMapReads);
        Telemetry telemetry = new Telemetry(() -> 100, Logger.getAnonymousLogger());
        telemetry.configure(true, false);
        BukkitBiomeResolver resolver = new BukkitBiomeResolver(
            fakeServer(), id -> FOREST_PROFILE, STORM_CLIMATE, new PaperTerrainClimate(), telemetry
        );

        BiomeContext context = resolver.resolveContext(FOREST, world, POSITION, true, false);

        assertEquals(state, context.terrainClimate().orElseThrow().state());
        assertEquals(exposed ? Optional.of(StormIntensity.forBiome(42L, FOREST)) : Optional.empty(),
            context.stormIntensity());
        assertEquals(expectedReads, heightMapReads.get());
        var measurement = telemetry.snapshot().measurements().getFirst();
        assertEquals(Operation.STORM_OBSERVATION, measurement.operation());
        Outcome expected = exposed ? Outcome.APPLIED : switch (state) {
            case SHELTERED, CAVE -> Outcome.UNCHANGED;
            case OPEN, PENDING, UNKNOWN -> Outcome.UNAVAILABLE;
        };
        assertEquals(1L, measurement.outcomes().get(expected));
    }

    private static World stormWorld(
        int surfaceY, int minHeight, boolean skylight, boolean loaded, AtomicInteger heightMapReads
    ) {
        PersistentDataContainer data = (PersistentDataContainer) Proxy.newProxyInstance(
            PersistentDataContainer.class.getClassLoader(),
            new Class<?>[] { PersistentDataContainer.class },
            (proxy, method, args) -> {
                if (method.getName().equals("get")) return 42L;
                throw new UnsupportedOperationException(method.getName());
            }
        );
        return (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[] { World.class },
            (proxy, method, args) -> switch (method.getName()) {
                case "getEnvironment" -> World.Environment.NORMAL;
                case "getSeaLevel" -> 63;
                case "getMinHeight" -> minHeight;
                case "hasSkyLight" -> skylight;
                case "isChunkLoaded" -> loaded;
                case "hasStorm" -> true;
                case "isThundering" -> false;
                case "getTime" -> 6000L;
                case "getPersistentDataContainer" -> data;
                case "getHighestBlockYAt" -> {
                    assertEquals(HeightMap.MOTION_BLOCKING, args[2]);
                    heightMapReads.incrementAndGet();
                    yield surfaceY;
                }
                default -> throw new UnsupportedOperationException(method.getName());
            }
        );
    }

    private static World fakeWorld(
        World.Environment environment,
        boolean storm,
        boolean thunder,
        LongSupplier clock
    ) {
        return (World) Proxy.newProxyInstance(
            World.class.getClassLoader(),
            new Class<?>[] { World.class },
            (proxy, method, args) -> {
                if (method.getName().equals("getEnvironment")) {
                    return environment;
                }
                if (environment == World.Environment.NORMAL) {
                    return switch (method.getName()) {
                        case "hasStorm" -> storm;
                        case "isThundering" -> thunder;
                        case "getTime" -> clock.getAsLong();
                        default -> throw new UnsupportedOperationException(method.getName());
                    };
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );
    }

    private static Server fakeServer() {
        return (Server) Proxy.newProxyInstance(
            BukkitBiomeResolverTest.class.getClassLoader(),
            new Class<?>[] { Server.class },
            (proxy, method, args) -> {
                throw new UnsupportedOperationException(method.getName());
            }
        );
    }

    private Path writeProfiles(String yaml) throws IOException {
        Path profileFile = temporaryDirectory.resolve("biome-profiles.yml");
        Files.writeString(profileFile, yaml);
        return profileFile;
    }
}
