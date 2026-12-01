package io.github.henriquemichelini.dynamicbiomes.ore.drops.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropMultiplierRange;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropPolicy;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.UnsupportedOreDropConfigurationException;
import io.github.henriquemichelini.dynamicbiomes.ore.identity.domain.OreKind;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.Yaml;

class YamlOreDropPolicyProviderTest {
    private static final BiomeId FOREST = new BiomeId("minecraft:forest");
    private static final OreKind IRON_ORE = new OreKind("minecraft:iron_ore");
    private static final SeasonId SUMMER = new SeasonId("minecraft:summer");
    private static final SeasonId WINTER = new SeasonId("minecraft:winter");

    @TempDir
    Path temporaryDirectory;

    @Test
    void bundledPoliciesCoverTheMinecraft1214OverworldBiomes()
        throws IOException, URISyntaxException {
        Path policyPath = bundledResourcePath("ore-drops.yml");
        OreDropPolicyProvider policies = new YamlOreDropPolicyProvider(policyPath).load();
        Yaml yaml = new Yaml();
        Map<?, ?> oreRoot = yaml.load(Files.readString(policyPath));
        assertEquals(Set.of("defaults", "biomes"), oreRoot.keySet());
        assertEquals(Map.of("multiplier", Map.of("min", 1.0, "max", 1.0)), oreRoot.get("defaults"));
        Map<?, ?> bundledPolicies = (Map<?, ?>) oreRoot.get("biomes");
        Map<?, ?> profileRoot = yaml.load(Files.readString(bundledResourcePath("biome-profiles.yml")));
        Map<?, ?> biomeProfiles = (Map<?, ?>) profileRoot.get("profiles");

        assertEquals(54, biomeProfiles.size());
        assertEquals(biomeProfiles.keySet(), bundledPolicies.keySet());

        Map<String, Double> forestMaximums = Map.ofEntries(
            Map.entry("minecraft:coal_ore", 1.1),
            Map.entry("minecraft:deepslate_coal_ore", 1.1),
            Map.entry("minecraft:copper_ore", 1.15),
            Map.entry("minecraft:deepslate_copper_ore", 1.15),
            Map.entry("minecraft:iron_ore", 1.2),
            Map.entry("minecraft:deepslate_iron_ore", 1.2),
            Map.entry("minecraft:gold_ore", 1.15),
            Map.entry("minecraft:deepslate_gold_ore", 1.15),
            Map.entry("minecraft:redstone_ore", 1.1),
            Map.entry("minecraft:deepslate_redstone_ore", 1.1),
            Map.entry("minecraft:lapis_ore", 1.1),
            Map.entry("minecraft:deepslate_lapis_ore", 1.1),
            Map.entry("minecraft:diamond_ore", 1.05),
            Map.entry("minecraft:deepslate_diamond_ore", 1.05),
            Map.entry("minecraft:emerald_ore", 1.05),
            Map.entry("minecraft:deepslate_emerald_ore", 1.05)
        );

        for (var biomeEntry : bundledPolicies.entrySet()) {
            BiomeId biomeId = new BiomeId((String) biomeEntry.getKey());
            OreDropPolicy policy = policies.policyFor(biomeId);
            Map<?, ?> biomePolicy = (Map<?, ?>) biomeEntry.getValue();
            if (biomeId.equals(FOREST)) {
                Map<?, ?> oreRules = (Map<?, ?>) biomePolicy.get("ores");
                assertEquals(forestMaximums.keySet(), oreRules.keySet());
                forestMaximums.forEach((ore, max) ->
                    assertEquals(Map.of("multiplier", Map.of("min", 1.0, "max", max)), oreRules.get(ore), ore));
            } else {
                assertTrue(biomePolicy.isEmpty(), biomeId.value());
            }

            for (var oreEntry : forestMaximums.entrySet()) {
                String oreKey = oreEntry.getKey();
                String rulePath = biomeId.value() + ".ores." + oreKey;
                double maximum = biomeId.equals(FOREST) ? oreEntry.getValue() : 1.0;
                assertEquals(
                    new OreDropMultiplierRange(1.0, maximum),
                    policy.multiplierRangeFor(new OreKind(oreKey)),
                    rulePath
                );
                for (String season : Set.of("spring", "summer", "autumn", "winter")) {
                    assertEquals(1.0, policy.seasonalMultiplierFactorFor(new OreKind(oreKey),
                        new SeasonId("minecraft:" + season)), rulePath);
                }
            }
        }
    }

