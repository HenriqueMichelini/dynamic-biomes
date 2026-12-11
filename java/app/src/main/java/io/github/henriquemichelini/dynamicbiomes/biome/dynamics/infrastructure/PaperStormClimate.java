package io.github.henriquemichelini.dynamicbiomes.biome.dynamics.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.StormIntensity;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Event;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.HeightMap;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.persistence.PersistentDataType;

public final class PaperStormClimate implements Listener {
    private final NamespacedKey seedKey;
    private final Telemetry telemetry;

    public PaperStormClimate(NamespacedKey seedKey) {
        this(seedKey, Telemetry.disabled());
    }

    public PaperStormClimate(NamespacedKey seedKey, Telemetry telemetry) {
        this.seedKey = Objects.requireNonNull(seedKey);
        this.telemetry = Objects.requireNonNull(telemetry);
    }

    public void initialize(World world) {
        if (!world.hasSkyLight()) {
            return;
        }
        var data = world.getPersistentDataContainer();
        if (!world.hasStorm()) {
            data.remove(seedKey);
        } else if (!data.has(seedKey, PersistentDataType.LONG)) {
            startStorm(world);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldLoad(WorldLoadEvent event) {
        initialize(event.getWorld());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWeatherChange(WeatherChangeEvent event) {
        World world = event.getWorld();
        // Paper fires the event before committing the new storm flag.
        boolean storming = event.toWeatherState();
        if (event.isCancelled() || !world.hasSkyLight() || storming == world.hasStorm()) {
            return;
        }
        long started = telemetry.start(Operation.STORM_TRANSITION);
        Outcome outcome = Outcome.FAILED;
        try {
            if (storming) {
                startStorm(world);
            } else {
                world.getPersistentDataContainer().remove(seedKey);
            }
            outcome = Outcome.APPLIED;
        } finally {
            telemetry.finish(Operation.STORM_TRANSITION, started, outcome);
        }
        telemetry.info(storming ? Event.STORM_STARTED : Event.STORM_ENDED, "cause=" + event.getCause());
    }

    /** Resolves local intensity during an active storm without loading the target chunk. */
    public Optional<StormIntensity> intensityAt(World world, BlockPosition position, BiomeId biomeId) {
        int x = position.x();
        int z = position.z();
        if (!world.hasSkyLight() || !world.isChunkLoaded(x >> 4, z >> 4)) {
            return Optional.empty();
        }
        Long seed = stormSeed(world);
        if (seed == null || world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING) > position.y()) {
            return Optional.empty();
        }
        return Optional.of(StormIntensity.forBiome(seed, biomeId));
    }

    /** Uses exposure confirmed by the current loaded terrain observation. */
    public Optional<StormIntensity> intensityInExposedColumn(World world, BiomeId biomeId) {
        Long seed = stormSeed(world);
        return seed == null ? Optional.empty() : Optional.of(StormIntensity.forBiome(seed, biomeId));
    }

    private Long stormSeed(World world) {
        return world.getPersistentDataContainer().get(seedKey, PersistentDataType.LONG);
    }

    private void startStorm(World world) {
        world.getPersistentDataContainer().set(seedKey, PersistentDataType.LONG, ThreadLocalRandom.current().nextLong());
    }
}
