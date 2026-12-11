package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure.InspectionTargetSelector.AnimalTarget;
import io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure.InspectionTargetSelector.BlockTarget;
import io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure.InspectionTargetSelector.Target;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

final class PaperInspectionHud implements Listener {
    private static final int SAMPLE_INTERVAL_TICKS = 4;
    private final JavaPlugin plugin;
    private final InspectionTargetSelector targets;
    private final Telemetry telemetry;
    private final NamespacedKey preferenceKey;
    private final List<Map<UUID, Session>> sessionsByPhase = new ArrayList<>(SAMPLE_INTERVAL_TICKS);
    private int nextPhase;
    private BukkitTask task;
    private View view;

    PaperInspectionHud(JavaPlugin plugin, InspectionTargetSelector targets, Telemetry telemetry) {
        this.plugin = plugin;
        this.targets = targets;
        this.telemetry = telemetry;
        preferenceKey = new NamespacedKey(plugin, "inspection-hud");
        for (int phase = 0; phase < SAMPLE_INTERVAL_TICKS; phase++) {
            sessionsByPhase.add(new HashMap<>());
        }
    }

    void useView(View view) {
        this.view = view;
    }

    void start() {
        var server = plugin.getServer();
        server.getPluginManager().registerEvents(this, plugin);
        server.getOnlinePlayers().forEach(this::restore);
        task = server.getScheduler().runTaskTimer(plugin, this::refresh, 1L, 1L);
    }

    void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        HandlerList.unregisterAll(this);
        for (var sessions : sessionsByPhase) {
            sessions.values().forEach(session -> session.player.hideBossBar(session.bar));
            sessions.clear();
        }
    }

    boolean isEnabled(Player player) {
        return findSession(player.getUniqueId()) != null;
    }

    void setEnabled(Player player, boolean enabled) {
        var data = player.getPersistentDataContainer();
        if (enabled) {
            data.set(preferenceKey, PersistentDataType.BOOLEAN, true);
            show(player);
        } else {
            data.remove(preferenceKey);
            hide(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        restore(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        hide(event.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Session session = findSession(event.getPlayer().getUniqueId());
        if (session != null) {
            session.previousTarget = null;
            session.setTitle(view.idle().apply(session.player));
        }
    }

    private void restore(Player player) {
        if (player.getPersistentDataContainer().getOrDefault(preferenceKey, PersistentDataType.BOOLEAN, false)) {
            show(player);
        }
    }

    private void show(Player player) {
        UUID playerId = player.getUniqueId();
        var smallestPhase = sessionsByPhase.getFirst();
        for (var sessions : sessionsByPhase) {
            if (sessions.containsKey(playerId)) return;
            if (sessions.size() < smallestPhase.size()) {
                smallestPhase = sessions;
            }
        }
        smallestPhase.put(playerId, new Session(player, view.idle().apply(player)));
    }

    private void hide(Player player) {
        UUID playerId = player.getUniqueId();
        for (var sessions : sessionsByPhase) {
            Session session = sessions.remove(playerId);
            if (session != null) {
                session.player.hideBossBar(session.bar);
                return;
            }
        }
    }

    private Session findSession(UUID playerId) {
        for (var sessions : sessionsByPhase) {
            Session session = sessions.get(playerId);
            if (session != null) return session;
        }
        return null;
    }

    private void refresh() {
        var sessions = sessionsByPhase.get(nextPhase);
        nextPhase = (nextPhase + 1) % SAMPLE_INTERVAL_TICKS;
        if (sessions.isEmpty()) return;

        long started = telemetry.start(Operation.HUD_BATCH);
        Outcome outcome = Outcome.FAILED;
        int targeted = 0;
        telemetry.beginBatch();
        try {
            for (Session session : sessions.values()) {
                boolean renderedTarget = refreshSession(session);
                if (renderedTarget) targeted++;
                telemetry.count(Operation.HUD_SAMPLE, renderedTarget ? Outcome.OBSERVED : Outcome.UNAVAILABLE);
            }
            outcome = Outcome.OBSERVED;
        } finally {
            telemetry.endBatch();
            telemetry.finish(Operation.HUD_BATCH, started, outcome);
        }
        if (telemetry.shouldLog(Operation.HUD_BATCH)) {
            telemetry.logSample(Operation.HUD_BATCH, outcome,
                "sessions=" + sessions.size() + " targeted=" + targeted + " idle=" + (sessions.size() - targeted));
        }
    }

    private boolean refreshSession(Session session) {
        Target target = targets.select(session.player).orElse(null);
        Object key = switch (target) {
            case AnimalTarget animal -> animal.entity().getUniqueId();
            case BlockTarget hit -> blockKey(hit.block());
            case null -> null;
        };
        boolean settled = key != null && key.equals(session.previousTarget);
        session.previousTarget = key;
        Component summary = settled ? summary(target) : null;
        session.setTitle(summary == null ? view.idle().apply(session.player) : summary);
        return summary != null;
    }

    private BlockKey blockKey(Block block) {
        Material material = block.getType();
        if (view.blocks().firstMatch(material).isEmpty()) return null;
        return new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ(), material);
    }

    private Component summary(Target target) {
        return switch (target) {
            case AnimalTarget animal -> view.animal().apply(animal.entity());
            case BlockTarget block -> view.blocks().hudSummary(block.block()).orElse(null);
        };
    }

    static Component environmentTitle(String season, Player player) {
        var location = player.getLocation();
        var biome = location.getWorld().getBiome(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        return Component.text(displayName(season) + " · " + displayName(biome.getKey().toString()));
    }

    private static String displayName(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        return Arrays.stream(path.split("[_/-]+"))
            .filter(word -> !word.isEmpty())
            .map(word -> word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1))
            .collect(Collectors.joining(" "));
    }

    record View(
        Function<Player, Component> idle,
        BlockInspectionDiagnostics blocks,
        Function<Entity, Component> animal
    ) {}

    private record BlockKey(UUID world, int x, int y, int z, Material material) {}

    private static final class Session {
        private final Player player;
        private final BossBar bar;
        private Object previousTarget;

        private Session(Player player, Component title) {
            this.player = player;
            bar = BossBar.bossBar(title, 1.0f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
            player.showBossBar(bar);
        }

        private void setTitle(Component title) {
            if (!title.equals(bar.name())) {
                bar.name(title);
            }
        }
    }
}
