package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.application.AnimalBreedingService;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.infrastructure.PaperAnimalBreedingListener;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.infrastructure.YamlAnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.drops.application.AnimalDropService;
import io.github.henriquemichelini.dynamicbiomes.animals.drops.infrastructure.PaperAnimalDropListener;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.infrastructure.PaperAnimalMapper;
import io.github.henriquemichelini.dynamicbiomes.animals.inspection.application.AnimalInspectionService;
import io.github.henriquemichelini.dynamicbiomes.animals.inspection.presentation.AnimalInspectDiagnostic;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.application.AnimalTemperatureStressService;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.infrastructure.PaperAnimalTemperatureListener;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.infrastructure.PaperStormClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.infrastructure.YamlBiomeProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.infrastructure.BukkitBiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.presentation.BiomeCommandExecutor;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropGrowthService;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropInspectionService;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure.PaperCropGrowthListener;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure.YamlCropGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.presentation.CropGrowthInspectDiagnostic;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.infrastructure.PaperCropMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropEnvironmentalStateComposer;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropPerformanceService;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.infrastructure.YamlCropPerformanceProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.application.CropYieldService;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldMultiplierCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldQuantityCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.infrastructure.PaperCropHarvestListener;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.infrastructure.YamlCropYieldPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.application.OreDropService;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.application.OreInspectionService;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropMultiplierCalculator;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropQuantityCalculator;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.infrastructure.PaperOreBreakListener;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.infrastructure.YamlOreDropPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.presentation.OreInspectDiagnostic;
import io.github.henriquemichelini.dynamicbiomes.ore.identity.infrastructure.PaperOreMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure.BufferedOreOriginRepository;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure.OreOriginWriterSettings;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure.PaperOreBreakCleanup;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure.PaperOreMovementListener;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure.PaperOrePlaceListener;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure.PaperOreRemovalListener;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.presentation.OreOriginDiagnosticsCommandExecutor;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application.CachedCurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application.SeasonAdvancementService;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application.SeasonInitializationService;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCalendar;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCycleSettings;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonStateRepository;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.infrastructure.PaperSeasonAdvancementListener;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.infrastructure.YamlSeasonCycleSettingsProvider;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.infrastructure.YamlSeasonStateRepository;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.presentation.SeasonCommandExecutor;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.MissingSeasonProfileException;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.infrastructure.YamlSeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.application.TreeGrowthService;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.domain.TreeGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.infrastructure.PaperTreeGrowthListener;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.infrastructure.YamlTreeGrowthPolicyProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.Biome;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class DynamicBiomes extends JavaPlugin {

    private static final List<String> CONFIGURATION_FILES = List.of(
        "config.yml",
        "ore-drops.yml",
        "crop-growth.yml",
        "crop-profiles.yml",
        "crop-yields.yml",
        "biome-profiles.yml",
        "season-profiles.yml",
        "season-cycle.yml",
        "tree-growth.yml",
        "animal-breeding.yml"
    );

    private final InspectionTargetSelector inspectionTargets =
        new InspectionTargetSelector(entity -> PaperAnimalMapper.kind(entity.getType()) != null);
    private PaperInspectionHud inspectionHud;
    private PaperStormClimate stormClimate;
    private SeasonStateRepository seasonStateRepository;
    private BufferedOreOriginRepository oreOriginRepository;
    private OreOriginTrackingService originTracking;
    private PaperOreBreakCleanup oreBreakCleanup;
    private CachedCurrentSeasonQuery currentSeasonQuery;
    private List<Listener> activeListeners = List.of();

    @Override
    public void onEnable() {
        Path dataPath = getDataFolder().toPath();
        try {
            inspectionHud = new PaperInspectionHud(this, inspectionTargets);
            startRuntime(dataPath);
            inspectionHud.start();
            getLogger().info("Dynamic Biomes enabled.");
        } catch (RuntimeException failure) {
            getLogger().log(Level.SEVERE, "Could not start DynamicBiomes runtime.", failure);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    private void startRuntime(Path dataPath) {
        if (oreOriginRepository != null && oreOriginRepository.diagnostics().workerAlive()) {
            throw new IllegalStateException("The previous ore origin writer is still stopping");
        }
        for (String file : CONFIGURATION_FILES) {
            if (Files.notExists(dataPath.resolve(file))) {
                saveResource(file, false);
            }
        }
        OreOriginWriterSettings writerSettings = OreOriginWriterSettings.load(dataPath.resolve("config.yml"));
        seasonStateRepository = new YamlSeasonStateRepository(dataPath.resolve("season-state.yml"));
        oreOriginRepository = new BufferedOreOriginRepository(
            dataPath.resolve("ore-origins.sqlite"), dataPath.resolve("ore-origins.yml"), writerSettings
        );
        originTracking = new OreOriginTrackingService(oreOriginRepository);
        oreBreakCleanup = new PaperOreBreakCleanup(
            originTracking,
            getServer()::getCurrentTick,
            (task, delay) -> getServer().getScheduler().runTaskLater(this, task, delay)
        );
        stormClimate = new PaperStormClimate(new NamespacedKey(this, "storm-seed"));
        configureRuntime(dataPath);
        getServer().getWorlds().forEach(stormClimate::initialize);
        getServer().getPluginManager().registerEvents(stormClimate, this);
    }

    private boolean reloadConfiguration() {
        try {
            configureRuntime(getDataFolder().toPath());
            return true;
        } catch (RuntimeException exception) {
            getLogger().log(Level.WARNING, "Could not reload DynamicBiomes configuration.", exception);
            return false;
        }
    }

    private void configureRuntime(Path dataPath) {
        Set<String> warnings = new LinkedHashSet<>();
        install(buildRuntime(dataPath, warnings));
        warnings.forEach(getLogger()::warning);
    }

    private RuntimeConfiguration buildRuntime(Path dataPath, Set<String> warnings) {
        SeasonCycleSettings cycleSettings = new YamlSeasonCycleSettingsProvider(
            dataPath.resolve("season-cycle.yml")
        ).settings();
        SeasonCalendar seasonCalendar = cycleSettings.calendar();

        Registry<Biome> biomeRegistry = getServer().getRegistry(Biome.class);
        BiomeProfileProvider biomeProfileProvider = new YamlBiomeProfileProvider(
            dataPath.resolve("biome-profiles.yml"),
            biome -> {
                NamespacedKey key = NamespacedKey.fromString(biome.value());
                if (biomeRegistry != null && (key == null || biomeRegistry.get(key) == null)) {
                    warnings.add("biome-profiles.yml defines " + biome.value()
                        + ", which is absent from the server biome registry.");
                }
            }
        );

        SeasonProfileProvider seasonProfileProvider = new YamlSeasonProfileProvider(
            dataPath.resolve("season-profiles.yml")
        );
        seasonCalendar.seasons().forEach(seasonProfileProvider::profileFor);
        ConfigurationWarnings references = new ConfigurationWarnings(biomeProfileProvider, seasonProfileProvider, warnings);

        BiomeResolver biomeResolver = new BukkitBiomeResolver(
            getServer(),
            biomeProfileProvider,
            stormClimate
        );

        OreDropPolicyProvider oreDropPolicyProvider = new YamlOreDropPolicyProvider(
            dataPath.resolve("ore-drops.yml"),
            references.biomesIn("ore-drops.yml"),
            references.seasonsIn("ore-drops.yml")
        );

        CropGrowthPolicyProvider cropGrowthPolicyProvider =
            new YamlCropGrowthPolicyProvider(
                dataPath.resolve("crop-growth.yml"),
                Math::random,
                references.biomesIn("crop-growth.yml"),
                references.seasonsIn("crop-growth.yml")
            );

        CropYieldPolicyProvider cropYieldPolicyProvider =
            new YamlCropYieldPolicyProvider(
                dataPath.resolve("crop-yields.yml"),
                references.biomesIn("crop-yields.yml"),
                references.seasonsIn("crop-yields.yml")
            );

        CropPerformanceProfileProvider cropPerformanceProfileProvider =
            new YamlCropPerformanceProfileProvider(
                dataPath.resolve("crop-profiles.yml")
            );

        TreeGrowthPolicyProvider treeGrowthPolicyProvider = new YamlTreeGrowthPolicyProvider(
            dataPath.resolve("tree-growth.yml"),
            Math::random,
            references.biomesIn("tree-growth.yml"),
            references.seasonsIn("tree-growth.yml")
        );
        AnimalBreedingPolicyProvider animalBreedingPolicyProvider =
            new YamlAnimalBreedingPolicyProvider(
                dataPath.resolve("animal-breeding.yml"), references.seasonsIn("animal-breeding.yml")
            );

        CachedCurrentSeasonQuery seasonQuery = seasonQueryFor(seasonCalendar);
        SeasonAdvancementService seasonAdvancement = new SeasonAdvancementService(
            seasonCalendar,
            seasonStateRepository,
            seasonQuery
        );
        OreDropService oreDropService = new OreDropService(
            originTracking,
            biomeResolver,
            oreDropPolicyProvider,
            seasonQuery,
            new OreDropMultiplierCalculator(Math::random),
            new OreDropQuantityCalculator(Math::random)
        );

        CropPerformanceService cropPerformanceService = new CropPerformanceService(
            seasonProfileProvider,
            new CropEnvironmentalStateComposer(),
            cropPerformanceProfileProvider,
            new CropPerformanceCalculator()
        );

        CropGrowthService cropGrowthService = new CropGrowthService(
            biomeResolver,
            cropGrowthPolicyProvider,
            seasonQuery,
            cropPerformanceService
        );

        CropYieldService cropYieldService = new CropYieldService(
            biomeResolver,
            cropYieldPolicyProvider,
            seasonQuery,
            cropPerformanceService,
            new CropYieldMultiplierCalculator(Math::random),
            new CropYieldQuantityCalculator(Math::random)
        );

        AnimalClimateService animalClimate = new AnimalClimateService(biomeResolver, seasonProfileProvider);
        var biomeCommand = new BiomeCommandExecutor(biomeResolver, seasonQuery, seasonProfileProvider);
        var cropInspection = new CropGrowthInspectDiagnostic(new CropInspectionService(
            biomeResolver, cropGrowthPolicyProvider, seasonQuery, cropPerformanceService, cropYieldPolicyProvider
        ));
        var oreInspection = new OreInspectDiagnostic(
            new OreInspectionService(biomeResolver, oreDropPolicyProvider, originTracking)
        );
        var animalInspection = new AnimalInspectDiagnostic(
            new AnimalInspectionService(animalBreedingPolicyProvider, seasonQuery, animalClimate)
        );
        var hudView = new PaperInspectionHud.View(
            player -> PaperInspectionHud.environmentTitle(
                seasonQuery.currentSeason().value(), biomeCommand.biomeIdAt(player).map(BiomeId::value)
            ),
            material -> PaperCropMaterialMapper.isSupportedCrop(material)
                || PaperOreMaterialMapper.isSupportedOre(material),
            block -> cropInspection.hudSummary(block).or(() -> oreInspection.hudSummary(block)),
            animalInspection::hudSummary
        );
        DynamicBiomesCommandExecutor command = new DynamicBiomesCommandExecutor(
            new SeasonCommandExecutor(seasonQuery, seasonAdvancement::setCurrentSeason, seasonCalendar.seasons()),
            biomeCommand,
            new DynamicBiomesInspectCommandExecutor(
                inspectionTargets, List.of(cropInspection::inspect, oreInspection::inspect), animalInspection::inspect
            ),
            new InspectionHudCommandExecutor(inspectionHud),
            new OreOriginDiagnosticsCommandExecutor(oreOriginRepository::diagnostics),
            this::reloadConfiguration
        );

        List<Listener> listeners = new ArrayList<>(List.of(
            new PaperOrePlaceListener(originTracking),
            new PaperOreBreakListener(oreDropService),
            new PaperOreRemovalListener(originTracking, oreBreakCleanup),
            new PaperOreMovementListener(originTracking),
            new PaperCropGrowthListener(cropGrowthService),
            new PaperCropHarvestListener(cropYieldService),
            new PaperTreeGrowthListener(
                new TreeGrowthService(biomeResolver, treeGrowthPolicyProvider, seasonQuery)
            ),
            new PaperAnimalBreedingListener(
                new AnimalBreedingService(animalBreedingPolicyProvider, seasonQuery, animalClimate, Math::random),
                task -> getServer().getScheduler().runTask(this, task)
            ),
            new PaperAnimalDropListener(new AnimalDropService(seasonQuery, animalClimate, Math::random)),
            new PaperAnimalTemperatureListener(
                getServer()::getWorlds, new AnimalTemperatureStressService(seasonQuery, animalClimate, Math::random)
            )
        ));
        if (cycleSettings.enabled()) {
            listeners.add(new PaperSeasonAdvancementListener(seasonAdvancement, cycleSettings));
        }

        return new RuntimeConfiguration(command, List.copyOf(listeners), seasonQuery, hudView);
    }

    private CachedCurrentSeasonQuery seasonQueryFor(SeasonCalendar calendar) {
        if (currentSeasonQuery == null) {
            SeasonId initialSeason = new SeasonInitializationService(calendar, seasonStateRepository)
                .initializeIfMissing();
            return new CachedCurrentSeasonQuery(initialSeason);
        }
        calendar.requireSeason(currentSeasonQuery.currentSeason());
        return currentSeasonQuery;
    }

    private void install(RuntimeConfiguration configuration) {
        PluginCommand command = Objects.requireNonNull(
            getCommand("dynamicbiomes"),
            "Missing dynamicbiomes command metadata"
        );
        try {
            for (Listener listener : configuration.listeners()) {
                getServer().getPluginManager().registerEvents(listener, this);
            }
            command.setExecutor(configuration.command());
        } catch (RuntimeException exception) {
            configuration.listeners().forEach(HandlerList::unregisterAll);
            throw exception;
        }

        unregisterRuntime();
        activeListeners = configuration.listeners();
        currentSeasonQuery = configuration.seasonQuery();
        inspectionHud.useView(configuration.hudView());
    }

    private void unregisterRuntime() {
        activeListeners.forEach(HandlerList::unregisterAll);
        activeListeners = List.of();
    }

    @Override
    public void onDisable() {
        if (inspectionHud != null) {
            inspectionHud.stop();
            inspectionHud = null;
        }
        unregisterRuntime();
        if (stormClimate != null) {
            HandlerList.unregisterAll(stormClimate);
            stormClimate = null;
        }
        if (oreOriginRepository != null) {
            try {
                if (oreBreakCleanup != null) oreBreakCleanup.flushConfirmedBreaks();
            } finally {
                var result = oreOriginRepository.stop();
                if (result.pendingChanges() > 0 || result.workerAlive()) {
                    getLogger().severe(
                        "Ore origin shutdown left %d pending change groups (%d deferred removals). %s"
                            .formatted(result.pendingChanges(), result.deferredRemovals(),
                                result.latestFailure().orElse("SQLite writer reached the shutdown deadline."))
                    );
                }
                if (!result.workerAlive()) oreOriginRepository = null;
            }
        }
        oreBreakCleanup = null;
        originTracking = null;
        currentSeasonQuery = null;
        getLogger().info("Dynamic Biomes disabled.");
    }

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

    private record RuntimeConfiguration(
        DynamicBiomesCommandExecutor command,
        List<Listener> listeners,
        CachedCurrentSeasonQuery seasonQuery,
        PaperInspectionHud.View hudView
    ) {}
}
