package io.github.henriquemichelini.dynamicbiomes.animals.temperature.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.application.AnimalTemperatureStressService;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Animals;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

class PaperAnimalTemperatureListenerTest {
    @Test
    void sweepsEverySixHundredTicksAndLimitsEachBatchToTickingFarmAnimals() {
        List<Animals> animals = new ArrayList<>();
        World world = proxy(World.class, Map.of("getEntitiesByClass", animals, "getUID", new UUID(0, 1)));
        Animals tickingCow = proxy(Animals.class, Map.of(
            "getType", EntityType.COW, "isTicking", true, "isValid", true, "isDead", false,
            "getLocation", new Location(world, 0, 64, 0), "getWorld", world
        ));
        animals.addAll(Collections.nCopies(129, tickingCow));
        animals.add(proxy(Animals.class, Map.of("getType", EntityType.CHICKEN, "isTicking", false)));
        animals.add(proxy(Animals.class, Map.of("getType", EntityType.WOLF)));

        AtomicInteger checks = new AtomicInteger();
        AnimalClimateService climate = new AnimalClimateService(
            position -> {
                checks.incrementAndGet();
                throw new UnsupportedBiomeException("No biome profile");
            },
            id -> { throw new AssertionError("A missing biome cannot produce a climate"); }
        );
        PaperAnimalTemperatureListener listener = new PaperAnimalTemperatureListener(
            () -> List.of(world),
            new AnimalTemperatureStressService(() -> new SeasonId("minecraft:winter"), climate, () -> {
                throw new AssertionError("A missing climate cannot damage an animal");
            })
        );

        for (int tick = 1; tick < 600; tick++) {
            listener.onTickEnd(new ServerTickEndEvent(tick, 0.0, 0L));
        }
        assertEquals(0, checks.get());
        listener.onTickEnd(new ServerTickEndEvent(600, 0.0, 0L));
        assertEquals(128, checks.get());
        listener.onTickEnd(new ServerTickEndEvent(601, 0.0, 0L));
        assertEquals(129, checks.get());
        listener.onTickEnd(new ServerTickEndEvent(602, 0.0, 0L));
        assertEquals(129, checks.get());
    }

    private static <T> T proxy(Class<T> type, Map<String, Object> methods) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
            (proxy, method, args) -> {
                if (!methods.containsKey(method.getName())) {
                    throw new AssertionError("Unexpected call to " + method.getName());
                }
                return methods.get(method.getName());
            }));
    }
}
