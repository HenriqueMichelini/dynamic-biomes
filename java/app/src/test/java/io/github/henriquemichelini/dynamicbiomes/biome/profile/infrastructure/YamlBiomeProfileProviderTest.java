package io.github.henriquemichelini.dynamicbiomes.biome.profile.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.Yaml;

class YamlBiomeProfileProviderTest {
    private static final BiomeId PLAINS = new BiomeId("minecraft:plains");

    @TempDir
    Path temporaryDirectory;

    @Test
    void bundledProfilesCoverTheMinecraft1214OverworldBiomes() throws IOException, URISyntaxException {
        URL resource = getClass().getClassLoader().getResource("biome-profiles.yml");
        assertNotNull(resource);
        Path path = Path.of(resource.toURI());
        BiomeProfileProvider profiles = new YamlBiomeProfileProvider(path);

        Map<?, ?> root = new Yaml().load(Files.readString(path));
        assertEquals(54, ((Map<?, ?>) root.get("profiles")).size());
        assertProfiles(profiles, 0.58, 0.56, 0.72, "forest");
        assertProfiles(profiles, 0.54, 0.55, 0.65, "birch_forest", "old_growth_birch_forest");
        assertProfiles(profiles, 0.57, 0.55, 0.69, "flower_forest");
        assertProfiles(profiles, 0.55, 0.62, 0.65, "dark_forest", "pale_garden");
        assertProfiles(profiles, 0.59, 0.50, 0.82, "plains", "sunflower_plains");
        assertProfiles(profiles, 0.52, 0.55, 0.69, "meadow", "cherry_grove");
        assertProfiles(profiles, 0.46, 0.52, 0.40, "taiga");
        assertProfiles(profiles, 0.46, 0.53, 0.42, "old_growth_pine_taiga");
        assertProfiles(profiles, 0.44, 0.56, 0.39, "old_growth_spruce_taiga");
        assertProfiles(profiles, 0.57, 0.46, 0.49, "snowy_plains");
        assertProfiles(profiles, 0.40, 0.51, 0.39, "snowy_taiga");
        assertProfiles(profiles, 0.38, 0.54, 0.39, "grove");
        assertProfiles(profiles, 0.30, 0.46, 0.17, "snowy_slopes");
        assertProfiles(profiles, 0.28, 0.45, 0.12, "jagged_peaks", "frozen_peaks");
        assertProfiles(profiles, 0.33, 0.41, 0.20, "ice_spikes");
        assertProfiles(profiles, 0.48, 0.53, 0.42, "windswept_hills");
        assertProfiles(profiles, 0.47, 0.50, 0.29, "windswept_gravelly_hills");
        assertProfiles(profiles, 0.49, 0.55, 0.51, "windswept_forest");
        assertProfiles(profiles, 0.50, 0.62, 0.21, "stony_shore");
        assertProfiles(profiles, 0.52, 0.48, 0.18, "stony_peaks");
        assertProfiles(profiles, 0.75, 0.47, 0.57, "savanna");
        assertProfiles(profiles, 0.69, 0.49, 0.55, "savanna_plateau");
        assertProfiles(profiles, 0.71, 0.43, 0.41, "windswept_savanna");
        assertProfiles(profiles, 0.83, 0.26, 0.23, "desert");
        assertProfiles(profiles, 0.78, 0.33, 0.23, "badlands");
        assertProfiles(profiles, 0.74, 0.38, 0.32, "wooded_badlands");
        assertProfiles(profiles, 0.78, 0.32, 0.17, "eroded_badlands");
        assertProfiles(profiles, 0.80, 0.81, 0.45, "jungle", "bamboo_jungle");
        assertProfiles(profiles, 0.78, 0.69, 0.47, "sparse_jungle");
        assertProfiles(profiles, 0.62, 0.73, 0.47, "swamp");
        assertProfiles(profiles, 0.80, 0.83, 0.28, "mangrove_swamp");
        assertProfiles(profiles, 0.58, 0.65, 0.75, "river");
        assertProfiles(profiles, 0.60, 0.61, 0.23, "beach");
        assertProfiles(profiles, 0.57, 0.65, 0.12, "ocean");
        assertProfiles(profiles, 0.48, 0.65, 0.08, "deep_ocean");
        assertProfiles(profiles, 0.41, 0.60, 0.22, "snowy_beach");
        assertProfiles(profiles, 0.42, 0.55, 0.64, "frozen_river");
        assertProfiles(profiles, 0.48, 0.62, 0.12, "cold_ocean");
        assertProfiles(profiles, 0.45, 0.62, 0.08, "deep_cold_ocean");
        assertProfiles(profiles, 0.42, 0.61, 0.12, "frozen_ocean");
        assertProfiles(profiles, 0.45, 0.61, 0.08, "deep_frozen_ocean");
        assertProfiles(profiles, 0.67, 0.68, 0.12, "lukewarm_ocean");
        assertProfiles(profiles, 0.50, 0.68, 0.08, "deep_lukewarm_ocean");
        assertProfiles(profiles, 0.76, 0.71, 0.12, "warm_ocean");
        assertProfiles(profiles, 0.57, 0.68, 0.54, "mushroom_fields");
        assertProfiles(profiles, 0.61, 0.76, 0.48, "lush_caves");
        assertProfiles(profiles, 0.60, 0.68, 0.25, "dripstone_caves");
        assertProfiles(profiles, 0.56, 0.63, 0.14, "deep_dark");
    }

