package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.MissingSeasonProfileException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameplayConfigurationLoaderTest {
    private static final BiomeId PLAINS = new BiomeId("minecraft:plains");
    private static final BiomeId CUSTOM = new BiomeId("example:registered");

    @TempDir
    Path dataPath;

    @BeforeEach
    void copyGameplayFiles() throws IOException {
        for (String file : List.of(
            "biome-profiles.yml", "season-profiles.yml", "season-cycle.yml", "ore-drops.yml",
            "crop-growth.yml", "crop-yields.yml", "crop-profiles.yml", "tree-growth.yml", "animal-breeding.yml"
        )) {
            try (var resource = getClass().getResourceAsStream("/" + file)) {
                Files.copy(resource, dataPath.resolve(file));
            }
        }
    }

    @Test
    void returnsTypedSnapshotsAndDistinctImmutableCrossFileWarnings() throws IOException {
        Files.writeString(dataPath.resolve("biome-profiles.yml"), """
              example:registered:
                climate: {temperature: 0.5, humidity: 0.25}
                soil-fertility: 0.5
            """, StandardOpenOption.APPEND);
        Files.writeString(dataPath.resolve("season-profiles.yml"), """
              example:monsoon:
                climate-adjustment: {temperature: 0.0, humidity: 0.0}
            """, StandardOpenOption.APPEND);
        Path growth = dataPath.resolve("crop-growth.yml");
        String rules = """
            crops:
              wheat:
                growth-chance: %s
                seasonal-factors: {example:monsoon: 1.0, example:unknown: 1.0}
              carrots:
                growth-chance: 1.0
                seasonal-factors: {example:unknown: 1.0}
            biomes:
              minecraft:nether_wastes:
                crops:
                  wheat:
                    growth-chance: 1.0
            """;
        Files.writeString(growth, rules.formatted("0.5"));

        var loader = new GameplayConfigurationLoader();
        var loaded = loader.load(dataPath, biome -> !PLAINS.equals(biome));

        assertEquals(CUSTOM, loaded.biomeProfiles().profileFor(CUSTOM).biomeId());
        assertFalse(loaded.cycleSettings().enabled());
        assertEquals(List.of(
            "biome-profiles.yml defines minecraft:plains, which is absent from the server biome registry.",
            "crop-growth.yml defines rules for example:unknown without a profile in season-profiles.yml. "
                + "Those rules are inactive.",
            "crop-growth.yml defines rules for minecraft:nether_wastes without a profile in biome-profiles.yml. "
                + "Those rules are inactive."
        ), loaded.warnings());
        assertThrows(UnsupportedOperationException.class, () -> loaded.warnings().clear());
        assertFalse(Files.exists(dataPath.resolve("season-state.yml")));
        assertFalse(Files.exists(dataPath.resolve("config.yml")));
        assertEquals(rules.formatted("0.5"), Files.readString(growth));

        Files.writeString(growth, rules.formatted("0.25"));
        var updated = loader.load(dataPath, biome -> true);

        assertEquals(0.5, loaded.cropGrowthPolicies().policyFor(PLAINS, CropKind.WHEAT).configuredChance().value());
        assertEquals(0.25, updated.cropGrowthPolicies().policyFor(PLAINS, CropKind.WHEAT).configuredChance().value());
    }

    @Test
    void rejectsACalendarSeasonWithoutAProfile() throws IOException {
        Files.writeString(dataPath.resolve("season-cycle.yml"), """
            calendar: [example:absent]
            advancement: {enabled: false, initial-delay-ticks: 1, interval-ticks: 1}
            """);

        var failure = assertThrows(MissingSeasonProfileException.class,
            () -> new GameplayConfigurationLoader().load(dataPath, biome -> true));

        assertTrue(failure.getMessage().contains("example:absent"));
        assertFalse(Files.exists(dataPath.resolve("season-state.yml")));
    }

    @Test
    void rejectsMalformedYamlInTheLastGameplayFile() throws IOException {
        Files.writeString(dataPath.resolve("animal-breeding.yml"), "animals: [\n");

        var failure = assertThrows(IllegalArgumentException.class,
            () -> new GameplayConfigurationLoader().load(dataPath, biome -> true));

        assertTrue(failure.getMessage().contains("Invalid animal breeding policy YAML"));
        assertFalse(Files.exists(dataPath.resolve("season-state.yml")));
    }

    @Test
    void defaultsLegacyConfigurationToEnabledAndRejectsAmbiguousHeatSettings() throws IOException {
        var loader = new GameplayConfigurationLoader();
        Path config = dataPath.resolve("config.yml");
        assertTrue(loader.load(dataPath, biome -> true).playerHeatStressEnabled());

        Files.writeString(config, "ore-origin-writer: {queue-capacity: 4096}\n");
        assertTrue(loader.load(dataPath, biome -> true).playerHeatStressEnabled());

        Files.writeString(config, "player-heat-stress: {enabled: false}\n");
        assertFalse(loader.load(dataPath, biome -> true).playerHeatStressEnabled());

        Files.writeString(config, "player-heat-stress: {enabled: 'false'}\n");
        var failure = assertThrows(IllegalArgumentException.class, () -> loader.load(dataPath, biome -> true));
        assertTrue(failure.getMessage().contains("player-heat-stress.enabled"));
    }
}
