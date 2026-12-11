package io.github.henriquemichelini.dynamicbiomes.biome.dynamics.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent.Cause;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.Test;

class PaperStormClimateTest {
    @Test
    void measuresAcceptedTransitionsAndLogsAfterSeedUpdates() {
        AtomicBoolean storm = new AtomicBoolean();
        AtomicReference<Long> seed = new AtomicReference<>();
        var data = (PersistentDataContainer) Proxy.newProxyInstance(
            PersistentDataContainer.class.getClassLoader(), new Class<?>[] { PersistentDataContainer.class },
            (proxy, method, args) -> switch (method.getName()) {
                case "set" -> { seed.set((Long) args[2]); yield null; }
                case "remove" -> { seed.set(null); yield null; }
                default -> throw new UnsupportedOperationException(method.getName());
            }
        );
        World world = (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[] { World.class },
            (proxy, method, args) -> switch (method.getName()) {
                case "hasSkyLight" -> true;
                case "hasStorm" -> storm.get();
                case "getPersistentDataContainer" -> data;
                default -> throw new UnsupportedOperationException(method.getName());
            }
        );
        List<Boolean> seedPresentWhenLogged = new ArrayList<>();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { seedPresentWhenLogged.add(seed.get() != null); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        Telemetry telemetry = new Telemetry(() -> 100, logger);
        telemetry.configure(true, false);
        PaperStormClimate climate = new PaperStormClimate(new NamespacedKey("dynamicbiomes", "storm-seed"), telemetry);

        WeatherChangeEvent cancelled = new WeatherChangeEvent(world, true, Cause.NATURAL);
        cancelled.setCancelled(true);
        climate.onWeatherChange(cancelled);
        assertNull(seed.get());
        climate.onWeatherChange(new WeatherChangeEvent(world, true, Cause.NATURAL));
        assertNotNull(seed.get());
        storm.set(true);
        climate.onWeatherChange(new WeatherChangeEvent(world, true, Cause.NATURAL));
        climate.onWeatherChange(new WeatherChangeEvent(world, false, Cause.NATURAL));
        assertNull(seed.get());

        var measurement = telemetry.snapshot().measurements().stream()
            .filter(candidate -> candidate.operation() == Operation.STORM_TRANSITION)
            .findFirst().orElseThrow();
        assertEquals(2, measurement.total());
        assertEquals(2L, measurement.outcomes().get(Outcome.APPLIED));
        assertEquals(List.of(true, false), seedPresentWhenLogged);
    }
}
