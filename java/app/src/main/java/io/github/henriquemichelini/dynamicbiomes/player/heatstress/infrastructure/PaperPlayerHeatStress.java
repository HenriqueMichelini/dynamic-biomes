package io.github.henriquemichelini.dynamicbiomes.player.heatstress.infrastructure;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.PLAYER_HEAT_BATCH;
import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.PLAYER_HEAT_CHECK;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import io.github.henriquemichelini.dynamicbiomes.player.heatstress.application.PlayerHeatStressService;
import io.github.henriquemichelini.dynamicbiomes.player.heatstress.application.PlayerHeatStressService.Sample;
import io.github.henriquemichelini.dynamicbiomes.player.heatstress.domain.PlayerHeatStress;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PaperPlayerHeatStress implements Listener {
    private static final int CHECK_INTERVAL_TICKS = 20;
    private static final double DAMAGE = 1.0;
    private static final PlayerHeatStress CLEAR = PlayerHeatStress.clear();
    private static final Component WARNING = Component.text(
        "Hot, humid air is causing heat stress. Move to cooler or drier air.", NamedTextColor.GOLD
    );

    private final Supplier<? extends Collection<? extends Player>> onlinePlayers;
    private final Telemetry telemetry;
    private final Map<UUID, PlayerHeatStress> exposure = new HashMap<>();
    private PlayerHeatStressService service;
    private int phase;

    public PaperPlayerHeatStress(Supplier<? extends Collection<? extends Player>> onlinePlayers) {
        this(onlinePlayers, Telemetry.disabled());
    }

    public PaperPlayerHeatStress(Supplier<? extends Collection<? extends Player>> onlinePlayers, Telemetry telemetry) {
        this.onlinePlayers = Objects.requireNonNull(onlinePlayers);
        this.telemetry = Objects.requireNonNull(telemetry);
    }

    public void useService(PlayerHeatStressService service) {
        this.service = service;
        if (service == null) exposure.clear();
    }

    @EventHandler
    public void onTickEnd(ServerTickEndEvent event) {
        phase = (phase + 1) % CHECK_INTERVAL_TICKS;
        if (service == null) return;
        var players = onlinePlayers.get();
        if (players.isEmpty()) return;

        long started = telemetry.start(PLAYER_HEAT_BATCH);
        boolean sampleBatch = telemetry.shouldLog(PLAYER_HEAT_BATCH);
        Sample[] sample = telemetry.sampleDue(PLAYER_HEAT_CHECK) ? new Sample[1] : null;
        Consumer<Sample> capture = sample == null ? null : value -> sample[0] = value;
        int checked = 0;
        Outcome outcome = Outcome.FAILED;
        telemetry.beginBatch();
        try {
            for (Player player : players) {
                UUID id = player.getUniqueId();
                if (Math.floorMod(id.hashCode(), CHECK_INTERVAL_TICKS) == phase && check(player, id, capture)) {
                    checked++;
                    if (capture != null && sample[0] != null) capture = null;
                }
            }
            outcome = Outcome.OBSERVED;
        } finally {
            telemetry.endBatch();
            telemetry.finish(PLAYER_HEAT_BATCH, started, outcome);
        }
        if (sampleBatch) {
            telemetry.logSample(PLAYER_HEAT_BATCH, outcome, "online=" + players.size() + " checked=" + checked);
        }
        if (sample != null && sample[0] != null && telemetry.shouldLog(PLAYER_HEAT_CHECK)) {
            Sample actual = sample[0];
            telemetry.logSample(PLAYER_HEAT_CHECK, actual.outcome(),
                "temperature=" + actual.climate().temperature().normalized()
                    + " humidity=" + actual.climate().humidity().normalized()
                    + " temperatureFactor=" + actual.adjustment().temperature().factor()
                    + " humidityFactor=" + actual.adjustment().humidity().factor()
                    + " previousChecks=" + actual.previousChecks() + " accumulatedChecks=" + actual.accumulatedChecks());
        }
    }

    private boolean check(Player player, UUID id, Consumer<Sample> capture) {
        GameMode mode = player.getGameMode();
        if (player.isDead() || mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) return false;

        Location location = player.getLocation();
        BlockPosition position = new BlockPosition(new WorldReference(location.getWorld().getUID()),
            location.getBlockX(), location.getBlockY(), location.getBlockZ());
        service.assess(position, exposure.getOrDefault(id, CLEAR), capture)
            .ifPresent(update -> apply(player, id, update));
        return true;
    }

    private void apply(Player player, UUID id, PlayerHeatStress.Update update) {
        if (update.stress().isClear()) {
            exposure.remove(id);
        } else {
            exposure.put(id, update.stress());
        }
        switch (update.effect()) {
            case NONE -> { }
            case WARN -> player.sendActionBar(WARNING);
            case DAMAGE -> player.damage(DAMAGE, DamageSource.builder(DamageType.DRY_OUT).build());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        exposure.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        exposure.remove(event.getEntity().getUniqueId());
    }
}
