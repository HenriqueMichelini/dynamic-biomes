package io.github.henriquemichelini.dynamicbiomes.crops.yield.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.UnsupportedCropYieldPolicyException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class YamlCropYieldPolicyProviderTest {
    private static final BiomeId FOREST = new BiomeId("minecraft:forest");
    private static final BiomeId DESERT = new BiomeId("minecraft:desert");
    private static final SeasonId SPRING = new SeasonId("minecraft:spring");

    @TempDir
    private Path tempDirectory;

    @Test
    void loadsDefaultPolicyForAllSupportedCropKinds() throws Exception {
        YamlCropYieldPolicyProvider provider = new YamlCropYieldPolicyProvider(
            defaultResourcePath()
        );

        for (String key : List.of("wheat", "carrots", "potatoes", "beetroot", "cocoa", "sweet_berry_bush",
            "nether_wart", "melon", "pumpkin")) {
            CropKind cropKind = CropKind.fromPolicyKey(key).orElseThrow();
            assertTrue(
                provider.policyFor(FOREST).multiplierRangeFor(cropKind).minimum() >= 0.0
            );
            assertTrue(
                provider.policyFor(FOREST).seasonalFactorFor(cropKind, SPRING) > 0.0
            );
        }
    }

    @Test
    void loadsConfiguredBiomeScopedMultiplierAndSeasonalFactor() throws Exception {
        YamlCropYieldPolicyProvider provider = providerFor("""
            minecraft:forest:
              crops:
                wheat:
                  multiplier:
                    min: 0.5
                    max: 1.25
                  seasonal-factors:
                    minecraft:spring: 1.4
            """);

        assertEquals(
            0.5,
            provider.policyFor(FOREST).multiplierRangeFor(CropKind.WHEAT).minimum()
        );
        assertEquals(
            1.25,
            provider.policyFor(FOREST).multiplierRangeFor(CropKind.WHEAT).maximum()
        );
        assertEquals(
            1.4,
            provider.policyFor(FOREST).seasonalFactorFor(CropKind.WHEAT, SPRING)
        );
    }

    @Test
    void returnsDifferentCropRulesForDifferentBiomes() throws Exception {
        YamlCropYieldPolicyProvider provider = providerFor("""
            minecraft:forest:
              crops:
                wheat:
                  multiplier:
                    min: 0.9
                    max: 1.1
            minecraft:desert:
              crops:
                wheat:
                  multiplier:
                    min: 0.5
                    max: 0.7
            """);

        assertEquals(
            0.9,
            provider.policyFor(FOREST).multiplierRangeFor(CropKind.WHEAT).minimum()
        );
        assertEquals(
            0.5,
            provider.policyFor(DESERT).multiplierRangeFor(CropKind.WHEAT).minimum()
        );
    }

    @Test
    void loadsCropDefaultsWithoutBiomePolicies() throws Exception {
        YamlCropYieldPolicyProvider provider = providerFor("""
            crops:
              wheat:
                multiplier:
                  min: 0.9
                  max: 1.1
                seasonal-factors:
                  minecraft:spring: 1.2
            """);

        assertEquals(0.9, provider.policyFor(DESERT).multiplierRangeFor(CropKind.WHEAT).minimum());
        assertEquals(1.2, provider.policyFor(DESERT).seasonalFactorFor(CropKind.WHEAT, SPRING));
        assertThrows(UnsupportedCropYieldPolicyException.class, () -> provider.policyFor(DESERT).multiplierRangeFor(CropKind.CARROTS));
    }

    @Test
    void usesBiomeCropOverridesAndFallsBackByCrop() throws Exception {
        YamlCropYieldPolicyProvider provider = providerFor("""
            crops:
              wheat:
                multiplier:
                  min: 0.9
                  max: 1.1
                seasonal-factors:
                  minecraft:spring: 1.2
              carrots:
                multiplier:
                  min: 0.6
                  max: 0.8
            minecraft:forest:
              crops:
                wheat:
                  multiplier:
                    min: 0.5
                    max: 0.7
            """);

        assertEquals(0.5, provider.policyFor(FOREST).multiplierRangeFor(CropKind.WHEAT).minimum());
        assertEquals(1.0, provider.policyFor(FOREST).seasonalFactorFor(CropKind.WHEAT, SPRING));
        assertEquals(0.6, provider.policyFor(FOREST).multiplierRangeFor(CropKind.CARROTS).minimum());
        assertEquals(0.9, provider.policyFor(DESERT).multiplierRangeFor(CropKind.WHEAT).minimum());
    }

    @Test
    void loadsCanonicalOverridesAndEmptyCropMaps() throws Exception {
        var provider = providerFor("""
            crops:
              wheat:
                multiplier:
                  min: 0.9
                  max: 1.1
                seasonal-factors:
                  minecraft:spring: 1.2
              carrots:
                multiplier:
                  min: 0.6
                  max: 0.8
            biomes:
              minecraft:forest:
                crops:
                  wheat:
                    multiplier:
                      min: 0.5
                      max: 0.7
              minecraft:desert:
                crops: {}
            """);

        assertEquals(0.5, provider.policyFor(FOREST).multiplierRangeFor(CropKind.WHEAT).minimum());
        assertEquals(1.0, provider.policyFor(FOREST).seasonalFactorFor(CropKind.WHEAT, SPRING));
        assertEquals(0.6, provider.policyFor(FOREST).multiplierRangeFor(CropKind.CARROTS).minimum());
        assertEquals(1.2, provider.policyFor(DESERT).seasonalFactorFor(CropKind.WHEAT, SPRING));

        var empty = providerFor("crops: {}\nbiomes: {}");
        assertThrows(UnsupportedCropYieldPolicyException.class, () -> empty.policyFor(FOREST));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "biomes: {}\nminecraft:forest: {crops: {}}",
        "biomes: {}\nextra: {}",
        "biomes: []",
        "biomes: {minecraft:forest: {wheat: {multiplier: {min: 1, max: 1}}}}",
        "biomes: {minecraft:forest: {crops: {}, ores: {}}}",
        "biomes: {minecraft:forest: {crops: null}}",
        "biomes: {minecraft:forest: {crops: {wheat: {multiplier: {min: 1, min: 2, max: 3}}}}}"
    })
    void rejectsInvalidCanonicalLayouts(String yaml) {
        assertThrows(IllegalArgumentException.class, () -> providerFor(yaml));
    }

    @Test
    void rejectsInvalidDefaultNumbersWhenLoading() {
        assertThrows(IllegalArgumentException.class, () -> providerFor("""
            crops:
              wheat:
                multiplier:
                  min: 0.9
                  max: 0.5
            """));
    }

    @Test
    void rejectsMisspelledOptionalSeasonalFactors() {
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> providerFor("""
                minecraft:forest:
                  crops:
                    wheat:
                      multiplier:
                        min: 1.0
                        max: 1.0
                      sesonal-factors:
                        minecraft:spring: 0.5
                """)
        );
        assertTrue(exception.getMessage().contains("sesonal-factors"));
    }

    @Test
    void missingBiomePolicyThrowsUnsupportedPolicy() throws Exception {
        YamlCropYieldPolicyProvider provider = providerFor("""
            minecraft:forest:
              crops:
                wheat:
                  multiplier:
                    min: 1.0
                    max: 1.0
            """);

        assertThrows(
            UnsupportedCropYieldPolicyException.class,
            () -> provider.policyFor(DESERT)
        );
    }

    @Test
    void missingCropRuleThrowsUnsupportedPolicy() throws Exception {
        YamlCropYieldPolicyProvider provider = providerFor("""
            minecraft:forest:
              crops:
                wheat:
                  multiplier:
                    min: 1.0
                    max: 1.0
            """);

        assertThrows(
            UnsupportedCropYieldPolicyException.class,
            () -> provider.policyFor(FOREST).multiplierRangeFor(CropKind.CARROTS)
        );
    }

    @Test
    void rejectsMalformedYamlAndDuplicateKeys() throws Exception {
        assertThrows(
            IllegalArgumentException.class,
            () -> providerFor("minecraft:forest: [")
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> providerFor("""
                minecraft:forest:
                  crops:
                    wheat:
                      multiplier:
                        min: 1.0
                        max: 1.0
                    wheat:
                      multiplier:
                        min: 1.0
                        max: 1.0
                """)
        );
    }

    @Test
    void rejectsInvalidNumbersUnsupportedBiomeKeysAndUnsupportedCropKeys() throws Exception {
        assertThrows(
            IllegalArgumentException.class,
            () -> providerFor("""
                minecraft:forest:
                  crops:
                    wheat:
                      multiplier:
                        min: -0.1
                        max: 1.0
                """).policyFor(FOREST)
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> providerFor("""
                minecraft:forest:
                  crops:
                    wheat:
                      seasonal-factors:
                        minecraft:spring: 1.0
                """).policyFor(FOREST)
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> providerFor("""
                Not_A_Biome:
                  crops:
                    wheat:
                      multiplier:
                        min: 1.0
                        max: 1.0
                """)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"melon_stem", "pumpkin_stem", "cactus"})
    void rejectsGrowthOnlyCropKeysInYieldFiles(String cropKey) {
        var exception = assertThrows(IllegalArgumentException.class, () -> providerFor("""
            crops:
              %s:
                multiplier: {min: 1.0, max: 1.0}
            """.formatted(cropKey)));
        assertTrue(exception.getMessage().contains("Unsupported crop yield policy key"));
        assertTrue(exception.getMessage().contains(cropKey));
    }

    private YamlCropYieldPolicyProvider providerFor(String yaml) throws Exception {
        Path policyFile = tempDirectory.resolve("crop-yields.yml");
        Files.writeString(policyFile, yaml);
        return new YamlCropYieldPolicyProvider(policyFile);
    }

    private static Path defaultResourcePath() throws URISyntaxException {
        return Path.of(
            YamlCropYieldPolicyProviderTest.class
                .getClassLoader()
                .getResource("crop-yields.yml")
                .toURI()
        );
    }
}
