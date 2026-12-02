package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.infrastructure.YamlAnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.animals.inspection.application.AnimalInspectionService;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.StormIntensity;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.infrastructure.YamlBiomeProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropInspectionService;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure.YamlCropGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropEnvironmentalStateComposer;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropPerformanceService;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.infrastructure.YamlCropPerformanceProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldMultiplierRange;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.infrastructure.YamlCropYieldPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCalendar;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCycleSettings;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.infrastructure.YamlSeasonCycleSettingsProvider;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.infrastructure.YamlSeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.plugin.InvalidDescriptionException;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.yaml.snakeyaml.Yaml;

class PluginResourcesTest {
    private static final ClassLoader CLASS_LOADER = PluginResourcesTest.class.getClassLoader();

    private static final List<SeasonId> SEASONS = List.of(
        new SeasonId("minecraft:spring"), new SeasonId("minecraft:summer"),
        new SeasonId("minecraft:autumn"), new SeasonId("minecraft:winter")
    );
    private static final Optional<StormIntensity> CLEAR = Optional.empty();
    private static final Optional<StormIntensity> STRONGEST_STORM = Optional.of(new StormIntensity(1.0));
    private static final List<Optional<StormIntensity>> WEATHER = List.of(
        CLEAR, Optional.of(new StormIntensity(0.0)), STRONGEST_STORM
    );
    private static final BlockPosition POSITION = new BlockPosition(new WorldReference(new UUID(0, 1)), 0, 64, 0);

    @Test
    void pluginMetadataResolvesTheLifecycleEntrypoint() throws IOException, ClassNotFoundException {
        String pluginMetadata = readResource("plugin.yml");
        String mainClassName = valueFor(pluginMetadata, "main");

        assertEquals(DynamicBiomes.class, Class.forName(mainClassName));
        assertTrue(pluginMetadata.contains("name: dynamic-biomes"));
        assertEquals(
            '"' + System.getProperty("dynamicBiomes.pluginVersion") + '"',
            valueFor(pluginMetadata, "version")
        );
        assertEquals("\"1.21.4\"", valueFor(pluginMetadata, "api-version"));
    }

    @Test
    void pluginMetadataListsCompleteCommandSyntax() throws IOException, InvalidDescriptionException {
        var metadata = new PluginDescriptionFile(new StringReader(readResource("plugin.yml")));
        var command = metadata.getCommands().get("dynamicbiomes");

        assertEquals(List.of("db"), command.get("aliases"));
        assertEquals(
            List.of(
                "/<command> season",
                "/<command> biome",
                "/<command> inspect",
                "/<command> hud [on|off]",
                "/<command> season set <namespaced-id>",
                "/<command> diagnostics",
                "/<command> reload"
            ),
            ((String) command.get("usage")).lines().toList()
        );
    }

    @Test
    void oreDropPolicyUsesItsCapabilityOwnedResourceName() throws IOException {
        String oreDropPolicy = readResource("ore-drops.yml");

        assertTrue(oreDropPolicy.contains("minecraft:forest:"));
        assertTrue(oreDropPolicy.contains("ores:"));
        assertTrue(oreDropPolicy.contains("minecraft:stony_peaks:"));
        assertNull(CLASS_LOADER.getResource("biomes.yml"));
    }

    @Test
    void cropYieldPolicyUsesItsCapabilityOwnedResourceName() throws IOException {
        String cropYieldPolicy = readResource("crop-yields.yml");

        assertTrue(cropYieldPolicy.contains("crops:"));
        assertTrue(cropYieldPolicy.contains("wheat:"));
        assertTrue(cropYieldPolicy.contains("multiplier:"));
        assertTrue(cropYieldPolicy.contains("seasonal-factors:"));
    }

    @Test
    void cropPerformanceProfilesUseTheirCapabilityOwnedResourceName() throws IOException {
        String cropProfiles = readResource("crop-profiles.yml");

        assertTrue(cropProfiles.contains("profiles:"));
        assertTrue(cropProfiles.contains("wheat:"));
        assertTrue(cropProfiles.contains("preferences:"));
        assertTrue(cropProfiles.contains("soil-fertility:"));
    }

