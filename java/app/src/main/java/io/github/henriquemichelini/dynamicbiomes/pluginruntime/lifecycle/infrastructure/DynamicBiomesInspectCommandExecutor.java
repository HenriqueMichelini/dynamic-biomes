package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure.InspectionTargetSelector.AnimalTarget;
import io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure.InspectionTargetSelector.BlockTarget;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

final class DynamicBiomesInspectCommandExecutor implements CommandExecutor {
    private static final String PLAYER_ONLY =
        "This command can only be used by a player.";
    private static final String USAGE = "Usage: /dynamicbiomes inspect";
    private static final String UNSUPPORTED_TARGET =
        "Inspection: target must be a supported ore, crop, or farm animal";

    private final InspectionTargetSelector targets;
    private final List<BiFunction<CommandSender, Block, Boolean>> blockDiagnostics;
    private final BiConsumer<CommandSender, Entity> animalDiagnostic;

    DynamicBiomesInspectCommandExecutor(
        InspectionTargetSelector targets,
        List<BiFunction<CommandSender, Block, Boolean>> blockDiagnostics,
        BiConsumer<CommandSender, Entity> animalDiagnostic
    ) {
        this.targets = Objects.requireNonNull(targets);
        this.blockDiagnostics = List.copyOf(blockDiagnostics);
        this.animalDiagnostic = Objects.requireNonNull(animalDiagnostic);
    }

    @Override
    public boolean onCommand(
        CommandSender sender,
        Command command,
        String label,
        String[] args
    ) {
        if (args.length != 1 || !args[0].equalsIgnoreCase("inspect")) {
            sender.sendMessage(USAGE);
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(PLAYER_ONLY);
            return true;
        }

        switch (targets.select(player).orElse(null)) {
            case AnimalTarget animal -> animalDiagnostic.accept(sender, animal.entity());
            case BlockTarget block -> inspectBlock(sender, block.block());
            case null -> {
                sender.sendMessage("Target block: none");
                sender.sendMessage(UNSUPPORTED_TARGET);
            }
        }
        return true;
    }

    private void inspectBlock(CommandSender sender, Block targetBlock) {
        sender.sendMessage("Target block: " + targetBlock.getType().name());
        for (BiFunction<CommandSender, Block, Boolean> diagnostic : blockDiagnostics) {
            if (Boolean.TRUE.equals(diagnostic.apply(sender, targetBlock))) {
                return;
            }
        }

        sender.sendMessage(UNSUPPORTED_TARGET);
    }
}