    @Test
    void loadsDefaultsOnlyForListedBiomesAndReplacesThemWithExplicitRules() throws IOException {
        Path policyFile = writePolicy("""
            defaults:
              multiplier:
                min: 0.8
                max: 1.0
            biomes:
              minecraft:forest:
                ores:
                  minecraft:iron_ore:
                    multiplier:
                      min: 1.25
                      max: 1.5
                    seasonal-factors:
                      minecraft:winter: 0.5
              minecraft:desert: {}
              minecraft:plains:
                ores: {}
            """);
        Set<BiomeId> configuredBiomes = new HashSet<>();
        Set<SeasonId> configuredSeasons = new HashSet<>();
        OreDropPolicyProvider provider = new YamlOreDropPolicyProvider(policyFile)
            .load(configuredBiomes::add, configuredSeasons::add);
        var desert = new BiomeId("minecraft:desert");
        var plains = new BiomeId("minecraft:plains");
        var inherited = new OreDropMultiplierRange(0.8, 1.0);

        assertEquals(Set.of(FOREST, desert, plains), configuredBiomes);
        assertEquals(Set.of(WINTER), configuredSeasons);
        assertEquals(new OreDropMultiplierRange(1.25, 1.5), provider.policyFor(FOREST).multiplierRangeFor(IRON_ORE));
        assertEquals(0.5, provider.policyFor(FOREST).seasonalMultiplierFactorFor(IRON_ORE, WINTER));
        assertEquals(1.0, provider.policyFor(FOREST).seasonalMultiplierFactorFor(IRON_ORE, SUMMER));
        var coal = new OreKind("minecraft:coal_ore");
        assertEquals(inherited, provider.policyFor(FOREST).multiplierRangeFor(coal));
        assertEquals(1.0, provider.policyFor(FOREST).seasonalMultiplierFactorFor(coal, WINTER));
        assertEquals(inherited, provider.policyFor(desert).multiplierRangeFor(IRON_ORE));
        assertEquals(1.0, provider.policyFor(desert).seasonalMultiplierFactorFor(IRON_ORE, WINTER));
        assertEquals(inherited, provider.policyFor(plains).multiplierRangeFor(IRON_ORE));
        assertThrows(UnsupportedOreDropConfigurationException.class,
            () -> provider.policyFor(new BiomeId("minecraft:swamp")));
    }

    @Test
    void emptyBiomeMapKeepsDefaultsFromApplyingAnywhere() throws IOException {
        var provider = new YamlOreDropPolicyProvider(writePolicy("""
            defaults:
              multiplier:
                min: 1.0
                max: 1.0
            biomes: {}
            """)).load();

        assertThrows(UnsupportedOreDropConfigurationException.class, () -> provider.policyFor(FOREST));
    }

    @Test
    void canonicalLayoutWithoutDefaultsOnlySupportsExplicitOres() throws IOException {
        var provider = new YamlOreDropPolicyProvider(writePolicy("""
            biomes:
              minecraft:forest:
                ores:
                  minecraft:iron_ore:
                    multiplier:
                      min: 1.1
                      max: 1.2
            """)).load();

        assertEquals(new OreDropMultiplierRange(1.1, 1.2), provider.policyFor(FOREST).multiplierRangeFor(IRON_ORE));
        assertThrows(UnsupportedOreDropConfigurationException.class,
            () -> provider.policyFor(FOREST).multiplierRangeFor(new OreKind("minecraft:coal_ore")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "biomes: {}\nminecraft:forest: {ores: {minecraft:iron_ore: {min: 1, max: 1}}}",
        "defaults: {multiplier: {min: 1, max: 1}}\nminecraft:forest: {ores: {}}",
        "biomes: {}\nextra: {}",
        "biomes: []",
        "biomes: {minecraft:forest: {}}",
        "biomes: {minecraft:forest: {ores: {}}}",
        "biomes: {minecraft:forest: {ores: null}}",
        "biomes: {}\ndefaults: {min: 1, max: 1}",
        "biomes: {}\ndefaults: {multiplier: {min: 1, max: 1}, seasonal-factors: {}}",
        "biomes: {}\ndefaults: {multiplier: {min: 1, max: 0.5}}",
        "biomes: {}\ndefaults: {multiplier: {min: '1', max: 1}}",
        "biomes: {}\ndefaults: {multiplier: {min: 1, min: 2, max: 2}}"
    })
    void rejectsInvalidCanonicalLayouts(String yaml) throws IOException {
        var provider = new YamlOreDropPolicyProvider(writePolicy(yaml));
        assertThrows(IllegalArgumentException.class, provider::load);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "seasonal-factors: {minecraft:winter: {multiplier-factor: 1}}",
        "seasonal-factors: {minecraft:winter: 1, minecraft:winter: 2}",
        "seasonal-factors: {minecraft:winter: 0}",
        "seasonal-factors: {minecraft:winter: .nan}",
        "seasonal-factors: null",
        "seasonal-factors: {}, seasonal-adjustments: {}"
    })
    void rejectsInvalidCanonicalSeasonalFactors(String seasonalFields) throws IOException {
        var provider = new YamlOreDropPolicyProvider(writePolicy("""
            biomes:
              minecraft:forest:
                ores:
                  minecraft:iron_ore: {multiplier: {min: 1, max: 1}, %s}
            """.formatted(seasonalFields)));
        assertThrows(IllegalArgumentException.class, provider::load);
    }

