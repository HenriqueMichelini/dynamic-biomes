package io.github.henriquemichelini.dynamicbiomes.animals.inspection.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicy;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.inspection.application.AnimalInspectionService;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.MissingSeasonProfileException;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AnimalInspectDiagnosticTest {
    private static final BiomeId BIOME = new BiomeId("minecraft:plains");
    private static final SeasonId SEASON = new SeasonId("minecraft:winter");
    private static final UUID WORLD = new UUID(0, 1);
    private static final BlockPosition ANIMAL_POSITION = new BlockPosition(new WorldReference(WORLD), 3, 64, -5);

    @ParameterizedTest
    @CsvSource({"COW, 0.8, 100.00", "SHEEP, 0.4, 60.00", "PIG, 0.6, 90.00", "CHICKEN, 0.2, 30.00"})
    void reportsEachSpeciesUsingOneSeasonAndClimateLookup(String species, double base, String effective) {
        AtomicInteger biomeLookups = new AtomicInteger();
        AtomicInteger seasonLookups = new AtomicInteger();
        AtomicInteger profileLookups = new AtomicInteger();
        AnimalInspectDiagnostic diagnostic = diagnostic(
            position -> {
                biomeLookups.incrementAndGet();
                assertEquals(ANIMAL_POSITION, position);
                return biome(0.50);
            },
            season -> {
                profileLookups.incrementAndGet();
                assertEquals(SEASON, season);
                return seasonProfile(0.2, 0.1);
            },
            base,
            seasonLookups
        );

        List<String> report = inspect(diagnostic, EntityType.valueOf(species));

        assertEquals(List.of(
            "Target animal: " + species,
            "Current biome: minecraft:plains",
            "Current season: minecraft:winter",
            "Season-adjusted temperature: 0.60",
            "Season-adjusted humidity: 0.55",
            "Climate suitability: 1.50×",
            "Base breeding chance: %d.00%%".formatted(Math.round(base * 100)),
            "Effective breeding chance (eligible attempt): " + effective + "%",
            "Extra baby chance (given successful breeding): 50.00%",
            "Temperature stress: safe",
            "Eligible death-drop multiplier: 1.50×"
        ), report);
        assertEquals(1, seasonLookups.get());
        assertEquals(1, biomeLookups.get());
        assertEquals(1, profileLookups.get());
        assertEquals(report, inspect(diagnostic, EntityType.valueOf(species)));
    }

    @ParameterizedTest
    @CsvSource({"0.25, cold", "0.95, hot"})
    void reportsStressRiskPerCheckAndDamage(double temperature, String stress) {
        var diagnostic = diagnostic(
            position -> biome(temperature), season -> seasonProfile(0.0, 0.0), 1.0, new AtomicInteger()
        );

        assertTrue(inspect(diagnostic, EntityType.COW).contains(
            "Temperature stress: " + stress + " (25.00% per check, 2.50 health points)"
        ));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void missingProfileRetainsBiomeIdentityAndUsesNeutralGameplayValues(boolean missingBiome) {
        var diagnostic = diagnostic(position -> {
            if (missingBiome) {
                throw new UnsupportedBiomeException(BIOME, "No biome profile");
            }
            return biome(0.25);
        }, season -> {
            if (missingBiome) {
                throw new AssertionError("No climate can be calculated without a biome profile");
            }
            throw new MissingSeasonProfileException(season);
        }, 0.4, new AtomicInteger());

        assertEquals(List.of(
            "Target animal: COW",
            "Current biome: minecraft:plains",
            "Current season: minecraft:winter",
            "Animal climate: neutral fallback (missing profile)",
            "Season-adjusted temperature: unavailable",
            "Season-adjusted humidity: unavailable",
            "Climate suitability: 1.00×",
            "Base breeding chance: 40.00%",
            "Effective breeding chance (eligible attempt): 40.00%",
            "Extra baby chance (given successful breeding): 0.00%",
            "Temperature stress: skipped (missing profile)",
            "Eligible death-drop multiplier: 1.00×"
        ), inspect(diagnostic, EntityType.COW));
    }

    private static AnimalInspectDiagnostic diagnostic(
        BiomeResolver biomes, SeasonProfileProvider profiles, double base, AtomicInteger seasonLookups
    ) {
        return new AnimalInspectDiagnostic(new AnimalInspectionService(
            animal -> Optional.of(new AnimalBreedingPolicy(Map.of(SEASON, base))),
            () -> {
                seasonLookups.incrementAndGet();
                return SEASON;
            },
            new AnimalClimateService(biomes, profiles)
        ));
    }

    private static BiomeContext biome(double temperature) {
        return new BiomeContext(BIOME, new BiomeProfile(
            BIOME, new ClimateProfile(new Humidity(0.50), new Temperature(temperature)), new Fertility(0.5)
        ));
    }

    private static SeasonProfile seasonProfile(double temperature, double humidity) {
        return new SeasonProfile(SEASON, new SeasonClimateAdjustment(
            new SeasonalAdjustment(temperature), new SeasonalAdjustment(humidity)
        ));
    }

    private static List<String> inspect(AnimalInspectDiagnostic diagnostic, EntityType species) {
        World world = (World) Proxy.newProxyInstance(
            World.class.getClassLoader(), new Class<?>[] {World.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getUID" -> WORLD;
                default -> throw new AssertionError(method);
            }
        );
        Entity entity = (Entity) Proxy.newProxyInstance(
            Entity.class.getClassLoader(), new Class<?>[] {Entity.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getType" -> species;
                case "getWorld" -> world;
                case "getLocation" -> new Location(world, 3.8, 64.2, -4.1);
                default -> throw new AssertionError("Inspection must only read animal identity and position: " + method);
            }
        );
        List<String> messages = new ArrayList<>();
        CommandSender sender = (CommandSender) Proxy.newProxyInstance(
            CommandSender.class.getClassLoader(), new Class<?>[] {CommandSender.class},
            (proxy, method, args) -> {
                if (!method.getName().equals("sendMessage")) {
                    throw new AssertionError(method);
                }
                messages.add((String) args[0]);
                return null;
            }
        );
        diagnostic.inspect(sender, entity);
        return messages;
    }
}
