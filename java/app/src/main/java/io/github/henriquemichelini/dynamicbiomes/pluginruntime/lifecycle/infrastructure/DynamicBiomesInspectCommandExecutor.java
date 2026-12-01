package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.animals.identity.infrastructure.PaperAnimalMapper;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

final class DynamicBiomesInspectCommandExecutor implements CommandExecutor {
    private static final String PLAYER_ONLY =
        "This command can only be used by a player.";
    private static final String USAGE = "Usage: /dynamicbiomes inspect";
    private static final String UNSUPPORTED_TARGET =
        "Inspection: target must be a supported ore, crop, or farm animal";
    private static final double TARGET_MAX_DISTANCE = 5.0;

    private final List<BiFunction<CommandSender, Block, Boolean>> blockDiagnostics;
    private final BiConsumer<CommandSender, Entity> animalDiagnostic;

    DynamicBiomesInspectCommandExecutor(
        List<BiFunction<CommandSender, Block, Boolean>> blockDiagnostics,
        BiConsumer<CommandSender, Entity> animalDiagnostic
    ) {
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

        Location eye = player.getEyeLocation();
        Vector origin = eye.toVector();
        RayTraceResult blockHit = player.rayTraceBlocks(TARGET_MAX_DISTANCE, FluidCollisionMode.NEVER);
        RayTraceResult animalHit = eye.getWorld().rayTraceEntities(
            eye, eye.getDirection(), TARGET_MAX_DISTANCE, 0.0,
            entity -> PaperAnimalMapper.kind(entity.getType()) != null
        );
        if (animalHit != null && (blockHit == null
            || animalHit.getHitPosition().distanceSquared(origin)
                < blockHit.getHitPosition().distanceSquared(origin))) {
            animalDiagnostic.accept(sender, animalHit.getHitEntity());
            return true;
        }

        if (blockHit == null) {
            sender.sendMessage("Target block: none");
            sender.sendMessage(UNSUPPORTED_TARGET);
            return true;
        }

        Block targetBlock = blockHit.getHitBlock();
        sender.sendMessage("Target block: " + targetBlock.getType().name());
        for (BiFunction<CommandSender, Block, Boolean> diagnostic : blockDiagnostics) {
            if (Boolean.TRUE.equals(diagnostic.apply(sender, targetBlock))) {
                return true;
            }
        }

        sender.sendMessage(UNSUPPORTED_TARGET);
        return true;
    }
}
