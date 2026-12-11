package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure.InspectionTargetSelector.AnimalTarget;
import io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure.InspectionTargetSelector.BlockTarget;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Objects;
import java.util.function.BiConsumer;
import org.bukkit.Material;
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
    private final BlockInspectionDiagnostics blockDiagnostics;
    private final BiConsumer<CommandSender, Entity> animalDiagnostic;
    private final Telemetry telemetry;

    DynamicBiomesInspectCommandExecutor(
        InspectionTargetSelector targets,
        BlockInspectionDiagnostics blockDiagnostics,
        BiConsumer<CommandSender, Entity> animalDiagnostic,
        Telemetry telemetry
    ) {
        this.targets = Objects.requireNonNull(targets);
        this.blockDiagnostics = Objects.requireNonNull(blockDiagnostics);
        this.animalDiagnostic = Objects.requireNonNull(animalDiagnostic);
        this.telemetry = Objects.requireNonNull(telemetry);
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

        long started = telemetry.start(Operation.INSPECT_COMMAND);
        Outcome outcome = Outcome.FAILED;
        String targetKind;
        Material material = null;
        try {
            switch (targets.select(player).orElse(null)) {
                case AnimalTarget animal -> {
                    animalDiagnostic.accept(sender, animal.entity());
                    outcome = Outcome.OBSERVED;
                    targetKind = "animal";
                }
                case BlockTarget block -> {
                    material = block.block().getType();
                    outcome = inspectBlock(sender, block.block(), material);
                    targetKind = "block";
                }
                case null -> {
                    sender.sendMessage("Target block: none");
                    sender.sendMessage(UNSUPPORTED_TARGET);
                    outcome = Outcome.UNAVAILABLE;
                    targetKind = "none";
                }
            }
        } finally {
            telemetry.finish(Operation.INSPECT_COMMAND, started, outcome);
        }
        if (telemetry.shouldLog(Operation.INSPECT_COMMAND)) {
            String fields = "target=" + targetKind;
            if (material != null) fields += " material=" + material.name();
            telemetry.logSample(Operation.INSPECT_COMMAND, outcome, fields);
        }
        return true;
    }

    private Outcome inspectBlock(CommandSender sender, Block targetBlock, Material material) {
        sender.sendMessage("Target block: " + material.name());
        var diagnostic = blockDiagnostics.firstMatch(material);
        if (diagnostic.isEmpty()) {
            sender.sendMessage(UNSUPPORTED_TARGET);
            return Outcome.UNAVAILABLE;
        }
        diagnostic.get().chat().accept(sender, targetBlock);
        return Outcome.OBSERVED;
    }
}
