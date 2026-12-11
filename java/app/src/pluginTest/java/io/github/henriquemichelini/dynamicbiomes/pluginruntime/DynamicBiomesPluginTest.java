package io.github.henriquemichelini.dynamicbiomes.pluginruntime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.destroystokyo.paper.event.server.ServerTickStartEvent;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.jar.JarFile;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import net.kyori.adventure.text.Component;
import org.bukkit.ExplosionResult;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.CommandResult;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.plugin.PluginManagerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DynamicBiomesPluginTest {
    private ServerMock server;
    private int tickNumber;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void loadsEnablesAndDisablesThePackagedPlugin() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);

        assertTrue(plugin.isEnabled());
        assertEquals(
            "io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure.DynamicBiomes",
            plugin.getClass().getName()
        );

        server.getPluginManager().disablePlugin(plugin);

        assertFalse(plugin.isEnabled());
    }

    @Test
    void packagedPluginKeepsItsExactLifecycleLogMessages() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        MessageRecordingHandler handler = new MessageRecordingHandler();
        plugin.getLogger().addHandler(handler);

        server.getPluginManager().enablePlugin(plugin);
        plugin.onDisable();

        assertEquals(
            List.of("Dynamic Biomes enabled.", "Dynamic Biomes disabled."),
            handler.messages
        );
    }

    @Test
    void packagedPluginKeepsItsResourceContract() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));

        try (JarFile pluginJar = new JarFile(System.getProperty("dynamicBiomes.pluginJar"))) {
            assertNotNull(pluginJar.getEntry("plugin.yml"));
            assertNotNull(pluginJar.getEntry("config.yml"));
            assertNotNull(pluginJar.getEntry("ore-drops.yml"));
            assertNotNull(pluginJar.getEntry("crop-growth.yml"));
            assertNotNull(pluginJar.getEntry("crop-yields.yml"));
            assertNotNull(pluginJar.getEntry("crop-profiles.yml"));
            assertNotNull(pluginJar.getEntry("biome-profiles.yml"));
            assertNotNull(pluginJar.getEntry("season-profiles.yml"));
            assertNotNull(pluginJar.getEntry("season-cycle.yml"));
            assertNotNull(pluginJar.getEntry("tree-growth.yml"));
            assertNotNull(pluginJar.getEntry("animal-breeding.yml"));
            assertNull(pluginJar.getEntry("biomes.yml"));
            assertEquals(System.getProperty("dynamicBiomes.pluginVersion"), plugin.getPluginMeta().getVersion());
            assertEquals(
                "io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure.DynamicBiomes",
                plugin.getPluginMeta().getMainClass()
            );
        }
    }

    @Test
    void installsThePackagedDefaultsByteForByteAndReloadsThem() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);

        assertTrue(plugin.isEnabled());
        Path dataFolder = plugin.getDataFolder().toPath();
        Map<String, byte[]> expectedBytes = new LinkedHashMap<>();
        for (String file : List.of(
            "config.yml", "ore-drops.yml", "crop-growth.yml", "crop-yields.yml", "crop-profiles.yml",
            "biome-profiles.yml", "season-profiles.yml", "season-cycle.yml", "tree-growth.yml", "animal-breeding.yml"
        )) {
            try (var resource = plugin.getResource(file)) {
                assertNotNull(resource, file);
                expectedBytes.put(file, resource.readAllBytes());
            }
        }
        assertConfigBytes(dataFolder, expectedBytes);

        assertEquals("DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage());
        assertConfigBytes(dataFolder, expectedBytes);
    }

    @Test
    void startupPreservesExistingBiomeProfilesAndRestoresTheBundleWhenMissing() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path dataFolder = plugin.getDataFolder().toPath();
        Files.createDirectories(dataFolder);
        Path profiles = dataFolder.resolve("biome-profiles.yml");
        String existing = """
            profiles:
              minecraft:forest:
                climate: {humidity: 0.45, temperature: 0.55}
                fertility: 0.60
            """;
        Files.writeString(profiles, existing);

        server.getPluginManager().enablePlugin(plugin);
        assertEquals(existing, Files.readString(profiles));

        server.getPluginManager().disablePlugin(plugin);
        Files.delete(profiles);
        server.getPluginManager().enablePlugin(plugin);
        try (var bundled = plugin.getResource("biome-profiles.yml")) {
            assertNotNull(bundled);
            assertArrayEquals(bundled.readAllBytes(), Files.readAllBytes(profiles));
        }
    }

    @Test
    void startupPreservesExistingOreDropsAndInstallsTheBundleWhenMissing() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path dataFolder = plugin.getDataFolder().toPath();
        Files.createDirectories(dataFolder);
        Path oreDrops = dataFolder.resolve("ore-drops.yml");
        byte[] existing = """
            # Customized server rules
            minecraft:forest:
              ores:
                minecraft:iron_ore:
                  min: 1.35
                  max: 1.6
            """.getBytes(StandardCharsets.UTF_8);
        Files.write(oreDrops, existing);

        server.getPluginManager().enablePlugin(plugin);
        assertTrue(plugin.isEnabled());
        assertArrayEquals(existing, Files.readAllBytes(oreDrops));

        server.getPluginManager().disablePlugin(plugin);
        Files.delete(oreDrops);
        server.getPluginManager().enablePlugin(plugin);
        assertTrue(plugin.isEnabled());
        try (var bundled = plugin.getResource("ore-drops.yml")) {
            assertNotNull(bundled);
            assertArrayEquals(bundled.readAllBytes(), Files.readAllBytes(oreDrops));
        }
    }

    @Test
    void startupAndReloadPreserveExistingGameplayYamlBytes() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path dataFolder = plugin.getDataFolder().toPath();
        Files.createDirectories(dataFolder);
        Map<String, String> configs = new LinkedHashMap<>(Map.of(
            "biome-profiles.yml", """
                profiles:
                  minecraft:forest:
                    climate: {humidity: 0.46, temperature: 0.54}
                    fertility: 0.63
                """,
            "ore-drops.yml", """
                minecraft:forest:
                  ores:
                    minecraft:iron_ore:
                      min: 1.25
                      max: 1.5
                      seasonal-adjustments:
                        minecraft:winter: {multiplier-factor: 0.5}
                """,
            "crop-growth.yml", """
                biomes:
                  minecraft:forest:
                    wheat: {growth-chance: 0.4}
                """,
            "crop-yields.yml", """
                minecraft:forest:
                  crops:
                    wheat: {multiplier: {min: 0.5, max: 0.75}}
                """,
            "animal-breeding.yml", "cow: {minecraft:winter: 0.5}\n"
        ));
        for (String file : List.of("crop-profiles.yml", "season-profiles.yml", "season-cycle.yml", "tree-growth.yml")) {
            try (var resource = plugin.getResource(file)) {
                assertNotNull(resource, file);
                configs.put(file, new String(resource.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        Map<String, byte[]> expectedBytes = new LinkedHashMap<>();
        for (var entry : configs.entrySet()) {
            byte[] bytes = ("# Server settings – preserve this comment\n" + entry.getValue())
                .replace("\n", "\r\n").getBytes(StandardCharsets.UTF_8);
            expectedBytes.put(entry.getKey(), bytes);
            Files.write(dataFolder.resolve(entry.getKey()), bytes);
        }

        server.getPluginManager().enablePlugin(plugin);
        assertTrue(plugin.isEnabled());
        assertConfigBytes(dataFolder, expectedBytes);

        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        assertConfigBytes(dataFolder, expectedBytes);
    }

    @Test
    void inspectReportsInheritedOreRulesAfterReloadAndKeepsThemAfterFailure() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path dataFolder = plugin.getDataFolder().toPath();
        Files.createDirectories(dataFolder);
        Path oreDrops = dataFolder.resolve("ore-drops.yml");
        Files.writeString(oreDrops, """
            minecraft:forest:
              ores:
                minecraft:iron_ore: {min: 1.25, max: 1.5}
            """);
        server.getPluginManager().enablePlugin(plugin);
        assertTrue(plugin.isEnabled());

        InspectWorld world = inspectWorld();
        Block target = world.getBlockAt(0, 64, 0);
        target.setType(Material.IRON_ORE);
        world.setBiome(0, 64, 0, Biome.PLAINS);
        PlayerMock inspector = inspector(world, target);

        assertOreInspection(inspector, "unsupported");
        String canonical = """
            # Shared server policy
            defaults:
              multiplier:
                min: 1.0
                max: 1.0
            biomes:
              minecraft:plains: {}
            """;
        byte[] valid = canonical.getBytes(StandardCharsets.UTF_8);
        Files.write(oreDrops, valid);
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        assertArrayEquals(valid, Files.readAllBytes(oreDrops));
        assertOreInspection(inspector, "supported");
        List<Listener> activeListeners = listenersFor(plugin);

        byte[] mixed = (canonical + """
            minecraft:forest:
              ores:
                minecraft:iron_ore: {min: 1.25, max: 1.5}
            """).getBytes(StandardCharsets.UTF_8);
        Files.write(oreDrops, mixed);
        assertEquals(
            "DynamicBiomes reload failed. See the server log for details.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        assertArrayEquals(mixed, Files.readAllBytes(oreDrops));
        assertEquals(activeListeners, listenersFor(plugin));
        assertOreInspection(inspector, "supported");
    }

    @Test
    void animalInspectionUsesTheLastValidReloadedConfiguration() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        assertTrue(plugin.isEnabled());

        InspectWorld world = inspectWorld();
        Location animalLocation = new Location(world, 0.5, world.getSeaLevel(), 2.5);
        world.setBiome(0, world.getSeaLevel(), 2, Biome.PLAINS);
        world.animal = world.spawnEntity(animalLocation, EntityType.COW);
        PlayerMock inspector = inspector(world, null);

        List<String> initial = inspectionReport(inspector);
        assertTrue(initial.contains("Target animal: COW"));
        assertTrue(initial.contains("Current biome: minecraft:plains"));
        assertTrue(initial.contains("Current season: minecraft:spring"));
        assertTrue(initial.contains("Base breeding chance: 100.00%"));

        Path breeding = plugin.getDataFolder().toPath().resolve("animal-breeding.yml");
        Files.writeString(breeding, "cow: {minecraft:spring: 0.4}\n");
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        List<String> reloaded = inspectionReport(inspector);
        assertTrue(reloaded.contains("Base breeding chance: 40.00%"));
        assertTrue(reloaded.contains("Effective breeding chance (eligible attempt): 58.00%"));

        Files.writeString(breeding, "cow: {minecraft:spring: 0.1}\npig: {minecraft:spring: 1.1}\n");
        assertEquals(
            "DynamicBiomes reload failed. See the server log for details.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        assertEquals(reloaded, inspectionReport(inspector));
    }

    @Test
    void exposedStormClimateMatchesCropInspectionAndSurvivesReload() {
        InspectWorld world = inspectWorld();
        world.setEnvironment(World.Environment.CUSTOM);
        int y = 100;
        Block crop = world.getBlockAt(0, y, 2);
        crop.setType(Material.WHEAT);
        world.setBiome(0, y, 2, Biome.DESERT);
        PlayerMock inspector = inspector(world, crop);
        inspector.teleport(new Location(world, 0.5, y, 2.5));
        world.loadChunk(0, 0);

        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        List<String> clear = biomeReport(inspector);
        assertEquals(0.7745, reading(clear, "Effective temperature: "), 0.001);
        assertEquals(0.26, reading(clear, "Effective humidity: "), 0.005);
        assertFalse(clear.stream().anyMatch(line -> line.startsWith("Local storm")));

        world.setStorm(true);
        List<String> storm = biomeReport(inspector);
        double temperature = reading(storm, "Effective temperature: ");
        double humidity = reading(storm, "Effective humidity: ");
        assertTrue(temperature >= 0.6245 && temperature <= 0.7045);
        assertTrue(humidity >= 0.36 && humidity <= 0.46);
        double intensity = reading(storm, "Local storm intensity: ");
        assertTrue(intensity >= 0 && intensity <= 1);
        List<String> cropReport = inspectionReport(inspector);
        assertEquals(temperature, reading(cropReport, "Crop environmental temperature: actual="), 1e-12);
        assertEquals(humidity, reading(cropReport, "Crop environmental humidity: actual="), 1e-12);
        double rainStrength = reading(cropReport, "Crop environmental rain strength: actual=");
        assertTrue(rainStrength >= 0.60 && rainStrength <= 0.90);
        world.animal = world.spawnEntity(new Location(world, 0.5, y, 2.5), EntityType.COW);
        List<String> animalReport = inspectionReport(inspector);
        assertEquals(temperature, reading(animalReport, "Effective temperature: "), 0.005);
        assertEquals(humidity, reading(animalReport, "Effective humidity: "), 0.005);
        world.animal = null;

        world.getBlockAt(0, y + 1, 2).setType(Material.GLASS);
        List<String> sheltered = biomeReport(inspector);
        assertEquals(0.7745, reading(sheltered, "Effective temperature: "), 0.001);
        assertEquals(0.26, reading(sheltered, "Effective humidity: "), 0.005);
        assertTrue(sheltered.contains("Local storm effect: none"));
        assertEquals(0.50, reading(inspectionReport(inspector), "Crop environmental rain strength: actual="));
        world.getBlockAt(0, y + 1, 2).setType(Material.AIR);

        assertEquals("DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage());
        List<String> reloaded = biomeReport(inspector);
        assertEquals(temperature, reading(reloaded, "Effective temperature: "));
        assertEquals(humidity, reading(reloaded, "Effective humidity: "));
    }

    @Test
    void activeStormReusesWorldDataAndCancelledTransitionsKeepItIntact() {
        InspectWorld world = inspectWorld();
        world.setStorm(true);
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        NamespacedKey seed = new NamespacedKey(plugin, "storm-seed");
        var worldData = world.getPersistentDataContainer();
        worldData.set(seed, PersistentDataType.LONG, 42L);
        server.getPluginManager().enablePlugin(plugin);

        assertEquals(42L, worldData.get(seed, PersistentDataType.LONG));
        world.setThundering(true);
        assertEquals(42L, worldData.get(seed, PersistentDataType.LONG));
        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
        assertEquals(42L, worldData.get(seed, PersistentDataType.LONG));

        Listener cancelWeather = new Listener() {};
        server.getPluginManager().registerEvent(
            WeatherChangeEvent.class, cancelWeather, EventPriority.HIGH,
            (listener, event) -> ((WeatherChangeEvent) event).setCancelled(true), plugin
        );
        world.setStorm(false);
        assertTrue(world.hasStorm());
        assertEquals(42L, worldData.get(seed, PersistentDataType.LONG));
        HandlerList.unregisterAll(cancelWeather);

        world.setStorm(false);
        assertNull(worldData.get(seed, PersistentDataType.LONG));
        server.getPluginManager().registerEvent(
            WeatherChangeEvent.class, cancelWeather, EventPriority.HIGH,
            (listener, event) -> ((WeatherChangeEvent) event).setCancelled(true), plugin
        );
        world.setStorm(true);
        assertFalse(world.hasStorm());
        assertNull(worldData.get(seed, PersistentDataType.LONG));
        HandlerList.unregisterAll(cancelWeather);

        world.setStorm(true);
        assertNotNull(worldData.get(seed, PersistentDataType.LONG));
    }

    @Test
    void heatWarningUsesLegacyDefaultAndReloadPreservesOrClearsExposureAtomically() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path data = plugin.getDataFolder().toPath();
        Files.createDirectories(data);
        Path config = data.resolve("config.yml");
        Files.writeString(config, "ore-origin-writer: {queue-capacity: 4096}\n");
        InspectWorld world = inspectWorld();
        int seaLevel = world.getSeaLevel();
        world.setBiome(0, seaLevel, 2, Biome.JUNGLE);
        PlayerMock player = server.addPlayer();
        player.teleport(new Location(world, 0.5, seaLevel, 2.5));
        server.getPluginManager().enablePlugin(plugin);

        performHeatChecks(4);
        assertNull(player.nextActionBar());
        Files.writeString(config, "player-heat-stress: {enabled: 'false'}\n");
        assertEquals("DynamicBiomes reload failed. See the server log for details.",
            server.executeConsole("db", "reload").getSender().nextMessage());
        performHeatChecks(1);
        assertNotNull(player.nextActionBar());
        performHeatChecks(4);

        Files.writeString(config, "player-heat-stress: {enabled: false}\n");
        assertEquals("DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage());
        performHeatChecks(15);
        assertNull(player.nextActionBar());

        Files.writeString(config, "player-heat-stress: {enabled: true}\n");
        assertEquals("DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage());
        performHeatChecks(4);
        assertNull(player.nextActionBar());
        performHeatChecks(1);
        assertNotNull(player.nextActionBar());
    }

    private void performHeatChecks(int checks) {
        for (int i = 0; i < checks * 20; i++) {
            server.getPluginManager().callEvent(new ServerTickEndEvent(++tickNumber, 0.0, 0L));
        }
    }

    private List<String> biomeReport(PlayerMock inspector) {
        assertTrue(server.execute("db", inspector, "biome").hasSucceeded());
        List<String> report = new ArrayList<>();
        for (String line; (line = inspector.nextMessage()) != null;) {
            report.add(line);
        }
        return report;
    }

    private static double reading(List<String> report, String prefix) {
        return report.stream().filter(line -> line.startsWith(prefix)).findFirst()
            .map(line -> Double.parseDouble(line.substring(prefix.length()).split(",", 2)[0]))
            .orElseThrow(() -> new AssertionError("Missing " + prefix + "in " + report));
    }

    @Test
    void packagedInspectCommandStillReportsEachSupportedCrop() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        InspectWorld world = inspectWorld();
        Block block = world.getBlockAt(0, 64, 2);
        world.setBiome(0, 64, 2, Biome.PLAINS);
        PlayerMock inspector = inspector(world, block);

        Map<Material, String> crops = Map.of(
            Material.WHEAT, "Wheat", Material.CARROTS, "Carrot",
            Material.POTATOES, "Potato", Material.BEETROOTS, "Beetroot"
        );
        crops.forEach((material, crop) -> {
            block.setType(material);
            List<String> report = inspectionReport(inspector);
            assertEquals("Target block: " + material, report.getFirst());
            assertTrue(report.contains(crop + " growth policy: supported"));
            assertTrue(report.contains(crop + " yield policy: supported"));
        });
    }

    @Test
    void packagedCropGrowthSupportsTheAdditionalCropsAndReloadsOverrides() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        InspectWorld world = inspectWorld();
        Block block = world.getBlockAt(0, 64, 2);
        world.setBiome(0, 64, 2, Biome.PLAINS);
        PlayerMock inspector = inspector(world, block);

        Map<Material, String> crops = Map.of(
            Material.COCOA, "Cocoa", Material.SWEET_BERRY_BUSH, "Sweet berry bush",
            Material.MELON_STEM, "Melon stem", Material.PUMPKIN_STEM, "Pumpkin stem",
            Material.NETHER_WART, "Nether wart"
        );
        crops.forEach((material, crop) -> {
            block.setType(material);
            List<String> report = inspectionReport(inspector);
            assertTrue(report.contains(crop + " growth policy: supported"), report::toString);
            String yieldStatus = material == Material.MELON_STEM || material == Material.PUMPKIN_STEM
                ? "unsupported" : "supported";
            assertTrue(report.contains(crop + " yield policy: " + yieldStatus), report::toString);
        });

        Path growth = plugin.getDataFolder().toPath().resolve("crop-growth.yml");
        Files.writeString(growth, "crops: {cocoa: {growth-chance: 0.0}}\n");
        assertEquals("DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage());
        block.setType(Material.COCOA);
        assertTrue(inspectionReport(inspector).contains("Effective cocoa chance to advance at least one stage: 0.0"));
    }

    @Test
    void packagedHarvestUsesReloadedRulesForFruitBreaksAndBerryPicking() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        InspectWorld world = inspectWorld();
        Block target = world.getBlockAt(0, 64, 2);
        world.setBiome(0, 64, 2, Biome.PLAINS);
        PlayerMock player = inspector(world, target);

        for (var entry : Map.of(Material.MELON, "Melon", Material.PUMPKIN, "Pumpkin").entrySet()) {
            target.setType(entry.getKey());
            List<String> report = inspectionReport(player);
            assertTrue(report.contains(entry.getValue() + " yield policy: supported"), report::toString);
        }

        Files.writeString(plugin.getDataFolder().toPath().resolve("crop-yields.yml"), """
            crops:
              melon: {multiplier: {min: 0.0, max: 0.0}}
              pumpkin: {multiplier: {min: 0.0, max: 0.0}}
              sweet_berry_bush: {multiplier: {min: 0.0, max: 0.0}}
            """);
        assertEquals("DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage());

        for (var entry : Map.of(Material.MELON, Material.MELON_SLICE, Material.PUMPKIN, Material.PUMPKIN).entrySet()) {
            target.setType(entry.getKey());
            var source = new ItemStack(entry.getValue());
            var drop = paperEventProxy(org.bukkit.entity.Item.class, Map.of("getItemStack", source));
            var event = new BlockDropItemEvent(target, target.getState(), player, new ArrayList<>(List.of(drop)));
            server.getPluginManager().callEvent(event);
            assertTrue(event.getItems().isEmpty(), () -> "Kept produce for " + entry.getKey());
        }

        Ageable berryAge = paperEventProxy(Ageable.class, Map.of("getAge", 2, "getMaximumAge", 3));
        Block berryBush = paperEventProxy(Block.class, Map.of("getType", Material.SWEET_BERRY_BUSH,
            "getWorld", world, "getX", 0, "getY", 64, "getZ", 2, "getBlockData", berryAge));
        var berries = new ItemStack(Material.SWEET_BERRIES, 2);
        var otherDrop = new ItemStack(Material.STICK);
        var picked = new PlayerHarvestBlockEvent(player, berryBush, EquipmentSlot.HAND,
            new ArrayList<>(List.of(berries, otherDrop)));
        server.getPluginManager().callEvent(picked);
        assertFalse(picked.isCancelled());
        assertEquals(List.of(otherDrop), picked.getItemsHarvested());
    }

    private List<String> inspectionReport(PlayerMock inspector) {
        assertTrue(server.execute("db", inspector, "inspect").hasSucceeded());
        List<String> report = new ArrayList<>();
        for (String line; (line = inspector.nextMessage()) != null;) {
            report.add(line);
        }
        return report;
    }

    @Test
    void hudSpreadsSessionsAcrossFourTicksAndKeepsEachSessionOnItsPhase() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        InspectWorld world = inspectWorld();
        world.setBiome(0, 64, 0, Biome.PLAINS);
        List<List<Integer>> samples = new ArrayList<>();
        List<PlayerMock> players = new ArrayList<>();
        AtomicInteger tick = new AtomicInteger();
        for (int i = 0; i < 8; i++) {
            List<Integer> playerSamples = new ArrayList<>();
            samples.add(playerSamples);
            PlayerMock player = inspector(world, null, "Inspector" + i, () -> playerSamples.add(tick.get()));
            players.add(player);
            server.addPlayer(player);
            player.teleport(new Location(world, 0.5, 64, 0.5));
            assertTrue(server.execute("db", player, "hud", "on").hasSucceeded());
        }
        assertTrue(server.execute("db", players.getFirst(), "hud", "on").hasSucceeded());
        assertEquals(1, players.getFirst().getBossBars().size());

        for (int i = 1; i <= 12; i++) {
            tick.set(i);
            server.getScheduler().performOneTick();
        }

        int[] sessionsPerPhase = new int[4];
        for (List<Integer> playerSamples : samples) {
            int first = playerSamples.getFirst();
            sessionsPerPhase[first - 1]++;
            assertEquals(List.of(first, first + 4, first + 8), playerSamples);
        }
        assertArrayEquals(new int[] {2, 2, 2, 2}, sessionsPerPhase);

        assertTrue(server.execute("db", players.getFirst(), "hud", "off").hasSucceeded());
        assertTrue(players.getFirst().getBossBars().isEmpty());
        server.getScheduler().performTicks(4);
        assertEquals(3, samples.getFirst().size());
        samples.subList(1, samples.size()).forEach(playerSamples -> assertEquals(4, playerSamples.size()));

        List<Integer> sampleCounts = samples.stream().map(List::size).toList();
        server.getPluginManager().disablePlugin(plugin);
        players.forEach(player -> assertTrue(player.getBossBars().isEmpty()));
        server.getScheduler().performTicks(4);
        assertEquals(sampleCounts, samples.stream().map(List::size).toList());
    }

    @Test
    void hudOptInDebouncesTargetsAndKeepsItsBarAcrossReloads() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        InspectWorld world = inspectWorld();
        world.setBiome(0, 64, 0, Biome.PLAINS);
        Block target = world.getBlockAt(0, 64, 2);
        target.setType(Material.IRON_ORE);
        world.setBiome(0, 64, 2, Biome.PLAINS);
        PlayerMock player = inspector(world, target);
        server.addPlayer(player);
        player.teleport(new Location(world, 0.5, 64, 0.5));
        server.getPluginManager().enablePlugin(plugin);

        server.getScheduler().performTicks(8);
        assertTrue(player.getBossBars().isEmpty());
        var command = server.getPluginCommand("dynamicbiomes");
        assertEquals(List.of("hud"), command.tabComplete(player, "db", new String[] { "h" }));
        assertEquals(List.of("on", "off"), command.tabComplete(player, "db", new String[] { "hud", "" }));
        assertEquals("This command can only be used by a player.",
            server.executeConsole("db", "hud", "on").getSender().nextMessage());
        server.execute("db", player, "hud");
        assertEquals("DynamicBiomes HUD is off. Use /db hud on or /db hud off.", player.nextMessage());
        server.execute("db", player, "hud", "on");
        assertEquals("DynamicBiomes HUD enabled.", player.nextMessage());
        var bar = player.getBossBars().iterator().next();
        assertEquals(Component.text("Spring · Plains"), bar.name());
        server.getScheduler().performTicks(4);
        assertEquals(Component.text("Spring · Plains"), bar.name());
        server.getScheduler().performTicks(4);
        assertEquals(oreHud("Biome drops eligible"), bar.name());

        server.getPluginManager().callEvent(new BlockPlaceEvent(
            target, null, null, null, player, true, EquipmentSlot.HAND
        ));
        server.getScheduler().performTicks(4);
        assertEquals(oreHud("Player-placed · Vanilla drops"), bar.name());
        Block natural = world.getBlockAt(0, 64, 3);
        natural.setType(Material.IRON_ORE);
        world.setBiome(0, 64, 3, Biome.PLAINS);
        world.target = natural;
        server.getScheduler().performTicks(4);
        assertEquals(Component.text("Spring · Plains"), bar.name());
        server.getScheduler().performTicks(4);
        assertEquals(oreHud("Biome drops eligible"), bar.name());

        Path oreDrops = plugin.getDataFolder().toPath().resolve("ore-drops.yml");
        Files.writeString(oreDrops, "minecraft:forest:\n  ores:\n    minecraft:iron_ore: {min: 1.0, max: 1.0}\n");
        assertEquals("DynamicBiomes configuration reloaded.", server.executeConsole("db", "reload").getSender().nextMessage());
        server.getScheduler().performTicks(4);
        assertEquals(oreHud("Vanilla drops"), bar.name());

        Files.writeString(oreDrops, "unknown-field: true\n");
        assertEquals("DynamicBiomes reload failed. See the server log for details.",
            server.executeConsole("db", "reload").getSender().nextMessage());
        server.getScheduler().performTicks(4);
        assertEquals(oreHud("Vanilla drops"), bar.name());
        assertEquals(java.util.Set.of(bar), player.getBossBars());

        server.getPluginManager().callEvent(new PlayerChangedWorldEvent(player, world));
        assertEquals(Component.text("Spring · Plains"), bar.name());
        server.getPluginManager().callEvent(new PlayerQuitEvent(
            player, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED
        ));
        assertTrue(player.getBossBars().isEmpty());
        server.getPluginManager().callEvent(new PlayerJoinEvent(player, Component.empty()));
        assertEquals(1, player.getBossBars().size());

        server.getPluginManager().disablePlugin(plugin);
        assertTrue(player.getBossBars().isEmpty());
        Files.delete(oreDrops);
        server.getPluginManager().enablePlugin(plugin);
        assertEquals(1, player.getBossBars().size());
        server.execute("db", player, "hud", "off");
        assertEquals("DynamicBiomes HUD disabled.", player.nextMessage());
        assertTrue(player.getBossBars().isEmpty());
        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
        assertTrue(player.getBossBars().isEmpty());
    }

    @Test
    void idleHudReadsBiomeIdentityWithOrWithoutAProfileAndSkipsWeather() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        InspectWorld world = inspectWorld();
        world.setBiome(0, 64, 0, Biome.PLAINS);
        PlayerMock player = inspector(world, null);
        server.addPlayer(player);
        player.teleport(new Location(world, 0.5, 64, 0.5));
        world.rejectWeatherReads = true;

        assertTrue(server.execute("db", player, "hud", "on").hasSucceeded());
        var bar = player.getBossBars().iterator().next();
        assertEquals(Component.text("Spring · Plains"), bar.name());

        world.setBiome(0, 64, 0, Biome.NETHER_WASTES);
        server.getScheduler().performTicks(4);
        assertEquals(Component.text("Spring · Nether Wastes"), bar.name());
    }

    private static Component oreHud(String status) {
        return Component.translatable(Material.IRON_ORE.translationKey()).append(Component.text(" · " + status));
    }

    @Test
    void hudUsesTargetClimateAndReportsCropGrowthAndYieldIndependently() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        InspectWorld world = inspectWorld();
        world.setBiome(0, 64, 0, Biome.PLAINS);
        world.setBiome(0, 64, 2, Biome.SNOWY_PLAINS);
        AtomicInteger cropAge = new AtomicInteger(2);
        Ageable cropData = paperEventProxy(Ageable.class, Map.of("getAge", (Supplier<Integer>) cropAge::get,
            "getMaximumAge", 7));
        Block crop = paperEventProxy(Block.class, Map.of(
            "getType", Material.WHEAT, "getWorld", world, "getX", 0, "getY", 64, "getZ", 2,
            "getBlockData", cropData
        ));
        PlayerMock player = inspector(world, crop);
        server.addPlayer(player);
        player.teleport(new Location(world, 0.5, 64, 0.5));

        Path data = plugin.getDataFolder().toPath();
        Files.writeString(data.resolve("crop-growth.yml"), "crops: {}\n");
        Files.writeString(data.resolve("crop-yields.yml"), "crops: {wheat: {multiplier: {min: 0.0, max: 0.0}}}\n");
        assertEquals("DynamicBiomes configuration reloaded.", server.executeConsole("db", "reload").getSender().nextMessage());
        server.execute("db", player, "hud", "on");
        player.nextMessage();
        var bar = player.getBossBars().iterator().next();
        server.getScheduler().performTicks(8);
        assertEquals(wheatHud("Growing · Vanilla growth"), bar.name());
        assertTrue(inspectionReport(player).contains("Current biome: minecraft:snowy_plains"));

        cropAge.set(7);
        server.getScheduler().performTicks(4);
        assertEquals(wheatHud("Ready · Yield ×0.00"), bar.name());

        Files.writeString(data.resolve("crop-yields.yml"), "crops: {}\n");
        assertEquals("DynamicBiomes configuration reloaded.", server.executeConsole("db", "reload").getSender().nextMessage());
        server.getScheduler().performTicks(4);
        assertEquals(wheatHud("Ready · Vanilla yield"), bar.name());

        assertEquals("Current season: minecraft:winter",
            server.executeConsole("db", "season", "set", "minecraft:winter").getSender().nextMessage());
        world.setBiome(0, 64, 2, Biome.SNOWY_SLOPES);
        world.animal = world.spawnEntity(new Location(world, 0.5, 64, 2.5), EntityType.COW);
        server.getScheduler().performTicks(4);
        assertEquals(Component.text("Winter · Plains"), bar.name());
        server.getScheduler().performTicks(4);
        String breeding = inspectionReport(player).stream()
            .filter(line -> line.startsWith("Effective breeding chance (eligible attempt): "))
            .findFirst().orElseThrow().substring("Effective breeding chance (eligible attempt): ".length());
        assertEquals(Component.translatable(EntityType.COW.translationKey())
            .append(Component.text(" · Cold stress · " + breeding + " breeding chance")), bar.name());
    }

    @Test
    void hudLabelsMatureStemsAsGrowthOnly() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        InspectWorld world = inspectWorld();
        world.setBiome(0, 64, 0, Biome.PLAINS);
        world.setBiome(0, 64, 2, Biome.PLAINS);
        world.setBiome(0, 64, 3, Biome.PLAINS);
        Ageable mature = paperEventProxy(Ageable.class, Map.of("getAge", 7, "getMaximumAge", 7));
        Block melonStem = paperEventProxy(Block.class, Map.of(
            "getType", Material.MELON_STEM, "getWorld", world, "getX", 0, "getY", 64, "getZ", 2,
            "getBlockData", mature
        ));
        Block pumpkinStem = paperEventProxy(Block.class, Map.of(
            "getType", Material.PUMPKIN_STEM, "getWorld", world, "getX", 0, "getY", 64, "getZ", 3,
            "getBlockData", mature
        ));
        PlayerMock player = inspector(world, melonStem);
        server.addPlayer(player);
        player.teleport(new Location(world, 0.5, 64, 0.5));
        server.execute("db", player, "hud", "on");
        var bar = player.getBossBars().iterator().next();

        server.getScheduler().performTicks(8);
        assertEquals(Component.translatable(Material.MELON_STEM.translationKey())
            .append(Component.text(" · Mature · Growth only")), bar.name());

        world.target = pumpkinStem;
        server.getScheduler().performTicks(8);
        assertEquals(Component.translatable(Material.PUMPKIN_STEM.translationKey())
            .append(Component.text(" · Mature · Growth only")), bar.name());
    }

    private static Component wheatHud(String status) {
        return Component.translatable(Material.WHEAT.translationKey()).append(Component.text(" · " + status));
    }

    private InspectWorld inspectWorld() {
        InspectWorld world = new InspectWorld();
        world.setName("inspect-world");
        server.addWorld(world);
        world.loadChunk(0, 0);
        return world;
    }

    private PlayerMock inspector(InspectWorld world, Block block) {
        return inspector(world, block, "Inspector", () -> {});
    }

    private PlayerMock inspector(InspectWorld world, Block block, String name, Runnable onSample) {
        return new PlayerMock(server, name) {
            @Override
            public Location getEyeLocation() {
                return new Location(world, 0.5, 65, 0.5);
            }

            @Override
            public RayTraceResult rayTraceBlocks(double maxDistance, FluidCollisionMode fluidCollisionMode) {
                onSample.run();
                Block hit = world.target == null ? block : world.target;
                return hit == null ? null : new RayTraceResult(
                    getEyeLocation().toVector().add(new Vector(0, 0, 3)), hit, BlockFace.NORTH
                );
            }
        };
    }

    private static final class InspectWorld extends WorldMock {
        private Block target;
        private Entity animal;
        private boolean rejectWeatherReads;

        @Override
        public boolean hasStorm() {
            if (rejectWeatherReads) {
                throw new AssertionError("Reading biome identity should not sample storm conditions");
            }
            return super.hasStorm();
        }

        @Override
        public RayTraceResult rayTraceEntities(
            Location start, Vector direction, double maxDistance, double raySize, Predicate<? super Entity> filter
        ) {
            return animal != null && filter.test(animal)
                ? new RayTraceResult(start.toVector().add(direction.clone().multiply(2)), animal)
                : null;
        }
    }

    private static void assertConfigBytes(Path dataFolder, Map<String, byte[]> expected) throws IOException {
        for (var entry : expected.entrySet()) {
            assertArrayEquals(entry.getValue(), Files.readAllBytes(dataFolder.resolve(entry.getKey())), entry.getKey());
        }
    }

    private void assertOreInspection(PlayerMock inspector, String support) {
        assertTrue(server.execute("db", inspector, "inspect").hasSucceeded());
        assertEquals("Target block: IRON_ORE", inspector.nextMessage());
        assertEquals("Current biome: minecraft:plains", inspector.nextMessage());
        assertEquals("DynamicBiomes profile: supported", inspector.nextMessage());
        assertEquals("Ore drop policy: " + support, inspector.nextMessage());
        assertEquals("Ore origin: natural/untracked", inspector.nextMessage());
        assertEquals("Eligible for multiplier: " + (support.equals("supported") ? "yes" : "no"), inspector.nextMessage());
    }

    @Test
    void registersRuntimeListenersOnEnable() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);

        List<String> listenerClassNames = HandlerList.getRegisteredListeners(plugin)
            .stream()
            .map(registeredListener -> registeredListener.getListener().getClass().getName())
            .toList();

        assertTrue(listenerClassNames.contains(
            "io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure.PaperOrePlaceListener"
        ));
        assertTrue(listenerClassNames.contains(
            "io.github.henriquemichelini.dynamicbiomes.ore.drops.infrastructure.PaperOreBreakListener"
        ));
        assertTrue(listenerClassNames.contains(
            "io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure.PaperOreMovementListener"
        ));
        assertTrue(listenerClassNames.contains(
            "io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure.PaperCropGrowthListener"
        ));
        assertTrue(listenerClassNames.contains(
            "io.github.henriquemichelini.dynamicbiomes.crops.yield.infrastructure.PaperCropHarvestListener"
        ));
        assertTrue(listenerClassNames.contains(
            "io.github.henriquemichelini.dynamicbiomes.trees.growth.infrastructure.PaperTreeGrowthListener"
        ));
        assertTrue(listenerClassNames.contains(
            "io.github.henriquemichelini.dynamicbiomes.animals.breeding.infrastructure.PaperAnimalBreedingListener"
        ));
        assertTrue(listenerClassNames.contains(
            "io.github.henriquemichelini.dynamicbiomes.animals.drops.infrastructure.PaperAnimalDropListener"
        ));
        assertTrue(listenerClassNames.contains(
            "io.github.henriquemichelini.dynamicbiomes.animals.temperature.infrastructure.PaperAnimalTemperatureListener"
        ));
    }

    @Test
    void destructiveExplosionClearsOnlyTheOriginsInItsFinalBlockList() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        UUID worldId = UUID.fromString("fdab89dd-8aac-4be0-9c26-8752ae6ce85e");
        World world = paperEventProxy(World.class, Map.of("getUID", worldId));
        Block explodedOre = paperEventProxy(Block.class, Map.of(
            "getType", Material.IRON_ORE, "getWorld", world, "getX", 10, "getY", 64, "getZ", -20
        ));
        Path origins = plugin.getDataFolder().toPath().resolve("ore-origins.yml");
        Files.createDirectories(origins.getParent());
        String originalOrigins = """
            origins:
              - world: %1$s
                x: 10
                y: 64
                z: -20
                type: PLAYER_PLACED
              - world: %1$s
                x: 11
                y: 64
                z: -20
                type: PLAYER_PLACED
            """.formatted(worldId);
        Files.writeString(origins, originalOrigins);
        server.getPluginManager().enablePlugin(plugin);
        assertEquals(2, originDiagnostics().tracked());
        Entity entity = paperEventProxy(Entity.class, Map.of());
        Location location = new Location(world, 10, 64, -20);
        var cancelled = new EntityExplodeEvent(
            entity, location, List.of(explodedOre), 0.0f, ExplosionResult.DESTROY
        );
        cancelled.setCancelled(true);
        var triggerOnly = new EntityExplodeEvent(
            entity, location, List.of(explodedOre), 0.0f, ExplosionResult.TRIGGER_BLOCK
        );
        server.getPluginManager().callEvent(cancelled);
        server.getPluginManager().callEvent(triggerOnly);
        assertEquals(2, originDiagnostics().tracked());

        Block shelteredOre = oreBlock(11, () -> Material.IRON_ORE);
        var blast = new EntityExplodeEvent(
            entity, location, new ArrayList<>(List.of(explodedOre, shelteredOre)), 0.0f, ExplosionResult.DESTROY_WITH_DECAY
        );
        Listener protector = new Listener() {};
        server.getPluginManager().registerEvent(
            EntityExplodeEvent.class, protector, EventPriority.HIGHEST,
            (listener, event) -> ((EntityExplodeEvent) event).blockList().remove(1), plugin
        );
        server.getPluginManager().callEvent(blast);
        HandlerList.unregisterAll(protector);
        assertEquals(1, originDiagnostics().tracked());

        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
        assertEquals(1, originDiagnostics().tracked());
        server.getPluginManager().callEvent(new EntityExplodeEvent(
            entity, location, List.of(explodedOre), 0.0f, ExplosionResult.DESTROY
        ));
        assertEquals(1, originDiagnostics().tracked());
        assertEquals(originalOrigins, Files.readString(origins));
    }

    private static <T> T paperEventProxy(Class<T> type, Map<String, Object> returnValues) {
        return type.cast(Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] { type },
            (proxy, method, arguments) -> {
                Object value = returnValues.get(method.getName());
                return value instanceof Supplier<?> supplier ? supplier.get() : value;
            }
        ));
    }

    @Test
    void registersAndExecutesTheCurrentSeasonCommand() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);

        assertNotNull(server.getPluginCommand("dynamicbiomes"));

        CommandResult result = server.executeConsole("dynamicbiomes", "season");

        assertTrue(result.hasSucceeded());
        assertEquals(
            "Current season: minecraft:spring",
            result.getSender().nextMessage()
        );
    }

    @Test
    void diagnosticsAllowConsoleAndReportTheHydratedOriginCount() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        Path origins = plugin.getDataFolder().toPath().resolve("ore-origins.yml");
        Files.writeString(origins, "invalid ore origin data");

        CommandResult result = server.executeConsole("db", "diagnostics");
        assertTrue(result.hasSucceeded());
        var console = result.getSender();
        assertTrue(console.nextMessage().matches(
            "Ore-origin write measurement window: [0-9]+\\.[0-9]{3} s since plugin startup"
        ));
        assertEquals("Ore-origin batches: 0 attempts, 0 succeeded, 0 failed", console.nextMessage());
        assertEquals("Approximate p95 batch write duration: no data (no write attempts)", console.nextMessage());
        assertEquals("Tracked ore origins: 0", console.nextMessage());
        assertEquals("Pending ore-origin changes: 0 (0 deferred removals)", console.nextMessage());
        assertEquals("invalid ore origin data", Files.readString(origins));

        var permission = plugin.getPluginMeta().getPermissions().stream()
            .filter(entry -> entry.getName().equals("dynamicbiomes.admin.diagnostics"))
            .findFirst()
            .orElseThrow();
        assertEquals(PermissionDefault.OP, permission.getDefault());
    }

    @Test
    void diagnosticsKeepObservationsAcrossReloadAndRestartRestoresOrigins() throws InterruptedException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        callOrePlacement(10);
        assertEquals(new OriginDiagnostics(1, 1, 0), drainedOriginDiagnostics());

        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        assertEquals(new OriginDiagnostics(1, 1, 0), originDiagnostics());
        callOrePlacement(11);
        assertEquals(2, originDiagnostics().tracked());

        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
        assertEquals(new OriginDiagnostics(0, 2, 0), originDiagnostics());
    }

    @Test
    void breaksOnBothSidesOfReloadShareOneNextTickChange() throws InterruptedException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        callOrePlacement(10);
        callOrePlacement(11);
        int beforeBreaks = drainedOriginDiagnostics().successes();

        callOreBreak(10);
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        callOreBreak(11);
        assertEquals(new OriginDiagnostics(beforeBreaks, 2, 0), originDiagnostics());

        server.getScheduler().performOneTick();

        assertEquals(new OriginDiagnostics(beforeBreaks + 1, 0, 0), drainedOriginDiagnostics());
        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
        assertEquals(new OriginDiagnostics(0, 0, 0), originDiagnostics());
    }

    @Test
    void shutdownCollectsAnAcceptedBreakBeforeItsScheduledCleanup() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        callOrePlacement(10);
        callOreBreak(10);
        assertEquals(1, originDiagnostics().tracked());

        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);

        assertEquals(new OriginDiagnostics(0, 0, 0), originDiagnostics());
    }

    @Test
    void malformedLegacyOriginsDisableThePluginBeforeListenerRegistration() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        MessageRecordingHandler handler = new MessageRecordingHandler();
        plugin.getLogger().addHandler(handler);
        Path origins = plugin.getDataFolder().toPath().resolve("ore-origins.yml");
        Files.createDirectories(origins.getParent());
        Files.writeString(origins, "invalid ore origin data");

        server.getPluginManager().enablePlugin(plugin);

        assertFalse(plugin.isEnabled());
        assertTrue(HandlerList.getRegisteredListeners(plugin).isEmpty());
        assertTrue(handler.messages.contains("Could not start DynamicBiomes runtime."));
    }

    @Test
    void oreWriterReadsExistingConfigAtStartupAndKeepsItsCapacityOnReload() throws Exception {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path config = plugin.getDataFolder().toPath().resolve("config.yml");
        Files.createDirectories(config.getParent());
        String configured = "ore-origin-writer:\n  queue-capacity: 1\n";
        Files.writeString(config, configured);
        server.getPluginManager().enablePlugin(plugin);
        assertTrue(plugin.isEnabled());
        assertEquals(configured, Files.readString(config));

        assertTrue(placeNestedOre(plugin, 10).isCancelled());
        assertEquals(1, drainedOriginDiagnostics().tracked());

        Files.writeString(config, "ore-origin-writer:\n  queue-capacity: 2\n");
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        assertTrue(placeNestedOre(plugin, 20).isCancelled());
        assertEquals(2, drainedOriginDiagnostics().tracked());

        server.getPluginManager().disablePlugin(plugin);
        server.getPluginManager().enablePlugin(plugin);
        assertFalse(placeNestedOre(plugin, 30).isCancelled());
        assertEquals(4, drainedOriginDiagnostics().tracked());
    }

    @Test
    void invalidWriterConfigDisablesThePluginBeforeListenerRegistration() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path config = plugin.getDataFolder().toPath().resolve("config.yml");
        Files.createDirectories(config.getParent());
        Files.writeString(config, "ore-origin-writer:\n  batch-size: 0\n");

        server.getPluginManager().enablePlugin(plugin);

        assertFalse(plugin.isEnabled());
        assertTrue(HandlerList.getRegisteredListeners(plugin).isEmpty());
        assertFalse(Files.exists(config.resolveSibling("ore-origins.sqlite")));
    }

    private BlockPlaceEvent placeNestedOre(Plugin plugin, int x) {
        var original = orePlacement(x);
        var nested = orePlacement(x + 1);
        Listener trigger = new Listener() {};
        server.getPluginManager().registerEvent(
            BlockPlaceEvent.class, trigger, EventPriority.HIGHEST,
            (listener, event) -> {
                if (event == original) server.getPluginManager().callEvent(nested);
            }, plugin
        );
        try {
            server.getPluginManager().callEvent(original);
            assertFalse(original.isCancelled());
            return nested;
        } finally {
            HandlerList.unregisterAll(trigger);
        }
    }

    private void callOreBreak(int x) {
        AtomicReference<Material> material = new AtomicReference<>(Material.IRON_ORE);
        Block ore = oreBlock(x, material::get);
        server.getPluginManager().callEvent(new BlockBreakEvent(ore, paperEventProxy(Player.class, Map.of())));
        material.set(Material.AIR);
    }

    private void callOrePlacement(int x) {
        server.getPluginManager().callEvent(orePlacement(x));
    }

    private static BlockPlaceEvent orePlacement(int x) {
        return new BlockPlaceEvent(
            oreBlock(x, () -> Material.IRON_ORE), null, null, null, null, true, EquipmentSlot.HAND
        );
    }

    private static Block oreBlock(int x, Supplier<Material> material) {
        UUID worldId = UUID.fromString("fdab89dd-8aac-4be0-9c26-8752ae6ce85e");
        World world = paperEventProxy(World.class, Map.of("getUID", worldId));
        return paperEventProxy(Block.class, Map.of(
            "getType", material, "getWorld", world, "getX", x, "getY", 64, "getZ", -20
        ));
    }

    private OriginDiagnostics drainedOriginDiagnostics() throws InterruptedException {
        long start = System.nanoTime();
        OriginDiagnostics diagnostics = originDiagnostics();
        while (diagnostics.pending() != 0) {
            assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5), "Writer did not drain");
            Thread.sleep(5);
            diagnostics = originDiagnostics();
        }
        return diagnostics;
    }

    private OriginDiagnostics originDiagnostics() {
        var report = diagnosticLines();
        assertTrue(report.get(0).startsWith("Ore-origin write measurement window:"));
        String batches = report.get(1);
        assertTrue(batches.matches("Ore-origin batches: [0-9]+ attempts, [0-9]+ succeeded, 0 failed"), batches);
        int successes = Integer.parseInt(batches.split(" ")[4]);
        assertTrue(report.get(2).startsWith("Approximate p95 batch write duration:"));
        int tracked = Integer.parseInt(report.get(3).substring("Tracked ore origins: ".length()));
        String pending = report.get(4).substring("Pending ore-origin changes: ".length());
        assertTrue(report.get(5).startsWith("Crop catch-up "));
        return new OriginDiagnostics(successes, tracked, Integer.parseInt(pending.split(" ")[0]));
    }

    private record OriginDiagnostics(int successes, int tracked, int pending) {}

    @Test
    void gameplayTelemetryDefaultsOnAndChangesOnlyAfterSuccessfulReload() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path config = plugin.getDataFolder().toPath().resolve("config.yml");
        Files.createDirectories(config.getParent());
        Files.writeString(config, "# existing file without telemetry settings\n");
        server.getPluginManager().enablePlugin(plugin);
        assertEquals("# existing file without telemetry settings\n", Files.readString(config));

        var player = server.addPlayer();
        assertEquals("You do not have permission to view DynamicBiomes diagnostics.",
            server.execute("db", player, "diagnostics").getSender().nextMessage());
        var report = diagnosticLines();
        assertTrue(report.stream().anyMatch(line -> line.startsWith("Telemetry window:")));
        assertTrue(report.stream().anyMatch(line -> line.startsWith("Terrain sampler since plugin startup:")));

        assertTrue(server.executeConsole("db", "season", "set", "minecraft:winter")
            .getSender().nextMessage().contains("minecraft:winter"));
        assertTrue(hasSeasonTelemetry());
        assertEquals("DynamicBiomes configuration reloaded.", reloadMessage());
        assertTrue(hasSeasonTelemetry());

        Files.writeString(config, "telemetry:\n  enabled: false\n  calculation-logs: 'true'\n");
        assertTrue(reloadMessage().startsWith("DynamicBiomes reload failed."));
        assertTrue(hasSeasonTelemetry());

        Files.writeString(config, "telemetry:\n  enabled: false\n  calculation-logs: true\n");
        assertEquals("DynamicBiomes configuration reloaded.", reloadMessage());
        assertTrue(diagnosticLines().contains("Telemetry disabled."));
        assertTrue(server.executeConsole("db", "season", "set", "minecraft:spring")
            .getSender().nextMessage().contains("minecraft:spring"));
        assertFalse(hasSeasonTelemetry());

        Files.writeString(config, "telemetry:\n  calculation-logs: true\n");
        assertEquals("DynamicBiomes configuration reloaded.", reloadMessage());
        assertFalse(hasSeasonTelemetry());
        assertTrue(diagnosticLines().contains("Calculation logs enabled."));
        assertTrue(server.executeConsole("db", "season", "set", "minecraft:summer")
            .getSender().nextMessage().contains("minecraft:summer"));
        assertTrue(hasSeasonTelemetry());
    }

    private boolean hasSeasonTelemetry() {
        return diagnosticLines().stream().anyMatch(line -> line.startsWith("season_change count=1 "));
    }

    private List<String> diagnosticLines() {
        var console = server.executeConsole("db", "diagnostics").getSender();
        List<String> lines = new ArrayList<>();
        String line;
        while ((line = console.nextMessage()) != null) lines.add(line);
        return lines;
    }

    @Test
    void invalidCropCatchUpReloadKeepsTheLastInstalledSetting() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        Path config = plugin.getDataFolder().toPath().resolve("config.yml");
        assertEquals("Crop catch-up disabled, evaluated=0, advanced=0, skipped=0, queued=0", cropDiagnostics());

        Files.writeString(config, "crop-catch-up:\n  enabled: true\n  max-active-ticks: 2\n");
        assertEquals("DynamicBiomes configuration reloaded.", reloadMessage());
        assertTrue(cropDiagnostics().startsWith("Crop catch-up enabled, evaluated=0, advanced=0, skipped=0, queued=0"));

        Files.writeString(config, "crop-catch-up:\n  enabled: false\n  max-active-ticks: 0\n");
        assertTrue(reloadMessage().startsWith("DynamicBiomes reload failed."));
        assertTrue(cropDiagnostics().startsWith("Crop catch-up enabled"));

        Files.writeString(config, "crop-catch-up:\n  enabled: false\n");
        assertEquals("DynamicBiomes configuration reloaded.", reloadMessage());
        assertTrue(cropDiagnostics().startsWith("Crop catch-up disabled"));
    }

    private String reloadMessage() {
        return server.executeConsole("db", "reload").getSender().nextMessage();
    }

    private String cropDiagnostics() {
        return diagnosticLines().get(5);
    }

    @Test
    void reloadAppliesNewScheduleWithoutResettingTheCurrentSeason() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        Path cycle = plugin.getDataFolder().toPath().resolve("season-cycle.yml");
        Files.writeString(cycle, """
            advancement:
              enabled: true
              initial-delay-ticks: 5
              interval-ticks: 7
            """);
        CommandResult setSeason = server.executeConsole("dynamicbiomes", "season", "set", "minecraft:autumn");
        assertTrue(setSeason.hasSucceeded());
        assertEquals("Current season: minecraft:autumn", setSeason.getSender().nextMessage());

        CommandResult reload = server.executeConsole("dynamicbiomes", "reload");

        assertEquals("DynamicBiomes configuration reloaded.", reload.getSender().nextMessage());
        assertEquals("Current season: minecraft:autumn", currentSeason());
        assertEquals(1, seasonTickListenerCount(plugin));
        performSeasonTicks(5);
        assertEquals("Current season: minecraft:winter", currentSeason());

        Files.writeString(cycle, """
            advancement:
              enabled: false
              initial-delay-ticks: 5
              interval-ticks: 7
            """);
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("dynamicbiomes", "reload").getSender().nextMessage()
        );
        performSeasonTicks(14);
        assertEquals("Current season: minecraft:winter", currentSeason());
    }

    @Test
    void badConfigurationLeavesTheActiveListenersAndScheduleInPlace() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path dataFolder = plugin.getDataFolder().toPath();
        Files.createDirectories(dataFolder);
        Files.writeString(dataFolder.resolve("season-cycle.yml"), """
            advancement:
              enabled: true
              initial-delay-ticks: 5
              interval-ticks: 7
            """);
        server.getPluginManager().enablePlugin(plugin);
        List<Listener> activeListeners = listenersFor(plugin);
        var command = server.getPluginCommand("dynamicbiomes");
        var activeExecutor = command.getExecutor();
        performSeasonTicks(2);
        Files.writeString(dataFolder.resolve("biome-profiles.yml"), """
            profiles:
              minecraft:forest:
                climate:
                  humidity: not-a-number
                  temperature: 0.5
                fertility: 0.5
            """);

        CommandResult reload = server.executeConsole("dynamicbiomes", "reload");

        assertEquals(
            "DynamicBiomes reload failed. See the server log for details.",
            reload.getSender().nextMessage()
        );
        assertEquals(activeListeners, listenersFor(plugin));
        assertEquals(activeExecutor, command.getExecutor());
        performSeasonTicks(2);
        assertEquals("Current season: minecraft:spring", currentSeason());
        performSeasonTicks(1);
        assertEquals("Current season: minecraft:summer", currentSeason());
    }

    @Test
    void misspelledCropGrowthOverridesRejectReloadAndKeepTheActiveListeners() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        Path cropGrowth = plugin.getDataFolder().toPath().resolve("crop-growth.yml");
        String configuration = """
            crops:
              wheat:
                growth-chance: 1.0
            biomes:
              minecraft:forest:
                wheat:
                  growth-chance: 0.0
            """;
        Files.writeString(cropGrowth, configuration);
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("dynamicbiomes", "reload").getSender().nextMessage()
        );
        List<Listener> activeListeners = listenersFor(plugin);

        Files.writeString(cropGrowth, configuration.replace("biomes:", "biomse:"));

        assertEquals(
            "DynamicBiomes reload failed. See the server log for details.",
            server.executeConsole("dynamicbiomes", "reload").getSender().nextMessage()
        );
        assertEquals(activeListeners, listenersFor(plugin));
    }

    @Test
    void invalidAnimalChanceLogsTheRuleAndKeepsTheActiveListeners() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        Path breeding = plugin.getDataFolder().toPath().resolve("animal-breeding.yml");
        Files.writeString(breeding, """
            cow: {minecraft:spring: 1.0}
            chicken: {minecraft:spring: 0.0}
            """);
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("dynamicbiomes", "reload").getSender().nextMessage()
        );
        List<Listener> activeListeners = listenersFor(plugin);
        MessageRecordingHandler handler = new MessageRecordingHandler();
        plugin.getLogger().addHandler(handler);

        Files.writeString(breeding, """
            cow: {minecraft:spring: 1.0}
            chicken: {minecraft:spring: 1.1}
            """);

        assertEquals(
            "DynamicBiomes reload failed. See the server log for details.",
            server.executeConsole("dynamicbiomes", "reload").getSender().nextMessage()
        );
        assertEquals(activeListeners, listenersFor(plugin));
        assertNotNull(handler.lastFailure);
        assertEquals(
            "Invalid breeding policy for chicken in " + breeding
                + ": Breeding chance for minecraft:spring must be within [0.0, 1.0]",
            handler.lastFailure.getMessage()
        );
    }

    @Test
    void validatesCalendarAndSeasonProfilesTogetherOnReload() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        Path dataFolder = plugin.getDataFolder().toPath();
        Files.writeString(dataFolder.resolve("season-cycle.yml"), """
            calendar: [minecraft:spring, test:monsoon]
            advancement:
              enabled: false
              initial-delay-ticks: 5
              interval-ticks: 7
            """);

        assertEquals(
            "DynamicBiomes reload failed. See the server log for details.",
            server.executeConsole("dynamicbiomes", "reload").getSender().nextMessage()
        );
        assertEquals("Current season: minecraft:spring", currentSeason());

        Path profiles = dataFolder.resolve("season-profiles.yml");
        Files.writeString(profiles, Files.readString(profiles) + """
              test:monsoon:
                climate-adjustment:
                  temperature: 0.1
                  humidity: 0.2
            """);
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("dynamicbiomes", "reload").getSender().nextMessage()
        );
        assertEquals(
            "Current season: test:monsoon",
            server.executeConsole("dynamicbiomes", "season", "set", "test:monsoon").getSender().nextMessage()
        );
        assertTrue(Files.readString(dataFolder.resolve("season-state.yml")).contains("test:monsoon"));

        Files.writeString(dataFolder.resolve("season-cycle.yml"), """
            calendar: [minecraft:spring, minecraft:summer]
            advancement:
              enabled: false
              initial-delay-ticks: 5
              interval-ticks: 7
            """);
        assertEquals(
            "DynamicBiomes reload failed. See the server log for details.",
            server.executeConsole("dynamicbiomes", "reload").getSender().nextMessage()
        );
        assertEquals("Current season: test:monsoon", currentSeason());
    }

    @Test
    void registersTheBiomeCommandAsPlayerOnly() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);

        assertNotNull(server.getPluginCommand("dynamicbiomes"));

        CommandResult result = server.executeConsole("dynamicbiomes", "biome");

        assertTrue(result.hasSucceeded());
        assertEquals(
            "This command can only be used by a player.",
            result.getSender().nextMessage()
        );
    }

    @Test
    void registersTheInspectCommandAsPlayerOnly() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);

        assertNotNull(server.getPluginCommand("dynamicbiomes"));

        CommandResult result = server.executeConsole("dynamicbiomes", "inspect");

        assertTrue(result.hasSucceeded());
        assertEquals(
            "This command can only be used by a player.",
            result.getSender().nextMessage()
        );
    }

    @Test
    void reloadReportsInactiveReferencesAndAllowsStagedSeasonProfiles() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        var log = new MessageRecordingHandler();
        plugin.getLogger().addHandler(log);
        server.getPluginManager().enablePlugin(plugin);
        log.messages.clear();
        Path dataFolder = plugin.getDataFolder().toPath();
        Files.writeString(dataFolder.resolve("tree-growth.yml"), """
            biomes:
              minecraft:nether_wastes:
                growth-chance: 0.5
                seasonal-factors:
                  minecraft:wintr: 0.5
                  example:monsoon: 0.5
            """);
        Files.writeString(dataFolder.resolve("ore-drops.yml"), """
            biomes:
              minecraft:nether_wastes:
                ores:
                  minecraft:gold_ore:
                    multiplier:
                      min: 1
                      max: 1
                    seasonal-factors:
                      minecraft:wintr: 1
            """);
        Files.writeString(dataFolder.resolve("crop-growth.yml"), """
            crops:
              wheat:
                growth-chance: 0.5
                seasonal-factors: {minecraft:wintr: 1.0}
            biomes:
              minecraft:nether_wastes:
                crops:
                  wheat:
                    growth-chance: 0.5
            """);
        Files.writeString(dataFolder.resolve("crop-yields.yml"), """
            biomes:
              minecraft:nether_wastes:
                crops:
                  wheat:
                    multiplier:
                      min: 1.0
                      max: 1.0
                    seasonal-factors:
                      minecraft:wintr: 1.0
            """);
        Files.writeString(dataFolder.resolve("animal-breeding.yml"), """
            animals:
              cow:
                seasonal-chances:
                  minecraft:wintr: 0.5
            """);
        Files.writeString(dataFolder.resolve("season-profiles.yml"), """
              example:monsoon:
                climate-adjustment:
                  temperature: 0.0
                  humidity: 0.0
            """, java.nio.file.StandardOpenOption.APPEND);

        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );

        List<String> biomeRuleFiles = List.of("ore-drops.yml", "crop-growth.yml", "crop-yields.yml", "tree-growth.yml");
        for (String file : biomeRuleFiles) {
            assertTrue(log.messages.stream().anyMatch(message -> message.contains(file)
                && message.contains("minecraft:nether_wastes") && message.contains("biome-profiles.yml")), file);
        }
        for (String file : List.of("ore-drops.yml", "crop-growth.yml", "crop-yields.yml", "tree-growth.yml", "animal-breeding.yml")) {
            assertTrue(log.messages.stream().anyMatch(message -> message.contains(file)
                && message.contains("minecraft:wintr") && message.contains("season-profiles.yml")), file);
        }
        assertTrue(log.messages.stream().noneMatch(message -> message.contains("example:monsoon")));
    }

    @Test
    void partialCandidateRegistrationFailureLeavesTheActiveRuntimeUsable() throws IOException {
        MockBukkit.unmock();
        var failingServer = MockBukkit.mock(new RegistrationFailingServer());
        server = failingServer;
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path dataFolder = plugin.getDataFolder().toPath();
        Files.createDirectories(dataFolder);
        Path cycleFile = dataFolder.resolve("season-cycle.yml");
        Files.writeString(cycleFile, """
            advancement: {enabled: true, initial-delay-ticks: 3, interval-ticks: 7}
            """);
        InspectWorld world = inspectWorld();
        Block ore = world.getBlockAt(0, 64, 2);
        ore.setType(Material.IRON_ORE);
        world.setBiome(0, 64, 2, Biome.PLAINS);
        PlayerMock player = inspector(world, ore);
        server.addPlayer(player);
        player.teleport(new Location(world, 0.5, 64, 0.5));
        server.getPluginManager().enablePlugin(plugin);
        assertEquals(1, seasonTickListenerCount(plugin));
        performSeasonTicks(1);
        server.execute("db", player, "hud", "on");
        assertEquals("DynamicBiomes HUD enabled.", player.nextMessage());
        var bar = player.getBossBars().iterator().next();
        server.getScheduler().performTicks(8);
        assertEquals(oreHud("Biome drops eligible"), bar.name());

        var command = server.getPluginCommand("dynamicbiomes");
        var initialExecutor = command.getExecutor();
        List<Listener> initialListeners = listenersFor(plugin);
        Files.writeString(cycleFile, """
            calendar: [minecraft:spring, minecraft:winter]
            advancement: {enabled: true, initial-delay-ticks: 1, interval-ticks: 7}
            """);
        Files.writeString(dataFolder.resolve("ore-drops.yml"), """
            minecraft:forest:
              ores:
                minecraft:iron_ore: {min: 1.0, max: 1.0}
            """);

        Set<String> lifecycleListenerNames = Set.of(
            "PaperInspectionHud", "PaperStormClimate", "PaperTerrainClimate", "PaperPlayerHeatStress"
        );
        List<Listener> lifecycleListeners = initialListeners.stream()
            .filter(listener -> lifecycleListenerNames.contains(listener.getClass().getSimpleName()))
            .toList();
        assertEquals(lifecycleListenerNames.size(), lifecycleListeners.size());
        failingServer.registrationsBeforeFailure = initialListeners.size() - lifecycleListeners.size();
        assertEquals(
            "DynamicBiomes reload failed. See the server log for details.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        assertEquals(0, failingServer.registrationsBeforeFailure);
        assertEquals(initialExecutor, command.getExecutor());
        assertEquals(initialListeners, listenersFor(plugin));
        server.getScheduler().performTicks(4);
        assertEquals(Set.of(bar), player.getBossBars());
        assertEquals(oreHud("Biome drops eligible"), bar.name());

        performSeasonTicks(1);
        assertEquals("Current season: minecraft:spring", currentSeason());
        performSeasonTicks(1);
        assertEquals("Current season: minecraft:summer", currentSeason());

        assertEquals("Current season: minecraft:spring",
            server.executeConsole("db", "season", "set", "minecraft:spring").getSender().nextMessage());
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        assertEquals(initialListeners.size(), listenersFor(plugin).size());
        assertEquals(Set.copyOf(lifecycleListeners),
            Set.copyOf(listenersFor(plugin).stream().filter(initialListeners::contains).toList()));
        server.getScheduler().performTicks(4);
        assertEquals(Set.of(bar), player.getBossBars());
        assertEquals(oreHud("Vanilla drops"), bar.name());
        performSeasonTicks(1);
        assertEquals("Current season: minecraft:winter", currentSeason());
    }

    @Test
    void completesAllowedCommandsAndUsesTheCalendarFromTheActiveRuntime() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);
        var command = server.getPluginCommand("dynamicbiomes");
        var unprivileged = (CommandSender) Proxy.newProxyInstance(
            CommandSender.class.getClassLoader(),
            new Class<?>[] { CommandSender.class },
            (proxy, method, arguments) -> {
                if ("hasPermission".equals(method.getName())) {
                    return false;
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );
        var operator = server.getConsoleSender();

        assertEquals(
            List.of("season", "biome", "inspect"),
            command.tabComplete(unprivileged, "db", new String[] { "" })
        );
        assertEquals(List.of(), command.tabComplete(unprivileged, "db", new String[] { "season", "" }));
        assertEquals(List.of("reload"), command.tabComplete(operator, "db", new String[] { "R" }));
        assertEquals(List.of("set"), command.tabComplete(operator, "db", new String[] { "season", "S" }));
        assertEquals(
            List.of("minecraft:spring", "minecraft:summer"),
            command.tabComplete(operator, "db", new String[] { "season", "set", "minecraft:s" })
        );

        Path dataFolder = plugin.getDataFolder().toPath();
        Files.writeString(dataFolder.resolve("season-cycle.yml"), """
            calendar: [minecraft:spring, minecraft:winter]
            advancement: {enabled: false, initial-delay-ticks: 5, interval-ticks: 7}
            """);
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("db", "reload").getSender().nextMessage()
        );
        assertEquals(
            List.of("minecraft:spring", "minecraft:winter"),
            command.tabComplete(operator, "db", new String[] { "season", "set", "" })
        );
    }

    @Test
    void withDefaultSeasonCyclePluginDoesNotRegisterASeasonTickListener() {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        server.getPluginManager().enablePlugin(plugin);

        assertEquals(0, seasonTickListenerCount(plugin));
    }

    @Test
    void advancesOnConfiguredTicksAcrossThePaperTickCounterWrap() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path dataFolder = plugin.getDataFolder().toPath();
        Files.createDirectories(dataFolder);
        Files.writeString(dataFolder.resolve("season-cycle.yml"), """
            advancement:
              enabled: true
              initial-delay-ticks: 5
              interval-ticks: 7
            """);
        tickNumber = Integer.MAX_VALUE - 1;

        server.getPluginManager().enablePlugin(plugin);

        assertEquals(1, seasonTickListenerCount(plugin));
        performSeasonTicks(4);
        assertEquals("Current season: minecraft:spring", currentSeason());
        performSeasonTicks(1);
        assertEquals("Current season: minecraft:summer", currentSeason());
        performSeasonTicks(6);
        assertEquals("Current season: minecraft:summer", currentSeason());
        performSeasonTicks(1);
        assertEquals("Current season: minecraft:autumn", currentSeason());
    }

    @Test
    void reloadReplacesTheRemainingDelayAndRetainsFullLongTickCounts() throws IOException {
        Plugin plugin = MockBukkit.loadJar(System.getProperty("dynamicBiomes.pluginJar"));
        Path dataFolder = plugin.getDataFolder().toPath();
        Files.createDirectories(dataFolder);
        Path cycle = dataFolder.resolve("season-cycle.yml");
        String configuration = """
            advancement:
              enabled: true
              initial-delay-ticks: %d
              interval-ticks: %d
            """;
        Files.writeString(cycle, configuration.formatted(3, 7));
        server.getPluginManager().enablePlugin(plugin);
        performSeasonTicks(2);

        Files.writeString(cycle, configuration.formatted(Long.MAX_VALUE, 7));
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("dynamicbiomes", "reload").getSender().nextMessage()
        );
        assertEquals(1, seasonTickListenerCount(plugin));
        performSeasonTicks(10);
        assertEquals("Current season: minecraft:spring", currentSeason());

        Files.writeString(cycle, configuration.formatted(0, Long.MAX_VALUE));
        assertEquals(
            "DynamicBiomes configuration reloaded.",
            server.executeConsole("dynamicbiomes", "reload").getSender().nextMessage()
        );
        assertEquals("Current season: minecraft:spring", currentSeason());
        performSeasonTicks(1);
        assertEquals("Current season: minecraft:summer", currentSeason());
        performSeasonTicks(10);
        assertEquals("Current season: minecraft:summer", currentSeason());
    }

    private void performSeasonTicks(int count) {
        for (int i = 0; i < count; i++) {
            server.getPluginManager().callEvent(new ServerTickStartEvent(++tickNumber));
        }
    }

    private static long seasonTickListenerCount(Plugin plugin) {
        return Arrays.stream(ServerTickStartEvent.getHandlerList().getRegisteredListeners())
            .filter(registration -> registration.getPlugin() == plugin)
            .filter(registration -> registration.getListener().getClass().getSimpleName()
                .equals("PaperSeasonAdvancementListener"))
            .count();
    }

    private String currentSeason() {
        return server.executeConsole("dynamicbiomes", "season").getSender().nextMessage();
    }

    private static List<Listener> listenersFor(Plugin plugin) {
        return HandlerList.getRegisteredListeners(plugin).stream()
            .map(registeredListener -> registeredListener.getListener())
            .distinct()
            .toList();
    }

    private static final class RegistrationFailingServer extends ServerMock {
        private int registrationsBeforeFailure;

        private final PluginManagerMock pluginManager = new PluginManagerMock(this) {
            @Override
            public void registerEvents(Listener listener, Plugin plugin) {
                super.registerEvents(listener, plugin);
                if (registrationsBeforeFailure > 0 && --registrationsBeforeFailure == 0) {
                    throw new IllegalStateException("Simulated event registration failure");
                }
            }
        };

        @Override
        public PluginManagerMock getPluginManager() {
            return pluginManager;
        }
    }

    private static final class MessageRecordingHandler extends Handler {
        private final List<String> messages = new ArrayList<>();
        private Throwable lastFailure;

        @Override
        public void publish(LogRecord record) {
            messages.add(record.getMessage());
            if (record.getThrown() != null) {
                lastFailure = record.getThrown();
            }
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}
    }
}
