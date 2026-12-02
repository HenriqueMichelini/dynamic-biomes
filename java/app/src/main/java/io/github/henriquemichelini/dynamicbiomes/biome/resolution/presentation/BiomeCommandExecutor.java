package io.github.henriquemichelini.dynamicbiomes.biome.resolution.presentation;

import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState;
import io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain.EcologicalRegionState.SkyWeather;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.EcologicalRegionId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.Locale;
import java.util.Optional;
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

    private final BiomeResolver biomeResolver;
    private final CurrentSeasonQuery currentSeason;
    private final SeasonProfileProvider seasonProfiles;

    public BiomeCommandExecutor(
        @NonNull BiomeResolver biomeResolver,
        @NonNull CurrentSeasonQuery currentSeason,
        @NonNull SeasonProfileProvider seasonProfiles
    ) {
        this.biomeResolver = biomeResolver;
        this.currentSeason = currentSeason;
        this.seasonProfiles = seasonProfiles;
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

        try {
            BiomeContext context = biomeResolver.resolveClimate(positionOf(player));
            sendStatus(sender, context.biomeId().value(), "supported");
            sendProfile(sender, context.profile());
            context.ecologicalState().ifPresent(state -> sendEcologicalState(sender, state));
            sendEffectiveClimate(sender, context);
        } catch (UnsupportedBiomeException exception) {
            String biomeId = exception
                .biomeId()
                .map(BiomeId::value)
                .orElse("unknown");
            sendStatus(sender, biomeId, "unsupported");
        }

        return true;
    }

    public Optional<BiomeId> biomeIdAt(Player player) {
        try {
            return Optional.of(biomeResolver.resolve(positionOf(player)).biomeId());
        } catch (UnsupportedBiomeException exception) {
            return exception.biomeId();
        }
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

    private void sendEffectiveClimate(CommandSender sender, BiomeContext context) {
        SeasonClimateAdjustment season = seasonProfiles.profileFor(currentSeason.currentSeason()).climateAdjustment();
        ClimateProfile effective = context.effectiveClimate(season.humidity().factor(), season.temperature().factor());
        sender.sendMessage("Effective temperature: " + effective.temperature().normalized());
        sender.sendMessage("Effective humidity: " + effective.humidity().normalized());
        if (context.stormIntensity().isPresent()) {
            sender.sendMessage("Local storm intensity: " + context.stormIntensity().get().normalized());
        } else if (context.ecologicalState().filter(state -> state.weather() != SkyWeather.CLEAR).isPresent()) {
            sender.sendMessage("Local storm effect: none");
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
