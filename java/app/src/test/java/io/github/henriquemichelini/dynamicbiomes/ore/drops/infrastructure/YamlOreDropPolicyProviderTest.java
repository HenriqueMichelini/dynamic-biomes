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
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
        Map<?, ?> bundledPolicies = yaml.load(Files.readString(policyPath));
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
            Map<?, ?> oreRules = (Map<?, ?>) biomePolicy.get("ores");
            assertEquals(forestMaximums.keySet(), oreRules.keySet(), biomeId.value());

            for (var oreEntry : forestMaximums.entrySet()) {
                String oreKey = oreEntry.getKey();
                String rulePath = biomeId.value() + ".ores." + oreKey;
                double maximum = biomeId.equals(FOREST) ? oreEntry.getValue() : 1.0;
                assertEquals(
                    new OreDropMultiplierRange(1.0, maximum),
                    policy.multiplierRangeFor(new OreKind(oreKey)),
                    rulePath
                );
                Map<?, ?> oreRule = (Map<?, ?>) oreRules.get(oreKey);
                assertEquals(Set.of("min", "max"), oreRule.keySet(), rulePath);
            }
        }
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

    @Test
    void seasonalAdjustmentsAreOptional() throws IOException {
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
