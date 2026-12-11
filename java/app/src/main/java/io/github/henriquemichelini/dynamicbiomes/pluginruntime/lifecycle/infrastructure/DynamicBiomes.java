package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.application.AnimalBreedingService;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.infrastructure.PaperAnimalBreedingListener;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.drops.application.AnimalDropService;
import io.github.henriquemichelini.dynamicbiomes.animals.drops.infrastructure.PaperAnimalDropListener;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.infrastructure.PaperAnimalMapper;
import io.github.henriquemichelini.dynamicbiomes.animals.inspection.application.AnimalInspectionService;
import io.github.henriquemichelini.dynamicbiomes.animals.inspection.presentation.AnimalInspectDiagnostic;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.application.AnimalTemperatureStressService;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.infrastructure.PaperAnimalTemperatureListener;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.infrastructure.PaperStormClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.infrastructure.BukkitBiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.infrastructure.PaperTerrainClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.presentation.BiomeCommandExecutor;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropGrowthService;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropInspectionService;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure.PaperCropCatchUp;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure.PaperCropGrowthListener;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.presentation.CropGrowthInspectDiagnostic;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.infrastructure.PaperCropMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropEnvironmentalStateComposer;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropPerformanceService;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.application.CropYieldService;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldMultiplierCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldQuantityCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.infrastructure.PaperCropHarvestListener;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.application.OreDropService;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.application.OreInspectionService;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropMultiplierCalculator;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropQuantityCalculator;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.infrastructure.PaperOreBreakListener;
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
import io.github.henriquemichelini.dynamicbiomes.player.heatstress.application.PlayerHeatStressService;
import io.github.henriquemichelini.dynamicbiomes.player.heatstress.infrastructure.PaperPlayerHeatStress;
import io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure.GameplayConfigurationLoader.GameplayConfiguration;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application.CachedCurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application.SeasonAdvancementService;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.application.SeasonInitializationService;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCalendar;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonCycleSettings;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonStateRepository;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.infrastructure.PaperSeasonAdvancementListener;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.infrastructure.YamlSeasonStateRepository;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.presentation.SeasonCommandExecutor;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.application.TreeGrowthService;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Event;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.infrastructure.PaperTreeGrowthListener;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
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
    private Telemetry telemetry;
    private PaperStormClimate stormClimate;
    private PaperTerrainClimate terrainClimate;
    private PaperPlayerHeatStress playerHeatStress;
    private PaperCropCatchUp cropCatchUp;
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
            telemetry = new Telemetry(System::nanoTime, getLogger());
            inspectionHud = new PaperInspectionHud(this, inspectionTargets, telemetry);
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
            dataPath.resolve("ore-origins.sqlite"), dataPath.resolve("ore-origins.yml"), writerSettings, telemetry
        );
        originTracking = new OreOriginTrackingService(oreOriginRepository, telemetry);
        oreBreakCleanup = new PaperOreBreakCleanup(
            originTracking,
            getServer()::getCurrentTick,
            (task, delay) -> getServer().getScheduler().runTaskLater(this, task, delay)
        );
        stormClimate = new PaperStormClimate(new NamespacedKey(this, "storm-seed"), telemetry);
        terrainClimate = new PaperTerrainClimate(telemetry);
        playerHeatStress = new PaperPlayerHeatStress(getServer()::getOnlinePlayers, telemetry);
        GameplayConfiguration configuration = loadConfiguration(dataPath);
        SeasonId initialSeason = new SeasonInitializationService(
            configuration.cycleSettings().calendar(), seasonStateRepository
        ).initializeIfMissing();
        installConfiguration(configuration, new CachedCurrentSeasonQuery(initialSeason));
        getServer().getWorlds().forEach(stormClimate::initialize);
        getServer().getPluginManager().registerEvents(stormClimate, this);
        getServer().getPluginManager().registerEvents(terrainClimate, this);
        getServer().getPluginManager().registerEvents(playerHeatStress, this);
    }

    private boolean reloadConfiguration() {
        try {
            GameplayConfiguration configuration = loadConfiguration(getDataFolder().toPath());
            configuration.cycleSettings().calendar().requireSeason(currentSeasonQuery.currentSeason());
            installConfiguration(configuration, currentSeasonQuery);
            telemetry.info(Event.RELOAD_SUCCEEDED, "");
            return true;
        } catch (RuntimeException exception) {
            getLogger().log(Level.WARNING, "Could not reload DynamicBiomes configuration.", exception);
            return false;
        }
    }

    private GameplayConfiguration loadConfiguration(Path dataPath) {
        Registry<Biome> biomeRegistry = getServer().getRegistry(Biome.class);
        return new GameplayConfigurationLoader().load(dataPath, biome -> {
            if (biomeRegistry == null) return true;
            NamespacedKey key = NamespacedKey.fromString(biome.value());
            return key != null && biomeRegistry.get(key) != null;
        });
    }

    private void installConfiguration(GameplayConfiguration configuration, CachedCurrentSeasonQuery seasonQuery) {
        install(buildRuntime(configuration, seasonQuery));
        telemetry.configure(configuration.telemetry().enabled(), configuration.telemetry().calculationLogs());
        configuration.warnings().forEach(getLogger()::warning);
    }

    private RuntimeConfiguration buildRuntime(
        GameplayConfiguration configuration,
        CachedCurrentSeasonQuery seasonQuery
    ) {
        SeasonCycleSettings cycleSettings = configuration.cycleSettings();
        SeasonCalendar seasonCalendar = cycleSettings.calendar();
        SeasonProfileProvider seasonProfileProvider = configuration.seasonProfiles();
        var biomeResolver = new BukkitBiomeResolver(
            getServer(), configuration.biomeProfiles(), stormClimate, terrainClimate, telemetry
        );
        SeasonAdvancementService seasonAdvancement = new SeasonAdvancementService(
            seasonCalendar,
            seasonStateRepository,
            seasonQuery,
            telemetry
        );
        OreDropService oreDropService = new OreDropService(
            originTracking,
            biomeResolver,
            configuration.oreDropPolicies(),
            seasonQuery,
            new OreDropMultiplierCalculator(Math::random),
            new OreDropQuantityCalculator(Math::random),
            telemetry
        );

        CropPerformanceService cropPerformanceService = new CropPerformanceService(
            seasonProfileProvider,
            new CropEnvironmentalStateComposer(),
            configuration.cropPerformanceProfiles(),
            new CropPerformanceCalculator(),
            telemetry
        );

        CropGrowthService cropGrowthService = new CropGrowthService(
            biomeResolver,
            configuration.cropGrowthPolicies(),
            seasonQuery,
            cropPerformanceService,
            telemetry
        );

        CropYieldService cropYieldService = new CropYieldService(
            biomeResolver,
            configuration.cropYieldPolicies(),
            seasonQuery,
            cropPerformanceService,
            new CropYieldMultiplierCalculator(Math::random),
            new CropYieldQuantityCalculator(Math::random),
            telemetry
        );

        AnimalClimateService animalClimate = new AnimalClimateService(biomeResolver, seasonProfileProvider, telemetry);
        var biomeCommand = new BiomeCommandExecutor(biomeResolver, seasonQuery, seasonProfileProvider, telemetry);
        var cropInspection = new CropGrowthInspectDiagnostic(new CropInspectionService(
            biomeResolver, configuration.cropGrowthPolicies(), seasonQuery,
            cropPerformanceService, configuration.cropYieldPolicies()
        ));
        var oreInspection = new OreInspectDiagnostic(
            new OreInspectionService(biomeResolver, configuration.oreDropPolicies(), originTracking)
        );
        var animalInspection = new AnimalInspectDiagnostic(
            new AnimalInspectionService(configuration.animalBreedingPolicies(), seasonQuery, animalClimate)
        );
        var blockDiagnostics = new BlockInspectionDiagnostics(List.of(
            new BlockInspectionDiagnostics.Diagnostic(
                PaperCropMaterialMapper::isSupportedCrop, cropInspection::inspect, cropInspection::hudSummary
            ),
            new BlockInspectionDiagnostics.Diagnostic(
                PaperOreMaterialMapper::isSupportedOre, oreInspection::inspect, oreInspection::hudSummary
            )
        ));
        var hudView = new PaperInspectionHud.View(
            player -> PaperInspectionHud.environmentTitle(seasonQuery.currentSeason().value(), player),
            blockDiagnostics,
            animalInspection::hudSummary
        );
        var settings = configuration.cropCatchUp();
        PaperCropCatchUp nextCatchUp = settings.enabled()
            ? new PaperCropCatchUp(getServer(), settings.maxActiveTicks(), seasonCalendar.seasons(), seasonQuery,
                biomeResolver::resolveCalmClimate, cropGrowthService, telemetry)
            : null;
        var oreDiagnostics = new OreOriginDiagnosticsCommandExecutor(oreOriginRepository::diagnostics);
        DynamicBiomesCommandExecutor command = new DynamicBiomesCommandExecutor(
            new SeasonCommandExecutor(seasonQuery, seasonAdvancement::setCurrentSeason, seasonCalendar.seasons()),
            biomeCommand,
            new DynamicBiomesInspectCommandExecutor(
                inspectionTargets, blockDiagnostics, animalInspection::inspect, telemetry
            ),
            new InspectionHudCommandExecutor(inspectionHud),
            (sender, invokedCommand, label, args) -> {
                oreDiagnostics.onCommand(sender, invokedCommand, label, args);
                sender.sendMessage(nextCatchUp == null
                    ? "Crop catch-up disabled, evaluated=0, advanced=0, skipped=0, queued=0"
                    : nextCatchUp.diagnostics());
                if (nextCatchUp != null) {
                    sender.sendMessage("Crop catch-up counts cover the time since startup or the last successful reload.");
                }
                TelemetryDiagnostics.report(sender, terrainClimate.diagnostics(), telemetry.snapshot(),
                    configuration.playerHeatStressEnabled(), cycleSettings.enabled());
                return true;
            },
            this::reloadConfiguration
        );

        List<Listener> listeners = new ArrayList<>(List.of(
            new PaperOrePlaceListener(originTracking),
            new PaperOreBreakListener(oreDropService, telemetry),
            new PaperOreRemovalListener(originTracking, oreBreakCleanup),
            new PaperOreMovementListener(originTracking),
            new PaperCropGrowthListener(cropGrowthService),
            new PaperCropHarvestListener(cropYieldService),
            new PaperTreeGrowthListener(
                new TreeGrowthService(biomeResolver, configuration.treeGrowthPolicies(), seasonQuery, telemetry)
            ),
            new PaperAnimalBreedingListener(
                new AnimalBreedingService(
                    configuration.animalBreedingPolicies(), seasonQuery, animalClimate, Math::random, telemetry
                ),
                task -> getServer().getScheduler().runTask(this, task)
            ),
            new PaperAnimalDropListener(new AnimalDropService(seasonQuery, animalClimate, Math::random), telemetry),
            new PaperAnimalTemperatureListener(
                getServer()::getWorlds,
                new AnimalTemperatureStressService(seasonQuery, animalClimate, Math::random, telemetry),
                telemetry
            )
        ));
        if (cycleSettings.enabled()) {
            listeners.add(new PaperSeasonAdvancementListener(seasonAdvancement, cycleSettings));
        }

        if (nextCatchUp != null) listeners.add(nextCatchUp);

        PlayerHeatStressService heatStressService = configuration.playerHeatStressEnabled()
            ? new PlayerHeatStressService(biomeResolver::resolvePlayerClimate, seasonQuery, seasonProfileProvider,
                telemetry)
            : null;
        return new RuntimeConfiguration(command, List.copyOf(listeners), seasonQuery, hudView, heatStressService, nextCatchUp);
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
        cropCatchUp = configuration.cropCatchUp();
        inspectionHud.useView(configuration.hudView());
        playerHeatStress.useService(configuration.heatStressService());
    }

    private void unregisterRuntime() {
        if (cropCatchUp != null) cropCatchUp.stop();
        cropCatchUp = null;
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
        if (terrainClimate != null) {
            HandlerList.unregisterAll(terrainClimate);
            terrainClimate = null;
        }
        if (playerHeatStress != null) {
            HandlerList.unregisterAll(playerHeatStress);
            playerHeatStress = null;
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
        if (telemetry != null) telemetry.configure(false, false);
        getLogger().info("Dynamic Biomes disabled.");
    }

    private record RuntimeConfiguration(
        DynamicBiomesCommandExecutor command,
        List<Listener> listeners,
        CachedCurrentSeasonQuery seasonQuery,
        PaperInspectionHud.View hudView,
        PlayerHeatStressService heatStressService,
        PaperCropCatchUp cropCatchUp
    ) {}
}
