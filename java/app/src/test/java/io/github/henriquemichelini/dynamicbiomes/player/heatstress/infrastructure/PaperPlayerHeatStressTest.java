package io.github.henriquemichelini.dynamicbiomes.player.heatstress.infrastructure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate;
import io.github.henriquemichelini.dynamicbiomes.player.heatstress.application.PlayerHeatStressService;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class PaperPlayerHeatStressTest {
    @Test
    void samplesTheNextEligiblePhaseWhenTheFirstPhaseHasNoChecks() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        List<String> messages = new ArrayList<>();
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { messages.add(record.getMessage()); }
            @Override public void flush() {}
            @Override public void close() {}
        });
        Telemetry telemetry = new Telemetry(() -> 1, logger);
        telemetry.configure(true, true);

        UUID phaseTwo = new UUID(0, 2);
        World world = proxy(World.class, Map.of("getUID", new UUID(0, 1)));
        Player player = proxy(Player.class, Map.of("getUniqueId", phaseTwo, "getGameMode", GameMode.SURVIVAL,
            "isDead", false, "getLocation", new Location(world, 12, 63, 34)));
        PaperPlayerHeatStress listener = new PaperPlayerHeatStress(() -> List.of(player), telemetry);
        BiomeId biome = new BiomeId("minecraft:plains");
        BiomeProfile profile = new BiomeProfile(biome, new ClimateProfile(new Humidity(0.5), new Temperature(0.3)),
            new Fertility(0.5));
        var terrain = new TerrainClimate(63, 63, TerrainClimate.State.OPEN, OptionalInt.empty());
        listener.useService(new PlayerHeatStressService(
            position -> new BiomeContext(biome, profile, Optional.empty(), Optional.empty(), Optional.of(terrain)),
            () -> new SeasonId("minecraft:spring"),
            season -> new SeasonProfile(season, new SeasonClimateAdjustment(
                new SeasonalAdjustment(0.0), new SeasonalAdjustment(0.0)
            )),
            telemetry
        ));

        listener.onTickEnd(new ServerTickEndEvent(1, 0.0, 0));
        assertFalse(messages.stream().anyMatch(message -> message.contains("operation=player_heat_check")));
        listener.onTickEnd(new ServerTickEndEvent(2, 0.0, 0));
        String sample = messages.stream().filter(message -> message.contains("operation=player_heat_check"))
            .findFirst().orElseThrow();
        assertTrue(sample.contains("temperature=0.3 humidity=0.5"));
        assertFalse(sample.contains(phaseTwo.toString()));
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
