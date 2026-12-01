package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

final class DynamicBiomesCommandExecutor implements TabExecutor {
    private static final String DIAGNOSTICS_PERMISSION = "dynamicbiomes.admin.diagnostics";
    private static final String RELOAD_PERMISSION = "dynamicbiomes.admin.reload";

    private final CommandExecutor seasonCommandExecutor;
    private final CommandExecutor biomeCommandExecutor;
    private final CommandExecutor inspectCommandExecutor;
    private final TabExecutor hudCommandExecutor;
    private final CommandExecutor diagnosticsCommandExecutor;
    private final BooleanSupplier reload;

    DynamicBiomesCommandExecutor(
        CommandExecutor seasonCommandExecutor,
        CommandExecutor biomeCommandExecutor,
        CommandExecutor inspectCommandExecutor,
        TabExecutor hudCommandExecutor,
        CommandExecutor diagnosticsCommandExecutor,
        BooleanSupplier reload
    ) {
        this.seasonCommandExecutor = Objects.requireNonNull(seasonCommandExecutor);
        this.biomeCommandExecutor = Objects.requireNonNull(biomeCommandExecutor);
        this.inspectCommandExecutor = Objects.requireNonNull(inspectCommandExecutor);
        this.hudCommandExecutor = Objects.requireNonNull(hudCommandExecutor);
        this.diagnosticsCommandExecutor = Objects.requireNonNull(diagnosticsCommandExecutor);
        this.reload = Objects.requireNonNull(reload);
    }

    @Override
    public boolean onCommand(
        CommandSender sender,
        Command command,
        String label,
        String[] args
    ) {
        if (args.length > 0 && args[0].equalsIgnoreCase("season")) {
            return seasonCommandExecutor.onCommand(sender, command, label, args);
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("biome")) {
            return biomeCommandExecutor.onCommand(sender, command, label, args);
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("inspect")) {
            return inspectCommandExecutor.onCommand(sender, command, label, args);
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("hud")) {
            return hudCommandExecutor.onCommand(sender, command, label, args);
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("diagnostics")) {
            if (!sender.hasPermission(DIAGNOSTICS_PERMISSION)) {
                sender.sendMessage("You do not have permission to view DynamicBiomes diagnostics.");
            } else if (args.length != 1) {
                sender.sendMessage("Usage: /dynamicbiomes diagnostics");
            } else {
                return diagnosticsCommandExecutor.onCommand(sender, command, label, args);
            }
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission(RELOAD_PERMISSION)) {
                sender.sendMessage("You do not have permission to reload DynamicBiomes.");
            } else if (args.length != 1) {
                sender.sendMessage("Usage: /dynamicbiomes reload");
            } else if (reload.getAsBoolean()) {
                sender.sendMessage("DynamicBiomes configuration reloaded.");
            } else {
                sender.sendMessage("DynamicBiomes reload failed. See the server log for details.");
            }
            return true;
        }

        sender.sendMessage("Usage: /dynamicbiomes <" + String.join("|", subcommandsFor(sender)) + ">");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return subcommandsFor(sender).stream().filter(name -> name.startsWith(prefix)).toList();
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("hud")) {
            return hudCommandExecutor.onTabComplete(sender, command, alias, args);
        }
        if (args.length > 1 && args[0].equalsIgnoreCase("season") && seasonCommandExecutor instanceof TabCompleter completer) {
            return completer.onTabComplete(sender, command, alias, args);
        }
        return List.of();
    }

    private static List<String> subcommandsFor(CommandSender sender) {
        List<String> subcommands = new ArrayList<>(List.of("season", "biome", "inspect"));
        if (sender instanceof Player) {
            subcommands.add("hud");
        }
        if (sender.hasPermission(DIAGNOSTICS_PERMISSION)) {
            subcommands.add("diagnostics");
        }
        if (sender.hasPermission(RELOAD_PERMISSION)) {
            subcommands.add("reload");
        }
        return subcommands;
    }
}
