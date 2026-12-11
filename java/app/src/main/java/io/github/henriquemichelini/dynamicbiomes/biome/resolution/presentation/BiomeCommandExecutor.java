package io.github.henriquemichelini.dynamicbiomes.biome.resolution.presentation;

import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState.SkyWeather;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeClimateQuery;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.TerrainClimate;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.EcologicalRegionId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Locale;
import lombok.NonNull;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class BiomeCommandExecutor implements CommandExecutor {

    private static final String PLAYER_ONLY =
        "This command can only be used by a player.";
    private static final String USAGE = "Usage: /dynamicbiomes biome";

    private final BiomeClimateQuery biomeClimate;
    private final CurrentSeasonQuery currentSeason;
    private final SeasonProfileProvider seasonProfiles;
    private final Telemetry telemetry;

    public BiomeCommandExecutor(
        @NonNull BiomeClimateQuery biomeClimate,
        @NonNull CurrentSeasonQuery currentSeason,
        @NonNull SeasonProfileProvider seasonProfiles
    ) {
        this(biomeClimate, currentSeason, seasonProfiles, Telemetry.disabled());
    }

    public BiomeCommandExecutor(
        @NonNull BiomeClimateQuery biomeClimate,
        @NonNull CurrentSeasonQuery currentSeason,
        @NonNull SeasonProfileProvider seasonProfiles,
        @NonNull Telemetry telemetry
    ) {
        this.biomeClimate = biomeClimate;
        this.currentSeason = currentSeason;
        this.seasonProfiles = seasonProfiles;
        this.telemetry = telemetry;
    }

    @Override
    public boolean onCommand(
        CommandSender sender,
        Command command,
        String label,
        String[] args
    ) {
        if (args.length != 1 || !args[0].equalsIgnoreCase("biome")) {
            sender.sendMessage(USAGE);
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(PLAYER_ONLY);
            return true;
        }

        long started = telemetry.start(Operation.BIOME_COMMAND);
        Outcome outcome = Outcome.FAILED;
        String fields = null;
        try {
            BiomeContext context = biomeClimate.resolveClimate(positionOf(player));
            sendStatus(sender, context.biomeId().value(), "supported");
            sendProfile(sender, context.profile());
            context.ecologicalState().ifPresent(state -> sendEcologicalState(sender, state));
            fields = sendEffectiveClimate(sender, context);
            outcome = Outcome.OBSERVED;
        } catch (UnsupportedBiomeException exception) {
            String biomeId = exception
                .biomeId()
                .map(BiomeId::value)
                .orElse("unknown");
            sendStatus(sender, biomeId, "unsupported");
            if (exception.biomeId().isEmpty()) sender.sendMessage("Terrain climate: unknown");
            outcome = Outcome.UNAVAILABLE;
            if (telemetry.shouldLog(Operation.BIOME_COMMAND)) fields = "biome=" + biomeId;
        } finally {
            telemetry.finish(Operation.BIOME_COMMAND, started, outcome);
        }
        if (fields != null) {
            telemetry.logSample(Operation.BIOME_COMMAND, outcome, fields);
        }

        return true;
    }

    private static BlockPosition positionOf(@NonNull Player player) {
        @NonNull
        Location location = player.getLocation();
        @NonNull
        World world = location.getWorld();
        return new BlockPosition(
            new WorldReference(world.getUID()),
            location.getBlockX(),
            location.getBlockY(),
            location.getBlockZ()
        );
    }

    private static void sendStatus(
        CommandSender sender,
        String biomeId,
        String profileStatus
    ) {
        sender.sendMessage("Current biome: " + biomeId);
        sender.sendMessage("DynamicBiomes profile: " + profileStatus);
    }

    private static void sendProfile(CommandSender sender, BiomeProfile profile) {
        sender.sendMessage(
            "Biome temperature: " + profile.climate().temperature().normalized()
        );
        sender.sendMessage(
            "Biome humidity: " + profile.climate().humidity().normalized()
        );
        sender.sendMessage("Biome soil fertility: " + profile.fertility().normalized());
    }

    private String sendEffectiveClimate(CommandSender sender, BiomeContext context) {
        var seasonId = currentSeason.currentSeason();
        SeasonClimateAdjustment season = seasonProfiles.profileFor(seasonId).climateAdjustment();
        ClimateProfile effective = context.effectiveClimate(season.humidity().factor(), season.temperature().factor());
        context.terrainClimate().ifPresent(terrain -> sendTerrain(sender, terrain));
        sender.sendMessage(String.format(Locale.ROOT, "Season climate factors: temperature x%.3f, humidity x%.3f",
            season.temperature().factor(), season.humidity().factor()));
        sender.sendMessage("Effective temperature: " + effective.temperature().normalized());
        sender.sendMessage("Effective humidity: " + effective.humidity().normalized());
        if (context.stormIntensity().isPresent()) {
            var storm = context.stormIntensity().get();
            sender.sendMessage("Local storm intensity: " + storm.normalized());
            sender.sendMessage(String.format(Locale.ROOT, "Storm adjustment: temperature %+.3f, humidity %+.3f",
                -storm.temperatureDrop(), storm.humidityIncrease()));
        } else if (context.ecologicalState().filter(state -> state.weather() != SkyWeather.CLEAR).isPresent()) {
            sender.sendMessage("Local storm effect: none");
        }
        if (!telemetry.shouldLog(Operation.BIOME_COMMAND)) return null;
        return "biome=" + context.biomeId().value() + " season=" + seasonId.value()
            + " base_temperature=" + context.profile().climate().temperature().normalized()
            + " base_humidity=" + context.profile().climate().humidity().normalized()
            + " season_temperature_factor=" + season.temperature().factor()
            + " season_humidity_factor=" + season.humidity().factor()
            + " terrain=" + context.terrainClimate().map(terrain -> terrain.state().name()).orElse("unknown")
            + " storm_intensity=" + context.stormIntensity().map(storm -> Double.toString(storm.normalized())).orElse("none")
            + " effective_temperature=" + effective.temperature().normalized()
            + " effective_humidity=" + effective.humidity().normalized();
    }

    private static void sendTerrain(CommandSender sender, TerrainClimate terrain) {
        sender.sendMessage("Terrain climate: " + terrain.state().name().toLowerCase(Locale.ROOT));
        sender.sendMessage("Elevation: " + terrain.elevation() + " blocks (Y " + terrain.y()
            + ", sea level " + terrain.seaLevel() + ")");
        if (terrain.burialDepth().isPresent()) {
            sender.sendMessage("Burial depth: " + terrain.burialDepth().getAsInt() + " blocks");
        }
        if (terrain.resolved()) {
            sender.sendMessage(String.format(Locale.ROOT, "Terrain adjustment: temperature %+.3f, humidity %+.3f",
                terrain.temperatureAdjustment(), terrain.humidityAdjustment()));
        } else {
            sender.sendMessage("Effective values shown without a terrain adjustment");
        }
    }

    private static void sendEcologicalState(
        CommandSender sender,
        EcologicalRegionState state
    ) {
        EcologicalRegionId region = state.regionId();
        sender.sendMessage("Ecological region: " + region.x() + ", " + region.z());
        sender.sendMessage("World weather: " + state.weather().name().toLowerCase(Locale.ROOT));
        sender.sendMessage("World day phase: " + state.dayPhase().name().toLowerCase(Locale.ROOT));
    }
}
