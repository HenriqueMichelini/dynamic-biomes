package io.github.henriquemichelini.dynamicbiomes.seasons.cycle.presentation;

import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonNotInCalendarException;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.SeasonStatePersistenceException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.InvalidSeasonIdException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

public final class SeasonCommandExecutor implements TabExecutor {
    private static final String USAGE = "Usage: /dynamicbiomes season";
    private static final String SET_USAGE = "Usage: /dynamicbiomes season [set <namespaced-id>]";
    private static final String SET_PERMISSION = "dynamicbiomes.admin.season";

    private final CurrentSeasonQuery currentSeasonQuery;
    private final Consumer<SeasonId> updateSeason;
    private final List<SeasonId> selectableSeasons;

    public SeasonCommandExecutor(CurrentSeasonQuery currentSeasonQuery) {
        this(currentSeasonQuery, null);
    }

    public SeasonCommandExecutor(
        CurrentSeasonQuery currentSeasonQuery,
        Consumer<SeasonId> updateSeason
    ) {
        this(currentSeasonQuery, updateSeason, List.of());
    }

    public SeasonCommandExecutor(
        CurrentSeasonQuery currentSeasonQuery,
        Consumer<SeasonId> updateSeason,
        List<SeasonId> selectableSeasons
    ) {
        this.currentSeasonQuery = Objects.requireNonNull(currentSeasonQuery);
        this.updateSeason = updateSeason;
        this.selectableSeasons = List.copyOf(selectableSeasons);
    }

    @Override
    public boolean onCommand(
        CommandSender sender,
        Command command,
        String label,
        String[] args
    ) {
        if (args.length == 1 && args[0].equalsIgnoreCase("season")) {
            sender.sendMessage(
                "Current season: " + currentSeasonQuery.currentSeason().value()
            );
            return true;
        }

        if (updateSeason != null && args.length == 3 && args[0].equalsIgnoreCase("season")
            && args[1].equalsIgnoreCase("set")) {
            setSeason(sender, args[2]);
            return true;
        }

        sender.sendMessage(updateSeason == null ? USAGE : SET_USAGE);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (updateSeason == null || !sender.hasPermission(SET_PERMISSION)) {
            return List.of();
        }
        if (args.length == 2 && "set".startsWith(args[1].toLowerCase(Locale.ROOT))) {
            return List.of("set");
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("set")) {
            String prefix = args[2].toLowerCase(Locale.ROOT);
            return selectableSeasons.stream().map(SeasonId::value).filter(id -> id.startsWith(prefix)).toList();
        }
        return List.of();
    }

    private void setSeason(CommandSender sender, String requestedSeason) {
        if (!sender.hasPermission(SET_PERMISSION)) {
            sender.sendMessage("You do not have permission to set the season.");
            return;
        }

        try {
            SeasonId season = new SeasonId(requestedSeason);
            updateSeason.accept(season);
            sender.sendMessage("Current season: " + season.value());
        } catch (InvalidSeasonIdException | SeasonNotInCalendarException exception) {
            sender.sendMessage(exception.getMessage());
        } catch (SeasonStatePersistenceException exception) {
            sender.sendMessage("Unable to set the current season. " + exception.getMessage());
        }
    }
}