    @Test
    void biomeProfilesUseTheirCapabilityOwnedResourceName() throws IOException {
        String biomeProfiles = readResource("biome-profiles.yml");

        assertTrue(biomeProfiles.contains("profiles:"));
        assertTrue(biomeProfiles.contains("minecraft:forest:"));
        assertNull(CLASS_LOADER.getResource("biomes.yml"));
    }

    @Test
    void seasonProfilesUseTheirCapabilityOwnedResourceName() throws IOException {
        String seasonProfiles = readResource("season-profiles.yml");

        assertTrue(seasonProfiles.contains("profiles:"));
        assertTrue(seasonProfiles.contains("climate-adjustment:"));
        assertTrue(seasonProfiles.contains("minecraft:spring:"));
        assertTrue(seasonProfiles.contains("minecraft:summer:"));
        assertTrue(seasonProfiles.contains("minecraft:autumn:"));
        assertTrue(seasonProfiles.contains("minecraft:winter:"));
        assertNull(CLASS_LOADER.getResource("seasons.yml"));
    }

    @Test
    void bundledCalendarDisablesAdvancementWithSevenDayDelays() throws URISyntaxException {
        var settings = new YamlSeasonCycleSettingsProvider(resourcePath("season-cycle.yml")).settings();
        assertEquals(new SeasonCycleSettings(false, 168_000, 168_000, new SeasonCalendar(SEASONS)), settings);
    }

    @ParameterizedTest
    @CsvSource({
        "spring,  0.00,  0.01",
        "summer,  0.12,  0.10",
        "autumn,  0.01, -0.01",
        "winter, -0.12, -0.10"
    })
    void bundledSeasonAdjustmentsMatchTheTemperateReference(String name, double temperature, double humidity)
        throws URISyntaxException {
        var profiles = new YamlSeasonProfileProvider(resourcePath("season-profiles.yml")).load();
        var adjustment = profiles.profileFor(new SeasonId("minecraft:" + name)).climateAdjustment();
        assertEquals(temperature, adjustment.temperature().normalized());
        assertEquals(humidity, adjustment.humidity().normalized());
    }

