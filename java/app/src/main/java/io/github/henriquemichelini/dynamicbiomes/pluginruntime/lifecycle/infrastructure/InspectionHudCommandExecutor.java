package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import java.util.List;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

final class InspectionHudCommandExecutor implements TabExecutor {
    private static final String USAGE = "Use /db hud on or /db hud off.";
    private static final List<String> OPTIONS = List.of("on", "off");
    private final PaperInspectionHud hud;

    InspectionHudCommandExecutor(PaperInspectionHud hud) {
        this.hud = hud;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used by a player.");
        } else if (args.length == 1) {
            String status = hud.isEnabled(player) ? "on" : "off";
            sender.sendMessage("DynamicBiomes HUD is " + status + ". " + USAGE);
        } else if (args.length == 2 && OPTIONS.contains(args[1].toLowerCase(Locale.ROOT))) {
            boolean enabled = args[1].equalsIgnoreCase("on");
            hud.setEnabled(player, enabled);
            sender.sendMessage(enabled ? "DynamicBiomes HUD enabled." : "DynamicBiomes HUD disabled.");
        } else {
            sender.sendMessage(USAGE);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (sender instanceof Player && args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return OPTIONS.stream().filter(option -> option.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