    private static Path bundledResourcePath(String name) throws URISyntaxException {
        URL resource = YamlOreDropPolicyProviderTest.class.getClassLoader().getResource(name);
        assertNotNull(resource, () -> "Missing packaged " + name);
        return Path.of(resource.toURI());
    }

    @Test
    void loadsConfiguredMultiplierRangeAsTypedPolicy() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
            """
        );

        OreDropPolicy policy = new YamlOreDropPolicyProvider(policyFile)
            .policyFor(FOREST);

        assertEquals(FOREST, policy.biomeId());
        assertEquals(
            new OreDropMultiplierRange(1.0, 1.2),
            policy.multiplierRangeFor(IRON_ORE)
        );
    }

    @Test
    void loadsAnIndependentSnapshotOfAllPolicies() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
            minecraft:desert:
              ores:
                minecraft:iron_ore:
                  min: 0.8
                  max: 1.0
            """
        );
        YamlOreDropPolicyProvider provider = new YamlOreDropPolicyProvider(policyFile);
        OreDropPolicyProvider snapshot = provider.load();

        Files.delete(policyFile);

        assertEquals(
            new OreDropMultiplierRange(1.0, 1.2),
            snapshot.policyFor(FOREST).multiplierRangeFor(IRON_ORE)
        );
        assertEquals(
            new OreDropMultiplierRange(0.8, 1.0),
            snapshot.policyFor(new BiomeId("minecraft:desert")).multiplierRangeFor(IRON_ORE)
        );
        assertThrows(
            UnsupportedOreDropConfigurationException.class,
            () -> snapshot.policyFor(new BiomeId("minecraft:ocean"))
        );
        assertThrows(IllegalArgumentException.class, () -> provider.policyFor(FOREST));
    }

    @Test
    void eagerLoadValidatesEveryBiomePolicy() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
            minecraft:desert:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 0.8
            """
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).load()
        );
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        ores: {'minecraft:iron_ore': {min: 1, max: 2}}, unexpected: true|unexpected
        ores: {'minecraft:iron_ore': {min: 1, max: 2, seasonal-adjustment: {}}}|seasonal-adjustment
        ores: {'minecraft:iron_ore': {multiplier: {min: 1, max: 2, extra: 3}}}|extra
        ores: {'minecraft:iron_ore': {min: 1, multiplier: {min: 1, max: 2}}}|multiplier
        ores: {'minecraft:iron_ore': {min: 1, max: 2, multiplier: null}}|multiplier
        ores: {'minecraft:iron_oer': {min: 1, max: 2}}|minecraft:iron_oer
        ores: {'minecraft:iron_ore': {min: 1, max: 2, seasonal-adjustments: {'minecraft:summer': {multiplier-factor: 2, extra: true}}}}|extra
        """)
    void rejectsUnknownFieldsConflictingBoundsAndUnsupportedMaterials(String policy, String invalidField) throws IOException {
        Path policyFile = writePolicy("minecraft:forest: {" + policy + "}\n");

        IllegalArgumentException failure = assertThrows(
            IllegalArgumentException.class, () -> new YamlOreDropPolicyProvider(policyFile).load()
        );

        assertTrue(failure.getMessage().contains("minecraft:forest"), failure.getMessage());
        assertTrue(failure.getMessage().contains(invalidField), failure.getMessage());
    }

    @Test
    void loadsMultiplierRangeUnderMultiplierKey() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  multiplier:
                    min: 1.0
                    max: 1.5
            """
        );

        OreDropPolicy policy = new YamlOreDropPolicyProvider(policyFile)
            .policyFor(FOREST);

        assertEquals(
            new OreDropMultiplierRange(1.0, 1.5),
            policy.multiplierRangeFor(IRON_ORE)
        );
    }

    @Test
    void loadsSeasonalAdjustments() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.5
                  seasonal-adjustments:
                    minecraft:summer:
                      multiplier-factor: 1.10
                    minecraft:winter:
                      multiplier-factor: 0.85
            """
        );

        OreDropPolicy policy = new YamlOreDropPolicyProvider(policyFile)
            .policyFor(FOREST);

        assertEquals(1.10, policy.seasonalMultiplierFactorFor(IRON_ORE, SUMMER));
        assertEquals(0.85, policy.seasonalMultiplierFactorFor(IRON_ORE, WINTER));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "seasonal-adjustments:"})
    void seasonalAdjustmentsAreOptional(String seasonalSettings) throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
                  %s
            """.formatted(seasonalSettings)
        );

        OreDropPolicy policy = new YamlOreDropPolicyProvider(policyFile)
            .policyFor(FOREST);

        assertEquals(1.0, policy.seasonalMultiplierFactorFor(IRON_ORE, SUMMER));
    }

    @Test
    void rejectsInvalidMultiplierRangeThroughDomainValidation() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.2
                  max: 1.0
            """
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).policyFor(FOREST)
        );
    }

    @Test
    void rejectsNonPositiveSeasonalMultiplierFactor() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
                  seasonal-adjustments:
                    minecraft:summer:
                      multiplier-factor: 0.0
            """
        );

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).policyFor(FOREST)
        );

        assertTrue(exception.getMessage().contains("finite positive"));
    }

    @Test
    void rejectsNonNumericSeasonalMultiplierFactor() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
                  seasonal-adjustments:
                    minecraft:summer:
                      multiplier-factor: "high"
            """
        );

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).policyFor(FOREST)
        );

        assertTrue(exception.getMessage().contains("multiplier-factor"));
    }

    @Test
    void failsClearlyWhenRequiredPolicyEntryIsMissing() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
            """
        );

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).policyFor(FOREST)
        );

        assertTrue(exception.getMessage().contains("max"));
    }

    @Test
    void failsClearlyWhenPolicyKeyIsMissing() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
            """
        );

        UnsupportedOreDropConfigurationException exception = assertThrows(
            UnsupportedOreDropConfigurationException.class,
            () -> new YamlOreDropPolicyProvider(policyFile)
                .policyFor(new BiomeId("minecraft:desert"))
        );

        assertTrue(exception.getMessage().contains("desert"));
    }

    @Test
    void rejectsMalformedBiomePolicyKey() throws IOException {
        Path policyFile = writePolicy(
            """
            forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
            """
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).policyFor(FOREST)
        );
    }

    @Test
    void rejectsMalformedOreKindKey() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                iron_ore:
                  min: 1.0
                  max: 1.2
            """
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).policyFor(FOREST)
        );
    }

    @Test
    void rejectsMalformedSeasonIdKey() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
                  seasonal-adjustments:
                    summer:
                      multiplier-factor: 1.10
            """
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).policyFor(FOREST)
        );
    }

    @Test
    void rejectsDuplicateBiomePolicyKeys() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.1
                  max: 1.3
            """
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).policyFor(FOREST)
        );
    }

    @Test
    void rejectsDuplicateOreKindKeys() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
                minecraft:iron_ore:
                  min: 1.1
                  max: 1.3
            """
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).policyFor(FOREST)
        );
    }

    @Test
    void rejectsDuplicateSeasonalAdjustmentKeys() throws IOException {
        Path policyFile = writePolicy(
            """
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.0
                  max: 1.2
                  seasonal-adjustments:
                    minecraft:summer:
                      multiplier-factor: 1.10
                    minecraft:summer:
                      multiplier-factor: 1.20
            """
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new YamlOreDropPolicyProvider(policyFile).policyFor(FOREST)
        );
    }

    private Path writePolicy(String yaml) throws IOException {
        Path policyFile = temporaryDirectory.resolve("ore-drops.yml");
        Files.writeString(policyFile, yaml);
        return policyFile;
    }
}