    private static void assertProfiles(
        BiomeProfileProvider profiles, double temperature, double humidity, double fertility, String... names
    ) {
        ClimateProfile climate = new ClimateProfile(new Humidity(humidity), new Temperature(temperature));
        for (String name : names) {
            BiomeId id = new BiomeId("minecraft:" + name);
            assertEquals(new BiomeProfile(id, climate, new Fertility(fertility)), profiles.profileFor(id), name);
        }
    }

    @Test
    void loadsConfiguredProfileAsTypedDomainProfile() throws IOException {
        Path profileFile = writeProfiles(validProfiles());

        BiomeProfile profile = new YamlBiomeProfileProvider(profileFile)
            .profileFor(PLAINS);

        assertEquals(
            new BiomeProfile(
                PLAINS,
                new ClimateProfile(new Humidity(0.40), new Temperature(0.80)),
                new Fertility(0.70)
            ),
            profile
        );
    }

    @Test
    void acceptsSoilFertilityAndKeepsTheIdentityOfAliasedProfiles() throws IOException {
        Path profileFile = writeProfiles("""
            profiles:
              minecraft:plains: &plains
                climate:
                  humidity: 0.4
                  temperature: 0.8
                soil-fertility: 0.7
              minecraft:sunflower_plains: *plains
            """);
        List<BiomeId> configuredBiomes = new ArrayList<>();
        var profiles = new YamlBiomeProfileProvider(profileFile, configuredBiomes::add);

        assertProfiles(profiles, 0.8, 0.4, 0.7, "plains", "sunflower_plains");
        assertEquals(List.of(PLAINS, new BiomeId("minecraft:sunflower_plains")), configuredBiomes);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "soil-fertility: 0.7, fertility: 0.7",
        "soil-fertility: 0.7, soil-fertility: 0.8",
        "soil-fertility: '0.7'",
        "soil-fertility: 0.7, soil-fertilty: 0.8"
    })
    void rejectsInvalidFertilityFields(String fields) throws IOException {
        Path profile = writeProfiles("profiles:\n  minecraft:plains: {climate: {humidity: 0.4, temperature: 0.8}, "
            + fields + "}");
        assertThrows(IllegalArgumentException.class, () -> new YamlBiomeProfileProvider(profile));
    }

    @Test
    void loadsAReusableSnapshotThatIsIndependentOfLaterFileChanges() throws IOException {
        Path profileFile = writeProfiles(validProfiles());
        BiomeProfileProvider snapshot = new YamlBiomeProfileProvider(profileFile);

        writeProfiles(profileWithClimate("humidity", 0.50));

        assertEquals(new Humidity(0.40), snapshot.profileFor(PLAINS).climate().humidity());
        var freshSnapshot = new YamlBiomeProfileProvider(profileFile);
        assertEquals(new Humidity(0.50), freshSnapshot.profileFor(PLAINS).climate().humidity());
        assertNull(snapshot.profileFor(new BiomeId("minecraft:desert")));
    }

    @Test
    void validatesAllProfilesWhenLoadingTheSnapshot() throws IOException {
        Path profileFile = writeProfiles(
            validProfiles() + """
              minecraft:desert:
                climate:
                  humidity: 1.50
                  temperature: 0.50
                fertility: 0.50
            """
        );
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class, () -> new YamlBiomeProfileProvider(profileFile)
        );
        assertTrue(exception.getMessage().contains(profileFile.toString()));
        assertTrue(exception.getMessage().contains("minecraft:desert"));
    }

    @ParameterizedTest
    @CsvSource(value = {
        "0|unknown: true|unknown",
        "4|cropYieldMultiplier: 2|profiles.minecraft:plains.cropYieldMultiplier",
        "6|wind: 0.5|profiles.minecraft:plains.climate.wind"
    }, delimiter = '|')
    void rejectsUnknownFieldsInTheSnapshot(int indentation, String field, String fieldPath)
        throws IOException {
        String fieldLine = " ".repeat(indentation) + field + "\n";
        Path profileFile = writeProfiles(indentation == 6
            ? validProfiles().replace("    fertility:", fieldLine + "    fertility:")
            : validProfiles() + fieldLine);

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class, () -> new YamlBiomeProfileProvider(profileFile)
        );

        assertTrue(exception.getMessage().contains(profileFile.toString()));
        assertTrue(exception.getMessage().contains(fieldPath));
    }

    @Test
    void returnsNullWhenRequestedProfileIsMissing() throws IOException {
        Path profileFile = writeProfiles(validProfiles());
        BiomeId desert = new BiomeId("minecraft:desert");

        BiomeProfile profile = new YamlBiomeProfileProvider(profileFile).profileFor(desert);

        assertNull(profile);
    }

    @Test
    void failsClearlyWhenConfiguredProfileIsNotAMapping() throws IOException {
        Path profileFile = writeProfiles(
            """
            profiles:
              minecraft:plains:
            """
        );

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new YamlBiomeProfileProvider(profileFile)
        );

        assertTrue(exception.getMessage().contains("must be a mapping"));
    }

    @Test
    void rejectsInvalidEnvironmentalValuesThroughDomainValidation() throws IOException {
        assertInvalidProfileValue("humidity", profileWithClimate("humidity", 1.1));
        assertInvalidProfileValue("temperature", profileWithClimate("temperature", -0.1));
        assertInvalidProfileValue("fertility", profileWithProperty("fertility", 1.1));
    }

    @Test
    void rejectsDuplicateBiomeProfileIds() throws IOException {
        Path profileFile = writeProfiles(
            """
            profiles:
              minecraft:plains:
                climate:
                  humidity: 0.40
                  temperature: 0.80
                fertility: 0.70
              minecraft:plains:
                climate:
                  humidity: 0.50
                  temperature: 0.50
                fertility: 0.50
            """
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new YamlBiomeProfileProvider(profileFile)
        );
    }

    @Test
    void failsClearlyWhenRequiredProfileFieldIsMissing() throws IOException {
        Path profileFile = writeProfiles(
            """
            profiles:
              minecraft:plains:
                climate:
                  humidity: 0.40
                  temperature: 0.80
            """
        );

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new YamlBiomeProfileProvider(profileFile)
        );

        assertTrue(exception.getMessage().contains("fertility"));
    }

    @Test
    void failsClearlyWhenProfileYamlIsMalformed() throws IOException {
        Path profileFile = writeProfiles(
            """
            profiles:
              minecraft:plains:
                climate: [
            """
        );

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new YamlBiomeProfileProvider(profileFile)
        );

        assertTrue(exception.getMessage().contains(profileFile.toString()));
    }

    @Test
    void failsClearlyWhenProfileFileIsAbsent() {
        Path missingFile = temporaryDirectory.resolve("missing-biome-profiles.yml");

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new YamlBiomeProfileProvider(missingFile)
        );

        assertTrue(exception.getMessage().contains(missingFile.toString()));
    }

    private void assertInvalidProfileValue(String expectedMessage, String yaml)
        throws IOException {
        Path profileFile = writeProfiles(yaml);

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new YamlBiomeProfileProvider(profileFile)
        );

        assertTrue(exception.getMessage().toLowerCase().contains(expectedMessage));
    }

    private Path writeProfiles(String yaml) throws IOException {
        Path profileFile = temporaryDirectory.resolve("biome-profiles.yml");
        Files.writeString(profileFile, yaml);
        return profileFile;
    }

    private static String validProfiles() {
        return """
            profiles:
              minecraft:plains:
                climate:
                  humidity: 0.40
                  temperature: 0.80
                fertility: 0.70
            """;
    }

    private static String profileWithClimate(String field, double value) {
        double humidity = field.equals("humidity") ? value : 0.40;
        double temperature = field.equals("temperature") ? value : 0.80;
        return """
            profiles:
              minecraft:plains:
                climate:
                  humidity: %s
                  temperature: %s
                fertility: 0.70
            """.formatted(humidity, temperature);
    }

    private static String profileWithProperty(String field, double value) {
        return """
            profiles:
              minecraft:plains:
                climate:
                  humidity: 0.40
                  temperature: 0.80
                fertility: %s
            """.formatted(field.equals("fertility") ? value : 0.70);
    }
}