    @ParameterizedTest
    @CsvSource({
        "WHEAT,    0.60, 0.68, 0.56, 0.74, 0.99, 1.15, 1.00, 0.98, 1.00, 0.96, 1.02, 0.99, 1.01, 0.98",
        "CARROTS,  0.61, 0.69, 0.54, 0.73, 1.00, 1.14, 1.00, 0.96, 1.00, 0.97, 1.02, 0.98, 1.02, 0.98",
        "POTATOES, 0.63, 0.70, 0.56, 0.77, 1.00, 1.16, 1.00, 0.95, 0.99, 0.96, 1.02, 0.97, 1.00, 0.98",
        "BEETROOT, 0.59, 0.68, 0.54, 0.74, 0.99, 1.15, 1.00, 0.97, 1.00, 0.97, 1.01, 0.99, 1.02, 0.98"
    })
    void bundledCropRulesCoverAllSeasonsAndKeepForestAndPlainsProductive(
        CropKind crop, double humidity, double temperature, double solar, double fertility,
        double yieldMin, double yieldMax, double springGrowth, double summerGrowth, double autumnGrowth,
        double winterGrowth,
        double springYield, double summerYield, double autumnYield, double winterYield
    ) throws IOException, URISyntaxException {
        var growthPolicies = new YamlCropGrowthPolicyProvider(resourcePath("crop-growth.yml"), () -> 0.5);
        var yieldPolicies = new YamlCropYieldPolicyProvider(resourcePath("crop-yields.yml"));
        var seasonProfiles = new YamlSeasonProfileProvider(resourcePath("season-profiles.yml")).load();
        var cropProfiles = new YamlCropPerformanceProfileProvider(resourcePath("crop-profiles.yml"));
        var performance = new CropPerformanceService(
            seasonProfiles, new CropEnvironmentalStateComposer(), cropProfiles, new CropPerformanceCalculator()
        );
        var preferences = cropProfiles.profileFor(crop);
        assertEquals(0.50, preferences.preferredWindSpeed().normalized());
        assertEquals(0.70, preferences.preferredRainStrength().normalized());
        assertEquals(humidity, preferences.preferredHumidity().normalized());
        assertEquals(temperature, preferences.preferredTemperature().normalized());
        assertEquals(solar, preferences.preferredSolarIncidence().normalized());
        assertEquals(fertility, preferences.preferredSoilFertility().normalized());

        Map<?, ?> yieldYaml = new Yaml().load(readResource("crop-yields.yml"));
        Map<?, ?> cropRule = (Map<?, ?>) ((Map<?, ?>) yieldYaml.get("crops")).get(crop.policyKey());
        assertEquals(Set.of("minecraft:spring", "minecraft:summer", "minecraft:autumn", "minecraft:winter"),
            ((Map<?, ?>) cropRule.get("seasonal-factors")).keySet());

        double[] growthFactors = {springGrowth, summerGrowth, autumnGrowth, winterGrowth};
        double[] yieldFactors = {springYield, summerYield, autumnYield, winterYield};
        for (String biome : List.of("forest", "plains")) {
            for (var storm : WEATHER) {
                BiomeResolver resolver = bundledBiome(biome, storm);
                for (int i = 0; i < SEASONS.size(); i++) {
                    SeasonId season = SEASONS.get(i);
                    String context = crop + " in " + biome + " during " + season.value() + " (" + stormContext(storm) + ")";
                    var inspection = new CropInspectionService(
                        resolver, growthPolicies, () -> season, performance, yieldPolicies
                    );
                    var conditions = inspection.inspect(POSITION, crop).conditions().orElseThrow();
                    var growth = conditions.growth().orElseThrow();
                    var harvest = conditions.harvest().orElseThrow();

                    assertEquals(1.00, growth.policy().configuredChance().value(), context);
                    assertEquals(growthFactors[i], growth.policy().seasonalFactorFor(season).orElseThrow().factor(),
                        context);
                    assertEquals(new CropYieldMultiplierRange(yieldMin, yieldMax), harvest.configuredRange(), context);
                    assertEquals(yieldFactors[i], harvest.seasonalFactor(), context);
                    assertTrue(growth.advanceChance().value() >= 0.74,
                        () -> context + " growth chance was " + growth.advanceChance().value());
                    // Uniform multiplier rolls and unbiased quantity rounding preserve this mean.
                    double expectedHarvest = (harvest.effectiveMinimum() + harvest.effectiveMaximum()) / 2;
                    assertTrue(expectedHarvest >= 0.90, () -> context + " expected harvest was " + expectedHarvest);
                }
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
        "cocoa,            0.99, 1.00, 0.99, 0.99, true",
        "sweet_berry_bush, 0.99, 1.00, 0.99, 0.97, true",
        "melon_stem,       0.99, 1.00, 0.99, 0.98, true",
        "pumpkin_stem,     0.99, 1.00, 0.99, 0.98, true",
        "nether_wart,      1.00, 1.00, 1.00, 1.00, false"
    })
    void bundledAdditionalCropsKeepForestAndPlainsGrowthProductive(
        String cropKey, double spring, double summer, double autumn, double winter, boolean hasPreferences
    ) throws URISyntaxException {
        CropKind crop = CropKind.fromPolicyKey(cropKey).orElseThrow();
        var growthPolicies = new YamlCropGrowthPolicyProvider(resourcePath("crop-growth.yml"), () -> 0.5);
        var yieldPolicies = new YamlCropYieldPolicyProvider(resourcePath("crop-yields.yml"));
        var seasonProfiles = new YamlSeasonProfileProvider(resourcePath("season-profiles.yml")).load();
        var cropProfiles = new YamlCropPerformanceProfileProvider(resourcePath("crop-profiles.yml"));
        var performance = new CropPerformanceService(
            seasonProfiles, new CropEnvironmentalStateComposer(), cropProfiles, new CropPerformanceCalculator()
        );
        double[] factors = {spring, summer, autumn, winter};

        for (String biome : List.of("forest", "plains")) {
            for (var storm : WEATHER) {
                BiomeResolver resolver = bundledBiome(biome, storm);
                for (int i = 0; i < SEASONS.size(); i++) {
                    SeasonId season = SEASONS.get(i);
                    String context = crop + " in " + biome + " during " + season.value() + " (" + stormContext(storm) + ")";
                    var inspection = new CropInspectionService(
                        resolver, growthPolicies, () -> season, performance, yieldPolicies
                    );
                    var conditions = inspection.inspect(POSITION, crop).conditions().orElseThrow();
                    var growth = conditions.growth().orElseThrow();

                    assertEquals(1.00, growth.policy().configuredChance().value(), context);
                    assertEquals(factors[i], growth.policy().seasonalFactorFor(season).orElseThrow().factor(), context);
                    assertEquals(hasPreferences, conditions.assessment().preferences().isPresent(), context);
                    assertEquals(!cropKey.endsWith("_stem"), conditions.harvest().isPresent(), context);
                    assertTrue(growth.advanceChance().value() >= 0.74,
                        () -> context + " growth chance was " + growth.advanceChance().value());
                }
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
        "cocoa,            1.00, 1.15, 1.00, 1.02, 1.00, 0.98",
        "sweet_berry_bush, 0.99, 1.15, 1.01, 1.02, 1.00, 0.98",
        "nether_wart,      1.00, 1.00, 1.00, 1.00, 1.00, 1.00",
        "melon,            0.99, 1.15, 1.00, 1.02, 1.00, 0.99",
        "pumpkin,          1.00, 1.14, 1.00, 1.01, 1.01, 0.99"
    })
    void bundledNewHarvestsHaveGentleSeasonalRanges(String cropKey, double minimum, double maximum,
        double spring, double summer, double autumn, double winter) throws URISyntaxException {
        CropKind crop = CropKind.fromPolicyKey(cropKey).orElseThrow();
        var growthPolicies = new YamlCropGrowthPolicyProvider(resourcePath("crop-growth.yml"), () -> 0.5);
        var yieldPolicies = new YamlCropYieldPolicyProvider(resourcePath("crop-yields.yml"));
        var seasonProfiles = new YamlSeasonProfileProvider(resourcePath("season-profiles.yml")).load();
        var cropProfiles = new YamlCropPerformanceProfileProvider(resourcePath("crop-profiles.yml"));
        var performance = new CropPerformanceService(
            seasonProfiles, new CropEnvironmentalStateComposer(), cropProfiles, new CropPerformanceCalculator()
        );
        double[] factors = {spring, summer, autumn, winter};
        for (String biome : List.of("forest", "plains")) {
            for (var storm : WEATHER) {
                var resolver = bundledBiome(biome, storm);
                for (int i = 0; i < SEASONS.size(); i++) {
                    SeasonId season = SEASONS.get(i);
                    String context = crop + " in " + biome + " during " + season.value() + " (" + stormContext(storm) + ")";
                    var inspection = new CropInspectionService(resolver, growthPolicies, () -> season, performance,
                        yieldPolicies);
                    var harvest = inspection.inspect(POSITION, crop).conditions().orElseThrow().harvest().orElseThrow();
                    assertEquals(new CropYieldMultiplierRange(minimum, maximum), harvest.configuredRange(), context);
                    assertEquals(factors[i], harvest.seasonalFactor(), context);
                    // Limiting fruit bonuses to vanilla quantity gives a conservative lower bound on yield.
                    double expectedFloor = (Math.min(1.0, harvest.effectiveMinimum())
                        + Math.min(1.0, harvest.effectiveMaximum())) / 2;
                    assertTrue(expectedFloor >= 0.90, () -> context + " expected harvest was at least " + expectedFloor);
                }
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
        "COW,     1.0000, 1.0000, 1.0000, 0.9979",
        "SHEEP,   1.0000, 1.0000, 1.0000, 0.9778",
        "PIG,     1.0000, 1.0000, 1.0000, 0.9979",
        "CHICKEN, 1.0000, 1.0000, 1.0000, 0.9274"
    })
    void bundledSnowyPlainsBreedingCombinesClimateAndEachSeasonalBaseChance(
        AnimalKind animal, double spring, double summer, double autumn, double winter
    ) throws URISyntaxException {
        var policies = new YamlAnimalBreedingPolicyProvider(resourcePath("animal-breeding.yml"));
        var seasonProfiles = new YamlSeasonProfileProvider(resourcePath("season-profiles.yml")).load();
        var climate = new AnimalClimateService(bundledBiome("snowy_plains", CLEAR), seasonProfiles);
        double[] expected = {spring, summer, autumn, winter};

        for (int i = 0; i < SEASONS.size(); i++) {
            SeasonId season = SEASONS.get(i);
            var inspection = new AnimalInspectionService(policies, () -> season, climate);
            assertEquals(expected[i], inspection.inspect(animal, POSITION).breeding().effective(), 0.00005,
                season.value());
        }
    }

    @ParameterizedTest
    @EnumSource(AnimalKind.class)
    void bundledSnowyPlainsWinterBreedingMeetsFloorInStrongestStorm(AnimalKind animal) throws URISyntaxException {
        var policies = new YamlAnimalBreedingPolicyProvider(resourcePath("animal-breeding.yml"));
        var seasonProfiles = new YamlSeasonProfileProvider(resourcePath("season-profiles.yml")).load();
        var climate = new AnimalClimateService(bundledBiome("snowy_plains", STRONGEST_STORM), seasonProfiles);
        var inspection = new AnimalInspectionService(policies, () -> new SeasonId("minecraft:winter"), climate);
        double chance = inspection.inspect(animal, POSITION).breeding().effective();
        assertTrue(chance >= 0.45, () -> animal + " winter breeding chance at maximum storm intensity was " + chance);
    }

    @Test
    void bundledClimateKeepsForestAndPlainsTemperateAndRetainsExtremeDamage() throws URISyntaxException {
        var seasonProfiles = new YamlSeasonProfileProvider(resourcePath("season-profiles.yml")).load();
        for (String biome : List.of("forest", "plains")) {
            for (var storm : WEATHER) {
                var climate = new AnimalClimateService(bundledBiome(biome, storm), seasonProfiles);
                for (SeasonId season : SEASONS) {
                    var temperature = climate.climateAt(POSITION, season).orElseThrow().temperature();
                    assertTrue(AnimalTemperatureStress.risk(temperature).isEmpty(),
                        biome + " during " + season.value() + " (" + stormContext(storm) + ")");
                }
            }
        }

        var mountain = new AnimalClimateService(bundledBiome("snowy_slopes", CLEAR), seasonProfiles);
        var winter = mountain.climateAt(POSITION, new SeasonId("minecraft:winter")).orElseThrow();
        assertEquals(AnimalTemperatureStress.Kind.COLD,
            AnimalTemperatureStress.risk(winter.temperature()).orElseThrow().kind());

        var desert = new AnimalClimateService(bundledBiome("desert", CLEAR), seasonProfiles);
        var summer = desert.climateAt(POSITION, new SeasonId("minecraft:summer")).orElseThrow();
        assertEquals(AnimalTemperatureStress.Kind.HEAT,
            AnimalTemperatureStress.risk(summer.temperature()).orElseThrow().kind());
    }

    private static String stormContext(Optional<StormIntensity> storm) {
        return storm.map(intensity -> "storm intensity " + intensity.normalized()).orElse("clear");
    }

    private static BiomeResolver bundledBiome(String name, Optional<StormIntensity> storm)
        throws URISyntaxException {
        var id = new BiomeId("minecraft:" + name);
        var profile = new YamlBiomeProfileProvider(resourcePath("biome-profiles.yml")).load().profileFor(id);
        return ignored -> new BiomeContext(id, profile, Optional.empty(), storm);
    }

    private static Path resourcePath(String name) throws URISyntaxException {
        var resource = CLASS_LOADER.getResource(name);
        assertNotNull(resource, () -> "Missing resource: " + name);
        return Path.of(resource.toURI());
    }

    private static String readResource(String name) throws IOException {
        try (InputStream resource = CLASS_LOADER.getResourceAsStream(name)) {
            assertNotNull(resource, () -> "Missing resource: " + name);
            return new String(resource.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String valueFor(String yaml, String key) {
        String prefix = key + ":";
        return yaml.lines()
            .filter(line -> line.startsWith(prefix))
            .map(line -> line.substring(prefix.length()).trim())
            .findFirst()
            .orElseThrow(() -> new AssertionError("Missing key: " + key));
    }
}
