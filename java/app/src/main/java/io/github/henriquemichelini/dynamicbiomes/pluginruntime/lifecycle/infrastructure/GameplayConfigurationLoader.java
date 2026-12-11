package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.infrastructure.YamlAnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.infrastructure.YamlBiomeProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure.YamlCropCatchUpSettings;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure.YamlCropGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.infrastructure.YamlCropPerformanceProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.infrastructure.YamlCropYieldPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.infrastructure.YamlOreDropPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.player.heatstress.infrastructure.YamlPlayerHeatStressSettings;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCycleSettings;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.infrastructure.YamlSeasonCycleSettingsProvider;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.MissingSeasonProfileException;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.infrastructure.YamlSeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.domain.TreeGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.infrastructure.YamlTreeGrowthPolicyProvider;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

final class GameplayConfigurationLoader {
    GameplayConfiguration load(Path dataPath, Predicate<BiomeId> registeredBiome) {
        Set<String> warnings = new LinkedHashSet<>();
        SeasonCycleSettings cycleSettings = new YamlSeasonCycleSettingsProvider(
            dataPath.resolve("season-cycle.yml")
        ).settings();

        BiomeProfileProvider biomeProfileProvider = new YamlBiomeProfileProvider(
            dataPath.resolve("biome-profiles.yml"),
            biome -> {
                if (!registeredBiome.test(biome)) {
                    warnings.add("biome-profiles.yml defines " + biome.value()
                        + ", which is absent from the server biome registry.");
                }
            }
        );

        SeasonProfileProvider seasonProfileProvider = new YamlSeasonProfileProvider(
            dataPath.resolve("season-profiles.yml")
        );
        cycleSettings.calendar().seasons().forEach(seasonProfileProvider::profileFor);
        ConfigurationWarnings references = new ConfigurationWarnings(
            biomeProfileProvider, seasonProfileProvider, warnings
        );

        OreDropPolicyProvider oreDropPolicyProvider = new YamlOreDropPolicyProvider(
            dataPath.resolve("ore-drops.yml"),
            references.biomesIn("ore-drops.yml"),
            references.seasonsIn("ore-drops.yml")
        );

        CropGrowthPolicyProvider cropGrowthPolicyProvider = new YamlCropGrowthPolicyProvider(
            dataPath.resolve("crop-growth.yml"),
            Math::random,
            references.biomesIn("crop-growth.yml"),
            references.seasonsIn("crop-growth.yml")
        );

        CropYieldPolicyProvider cropYieldPolicyProvider = new YamlCropYieldPolicyProvider(
            dataPath.resolve("crop-yields.yml"),
            references.biomesIn("crop-yields.yml"),
            references.seasonsIn("crop-yields.yml")
        );

        CropPerformanceProfileProvider cropPerformanceProfileProvider = new YamlCropPerformanceProfileProvider(
            dataPath.resolve("crop-profiles.yml")
        );

        TreeGrowthPolicyProvider treeGrowthPolicyProvider = new YamlTreeGrowthPolicyProvider(
            dataPath.resolve("tree-growth.yml"),
            Math::random,
            references.biomesIn("tree-growth.yml"),
            references.seasonsIn("tree-growth.yml")
        );
        AnimalBreedingPolicyProvider animalBreedingPolicyProvider = new YamlAnimalBreedingPolicyProvider(
            dataPath.resolve("animal-breeding.yml"),
            references.seasonsIn("animal-breeding.yml")
        );

        return new GameplayConfiguration(
            YamlPlayerHeatStressSettings.enabled(dataPath.resolve("config.yml")),
            YamlCropCatchUpSettings.load(dataPath.resolve("config.yml")),
            YamlTelemetrySettings.load(dataPath.resolve("config.yml")),
            cycleSettings,
            biomeProfileProvider,
            seasonProfileProvider,
            oreDropPolicyProvider,
            cropGrowthPolicyProvider,
            cropYieldPolicyProvider,
            cropPerformanceProfileProvider,
            treeGrowthPolicyProvider,
            animalBreedingPolicyProvider,
            List.copyOf(warnings)
        );
    }

    record GameplayConfiguration(
        boolean playerHeatStressEnabled,
        YamlCropCatchUpSettings cropCatchUp,
        YamlTelemetrySettings telemetry,
        SeasonCycleSettings cycleSettings,
        BiomeProfileProvider biomeProfiles,
        SeasonProfileProvider seasonProfiles,
        OreDropPolicyProvider oreDropPolicies,
        CropGrowthPolicyProvider cropGrowthPolicies,
        CropYieldPolicyProvider cropYieldPolicies,
        CropPerformanceProfileProvider cropPerformanceProfiles,
        TreeGrowthPolicyProvider treeGrowthPolicies,
        AnimalBreedingPolicyProvider animalBreedingPolicies,
        List<String> warnings
    ) {}

    private record ConfigurationWarnings(
        BiomeProfileProvider biomeProfiles,
        SeasonProfileProvider seasonProfiles,
        Set<String> warnings
    ) {
        Consumer<BiomeId> biomesIn(String file) {
            return biome -> {
                if (biomeProfiles.profileFor(biome) == null) {
                    warnings.add(file + " defines rules for " + biome.value()
                        + " without a profile in biome-profiles.yml. Those rules are inactive.");
                }
            };
        }

        Consumer<SeasonId> seasonsIn(String file) {
            return season -> {
                try {
                    seasonProfiles.profileFor(season);
                } catch (MissingSeasonProfileException missingProfile) {
                    warnings.add(file + " defines rules for " + season.value()
                        + " without a profile in season-profiles.yml. Those rules are inactive.");
                }
            };
        }
    }
}
