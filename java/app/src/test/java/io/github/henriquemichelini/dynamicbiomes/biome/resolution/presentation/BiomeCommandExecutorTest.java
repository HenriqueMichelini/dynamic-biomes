package io.github.henriquemichelini.dynamicbiomes.biome.resolution.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState.SkyWeather;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeClimateQuery;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class BiomeCommandExecutorTest {
    private static final UUID WORLD_ID = UUID.fromString(
        "00000000-0000-0000-0000-000000000001"
    );

    @Test
    void reportsSupportedProfileForAPlayerCurrentBiome() {
        RecordingSender sender = RecordingSender.playerAt(10.0, 64.0, -3.0);
        List<String> logs = new ArrayList<>();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { logs.add(record.getMessage()); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        Telemetry telemetry = new Telemetry(() -> 100, logger);
        telemetry.configure(true, true);
        RecordingBiomeClimateQuery climateQuery = new RecordingBiomeClimateQuery(
            position -> new BiomeContext(
                new BiomeId("minecraft:forest"),
                profileFor(new BiomeId("minecraft:forest"))
            )
        );
        BiomeCommandExecutor command = commandWith(climateQuery, telemetry);

        boolean handled = command.onCommand(
            sender.commandSender(),
            null,
            "dynamicbiomes",
            new String[] { "biome" }
        );

        assertTrue(handled);
        assertEquals(
            List.of(
                "Current biome: minecraft:forest",
                "DynamicBiomes profile: supported",
                "Biome temperature: 0.6",
                "Biome humidity: 0.4",
                "Biome soil fertility: 0.8",
                "Season climate factors: temperature x1.000, humidity x1.000",
                "Effective temperature: 0.6",
                "Effective humidity: 0.4"
            ),
            sender.messages
        );
        assertEquals(new BlockPosition(sender.worldReference(), 10, 64, -3), climateQuery.position);
        var measurement = telemetry.snapshot().measurements().getFirst();
        assertEquals(Operation.BIOME_COMMAND, measurement.operation());
        assertEquals(1L, measurement.outcomes().get(Outcome.OBSERVED));
        assertEquals(1, logs.size());
        assertTrue(logs.getFirst().contains("base_temperature=0.6"));
        assertTrue(logs.getFirst().contains("season_temperature_factor=1.0"));
        assertTrue(logs.getFirst().contains("effective_temperature=0.6"));
    }

    @Test
    void reportsRegionAndWorldConditionsWhenAvailable() {
        RecordingSender sender = RecordingSender.playerAt(128.0, 64.0, -3.0);
        BiomeId forest = new BiomeId("minecraft:forest");
        BiomeCommandExecutor command = commandWith(
            position -> new BiomeContext(
                forest,
                profileFor(forest),
                Optional.of(EcologicalRegionState.observedAt(position, SkyWeather.STORM, 13000))
            )
        );

        assertTrue(command.onCommand(
            sender.commandSender(), null, "dynamicbiomes", new String[] { "biome" }
        ));
        assertEquals(
            List.of(
                "Current biome: minecraft:forest",
                "DynamicBiomes profile: supported",
                "Biome temperature: 0.6",
                "Biome humidity: 0.4",
                "Biome soil fertility: 0.8",
                "Ecological region: 1, -1",
                "World weather: storm",
                "World day phase: night",
                "Season climate factors: temperature x1.000, humidity x1.000",
                "Effective temperature: 0.6",
                "Effective humidity: 0.4",
                "Local storm effect: none"
            ),
            sender.messages
        );
    }

    @Test
    void reportsExactElevationBurialAndPendingTerrain() {
        RecordingSender sender = RecordingSender.playerAt(0.0, -12.0, 8.0);
        BiomeId forest = new BiomeId("minecraft:forest");
        BiomeCommandExecutor command = commandWith(position -> new BiomeContext(
            forest, profileFor(forest), Optional.empty(), Optional.empty(),
            Optional.of(new TerrainClimate(position.y(), 73, TerrainClimate.State.PENDING, OptionalInt.of(36)))
        ));

        assertTrue(command.onCommand(sender.commandSender(), null, "db", new String[] { "biome" }));
        assertTrue(sender.messages.contains("Terrain climate: pending"));
        assertTrue(sender.messages.contains("Elevation: -85 blocks (Y -12, sea level 73)"));
        assertTrue(sender.messages.contains("Burial depth: 36 blocks"));
        assertTrue(sender.messages.contains("Effective values shown without a terrain adjustment"));
    }

    @Test
    void reportsUnsupportedProfileWhenClimateQueryRejectsTheCurrentBiome() {
        RecordingSender sender = RecordingSender.playerAt(0.0, -12.0, 8.0);
        BiomeId biomeId = new BiomeId("minecraft:dripstone_caves");
        RecordingBiomeClimateQuery climateQuery = new RecordingBiomeClimateQuery(
            position -> {
                throw new UnsupportedBiomeException(
                    biomeId,
                    "Missing static biome profile for resolved biome: " + biomeId.value()
                );
            }
        );
        BiomeCommandExecutor command = commandWith(climateQuery);

        boolean handled = command.onCommand(
            sender.commandSender(),
            null,
            "dynamicbiomes",
            new String[] { "biome" }
        );

        assertTrue(handled);
        assertEquals(
            List.of(
                "Current biome: minecraft:dripstone_caves",
                "DynamicBiomes profile: unsupported"
            ),
            sender.messages
        );
        assertEquals(new BlockPosition(sender.worldReference(), 0, -12, 8), climateQuery.position);
    }

    @Test
    void rejectsConsoleSendersWithoutResolvingBiome() {
        RecordingSender sender = RecordingSender.console();
        CountingBiomeClimateQuery climateQuery = new CountingBiomeClimateQuery();
        BiomeCommandExecutor command = commandWith(climateQuery);

        boolean handled = command.onCommand(
            sender.commandSender(),
            null,
            "dynamicbiomes",
            new String[] { "biome" }
        );

        assertTrue(handled);
        assertEquals(
            List.of("This command can only be used by a player."),
            sender.messages
        );
        assertEquals(0, climateQuery.queryCount);
    }

    private static BiomeCommandExecutor commandWith(BiomeClimateQuery biomeClimate) {
        return commandWith(biomeClimate, Telemetry.disabled());
    }

    private static BiomeCommandExecutor commandWith(BiomeClimateQuery biomeClimate, Telemetry telemetry) {
        SeasonId spring = new SeasonId("minecraft:spring");
        SeasonalAdjustment neutral = new SeasonalAdjustment(0.0);
        return new BiomeCommandExecutor(
            biomeClimate,
            () -> spring,
            season -> new SeasonProfile(season, new SeasonClimateAdjustment(neutral, neutral)),
            telemetry
        );
    }

    private static BiomeProfile profileFor(BiomeId biomeId) {
        return new BiomeProfile(
            biomeId,
            new ClimateProfile(new Humidity(0.4), new Temperature(0.6)),
            new Fertility(0.8)
        );
    }

    private static final class RecordingBiomeClimateQuery implements BiomeClimateQuery {
        private final BiomeClimateQuery climateQuery;
        private BlockPosition position;

        private RecordingBiomeClimateQuery(BiomeClimateQuery climateQuery) {
            this.climateQuery = climateQuery;
        }

        @Override
        public BiomeContext resolveClimate(BlockPosition position) {
            this.position = position;
            return climateQuery.resolveClimate(position);
        }
    }

    private static final class CountingBiomeClimateQuery implements BiomeClimateQuery {
        private int queryCount;

        @Override
        public BiomeContext resolveClimate(BlockPosition position) {
            queryCount++;
            throw new UnsupportedOperationException();
        }
    }

    private static final class RecordingSender {
        private final List<String> messages = new ArrayList<>();
        private CommandSender commandSender;
        private World world;

        private RecordingSender() {}

        private static RecordingSender playerAt(double x, double y, double z) {
            RecordingSender sender = new RecordingSender();
            sender.world = world();
            Player player = (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[] { Player.class },
                (proxy, method, arguments) -> {
                    if (method.getName().equals("sendMessage")) {
                        sender.recordMessages(arguments);
                    }
                    if (method.getName().equals("getLocation")) {
                        return new Location(sender.world, x, y, z);
                    }
                    return defaultValue(method.getReturnType());
                }
            );
            sender.commandSender = player;
            return sender;
        }

        private static RecordingSender console() {
            RecordingSender sender = new RecordingSender();
            sender.commandSender = (CommandSender) Proxy.newProxyInstance(
                CommandSender.class.getClassLoader(),
                new Class<?>[] { CommandSender.class },
                (proxy, method, arguments) -> {
                    if (method.getName().equals("sendMessage")) {
                        sender.recordMessages(arguments);
                    }
                    return defaultValue(method.getReturnType());
                }
            );
            return sender;
        }

        CommandSender commandSender() {
            return commandSender;
        }

        WorldReference worldReference() {
            return new WorldReference(world.getUID());
        }

        void recordMessages(Object[] arguments) {
            if (arguments == null) {
                return;
            }
            for (Object argument : arguments) {
                if (argument instanceof String message) {
                    messages.add(message);
                } else if (argument instanceof String[] messageArray) {
                    messages.addAll(List.of(messageArray));
                }
            }
        }

        private static World world() {
            return (World) Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[] { World.class },
                (proxy, method, arguments) -> {
                    if (method.getName().equals("getUID")) {
                        return WORLD_ID;
                    }
                    return defaultValue(method.getReturnType());
                }
            );
        }

        private static Object defaultValue(Class<?> returnType) {
            if (returnType == boolean.class) {
                return false;
            }
            if (returnType == int.class) {
                return 0;
            }
            if (returnType == double.class) {
                return 0.0;
            }
            if (returnType == float.class) {
                return 0.0f;
            }
            if (returnType == long.class) {
                return 0L;
            }
            return null;
        }
    }
}
